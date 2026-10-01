package com.yanxi.practice.internal.service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * 错题档案 + SM-2 调度 + 今日待复习（计划书 20 章）。
 * attempt→错题→复习闭环：recordAttempt（交卷后由 submit 调用或手动触发）→
 * wb_entry upsert + wb_review_log + pf_kp_mastery/pf_daily_stat 增量更新。
 * P6 其余入口（17.I 错题重练 / 17.M 收藏训练 / 17.J 薄弱点规则版 / 模考历史）复用 P3 训练引擎。
 */
@Service
public class WrongBookService {

    private final JdbcTemplate jdbc;

    private final FavoriteService favoriteService;

    private final org.springframework.beans.factory.ObjectProvider<PracticeSessionService> sessionProvider;

    private final org.springframework.beans.factory.ObjectProvider<MasteryService> masteryProvider;

    public WrongBookService(
            JdbcTemplate jdbc,
            FavoriteService favoriteService,
            org.springframework.beans.factory.ObjectProvider<PracticeSessionService> sessionProvider,
            org.springframework.beans.factory.ObjectProvider<MasteryService> masteryProvider) {
        this.jdbc = jdbc;
        this.favoriteService = favoriteService;
        this.sessionProvider = sessionProvider;
        this.masteryProvider = masteryProvider;
    }

    /** 交卷后记录：WRONG→建/更新档案（回归）；PARTIAL→按 q=2 建档（多选漏选=丢分点）；CORRECT→仅已有档案走复习；UNGRADED 不建档（待批改≠做错）。 */
    @Transactional
    public void recordAttempt(
            Long userId,
            Long questionId,
            Long attemptId,
            String result,
            int quality,
            Long timeSpentMs,
            List<Long> kpIds,
            Long primaryKpId) {
        boolean correct = "CORRECT".equals(result);
        boolean partial = "PARTIAL".equals(result);
        boolean ungraded = "UNGRADED".equals(result);
        if (correct) {
            // 做对：仅已有档案才走 SM-2 复习（新对题不建档）
            reviewIfExists(userId, questionId, attemptId, quality);
        } else if (partial) {
            // 半对：部分掌握信号，q=2（<3 → 明天再见），档案 wrong_count 计 1
            upsertWrong(userId, questionId, attemptId, 2, timeSpentMs);
        } else if (!ungraded) {
            upsertWrong(userId, questionId, attemptId, quality, timeSpentMs);
        }
        // 掌握度与统计（含 UNGRADED：计做题数不计正确数——口径测试固化）
        updateMasteryAndStats(userId, questionId, correct, kpIds, primaryKpId, timeSpentMs);
    }

    private void upsertWrong(Long userId, Long questionId, Long attemptId, int quality, Long timeSpentMs) {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        var existing = jdbc.queryForList(
                "SELECT id, wrong_count, consecutive_wrong, sm_ef, sm_interval, sm_repetitions, status "
                        + "FROM wb_entry WHERE user_id = ? AND question_id = ?",
                userId,
                questionId);
        if (existing.isEmpty()) {
            Long entryId = nextId();
            jdbc.update(
                    "INSERT INTO wb_entry (id, user_id, question_id, wrong_count, consecutive_wrong, "
                            + "first_wrong_at, last_wrong_at, error_types, status, sm_ef, sm_interval, sm_repetitions, "
                            + "next_review_at, latest_attempt_id, created_at, updated_at) "
                            + "VALUES (?, ?, ?, 1, 1, ?, ?, NULL, 'UNMASTERED', 2.50, 1, 0, ?, ?, ?, ?)",
                    entryId,
                    userId,
                    questionId,
                    now,
                    now,
                    Timestamp.valueOf(LocalDateTime.now().plusDays(1)),
                    attemptId,
                    now,
                    now);
            // 建档即首次 SM-2 更新（quality<3 → 间隔 1），日志链从第一笔开始可对账
            jdbc.update(
                    "INSERT INTO wb_review_log (id, entry_id, attempt_id, quality, interval_before, interval_after, created_at) "
                            + "VALUES (?, ?, ?, ?, 0, 1, NOW(3))",
                    nextId(),
                    entryId,
                    attemptId,
                    quality);
        } else {
            var row = existing.get(0);
            Long entryId = ((Number) row.get("id")).longValue();
            int wrongCount = ((Number) row.get("wrong_count")).intValue() + 1;
            int consecutive = ((Number) row.get("consecutive_wrong")).intValue() + 1;
            // 连续错 2 次以上 quality 强制 0（20.3）
            int q = quality;
            if (q >= 3 && consecutive >= 2) {
                q = 0;
            }
            jdbc.update(
                    "UPDATE wb_entry SET wrong_count = ?, consecutive_wrong = ?, last_wrong_at = ?, "
                            + "latest_attempt_id = ?, status = 'UNMASTERED', updated_at = ? WHERE id = ?",
                    wrongCount,
                    consecutive,
                    now,
                    attemptId,
                    now,
                    entryId);
            applySm2(entryId, attemptId, q);
        }
    }

