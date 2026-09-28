package com.yanxi.practice.internal.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.practice.internal.entity.PracticeSession;
import com.yanxi.practice.internal.entity.QuestionInstance;
import com.yanxi.practice.internal.mapper.PracticeSessionMapper;
import com.yanxi.practice.internal.mapper.QuestionInstanceMapper;
import com.yanxi.question.api.QuestionApi;

/**
 * 随机训练 + 反记忆入口（指令 §5/§6/§14-16/§23-26/§29）：
 * SelectionEngine 抽题 → seeded 冻结到 Session（config_snapshot 含 seed/strategy/feedbackPolicy）
 * → 实例化（含安全洗牌置换）→ Reveal 服务端策略。
 * 重新生成 = 新 Session（旧 Session 不可篡改 §29）。
 */
@Service
public class RandomTrainingService {

    public static final String FEEDBACK_IMMEDIATE = "IMMEDIATE";
    public static final String FEEDBACK_AFTER_SUBMIT = "AFTER_SUBMIT";

    private final SelectionEngine selectionEngine;

    private final PracticeSessionService sessionService;

    private final QuestionApi questionApi;

    private final JdbcTemplate jdbc;

    private final PracticeSessionMapper sessionMapper;

    private final QuestionInstanceMapper instanceMapper;

    public RandomTrainingService(
            SelectionEngine selectionEngine,
            PracticeSessionService sessionService,
            QuestionApi questionApi,
            JdbcTemplate jdbc,
            PracticeSessionMapper sessionMapper,
            QuestionInstanceMapper instanceMapper) {
        this.selectionEngine = selectionEngine;
        this.sessionService = sessionService;
        this.questionApi = questionApi;
        this.jdbc = jdbc;
        this.sessionMapper = sessionMapper;
        this.instanceMapper = instanceMapper;
    }

    public record RandomRequest(
            Long schemeId,
            Long nodeId,
            Long patternId,
            List<Long> questionTypeIds,
            Integer yearFrom,
            Integer yearTo,
            Integer difficultyMin,
            Integer difficultyMax,
            Integer count,
            String strategy,
            Boolean shuffleOrder,
            Boolean shuffleOptions,
            Integer cooldownDays,
            String feedbackPolicy,
            Integer durationMinutes,
            Long seed) {}

