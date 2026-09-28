package com.yanxi.sync.internal.service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * 跨端同步（计划书 38 章——数据正确性红线域）：
 * - attempt = append-only 事件（两设备同题作答都保留，天然合并）；
 * - 会话题状态/收藏 = LWW（client_updated_at 最新者胜，同时间戳 device_id 字典序决胜）；
 * - client_op_id 幂等（重放不重复）；client_session_key 幂等（离线随机会话重放不重建）；
 * - 派生数据（SM-2/掌握度/统计）只由服务端从事件流计算（38.1——客户端不写派生值）；
 * - pull = sync_changelog 全局 seq 游标；批内事务，失败整批可安全重试（幂等）。
 */
@Service
public class SyncService {

    private final JdbcTemplate jdbc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public SyncService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Change(
            String entity,
            String entityId,
            String op,
            Map<String, Object> payload,
            String clientOpId,
            String clientUpdatedAt,
            String deviceId) {}

    /** 上行：逐条幂等应用 → 每条 accepted/conflict + 服务端当前值（38.2）。 */
    @Transactional
    public List<Map<String, Object>> push(Long userId, List<Change> changes) {
        List<Map<String, Object>> results = new ArrayList<>();
        for (Change c : changes) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("clientOpId", c.clientOpId());
            // RP-2 审计 MEDIUM-3a：deviceId/clientOpId 格式校验（防伪造垃圾决胜值/账本键注入）
            if (!SAFE_ID.matcher(c.deviceId() == null ? "" : c.deviceId()).matches()
                    || !SAFE_OP.matcher(c.clientOpId() == null ? "" : c.clientOpId())
                            .matches()) {
                r.put("accepted", false);
                r.put("duplicate", false);
                r.put("conflictReason", "deviceId/clientOpId 非法（8-64 位安全字符）");
                results.add(r);
                continue;
            }
            // 幂等：已应用过的 op 直接返回上次结论
            List<Map<String, Object>> seen = jdbc.queryForList(
                    "SELECT accepted, conflict_reason FROM sync_client_op WHERE client_op_id = ?", c.clientOpId());
            if (!seen.isEmpty()) {
                // TINYINT(1) 双形态（P6/P11 同坑）
                Object accepted = seen.get(0).get("accepted");
                r.put("accepted", accepted instanceof Boolean b ? b : ((Number) accepted).intValue() == 1);
                r.put("duplicate", true);
                r.put("conflictReason", seen.get(0).get("conflict_reason"));
                results.add(r);
                continue;
            }
            try {
                applyOne(userId, c);
                recordOp(c, true, null);
                r.put("accepted", true);
                r.put("duplicate", false);
            } catch (ApiException e) {
                recordOp(c, false, e.getMessage());
                r.put("accepted", false);
                r.put("duplicate", false);
                r.put("conflictReason", e.getMessage());
            }
            r.put("serverValue", serverValue(userId, c.entity(), c.entityId()));
            results.add(r);
        }
        return results;
    }

    private void applyOne(Long userId, Change c) {
        switch (c.entity()) {
            case "ATTEMPT" -> applyAttempt(userId, c);
            case "SESSION_STATE" -> applySessionState(userId, c);
            case "FAVORITE" -> applyFavorite(userId, c);
            case "SESSION_CREATE" -> applySessionCreate(userId, c);
            default -> throw new ApiException(ErrorCode.BAD_REQUEST, "未知同步实体：" + c.entity());
        }
        // 每条成功应用都写变更日志（下行 pull 数据源）
        jdbc.update(
                "INSERT INTO sync_changelog (user_id, entity, entity_id, op, payload, device_id, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                userId,
                c.entity(),
                c.entityId(),
                c.op(),
                toJson(c.payload()),
                c.deviceId(),
                Timestamp.valueOf(LocalDateTime.now()));
    }

    /** ATTEMPT：append-only——gr_attempt 追加（questionId/answer/result 事件字段全保留）。 */
    private void applyAttempt(Long userId, Change c) {
        Map<String, Object> p = c.payload();
        Long questionId = longOf(p.get("questionId"));
        if (questionId == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "ATTEMPT 缺 questionId");
        }
        // RP-2 审计 MEDIUM-3b：离线 attempt 红线（16.5）——仅 PUBLISHED+REAL_EXAM 题可入事件流
        Integer eligible = jdbc.queryForObject(
                "SELECT COUNT(*) FROM qb_question WHERE id = ? AND publish_status = 'PUBLISHED' "
                        + "AND origin = 'REAL_EXAM'",
                Integer.class,
                questionId);
        if (eligible == null || eligible == 0) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "题目不存在或不可训练（未发布/非真题）");
        }
        long attemptId = nextId();
        jdbc.update(
                "INSERT INTO gr_attempt (id, uuid, user_id, question_id, session_id, instance_id, answer, result, "
                        + "score_awarded, max_score, time_spent_ms, hint_used_count, graded_by, detail, created_at) "
                        + "VALUES (?, ?, ?, ?, 0, ?, ?, ?, 0, 0, ?, 0, 'OFFLINE_SYNC', ?, ?)",
                attemptId,
                truncate("sync-" + c.clientOpId(), 36),
                userId,
                questionId,
                attemptId + 1, // instance_id 与 (session_id=0) 组合受唯一键约束——离线事件各自独立编号
                answerJson(p.get("answer")),
                resultOf(p),
                intOr(p.get("timeSpentMs")),
                toJson(Map.of("clientUpdatedAt", c.clientUpdatedAt(), "deviceId", c.deviceId())),
                clientTime(c.clientUpdatedAt()));
    }

    /** SESSION_STATE：LWW——client_updated_at 最新者胜；同时间戳 device_id 字典序决胜（38.1）。 */
    private void applySessionState(Long userId, Change c) {
        // 会话题状态以 payload 存于 changelog 本身（服务端权威=事件流最新值）；
        // 冲突判定：同 entity 已有更新或同时间戳更大 device 的变更
        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT payload, device_id, created_at FROM sync_changelog "
                        + "WHERE user_id = ? AND entity = 'SESSION_STATE' AND entity_id = ? "
                        + "ORDER BY id DESC LIMIT 1",
                userId,
                c.entityId());
        if (!existing.isEmpty()) {
            Map<String, Object> prev = existing.get(0);
            int cmp = compareLww(
                    c.clientUpdatedAt(),
                    c.deviceId(),
                    str(((Map<?, ?>) fromJson(str(prev.get("payload")))).get("clientUpdatedAt")),
                    str(prev.get("device_id")));
            if (cmp < 0) {
                throw new ApiException(ErrorCode.SYNC_CONFLICT, "服务端有更新状态（LWW 落败——本条已记录不覆盖）");
            }
        }
    }

    /** FAVORITE：LWW（最后操作生效；payload.enabled）。 */
    private void applyFavorite(Long userId, Change c) {
        Boolean enabled = boolOf(c.payload().get("enabled"));
        if (enabled == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "FAVORITE 缺 enabled");
        }
        Long questionId = longOf(c.payload().get("questionId"));
        if (!enabled) {
            // 软删（无行可删=幂等无操作——离线未收藏时取消）
            jdbc.update(
                    "UPDATE sys_user_favorite SET deleted_at = ? WHERE user_id = ? AND question_id = ? "
                            + "AND deleted_at IS NULL",
                    clientTime(c.clientUpdatedAt()),
                    userId,
                    questionId);
        } else {
            jdbc.update(
                    "INSERT INTO sys_user_favorite (id, user_id, question_id, group_name, created_at) "
                            + "VALUES (?, ?, ?, ?, ?) AS new "
                            + "ON DUPLICATE KEY UPDATE deleted_at = NULL, created_at = new.created_at",
                    nextId(),
                    userId,
                    questionId,
                    str(c.payload().get("groupName")),
                    clientTime(c.clientUpdatedAt()));
        }
    }

    /** SESSION_CREATE：client_session_key 幂等（离线随机会话重放不重建）。 */
    private void applySessionCreate(Long userId, Change c) {
        String key = str(c.payload().get("clientSessionKey"));
        if (key.isBlank()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "SESSION_CREATE 缺 clientSessionKey");
        }
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pr_session WHERE user_id = ? AND client_session_key = ?",
                Integer.class,
                userId,
                key);
        if (exists != null && exists > 0) {
            throw new ApiException(ErrorCode.SYNC_CONFLICT, "会话已存在（clientSessionKey 幂等命中——不重复建）");
        }
        jdbc.update(
                "INSERT INTO pr_session (id, uuid, user_id, mode, status, config_snapshot, question_ids, "
                        + "client_session_key, created_at, updated_at) VALUES (?, ?, ?, ?, 'OFFLINE_PENDING', "
                        + "'{\"mode\":\"OFFLINE\"}', '[]', ?, ?, ?)",
                nextId(),
                "sync-" + key,
                userId,
                str(c.payload().getOrDefault("mode", "RANDOM")),
                key,
                clientTime(c.clientUpdatedAt()),
                clientTime(c.clientUpdatedAt()));
    }

    /** 下行：cursor 之后该用户的变更（38.2）。nextCursor=本批末条 id（续拉游标）。 */
    public Map<String, Object> pull(Long userId, long cursor, int limit) {
        int capped = Math.max(1, Math.min(200, limit));
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, entity, entity_id, op, payload, created_at FROM sync_changelog "
                        + "WHERE user_id = ? AND id > ? ORDER BY id LIMIT ?",
                userId,
                cursor,
                capped + 1);
        boolean hasMore = rows.size() > capped;
        if (hasMore) {
            rows = new ArrayList<>(rows.subList(0, capped));
        }
        long lastId =
                rows.isEmpty() ? cursor : ((Number) rows.get(rows.size() - 1).get("id")).longValue();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("changes", rows);
        out.put("nextCursor", lastId);
        out.put("hasMore", hasMore);
        return out;
    }

    /** 同步状态（38.4：待上行由客户端 outbox 报；服务端给最新 seq/时间）。 */
    public Map<String, Object> status(Long userId) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(
                "latestSeq",
                jdbc.queryForObject(
                        "SELECT COALESCE(MAX(id), 0) FROM sync_changelog WHERE user_id = ?", Long.class, userId));
        out.put(
                "lastChangeAt",
                jdbc.queryForObject(
                        "SELECT COALESCE(MAX(created_at), '1970-01-01') FROM sync_changelog WHERE user_id = ?",
                        String.class,
                        userId));
        out.put("serverTime", String.valueOf(LocalDateTime.now()));
        return out;
    }

    // ---------- helpers ----------

    /** LWW 比较：>0 胜出（新时间戳胜；同时间戳 device_id 字典序大者胜）。 */
    public static int compareLww(String timeA, String deviceA, String timeB, String deviceB) {
        int t = String.valueOf(timeA).compareTo(String.valueOf(timeB));
        return t != 0 ? t : String.valueOf(deviceA).compareTo(String.valueOf(deviceB));
    }

    private static String resultOf(Map<String, Object> p) {
        String r = str(p.get("result"));
        return r.isBlank() ? "UNGRADED" : r; // 离线判分 L1/L2 结果由客户端带；缺省 UNGRADED（保守）
    }

    /** gr_attempt.answer 为 JSON 列——文本答案包装为对象（已是 JSON 则透传）。 */
    private static String answerJson(Object answer) {
        if (answer == null) {
            return "{\"text\":null}";
        }
        String s = String.valueOf(answer);
        s = s.trim();
        if (s.startsWith("{") || s.startsWith("[")) {
            return s;
        }
        return "{\"text\":" + quote(s) + "}";
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private void recordOp(Change c, boolean accepted, String reason) {
        jdbc.update(
                "INSERT IGNORE INTO sync_client_op (client_op_id, user_id, device_id, entity, entity_id, "
                        + "accepted, conflict_reason, applied_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                c.clientOpId(),
                0L,
                c.deviceId(),
                c.entity(),
                c.entityId(),
                accepted ? 1 : 0,
                reason,
                Timestamp.valueOf(LocalDateTime.now()));
    }

    private Map<String, Object> serverValue(Long userId, String entity, String entityId) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT payload, device_id, created_at FROM sync_changelog WHERE user_id = ? AND entity = ? "
                            + "AND entity_id = ? ORDER BY id DESC LIMIT 1",
                    userId,
                    entity,
                    entityId);
            return rows.isEmpty()
                    ? Map.of()
                    : Map.of(
                            "payload", fromJson(str(rows.get(0).get("payload"))),
                            "deviceId", str(rows.get(0).get("device_id")),
                            "serverUpdatedAt", str(rows.get(0).get("created_at")));
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static Timestamp clientTime(String iso) {
        try {
            return Timestamp.valueOf(LocalDateTime.parse(iso.replace('Z', ' ').trim()));
        } catch (Exception e) {
            return Timestamp.valueOf(LocalDateTime.now());
        }
    }

    private Object fromJson(String json) {
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }

    private static Long longOf(Object v) {
        return v instanceof Number n ? n.longValue() : v == null ? null : Long.valueOf(String.valueOf(v));
    }

    private static Boolean boolOf(Object v) {
        return v instanceof Boolean b ? b : v == null ? null : Boolean.valueOf(String.valueOf(v));
    }

    private static Integer intOr(Object v) {
        return v instanceof Number n ? n.intValue() : 0;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    /** RP-2：同步标识白名单（deviceId 与 AppClientController 注册口径一致）。 */
    private static final java.util.regex.Pattern SAFE_ID = java.util.regex.Pattern.compile("[A-Za-z0-9-]{8,64}");

    private static final java.util.regex.Pattern SAFE_OP = java.util.regex.Pattern.compile("[A-Za-z0-9-]{4,64}");

    private static long seq = 0;

    private static synchronized Long nextId() {
        return (System.currentTimeMillis() << 16) | (++seq & 0xFFFF);
    }
}