    private void reviewIfExists(Long userId, Long questionId, Long attemptId, int quality) {
        var existing = jdbc.queryForList(
                "SELECT id, sm_ef, sm_interval, sm_repetitions, status FROM wb_entry WHERE user_id = ? AND question_id = ?",
                userId,
                questionId);
        if (existing.isEmpty()) {
            return;
        }
        var row = existing.get(0);
        Long entryId = ((Number) row.get("id")).longValue();
        jdbc.update(
                "UPDATE wb_entry SET consecutive_wrong = 0, updated_at = ? WHERE id = ?",
                Timestamp.valueOf(LocalDateTime.now()),
                entryId);
        applySm2(entryId, attemptId, quality);
    }

    private void applySm2(Long entryId, Long attemptId, int quality) {
        var row = jdbc.queryForList(
                "SELECT sm_ef, sm_interval, sm_repetitions, status FROM wb_entry WHERE id = ?", entryId);
        if (row.isEmpty()) {
            return;
        }
        var r = row.get(0);
        Sm2.State prev = new Sm2.State(
                ((Number) r.get("sm_ef")).doubleValue(),
                ((Number) r.get("sm_interval")).intValue(),
                ((Number) r.get("sm_repetitions")).intValue(),
                "MASTERED".equals(r.get("status")));
        Sm2.Update upd = Sm2.review(quality, prev, LocalDateTime.now());
        jdbc.update(
                "UPDATE wb_entry SET sm_ef = ?, sm_interval = ?, sm_repetitions = ?, status = ?, "
                        + "next_review_at = ?, updated_at = ? WHERE id = ?",
                upd.state().ef(),
                upd.state().interval(),
                upd.state().repetitions(),
                upd.state().mastered() ? "MASTERED" : "UNMASTERED",
                Timestamp.valueOf(upd.nextReviewAt()),
                Timestamp.valueOf(LocalDateTime.now()),
                entryId);
        jdbc.update(
                "INSERT INTO wb_review_log (id, entry_id, attempt_id, quality, interval_before, interval_after, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, NOW(3))",
                nextId(),
                entryId,
                attemptId,
                quality,
                prev.interval(),
                upd.intervalAfter());
    }

    private void updateMasteryAndStats(
            Long userId, Long questionId, boolean correct, List<Long> kpIds, Long primaryKpId, Long timeSpentMs) {
        // P10 掌握度 v2：attempt 后按 KP 全量重算（多因子+衰减+提示惩罚；辅助 KP 0.3 权重在
        // facts 归属端体现为同样计入，21.2 分摊语义由 kp 归属表承载）
        java.util.Set<Long> targets = new java.util.LinkedHashSet<>();
        if (primaryKpId != null) {
            targets.add(primaryKpId);
        }
        if (kpIds != null) {
            targets.addAll(kpIds);
        }
        for (Long kp : targets) {
            try {
                masteryProvider.getObject().recomputeKp(userId, kp);
            } catch (Exception e) {
                // 画像失败不阻塞交卷主流程（留痕）
                org.slf4j.LoggerFactory.getLogger(WrongBookService.class)
                        .warn("mastery recompute failed user={} kp={}: {}", userId, kp, e.getMessage());
            }
        }
        // 每日统计
        LocalDate today = LocalDate.now();
        jdbc.update(
                "INSERT INTO pf_daily_stat (user_id, stat_date, questions_count, correct_count, study_ms) "
                        + "VALUES (?, ?, 1, ?, ?) ON DUPLICATE KEY UPDATE questions_count = questions_count + 1, "
                        + "correct_count = correct_count + ?, study_ms = study_ms + ?",
                userId,
                today,
                correct ? 1 : 0,
                timeSpentMs == null ? 0 : timeSpentMs,
                correct ? 1 : 0,
                timeSpentMs == null ? 0 : timeSpentMs);
    }

    // P6 规则版 updateKpMastery 已由 P10 MasteryService.recomputeKp（v2 多因子）替换