    /** 随机训练会话创建（含反记忆）。返回 sessionId + seed（复现凭据）。 */
    public Map<String, Object> createSession(Long userId, RandomRequest req) {
        List<Long> kpIds = null;
        if (req.nodeId() != null) {
            kpIds = jdbc.queryForList(
                    "SELECT descendant_id FROM tax_knowledge_path WHERE ancestor_id = ?", Long.class, req.nodeId());
        }
        SelectionEngine.Strategy strategy;
        try {
            strategy = SelectionEngine.Strategy.valueOf(req.strategy() == null ? "UNIFORM" : req.strategy());
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "未知策略：" + req.strategy());
        }
        String feedback = req.feedbackPolicy() == null ? FEEDBACK_IMMEDIATE : req.feedbackPolicy();
        if (!FEEDBACK_IMMEDIATE.equals(feedback) && !FEEDBACK_AFTER_SUBMIT.equals(feedback)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "未知 feedbackPolicy：" + feedback);
        }
        QuestionApi.PracticeFilter filter = new QuestionApi.PracticeFilter(
                req.schemeId(),
                kpIds,
                req.patternId() == null ? null : List.of(req.patternId()),
                req.questionTypeIds(),
                req.yearFrom(),
                req.yearTo(),
                req.difficultyMin(),
                req.difficultyMax(),
                500,
                "ASC");
        SelectionEngine.SelectionResult selection = selectionEngine.select(
                userId,
                new SelectionEngine.SelectionConfig(
                        filter,
                        req.count() == null ? 10 : req.count(),
                        strategy,
                        Boolean.TRUE.equals(req.shuffleOrder()),
                        Boolean.TRUE.equals(req.shuffleOptions()),
                        req.cooldownDays(),
                        req.seed()));
        if (selection.selectedIds().isEmpty()) {
            throw new ApiException(
                    ErrorCode.BAD_REQUEST,
                    "候选不足（pool=" + selection.poolSize() + (selection.relaxedCooldown() ? "，冷却后为空已放宽" : "") + "）");
        }
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("mode", "RANDOM");
        config.put("strategy", strategy.name());
        config.put("seed", selection.seed());
        config.put("shuffleOrder", Boolean.TRUE.equals(req.shuffleOrder()));
        config.put("shuffleOptions", Boolean.TRUE.equals(req.shuffleOptions()));
        config.put("cooldownDays", req.cooldownDays());
        config.put("feedbackPolicy", feedback);
        config.put("poolSize", selection.poolSize());
        config.put("relaxedCooldown", selection.relaxedCooldown());
        config.put("schemeId", req.schemeId());
        config.put("nodeId", req.nodeId());
        config.put("patternId", req.patternId());
        config.put("yearFrom", req.yearFrom());
        config.put("yearTo", req.yearTo());
        Map<String, Object> created = sessionService.createFromIds(userId, "RANDOM", selection.selectedIds(), config);
        // 限时
        if (req.durationMinutes() != null) {
            PracticeSession s = sessionMapper.selectById((Long) created.get("sessionId"));
            s.setDeadlineAt(java.time.LocalDateTime.now().plusMinutes(req.durationMinutes()));
            sessionMapper.updateById(s);
        }
        // 反记忆选项洗牌（Runtime 防线：实例级 seeded 置换）
        if (Boolean.TRUE.equals(req.shuffleOptions())) {
            applyShuffles((Long) created.get("sessionId"), selection.seed(), selection.selectedIds());
        }
        Map<String, Object> out = new LinkedHashMap<>(created);
        out.put("seed", selection.seed());
        out.put("poolSize", selection.poolSize());
        out.put("relaxedCooldown", selection.relaxedCooldown());
        return out;
    }

    /** 对已建会话的实例应用安全洗牌（四层防线第 3 层）。 */
    @SuppressWarnings("unchecked")
    private void applyShuffles(Long sessionId, Long seed, List<Long> ids) {
        List<Map<String, Object>> practiceData = questionApi.getPracticeData(ids);
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> q : practiceData) {
            byId.put(((Number) q.get("id")).longValue(), q);
        }
        List<QuestionInstance> instances = instanceMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<QuestionInstance>()
                        .eq("session_id", sessionId));
        int i = 0;
        for (QuestionInstance ins : instances) {
            Map<String, Object> q = byId.get(ins.getQuestionId());
            if (q == null) {
                continue;
            }
            long instanceSeed = seed + i++;
            List<String> originalKeys = optionKeys(q);
            String stemText = String.valueOf(q.get("stemText") == null ? "" : q.get("stemText"));
            List<String> optionTexts = optionTexts(q);
            String explanation = explanationText(q);
            Map<String, Object> rule = q.get("shuffleRule") instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
            List<String> perm = ShuffleSafety.buildPermutation(
                    instanceSeed,
                    originalKeys,
                    stemText,
                    optionTexts,
                    explanation,
                    Boolean.TRUE.equals(q.get("optionShuffleAllowed")),
                    rule);
            if (perm != null) {
                ins.setOptionPermutation(OptionPermutation.toJson(perm));
                instanceMapper.updateById(ins);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> optionKeys(Map<String, Object> q) {
        Object options = q.get("options");
        if (!(options instanceof List<?> list)) {
            return null;
        }
        List<String> keys = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof Map<?, ?> m && m.get("key") != null) {
                keys.add(String.valueOf(m.get("key")));
            }
        }
        return keys;
    }

    @SuppressWarnings("unchecked")
    private static List<String> optionTexts(Map<String, Object> q) {
        Object options = q.get("options");
        if (!(options instanceof List<?> list)) {
            return List.of();
        }
        List<String> texts = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof Map<?, ?> m) {
                Object blocks = m.get("blocks");
                StringBuilder sb = new StringBuilder();
                if (blocks instanceof List<?> bl) {
                    for (Object b : bl) {
                        if (b instanceof Map<?, ?> bm && bm.get("text") != null) {
                            sb.append(bm.get("text")).append(' ');
                        }
                    }
                }
                texts.add(sb.toString());
            }
        }
        return texts;
    }

    private static String explanationText(Map<String, Object> q) {
        Object blocks = q.get("explanationBlocks");
        if (!(blocks instanceof List<?> list)) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (Object b : list) {
            if (b instanceof Map<?, ?> m) {
                if (m.get("text") != null) {
                    sb.append(m.get("text")).append(' ');
                }
                if (m.get("latex") != null) {
                    sb.append(m.get("latex")).append(' ');
                }
            }
        }
        return sb.toString();
    }

    /** 预览（§15）：不建会话。 */
    public Map<String, Object> preview(Long userId, RandomRequest req) {
        List<Long> kpIds = req.nodeId() == null
                ? null
                : jdbc.queryForList(
                        "SELECT descendant_id FROM tax_knowledge_path WHERE ancestor_id = ?", Long.class, req.nodeId());
        QuestionApi.PracticeFilter filter = new QuestionApi.PracticeFilter(
                req.schemeId(),
                kpIds,
                req.patternId() == null ? null : List.of(req.patternId()),
                req.questionTypeIds(),
                req.yearFrom(),
                req.yearTo(),
                req.difficultyMin(),
                req.difficultyMax(),
                500,
                "ASC");
        return selectionEngine.preview(
                userId,
                new SelectionEngine.SelectionConfig(
                        filter,
                        req.count() == null ? 10 : req.count(),
                        SelectionEngine.Strategy.UNIFORM,
                        false,
                        false,
                        req.cooldownDays(),
                        null));
    }

    // ---------- 训练预设（§26：存配置不存题目） ----------

    public Map<String, Object> savePreset(Long userId, String name, RandomRequest req) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("schemeId", req.schemeId());
        config.put("nodeId", req.nodeId());
        config.put("patternId", req.patternId());
        config.put("questionTypeIds", req.questionTypeIds());
        config.put("yearFrom", req.yearFrom());
        config.put("yearTo", req.yearTo());
        config.put("difficultyMin", req.difficultyMin());
        config.put("difficultyMax", req.difficultyMax());
        config.put("count", req.count() == null ? 10 : req.count());
        config.put("strategy", req.strategy());
        config.put("shuffleOrder", Boolean.TRUE.equals(req.shuffleOrder()));
        config.put("shuffleOptions", Boolean.TRUE.equals(req.shuffleOptions()));
        config.put("cooldownDays", req.cooldownDays());
        config.put("feedbackPolicy", req.feedbackPolicy());
        config.put("durationMinutes", req.durationMinutes());
        Long id = System.currentTimeMillis(); // 低频写路径
        try {
            id = (long) id.intValue();
            jdbc.update(
                    "INSERT INTO pr_training_preset (id, user_id, name, config, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, NOW(3), NOW(3))",
                    id,
                    userId,
                    name,
                    toJson(config));
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "预设保存失败：" + e.getMessage());
        }
        return Map.of("presetId", id, "name", name);
    }

    public void deletePreset(Long userId, Long presetId) {
        int n = jdbc.update("DELETE FROM pr_training_preset WHERE id = ? AND user_id = ?", presetId, userId);
        if (n == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND, "预设不存在");
        }
    }

    public List<Map<String, Object>> listPresets(Long userId) {
        return jdbc.queryForList(
                "SELECT id, name, config FROM pr_training_preset WHERE user_id = ? ORDER BY id DESC", userId);
    }

    private String toJson(Object value) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "JSON 序列化失败");
        }
    }
}
