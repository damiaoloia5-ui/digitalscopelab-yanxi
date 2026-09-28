package com.yanxi.sync.internal.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * 离线题包（38 章/48.P13：下载/校验/管理——客户端防篡改 sha256）。
 * 内容=题目训练快照（PUBLISHED+REAL_EXAM 红线过滤）+ 版本号（题目修订感知：38.3 最后一行）。
 */
@Service
public class OfflinePackService {

    private final JdbcTemplate jdbc;

    public OfflinePackService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 构建包：范围（scheme/KP 可选）→ 快照 JSON → sha256 → 入库。 */
    @Transactional
    public Map<String, Object> build(Long schemeId, Long kpNodeId, String scopeDesc) {
        StringBuilder where = new StringBuilder("WHERE q.publish_status = 'PUBLISHED' AND q.origin = 'REAL_EXAM'");
        if (kpNodeId != null) {
            where.append(" AND q.kp_primary_id = ").append(kpNodeId);
        }
        List<Map<String, Object>> questions =
                jdbc.queryForList("SELECT q.id, q.stem_text, c.content_blocks, c.options, c.answer, q.difficulty, "
                        + "q.kp_primary_id, c.updated_at content_version FROM qb_question q "
                        + "LEFT JOIN qb_question_content c ON c.question_id = q.id " + where
                        + " ORDER BY q.id LIMIT 2000");
        if (questions.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "范围内无已发布题（红线过滤后为空）");
        }
        String content = toJson(questions);
        String sha = sha256(content);
        Long id = nextId();
        jdbc.update(
                "INSERT INTO sync_offline_pack (id, scheme_id, scope, question_ids, content_sha, version, "
                        + "status, built_at) VALUES (?, ?, ?, ?, ?, 1, 'READY', ?)",
                id,
                schemeId,
                scopeDesc == null || scopeDesc.isBlank() ? "范围-" + id : scopeDesc,
                "["
                        + questions.stream()
                                .map(q -> String.valueOf(q.get("id")))
                                .reduce((a, b) -> a + "," + b)
                                .orElse("")
                        + "]",
                sha,
                Timestamp.valueOf(LocalDateTime.now()));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("packId", id);
        out.put("questionCount", questions.size());
        out.put("contentSha256", sha);
        out.put("scope", scopeDesc);
        return out;
    }

    /** 包清单（客户端下载入口；含 sha 与题数）。 */
    public List<Map<String, Object>> list() {
        return jdbc.queryForList("SELECT id, scheme_id, scope, question_ids, content_sha, version, status, built_at "
                + "FROM sync_offline_pack WHERE status = 'READY' ORDER BY built_at DESC");
    }

    /** 包内容（客户端拉取后按 content_sha256 自校验——防篡改）。 */
    public Map<String, Object> content(Long packId) {
        List<Map<String, Object>> packs =
                jdbc.queryForList("SELECT * FROM sync_offline_pack WHERE id = ? AND status = 'READY'", packId);
        if (packs.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题包不存在或已下线");
        }
        var p = packs.get(0);
        List<Map<String, Object>> questions = rebuild(p);
        String content = toJson(questions);
        String sha = sha256(content);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("packId", packId);
        out.put("version", p.get("version"));
        out.put("contentSha256", sha);
        out.put("shaMatches", sha.equals(String.valueOf(p.get("content_sha"))));
        out.put("questions", questions);
        return out;
    }

    private List<Map<String, Object>> rebuild(Map<String, Object> pack) {
        // 按 question_ids 重建同序内容（与 build 完全同构——sha 才可比）
        List<Long> ids = java.util.Arrays.stream(String.valueOf(pack.get("question_ids"))
                        .replaceAll("[\\[\\] ]", "")
                        .split(","))
                .filter(s -> !s.isBlank())
                .map(Long::valueOf)
                .toList();
        Map<Long, Map<String, Object>> byId = new java.util.LinkedHashMap<>();
        for (Map<String, Object> q : jdbc.queryForList(
                "SELECT q.id, q.stem_text, c.content_blocks, c.options, c.answer, q.difficulty, "
                        + "q.kp_primary_id, c.updated_at content_version FROM qb_question q "
                        + "LEFT JOIN qb_question_content c ON c.question_id = q.id "
                        + "WHERE q.id IN (" + placeholders(ids.size()) + ")",
                ids.toArray())) {
            byId.put(((Number) q.get("id")).longValue(), q);
        }
        return ids.stream()
                .map(i -> byId.get(i))
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private static String placeholders(int n) {
        return String.join(",", java.util.Collections.nCopies(n, "?"));
    }

    private static String sha256(String s) {
        try {
            StringBuilder sb = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "sha256 计算失败");
        }
    }

    private String toJson(Object value) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "JSON 序列化失败");
        }
    }

    private static long seq = 0;

    private static synchronized Long nextId() {
        return (System.currentTimeMillis() << 16) | (++seq & 0xFFFF);
    }
}