    /** 今日待复习（next_review_at <= now 且 UNMASTERED；上限 op_config，超出自然顺延）。 */
    public List<Map<String, Object>> todayReview(Long userId) {
        return normalizeErrorTypes(jdbc.queryForList(
                "SELECT e.question_id, e.wrong_count, e.consecutive_wrong, e.error_types, e.sm_interval, "
                        + "e.next_review_at FROM wb_entry e "
                        + "WHERE e.user_id = ? AND e.status = 'UNMASTERED' AND e.next_review_at <= NOW(3) "
                        + "ORDER BY e.next_review_at LIMIT ?",
                userId,
                reviewDailyLimit()));
    }

    /** 每日复习上限（op_config，缺省 50；风险条目：溢出顺延=next_review_at 不动、次日继续到期）。 */
    public int reviewDailyLimit() {
        try {
            String v = jdbc.queryForObject(
                    "SELECT cfg_value FROM op_config WHERE cfg_key = 'wrongbook.review_daily_limit'", String.class);
            return v == null ? 50 : Math.max(1, Integer.parseInt(v.trim()));
        } catch (Exception e) {
            return 50;
        }
    }

    /** 错题本列表（筛选 + 排序 + 科目归属 Q2：JOIN qb_question 取 scheme_name）。 */
    public List<Map<String, Object>> list(
            Long userId, String status, String errorType, String sort, long page, long size) {
        StringBuilder where = new StringBuilder("WHERE e.user_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(userId);
        if (status != null && !status.isBlank()) {
            where.append(" AND e.status = ?");
            params.add(status);
        }
        if (errorType != null && !errorType.isBlank()) {
            where.append(" AND JSON_SEARCH(e.error_types, 'one', ?) IS NOT NULL");
            params.add(errorType);
        }
        String order =
                "FREQ".equalsIgnoreCase(sort) ? "e.wrong_count DESC, e.last_wrong_at DESC" : "e.last_wrong_at DESC";
        params.add((page - 1) * size);
        params.add(size);
        return normalizeErrorTypes(jdbc.queryForList(
                "SELECT e.question_id, e.wrong_count, e.consecutive_wrong, e.error_types, e.status, "
                        + "e.next_review_at, e.last_wrong_at, "
                        + "COALESCE(sc.name, '未分科') AS scheme_name "
                        + "FROM wb_entry e "
                        + "LEFT JOIN qb_question q ON q.id = e.question_id "
                        + "LEFT JOIN tax_exam_scheme sc ON sc.id = q.scheme_id "
                        + where + " ORDER BY " + order + " LIMIT ?, ?",
                params.toArray()));
    }

    /**
     * error_types 规范化：MySQL JSON 列经 queryForList 直出为字符串（'["a","b"]'）——
     * 反序列化为真数组再下发，客户端不再需要各自兜底（历史上 App 端 .join 崩溃的根因）。
     */
    private List<Map<String, Object>> normalizeErrorTypes(List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            Object v = row.get("error_types");
            if (v instanceof String s && !s.isBlank()) {
                try {
                    row.put("error_types", JSON_MAPPER.readValue(s, List.class));
                } catch (Exception ignored) {
                    // 非 JSON 文本保持原样（客户端仍有兜底）
                }
            }
        }
        return rows;
    }

    /** 更新错误类型（用户自评标签）。 */
    @Transactional
    public void updateErrorTypes(Long userId, Long questionId, List<String> types) {
        String json = types == null ? null : toJson(types);
        int n = jdbc.update(
                "UPDATE wb_entry SET error_types = ?, updated_at = NOW(3) WHERE user_id = ? AND question_id = ?",
                json,
                userId,
                questionId);
        if (n == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND, "错题记录不存在");
        }
    }

    /** 学习数据页 v1：概览+趋势+学科对比。 */
    public Map<String, Object> statsOverview(Long userId) {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> totals = jdbc.queryForMap(
                "SELECT COALESCE(SUM(questions_count),0) q, COALESCE(SUM(correct_count),0) c, "
                        + "COALESCE(SUM(study_ms),0) ms FROM pf_daily_stat WHERE user_id = ?",
                userId);
        long q = ((Number) totals.get("q")).longValue();
        long c = ((Number) totals.get("c")).longValue();
        out.put("totalQuestions", q);
        out.put("totalCorrect", c);
        out.put("accuracy", q == 0 ? 0d : (double) c / q);
        out.put("totalStudyMs", ((Number) totals.get("ms")).longValue());
        Map<String, Object> wb = jdbc.queryForMap(
                "SELECT COUNT(*) entries, COALESCE(SUM(status = 'UNMASTERED'),0) unmastered FROM wb_entry WHERE user_id = ?",
                userId);
        out.put("wrongEntries", ((Number) wb.get("entries")).longValue());
        out.put("unmasteredCount", ((Number) wb.get("unmastered")).longValue());
        out.put(
                "todayReviewCount",
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM wb_entry WHERE user_id = ? AND status = 'UNMASTERED' AND next_review_at <= NOW(3)",
                        Long.class,
                        userId));
        out.put(
                "recentDaily",
                jdbc.queryForList(
                        "SELECT stat_date, questions_count, correct_count, study_ms FROM pf_daily_stat "
                                + "WHERE user_id = ? ORDER BY stat_date DESC LIMIT 30",
                        userId));
        out.put(
                "masteryTop",
                jdbc.queryForList(
                        "SELECT kp_node_id, mastery_display, sample_count FROM pf_kp_mastery "
                                + "WHERE user_id = ? AND sample_count >= 3 ORDER BY mastery_display DESC LIMIT 10",
                        userId));
        out.put(
                "masteryWeak",
                jdbc.queryForList(
                        "SELECT kp_node_id, mastery_display, sample_count FROM pf_kp_mastery "
                                + "WHERE user_id = ? AND sample_count >= 3 ORDER BY mastery_display ASC LIMIT 10",
                        userId));
        return out;
    }

    private static long seq = 0;

    /** 错题详情（20.1 错误档案视图：重做记录 + 相似题占位——题目本体走单题重练渲染）。 */
    public Map<String, Object> detail(Long userId, Long questionId) {
        List<Map<String, Object>> rows =
                jdbc.queryForList("SELECT * FROM wb_entry WHERE user_id = ? AND question_id = ?", userId, questionId);
        if (rows.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "错题记录不存在");
        }
        Map<String, Object> entry = rows.get(0);
        Map<String, Object> out = new LinkedHashMap<>(entry);
        out.put(
                "reviewLogs",
                jdbc.queryForList(
                        "SELECT quality, interval_before, interval_after, created_at FROM wb_review_log "
                                + "WHERE entry_id = ? ORDER BY id DESC LIMIT 20",
                        entry.get("id")));
        out.put(
                "redoAttempts",
                jdbc.queryForList(
                        "SELECT id, result, score_awarded, max_score, time_spent_ms, created_at FROM gr_attempt "
                                + "WHERE user_id = ? AND question_id = ? ORDER BY id DESC LIMIT 10",
                        userId,
                        questionId));
        // 相似题占位：P4 规则版 Similar v1 已可用（/special/questions/{id}/similar），P8 接 Embedding 版
        out.put("similarAvailable", true);
        return out;
    }

    /** 17.I 错题重练：显式题集（限本人档案）或今日待复习队列 → 复用 P3 引擎建 WRONGBOOK 会话。 */
    @Transactional
    public Map<String, Object> reviewSession(
            Long userId, List<Long> questionIds, Integer limit, Integer durationMinutes) {
        List<Long> ids;
        if (questionIds != null && !questionIds.isEmpty()) {
            String placeholders = String.join(",", java.util.Collections.nCopies(questionIds.size(), "?"));
            List<Object> params = new ArrayList<>(questionIds);
            params.add(0, userId);
            ids = jdbc.queryForList(
                    "SELECT question_id FROM wb_entry WHERE user_id = ? AND question_id IN (" + placeholders
                            + ") ORDER BY next_review_at",
                    Long.class,
                    params.toArray());
            if (ids.isEmpty()) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "选中的题目不在你的错题档案中");
            }
        } else {
            int cap = limit == null ? reviewDailyLimit() : Math.max(1, limit);
            ids = todayReview(userId).stream()
                    .map(r -> ((Number) r.get("question_id")).longValue())
                    .limit(cap)
                    .toList();
        }
        if (ids.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "今日没有待复习的错题");
        }
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("mode", "WRONGBOOK");
        config.put("source", questionIds == null || questionIds.isEmpty() ? "TODAY_REVIEW" : "SELECTED");
        config.put("questionIds", ids);
        if (durationMinutes != null) {
            config.put("durationMinutes", durationMinutes);
        }
        Map<String, Object> created = sessionProvider.getObject().createFromIds(userId, "WRONGBOOK", ids, config);
        if (durationMinutes != null) {
            sessionProvider.getObject().setDuration((Long) created.get("sessionId"), durationMinutes);
        }
        return created;
    }

    /** 17.M 收藏训练：收藏题集（可按分组）→ FAVORITE 会话。 */
    @Transactional
    public Map<String, Object> favoriteSession(Long userId, String groupName, Integer durationMinutes) {
        List<Long> ids = favoriteService.list(userId).stream()
                .filter(f -> groupName == null || groupName.isBlank() || groupName.equals(f.get("groupName")))
                .map(f -> ((Number) f.get("questionId")).longValue())
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "收藏夹内没有可训练的题目");
        }
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("mode", "FAVORITE");
        if (groupName != null && !groupName.isBlank()) {
            config.put("groupName", groupName);
        }
        config.put("questionIds", ids);
        if (durationMinutes != null) {
            config.put("durationMinutes", durationMinutes);
        }
        Map<String, Object> created = sessionProvider.getObject().createFromIds(userId, "FAVORITE", ids, config);
        if (durationMinutes != null) {
            sessionProvider.getObject().setDuration((Long) created.get("sessionId"), durationMinutes);
        }
        return created;
    }

    /** 17.J 薄弱点训练规则版：mastery_display 最薄弱 K 个 KP → 错题优先抽 questionCount 题（P10 升级完整模型）。 */
    @Transactional
    public Map<String, Object> weaknessSession(Long userId, Integer kpCount, Integer questionCount) {
        int k = kpCount == null ? 3 : Math.max(1, Math.min(10, kpCount));
        int want = questionCount == null ? defaultQuestionCount() : Math.max(1, questionCount);
        List<Long> weakKps = jdbc.queryForList(
                "SELECT kp_node_id FROM pf_kp_mastery WHERE user_id = ? AND sample_count >= 3 "
                        + "ORDER BY mastery_display ASC LIMIT ?",
                Long.class,
                userId,
                k);
        if (weakKps.isEmpty()) {
            // 冷启动：错题未掌握题的主 KP 兜底
            weakKps = jdbc.queryForList(
                    "SELECT q.kp_primary_id FROM wb_entry e "
                            + "JOIN qb_question q ON q.id = e.question_id "
                            + "WHERE e.user_id = ? AND e.status = 'UNMASTERED' AND q.kp_primary_id IS NOT NULL "
                            + "GROUP BY q.kp_primary_id ORDER BY MAX(e.wrong_count) DESC LIMIT ?",
                    Long.class,
                    userId,
                    k);
        }
        if (weakKps.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "暂无薄弱点数据——先完成一些训练再来");
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(weakKps.size(), "?"));
        List<Object> params = new ArrayList<>(weakKps);
        params.add(userId);
        params.add(want);
        // 错题优先（UNMASTERED 在前），红线过滤（REAL_EXAM+PUBLISHED）由 createFromIds→getPracticeData 兜底
        List<Long> ids = jdbc.queryForList(
                "SELECT q.id FROM qb_question q WHERE q.kp_primary_id IN (" + placeholders + ") "
                        + "AND q.publish_status = 'PUBLISHED' AND q.origin = 'REAL_EXAM' "
                        + "ORDER BY (q.id IN (SELECT question_id FROM wb_entry "
                        + "WHERE user_id = ? AND status = 'UNMASTERED')) DESC, q.id LIMIT ?",
                Long.class,
                params.toArray());
        if (ids.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "薄弱知识点范围内暂无可训练的已发布题");
        }
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("mode", "WEAKNESS");
        config.put("kpNodeIds", weakKps);
        config.put("questionIds", ids);
        Map<String, Object> created = sessionProvider.getObject().createFromIds(userId, "WEAKNESS", ids, config);
        return created;
    }

    /** 模考历史（mode=RANDOM 且 config.mode=MOCK 的会话摘要，新→旧）。 */
    public List<Map<String, Object>> mockHistory(Long userId, long page, long size) {
        return jdbc.queryForList(
                "SELECT id, uuid, status, total_score, duration_seconds, started_at, submitted_at, "
                        + "JSON_UNQUOTE(JSON_EXTRACT(config_snapshot, '$.blueprintId')) blueprint_id "
                        + "FROM pr_session WHERE user_id = ? AND mode = 'RANDOM' "
                        + "AND JSON_UNQUOTE(JSON_EXTRACT(config_snapshot, '$.mode')) = 'MOCK' "
                        + "ORDER BY created_at DESC LIMIT ?, ?",
                userId,
                (page - 1) * size,
                size);
    }

    private int defaultQuestionCount() {
        try {
            String v = jdbc.queryForObject(
                    "SELECT cfg_value FROM op_config WHERE cfg_key = 'wrongbook.default_question_count'", String.class);
            return v == null ? 15 : Math.max(1, Integer.parseInt(v.trim()));
        } catch (Exception e) {
            return 15;
        }
    }

    private static synchronized Long nextId() {
        return (System.currentTimeMillis() << 16) | (++seq & 0xFFFF);
    }

    private String toJson(Object value) {
        try {
            return JSON_MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "JSON 序列化失败");
        }
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON_MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();
}
