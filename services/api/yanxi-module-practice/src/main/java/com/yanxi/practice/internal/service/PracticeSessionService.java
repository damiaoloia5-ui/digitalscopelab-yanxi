package com.yanxi.practice.internal.service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.grading.api.GradingApi;
import com.yanxi.practice.internal.entity.AnswerEvent;
import com.yanxi.practice.internal.entity.GradingAttempt;
import com.yanxi.practice.internal.entity.PracticeSession;
import com.yanxi.practice.internal.entity.QuestionInstance;
import com.yanxi.practice.internal.mapper.AnswerEventMapper;
import com.yanxi.practice.internal.mapper.GradingAttemptMapper;
import com.yanxi.practice.internal.mapper.PracticeSessionMapper;
import com.yanxi.practice.internal.mapper.QuestionInstanceMapper;
import com.yanxi.question.api.QuestionApi;

/**
 * Practice 域核心服务（计划书 17/19 章 + 指令 §5-8/11/13/14/18）：
 * 会话生命周期 / 题目实例（快照+洗牌映射）/ 作答事件（幂等）/ 交卷批量评分 / 结果。
 * 数据隔离红线：一切读写先校验 session.userId == 当前用户。
 */
@Service
public class PracticeSessionService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final PracticeSessionMapper sessionMapper;

    private final QuestionInstanceMapper instanceMapper;

    private final AnswerEventMapper answerMapper;

    private final GradingAttemptMapper attemptMapper;

    private final QuestionApi questionApi;

    private final GradingApi gradingApi;

    private final org.springframework.beans.factory.ObjectProvider<WrongBookService> wrongBookProvider;

    private final ObjectMapper objectMapper;

    public PracticeSessionService(
            PracticeSessionMapper sessionMapper,
            QuestionInstanceMapper instanceMapper,
            AnswerEventMapper answerMapper,
            GradingAttemptMapper attemptMapper,
            QuestionApi questionApi,
            GradingApi gradingApi,
            ObjectMapper objectMapper,
            org.springframework.beans.factory.ObjectProvider<WrongBookService> wrongBookProvider) {
        this.sessionMapper = sessionMapper;
        this.instanceMapper = instanceMapper;
        this.answerMapper = answerMapper;
        this.attemptMapper = attemptMapper;
        this.questionApi = questionApi;
        this.gradingApi = gradingApi;
        this.objectMapper = objectMapper;
        this.wrongBookProvider = wrongBookProvider;
    }

    // ---------- 创建 ----------

    public record CreateRequest(
            String mode,
            Long paperId,
            Long questionTypeId,
            Long kpNodeId,
            /** 科目方案（V763）：SPECIAL/CUSTOM 按卷取题——数一/二/三/408 不互串。 */
            Long schemeId,
            Integer durationMinutes,
            Boolean shuffleOptions,
            String clientSessionKey) {

        /** 兼容构造（V763 前签名，schemeId=null）：既有调用方/测试不改即编译。 */
        public CreateRequest(
                String mode,
                Long paperId,
                Long questionTypeId,
                Long kpNodeId,
                Integer durationMinutes,
                Boolean shuffleOptions,
                String clientSessionKey) {
            this(mode, paperId, questionTypeId, kpNodeId, null, durationMinutes, shuffleOptions, clientSessionKey);
        }
    }

    /**
     * 创建训练会话。模式：
     * - PAPER：原卷（原顺序/原分值，17.A）；
     * - SPECIAL：按知识点/题型筛选已发布题（17.B-D 基础）；
     * - CUSTOM：统一过滤器（17.N 域，P5 全参数 UI）。
     * 每题生成 QuestionInstance：快照=当时题目完整训练数据（18 章：历史训练永远看到当时版本）；
     * 洗牌只存映射不复制题（19.3 红线；默认原序，显式开启且题目允许时才洗）。
     */
    @Transactional
    public Map<String, Object> create(Long userId, CreateRequest req) {
        List<Map<String, Object>> practiceData;
        List<BigDecimal> weights = new ArrayList<>();
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("mode", req.mode());
        if (req.durationMinutes() != null) {
            config.put("durationMinutes", req.durationMinutes());
        }
        config.put("shuffleOptions", Boolean.TRUE.equals(req.shuffleOptions()));

        if (PracticeSession.MODE_PAPER.equals(req.mode())) {
            if (req.paperId() == null) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "原卷模式必须提供 paperId");
            }
            Map<String, Object> paper = questionApi.getPaperStructure(req.paperId());
            if (paper == null) {
                throw new ApiException(ErrorCode.NOT_FOUND, "试卷不存在");
            }
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> links = (List<Map<String, Object>>) paper.get("questions");
            List<Long> ids = links.stream()
                    .map(l -> ((Number) l.get("questionId")).longValue())
                    .toList();
            practiceData = questionApi.getPracticeData(ids);
            for (var l : links) {
                practiceData.stream()
                        .filter(q -> q.get("id").equals(((Number) l.get("questionId")).longValue()))
                        .findFirst()
                        .ifPresent(q -> weights.add(BigDecimal.valueOf(
                                l.get("score") == null ? 1d : ((Number) l.get("score")).doubleValue())));
            }
            config.put("paperId", req.paperId());
        } else if (PracticeSession.MODE_SPECIAL.equals(req.mode()) || PracticeSession.MODE_CUSTOM.equals(req.mode())) {
            // 专项/自定义：按科目/知识点/题型筛选已发布题（上限保护）——按卷隔离（V763）
            List<Long> ids = selectPublishedIds(req.questionTypeId(), req.kpNodeId(), req.schemeId());
            practiceData = questionApi.getPracticeData(ids);
            config.put("questionTypeId", req.questionTypeId());
            config.put("kpNodeId", req.kpNodeId());
            config.put("schemeId", req.schemeId());
        } else {
            throw new ApiException(ErrorCode.BAD_REQUEST, "未知训练模式：" + req.mode());
        }
        if (practiceData.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "筛选范围内没有可训练的已发布题目");
        }

        PracticeSession session = new PracticeSession();
        session.setUuid(UUID.randomUUID().toString());
        session.setUserId(userId);
        session.setMode(req.mode());
        session.setPaperId(req.paperId());
        session.setStatus(PracticeSession.STATUS_CREATED);
        session.setConfigSnapshot(toJson(config));
        session.setQuestionIds("[]");
        session.setClientSessionKey(req.clientSessionKey());
        sessionMapper.insert(session);

        List<Long> orderedIds = new ArrayList<>();
        int order = 1;
        for (int i = 0; i < practiceData.size(); i++) {
            Map<String, Object> q = practiceData.get(i);
            Long qid = ((Number) q.get("id")).longValue();
            orderedIds.add(qid);
            QuestionInstance instance = new QuestionInstance();
            instance.setSessionId(session.getId());
            instance.setQuestionId(qid);
            instance.setDisplayOrder(order++);
            instance.setSnapshot(toJson(q));
            instance.setSnapshotVersion(1);
            instance.setScoreWeight(weights.isEmpty() ? BigDecimal.ONE : weights.get(i));
            instance.setOptionPermutation(buildPermutation(q, Boolean.TRUE.equals(req.shuffleOptions())));
            instance.setStatus(QuestionInstance.STATUS_NOT_VISITED);
            instanceMapper.insert(instance);
        }
        session.setQuestionIds(toJson(orderedIds));
        if (req.durationMinutes() != null) {
            session.setDeadlineAt(LocalDateTime.now().plusMinutes(req.durationMinutes()));
        }
        sessionMapper.updateById(session);
        return Map.of("sessionId", session.getId(), "uuid", session.getUuid(), "questionCount", orderedIds.size());
    }

    /** 按科目/知识点/题型选已发布题（走 Question 模块红线查询）。 */
    private List<Long> selectPublishedIds(Long questionTypeId, Long kpNodeId, Long schemeId) {
        // 简化实现：QuestionApi.getPracticeData 已强制 PUBLISHED+REAL_EXAM；
        // 这里取一页候选 ID（题库规模增长后升级为游标分页，18 章）
        var page = questionApi.visiblePracticeIds(questionTypeId, kpNodeId, schemeId, 100);
        return page;
    }

    /**
     * P4 专项统一入口：由已筛选的题目 ID 集合直接建会话（SpecialTrainingService 调用）。
     * 与 create() 共享实例化逻辑：快照+洗牌映射+原分值。
     */
    @Transactional
    public Map<String, Object> createFromIds(Long userId, String mode, List<Long> ids, Map<String, Object> config) {
        List<Map<String, Object>> practiceData = questionApi.getPracticeData(ids);
        if (practiceData.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "集合内无可训练的已发布题目");
        }
        PracticeSession session = new PracticeSession();
        session.setUuid(UUID.randomUUID().toString());
        session.setUserId(userId);
        session.setMode(mode);
        session.setStatus(PracticeSession.STATUS_CREATED);
        session.setConfigSnapshot(toJson(config));
        session.setQuestionIds("[]");
        sessionMapper.insert(session);
        List<Long> orderedIds = new ArrayList<>();
        int order = 1;
        for (Map<String, Object> q : practiceData) {
            Long qid = ((Number) q.get("id")).longValue();
            orderedIds.add(qid);
            QuestionInstance instance = new QuestionInstance();
            instance.setSessionId(session.getId());
            instance.setQuestionId(qid);
            instance.setDisplayOrder(order++);
            instance.setSnapshot(toJson(q));
            instance.setSnapshotVersion(1);
            instance.setScoreWeight(BigDecimal.ONE);
            instance.setStatus(QuestionInstance.STATUS_NOT_VISITED);
            instanceMapper.insert(instance);
        }
        session.setQuestionIds(toJson(orderedIds));
        sessionMapper.updateById(session);
        return Map.of("sessionId", session.getId(), "uuid", session.getUuid(), "questionCount", orderedIds.size());
    }

    /**
     * 洗牌映射（19.3 执行防线）：仅当 shuffleOptions 开启 且 题目 optionShuffleAllowed
     * 且 shuffleRule 非 FORBIDDEN 时生成随机置换；否则 null=原序。映射 {display:[原始key...]}。
     */
    private String buildPermutation(Map<String, Object> q, boolean shuffleRequested) {
        if (!shuffleRequested || !Boolean.TRUE.equals(q.get("optionShuffleAllowed"))) {
            return null;
        }
        JsonNode rule = q.get("shuffleRule") == null ? null : (JsonNode) q.get("shuffleRule");
        if (rule != null
                && rule.has("mode")
                && "FORBIDDEN".equals(rule.get("mode").asText())) {
            return null;
        }
        JsonNode options = q.get("options") == null ? null : (JsonNode) q.get("options");
        if (options == null || !options.isArray() || options.isEmpty()) {
            return null;
        }
        List<String> keys = new ArrayList<>();
        for (JsonNode opt : options) {
            if (opt.has("key")) {
                keys.add(opt.get("key").asText());
            }
        }
        if (keys.size() < 2) {
            return null;
        }
        List<String> shuffled = new ArrayList<>(keys);
        Collections.shuffle(shuffled, RANDOM);
        return toJson(Map.of("display", shuffled));
    }

    // ---------- 查询 ----------

    /** 会话详情（含实例清单；答案字段永不下发——36.3 reveal 语义，P3 暂不做逐题 reveal）。 */
    /** 最近会话（新→旧，含题数；首页「最近训练」——UI 检验实测补齐）。 */
    public List<Map<String, Object>> recentSessions(Long userId, long page) {
        int size = 10;
        long offset = (Math.max(1, page) - 1) * size;
        List<PracticeSession> rows = sessionMapper.selectList(Wrappers.<PracticeSession>lambdaQuery()
                .eq(PracticeSession::getUserId, userId)
                .orderByDesc(PracticeSession::getId)
                .last("LIMIT " + size + " OFFSET " + offset));
        List<Map<String, Object>> out = new ArrayList<>();
        for (PracticeSession s : rows) {
            Long cnt = instanceMapper.selectCount(
                    Wrappers.<QuestionInstance>lambdaQuery().eq(QuestionInstance::getSessionId, s.getId()));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("sessionId", s.getId());
            m.put("mode", s.getMode());
            m.put("status", s.getStatus());
            m.put("questionCount", cnt == null ? 0 : cnt.intValue());
            m.put("createdAt", String.valueOf(s.getCreatedAt()));
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> detail(Long userId, Long sessionId) {
        PracticeSession session = owned(userId, sessionId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sessionId", session.getId());
        out.put("uuid", session.getUuid());
        out.put("mode", session.getMode());
        out.put("paperId", session.getPaperId());
        out.put("status", session.getStatus());
        out.put("deadlineAt", session.getDeadlineAt());
        out.put("remainingSeconds", session.getRemainingSeconds());
        out.put("totalScore", session.getTotalScore());
        out.put("durationSeconds", session.getDurationSeconds());
        List<QuestionInstance> instances = instanceMapper.selectList(Wrappers.<QuestionInstance>lambdaQuery()
                .eq(QuestionInstance::getSessionId, sessionId)
                .orderByAsc(QuestionInstance::getDisplayOrder));
        List<Map<String, Object>> items = new ArrayList<>();
        List<GradingAttempt> insertedAttempts = new ArrayList<>();
        for (QuestionInstance ins : instances) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("instanceId", ins.getId());
            m.put("questionId", ins.getQuestionId());
            m.put("displayOrder", ins.getDisplayOrder());
            m.put("scoreWeight", ins.getScoreWeight());
            m.put("optionPermutation", ins.getOptionPermutation());
            m.put("status", ins.getStatus());
            m.put("snapshot", sanitizeSnapshot(plain(readTree(ins.getSnapshot()))));
            items.add(m);
        }
        out.put("questions", items);
        return out;
    }

    /** 当前题视图（按 displayOrder；作答状态一并返回）。 */
    public Map<String, Object> questionAt(Long userId, Long sessionId, int order) {
        PracticeSession session = owned(userId, sessionId);
        requireActive(session);
        QuestionInstance ins = instanceMapper.selectOne(Wrappers.<QuestionInstance>lambdaQuery()
                .eq(QuestionInstance::getSessionId, sessionId)
                .eq(QuestionInstance::getDisplayOrder, order));
        if (ins == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题号越界");
        }
        AnswerEvent finalEvent = answerMapper.selectOne(Wrappers.<AnswerEvent>lambdaQuery()
                .eq(AnswerEvent::getInstanceId, ins.getId())
                .eq(AnswerEvent::getIsFinal, true)
                .orderByDesc(AnswerEvent::getId)
                .last("LIMIT 1"));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("instanceId", ins.getId());
        m.put("questionId", ins.getQuestionId());
        m.put("displayOrder", ins.getDisplayOrder());
        m.put("scoreWeight", ins.getScoreWeight());
        m.put("optionPermutation", ins.getOptionPermutation());
        m.put("status", ins.getStatus());
        m.put(
                "snapshot",
                withLiveFormulaFallback(ins.getQuestionId(), sanitizeSnapshot(plain(readTree(ins.getSnapshot())))));
        m.put("savedAnswer", finalEvent == null ? null : plain(readTree(finalEvent.getUserAnswer())));
        return m;
    }

    /** P7（15.4）：治理状态实时注入视图（快照固化内容，降级标记随治理结果变化）。 */
    private Object withLiveFormulaFallback(Long questionId, Object snapshot) {
        try {
            Map<String, Long> fb =
                    questionApi.formulaFallbacks(List.of(questionId)).getOrDefault(questionId, Map.of());
            if (!fb.isEmpty() && snapshot instanceof Map<?, ?> m) {
                injectFallback(m.get("contentBlocks"), fb);
                injectFallback(m.get("options"), fb);
            }
        } catch (Exception ignored) {
            // 治理链未部署环境不阻断做题
        }
        return snapshot;
    }

    /**
     * 安全视图净化（36.3 红线 / RP-2 审计 HIGH-1）：detail()/questionAt() 下发的快照
     * **必须剔除 answer（含 correctKeys）与 explanationBlocks**——答案与解析只经
     * reveal()（feedbackPolicy 服务端控制）或交卷后结果页下发；判分在服务端用库内快照，不受影响。
     */
    @SuppressWarnings("unchecked")
    private static Object sanitizeSnapshot(Object snapshot) {
        if (snapshot instanceof Map<?, ?> m) {
            Map<String, Object> copy = new LinkedHashMap<>((Map<String, Object>) m);
            copy.remove("answer");
            copy.remove("explanationBlocks");
            return copy;
        }
        return snapshot;
    }

    @SuppressWarnings("unchecked")
    private static void injectFallback(Object blocks, Map<String, Long> fb) {
        if (!(blocks instanceof List<?> list)) {
            return;
        }
        for (Object o : list) {
            if (o instanceof Map<?, ?> m) {
                if ("latex".equals(m.get("type")) && m.get("latex") != null) {
                    Long fid = fb.get(String.valueOf(m.get("latex")));
                    if (fid != null) {
                        ((Map<String, Object>) m).put("fallbackFormulaId", fid);
                    }
                }
                injectFallback(m.get("blocks"), fb);
            }
        }
    }

    // ---------- 生命周期 ----------

    @Transactional
    public Map<String, Object> start(Long userId, Long sessionId) {
        PracticeSession session = owned(userId, sessionId);
        if (!PracticeSession.STATUS_CREATED.equals(session.getStatus())
                && !PracticeSession.STATUS_PAUSED.equals(session.getStatus())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "会话状态不允许开始：" + session.getStatus());
        }
        if (PracticeSession.STATUS_PAUSED.equals(session.getStatus())) {
            // 恢复：从剩余时间继续
            if (session.getDeadlineAt() != null && session.getRemainingSeconds() != null) {
                session.setDeadlineAt(LocalDateTime.now().plusSeconds(session.getRemainingSeconds()));
            }
            session.setRemainingSeconds(null);
            session.setPausedAt(null);
        } else {
            session.setStartedAt(LocalDateTime.now());
        }
        session.setStatus(PracticeSession.STATUS_RUNNING);
        sessionMapper.updateById(session);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", session.getStatus());
        out.put("deadlineAt", session.getDeadlineAt());
        return out;
    }

    @Transactional
    public Map<String, Object> pause(Long userId, Long sessionId) {
        PracticeSession session = owned(userId, sessionId);
        requireRunning(session);
        if (session.getDeadlineAt() != null) {
            long remain = java.time.Duration.between(LocalDateTime.now(), session.getDeadlineAt())
                    .toSeconds();
            session.setRemainingSeconds((int) Math.max(0, remain));
        }
        session.setPausedAt(LocalDateTime.now());
        session.setStatus(PracticeSession.STATUS_PAUSED);
        sessionMapper.updateById(session);
        Map<String, Object> pauseOut = new LinkedHashMap<>();
        pauseOut.put("status", session.getStatus());
        pauseOut.put("remainingSeconds", session.getRemainingSeconds());
        return pauseOut;
    }

    // ---------- 作答（自动保存） ----------

    public record SaveAnswerRequest(Long instanceId, Object answer, Integer dwellMs, String clientOpId) {}

    /**
     * 保存/修改答案（自动保存落点；幂等：clientOpId 去重；修改计数=已有事件数）。
     * 用户答案保持"display 位置原始 key"形态入库——批改时才按置换表映射（19.3）。
     */
    @Transactional
    public Map<String, Object> saveAnswer(Long userId, Long sessionId, SaveAnswerRequest req) {
        PracticeSession session = owned(userId, sessionId);
        requireRunning(session);
        // 限时模式：服务端权威 deadline（17.K 防客户端改时间）
        if (session.getDeadlineAt() != null && session.getDeadlineAt().isBefore(LocalDateTime.now())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "已超过截止时间，自动交卷中");
        }
        QuestionInstance ins = instanceMapper.selectById(req.instanceId());
        if (ins == null || !ins.getSessionId().equals(sessionId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题目实例不属于该会话");
        }
        if (req.clientOpId() != null) {
            Long dup = answerMapper.selectCount(
                    Wrappers.<AnswerEvent>lambdaQuery().eq(AnswerEvent::getClientOpId, req.clientOpId()));
            if (dup != null && dup > 0) {
                return Map.of("instanceId", ins.getId(), "saved", true, "deduplicated", true);
            }
        }
        Long prior = answerMapper.selectCount(
                Wrappers.<AnswerEvent>lambdaQuery().eq(AnswerEvent::getInstanceId, ins.getId()));
        AnswerEvent event = new AnswerEvent();
        event.setInstanceId(ins.getId());
        event.setUserId(userId);
        event.setUserAnswer(toJson(req.answer()));
        event.setIsFinal(true);
        event.setEditCount(prior == null ? 0 : prior.intValue());
        event.setDwellMs(req.dwellMs());
        event.setClientOpId(req.clientOpId());
        answerMapper.insert(event);
        // 旧事件退位
        if (prior != null && prior > 0) {
            com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AnswerEvent> demote =
                    new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<>();
            demote.eq(AnswerEvent::getInstanceId, ins.getId())
                    .ne(AnswerEvent::getId, event.getId())
                    .set(AnswerEvent::getIsFinal, false);
            answerMapper.update(null, demote);
        }
        ins.setStatus(QuestionInstance.STATUS_ANSWERED);
        ins.setAnsweredAt(LocalDateTime.now());
        instanceMapper.updateById(ins);
        return Map.of("instanceId", ins.getId(), "saved", true, "editCount", event.getEditCount());
    }

    // ---------- 交卷与评分 ----------

    @Transactional
    public Map<String, Object> submit(Long userId, Long sessionId) {
        PracticeSession session = owned(userId, sessionId);
        requireRunning(session);
        List<QuestionInstance> instances = instanceMapper.selectList(Wrappers.<QuestionInstance>lambdaQuery()
                .eq(QuestionInstance::getSessionId, sessionId)
                .orderByAsc(QuestionInstance::getDisplayOrder));
        BigDecimal total = BigDecimal.ZERO;
        int correct = 0;
        int wrong = 0;
        int ungraded = 0;
        List<Map<String, Object>> items = new ArrayList<>();
        List<GradingAttempt> insertedAttempts = new ArrayList<>();
        for (QuestionInstance ins : instances) {
            AnswerEvent finalEvent = answerMapper.selectOne(Wrappers.<AnswerEvent>lambdaQuery()
                    .eq(AnswerEvent::getInstanceId, ins.getId())
                    .eq(AnswerEvent::getIsFinal, true)
                    .orderByDesc(AnswerEvent::getId)
                    .last("LIMIT 1"));
            JsonNode snapshot = readTree(ins.getSnapshot());
            Object userAnswer = null;
            if (finalEvent != null) {
                userAnswer = remapAnswer(readTree(finalEvent.getUserAnswer()), ins.getOptionPermutation());
            }
            // 判分输入：题型 answer_schema（快照内 questionTypeId → grading_route 由题型表带出，
            // P3 简化：快照里未含题型表信息时按 answer 结构走 RULE_CHOICE/RULE_BLANK）
            GradingApi.GradeResult grade = gradeInstance(snapshot, userAnswer, ins.getScoreWeight());
            GradingAttempt attempt = new GradingAttempt();
            attempt.setUuid(UUID.randomUUID().toString());
            attempt.setUserId(userId);
            attempt.setQuestionId(ins.getQuestionId());
            attempt.setSessionId(sessionId);
            attempt.setInstanceId(ins.getId());
            attempt.setAnswer(toJson(userAnswer));
            attempt.setResult(grade.result());
            attempt.setScoreAwarded(grade.score());
            attempt.setMaxScore(grade.maxScore());
            attempt.setTimeSpentMs(finalEvent == null ? null : finalEvent.getDwellMs());
            attempt.setGradedBy("RULE");
            attempt.setDetail(toJson(grade.detail()));
            attemptMapper.insert(attempt);
            insertedAttempts.add(attempt);
            total = total.add(grade.score());
            switch (grade.result()) {
                case "CORRECT" -> correct++;
                case "WRONG" -> wrong++;
                default -> ungraded++;
            }
            if (!QuestionInstance.STATUS_ANSWERED.equals(ins.getStatus())) {
                ins.setStatus(QuestionInstance.STATUS_UNANSWERED);
                instanceMapper.updateById(ins);
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("instanceId", ins.getId());
            item.put("questionId", ins.getQuestionId());
            item.put("result", grade.result());
            item.put("score", grade.score());
            item.put("maxScore", grade.maxScore());
            item.put("timeSpentMs", finalEvent == null ? null : finalEvent.getDwellMs());
            items.add(item);
        }
        // P6 错题闭环：attempt → 错题档案 + SM-2 + 统计（延迟调用避免事务循环）
        try {
            var wrongBook = wrongBookProvider.getIfAvailable();
            if (wrongBook != null) {
                for (var item : items) {
                    Long qid = (Long) item.get("questionId");
                    JsonNode snap = null;
                    for (var ins : instances) {
                        if (ins.getQuestionId().equals(qid)) {
                            snap = readTree(ins.getSnapshot());
                            break;
                        }
                    }
                    Long primaryKp = snap != null && snap.hasNonNull("kpPrimaryId")
                            ? snap.get("kpPrimaryId").asLong()
                            : null;
                    Integer dwellRaw = (Integer) item.get("timeSpentMs");
                    Long dwell = dwellRaw == null ? null : dwellRaw.longValue();
                    // 22.8/21.2 hint 联动：用提示做对 → q 上限 3（按 0.5 次对计入掌握度）
                    int hintsUsed = attemptById(insertedAttempts, (Long) item.get("instanceId"))
                            .map(a -> a.getHintUsedCount() == null ? 0 : a.getHintUsedCount())
                            .orElse(0);
                    int quality =
                            switch (String.valueOf(item.get("result"))) {
                                case "CORRECT" -> hintsUsed > 0 ? 3 : 4;
                                case "PARTIAL" -> 3;
                                default -> 1;
                            };
                    Long attemptId = jdbcLikeAttemptId((Long) item.get("instanceId"));
                    wrongBook.recordAttempt(
                            userId,
                            qid,
                            attemptId,
                            String.valueOf(item.get("result")),
                            quality,
                            dwell,
                            null,
                            primaryKp);
                }
            }
        } catch (Exception e) {
            // 错题闭环不阻塞交卷主流程，但必须留痕——对账/E2E 依赖可见性（禁止静默吞）
            org.slf4j.LoggerFactory.getLogger(PracticeSessionService.class)
                    .warn("wrongbook record failed for session {}: {}", sessionId, e.getMessage());
        }
        // P9：主观题批改触发（Rubric Mock：NEEDS_RUBRIC/PENDING_MANUAL/PENDING_REVIEW/GRADED）。
        // REQUIRES_NEW 语义下必须等交卷事务提交后触发（批改事务才能看到 attempt 行）
        var logger = org.slf4j.LoggerFactory.getLogger(PracticeSessionService.class);
        var pendingGrading = insertedAttempts.stream()
                .filter(a -> "UNGRADED".equals(String.valueOf(a.getResult())))
                .toList();
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        for (var attempt : pendingGrading) {
                            try {
                                gradingApi.gradeSubjective(attempt.getId());
                            } catch (Exception e) {
                                logger.warn(
                                        "subjective grading failed for attempt {}: {}",
                                        attempt.getId(),
                                        e.getMessage());
                            }
                        }
                    }
                });
        session.setStatus(PracticeSession.STATUS_SUBMITTED);
        session.setSubmittedAt(LocalDateTime.now());
        session.setTotalScore(total);
        if (session.getStartedAt() != null) {
            session.setDurationSeconds(
                    (int) java.time.Duration.between(session.getStartedAt(), session.getSubmittedAt())
                            .toSeconds());
        }
        sessionMapper.updateById(session);
        return Map.of(
                "sessionId",
                sessionId,
                "totalScore",
                total,
                "correct",
                correct,
                "wrong",
                wrong,
                "ungraded",
                ungraded,
                "items",
                items);
    }

    /**
     * 大题自评（§22 P9 人工兜底闭环）：结果页对照标准答案后人工确认对/半对/错。
     * 仅 SUBMITTED 会话中 UNGRADED 的 attempt 可自评；gradedBy=SELF 留审计痕迹。
     * 联动：错题本/SM-2/掌握度（quality 口径与交卷一致：4/3/1）+ 会话总分重算。
     */
    @Transactional
    public Map<String, Object> selfGrade(Long userId, Long sessionId, Long instanceId, String result) {
        PracticeSession session = owned(userId, sessionId);
        if (!PracticeSession.STATUS_SUBMITTED.equals(session.getStatus())
                && !PracticeSession.STATUS_FINISHED.equals(session.getStatus())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "仅交卷后可自评");
        }
        if (!"CORRECT".equals(result) && !"PARTIAL".equals(result) && !"WRONG".equals(result)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "自评结果只允许 CORRECT/PARTIAL/WRONG");
        }
        QuestionInstance ins = instanceMapper.selectById(instanceId);
        if (ins == null || !sessionId.equals(ins.getSessionId())) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题目实例不存在");
        }
        GradingAttempt attempt = attemptMapper.selectOne(Wrappers.<GradingAttempt>lambdaQuery()
                .eq(GradingAttempt::getInstanceId, instanceId)
                .orderByDesc(GradingAttempt::getId)
                .last("LIMIT 1"));
        if (attempt == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "该题没有交卷作答记录");
        }
        // 可自评状态：UNGRADED（未批）+ P9 主观批改的"待人工"态（NEEDS_RUBRIC/PENDING_MANUAL/PENDING_REVIEW）
        String current = String.valueOf(attempt.getResult());
        if (!"UNGRADED".equals(current)
                && !"PENDING_REVIEW".equals(current)
                && !"PENDING_MANUAL".equals(current)
                && !"NEEDS_RUBRIC".equals(current)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "该题已有评分结果，无需自评");
        }
        BigDecimal max = attempt.getMaxScore() == null ? BigDecimal.ONE : attempt.getMaxScore();
        BigDecimal score =
                switch (result) {
                    case "CORRECT" -> max;
                    case "PARTIAL" -> max.divide(BigDecimal.valueOf(2), 1, java.math.RoundingMode.DOWN);
                    default -> BigDecimal.ZERO;
                };
        attempt.setResult(result);
        attempt.setScoreAwarded(score);
        attempt.setGradedBy("SELF");
        attemptMapper.updateById(attempt);
        try {
            var wrongBook = wrongBookProvider.getIfAvailable();
            if (wrongBook != null) {
                JsonNode snap = readTree(ins.getSnapshot());
                Long primaryKp = snap != null && snap.hasNonNull("kpPrimaryId")
                        ? snap.get("kpPrimaryId").asLong()
                        : null;
                Long dwell = attempt.getTimeSpentMs() == null
                        ? null
                        : attempt.getTimeSpentMs().longValue();
                wrongBook.recordAttempt(
                        userId,
                        attempt.getQuestionId(),
                        attempt.getId(),
                        result,
                        "CORRECT".equals(result) ? 4 : "PARTIAL".equals(result) ? 3 : 1,
                        dwell,
                        null,
                        primaryKp);
            }
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(PracticeSessionService.class)
                    .warn("self-grade wrongbook record failed for instance {}: {}", instanceId, e.getMessage());
        }
        List<GradingAttempt> all = attemptMapper.selectList(
                Wrappers.<GradingAttempt>lambdaQuery().eq(GradingAttempt::getSessionId, sessionId));
        BigDecimal total = all.stream()
                .map(a -> a.getScoreAwarded() == null ? BigDecimal.ZERO : a.getScoreAwarded())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        session.setTotalScore(total);
        sessionMapper.updateById(session);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("instanceId", instanceId);
        out.put("result", result);
        out.put("score", score);
        out.put("maxScore", max);
        out.put("sessionTotalScore", total);
        return out;
    }

    private GradingApi.GradeResult gradeInstance(JsonNode snapshot, Object userAnswer, BigDecimal maxScore) {
        // 判分路线：按快照 answer 结构推导（{"correctKeys":…}→RULE_CHOICE；{"answer":…}→RULE_BLANK；
        // 其余 UNGRADED）。题型表 route 联动在金集扩充时接入。
        JsonNode answer = snapshot == null ? null : snapshot.get("answer");
        Map<String, Object> schema = new LinkedHashMap<>();
        String route = "RULE_SUBJECTIVE";
        if (answer != null && answer.isObject()) {
            if (answer.has("correctKeys")) {
                route = "RULE_CHOICE";
                schema.put("correctKeys", plainList(answer.get("correctKeys")));
            } else if (answer.has("answer")) {
                route = "RULE_BLANK";
                schema.put("answer", answer.get("answer").asText());
                if (answer.has("accepted") && answer.get("accepted").isArray()) {
                    schema.put("accepted", plainList(answer.get("accepted")));
                }
            }
        }
        return gradingApi.grade(route, schema, userAnswer, maxScore);
    }

    /**
     * 洗牌重映射（19.3）：用户按 display 位置提交的原始 key → 置换表映射回原始 key。
     * 置换表语义：display[i] = 原始 key；用户答案若为 display 序号则换算，若已是 key 则按位置反查。
     * P3 选择题答案统一为 "用户点选的原始 key"，显示顺序由前端按 permutation 排——
     * 因此这里做防御性恒等（key 不变），映射逻辑保留给 P5 位置型答案形态。
     */
    private Object remapAnswer(JsonNode userAnswer, String permutation) {
        // JsonNode → 普通值（grading 的 stringSet 按 String/Iterable 匹配，
        // 直接传 JsonNode 会被 String.valueOf 加引号导致错判）
        if (userAnswer == null || userAnswer.isNull()) {
            return null;
        }
        if (userAnswer.isValueNode()) {
            return userAnswer.asText();
        }
        try {
            return objectMapper.convertValue(userAnswer, Object.class);
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- 结果 ----------

    public Map<String, Object> result(Long userId, Long sessionId) {
        PracticeSession session = owned(userId, sessionId);
        if (!PracticeSession.STATUS_SUBMITTED.equals(session.getStatus())
                && !PracticeSession.STATUS_FINISHED.equals(session.getStatus())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "会话未交卷，无结果");
        }
        List<GradingAttempt> attempts = attemptMapper.selectList(Wrappers.<GradingAttempt>lambdaQuery()
                .eq(GradingAttempt::getSessionId, sessionId)
                .orderByAsc(GradingAttempt::getId));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sessionId", sessionId);
        out.put("totalScore", session.getTotalScore());
        out.put("durationSeconds", session.getDurationSeconds());
        long correct =
                attempts.stream().filter(a -> "CORRECT".equals(a.getResult())).count();
        long wrong =
                attempts.stream().filter(a -> "WRONG".equals(a.getResult())).count();
        long ungraded =
                attempts.stream().filter(a -> "UNGRADED".equals(a.getResult())).count();
        out.put("correctCount", correct);
        out.put("wrongCount", wrong);
        out.put("ungradedCount", ungraded);
        out.put("accuracy", attempts.isEmpty() ? 0d : (double) correct / (correct + wrong == 0 ? 1 : correct + wrong));
        List<Map<String, Object>> items = new ArrayList<>();
        for (GradingAttempt a : attempts) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("instanceId", a.getInstanceId());
            m.put("questionId", a.getQuestionId());
            m.put("result", a.getResult());
            m.put("score", a.getScoreAwarded());
            m.put("maxScore", a.getMaxScore());
            m.put("timeSpentMs", a.getTimeSpentMs());
            items.add(m);
        }
        out.put("items", items);
        return out;
    }

    /**
     * P5 Reveal（指令 §23-24）：服务端按会话 feedbackPolicy 控制答案/解析下发。
     * IMMEDIATE：作答后即可 reveal 单题；AFTER_SUBMIT：仅 SUBMITTED 后。
     * 前端不得自行判断——答案从不出现在 questionAt 视图。
     */
    public Map<String, Object> reveal(Long userId, Long sessionId, int order) {
        PracticeSession session = owned(userId, sessionId);
        String policy = feedbackPolicyOf(session);
        boolean submitted = PracticeSession.STATUS_SUBMITTED.equals(session.getStatus())
                || PracticeSession.STATUS_FINISHED.equals(session.getStatus());
        if (!submitted && FEEDBACK_AFTER_SUBMIT.equals(policy)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "本会话为交卷后反馈模式：考试结束前不可查看答案");
        }
        QuestionInstance ins = instanceMapper
                .selectList(Wrappers.<QuestionInstance>lambdaQuery()
                        .eq(QuestionInstance::getSessionId, sessionId)
                        .eq(QuestionInstance::getDisplayOrder, order))
                .stream()
                .findFirst()
                .orElse(null);
        if (ins == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题号越界");
        }
        JsonNode snapshot = readTree(ins.getSnapshot());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("displayOrder", order);
        // 评分结果
        GradingAttempt attempt = attemptMapper.selectOne(Wrappers.<GradingAttempt>lambdaQuery()
                .eq(GradingAttempt::getInstanceId, ins.getId())
                .orderByDesc(GradingAttempt::getId)
                .last("LIMIT 1"));
        if (attempt != null) {
            out.put("result", attempt.getResult());
            out.put("score", attempt.getScoreAwarded());
            out.put("maxScore", attempt.getMaxScore());
            out.put("correctAnswer", extractAnswer(snapshot));
            // 大题对照自评：回显本人作答（大题 UNGRADED 时结果页展示用）
            out.put("userAnswer", attempt.getAnswer() == null ? null : readTree(attempt.getAnswer()));
        } else if (FEEDBACK_IMMEDIATE.equals(policy)) {
            // 未交卷无评分：仅返回正确答案（练习模式逐题反馈）
            out.put("correctAnswer", extractAnswer(snapshot));
        }
        // 解析（Option Ref 经置换重排——§8）
        List<String> perm = OptionPermutation.parse(ins.getOptionPermutation());
        out.put("explanationBlocks", remapRefs(snapshot == null ? null : snapshot.get("explanationBlocks"), perm));
        return out;
    }

    private static final String FEEDBACK_IMMEDIATE = "IMMEDIATE";
    private static final String FEEDBACK_AFTER_SUBMIT = "AFTER_SUBMIT";

    private String feedbackPolicyOf(PracticeSession session) {
        try {
            JsonNode cfg = readTree(session.getConfigSnapshot());
            if (cfg != null && cfg.has("feedbackPolicy")) {
                return cfg.get("feedbackPolicy").asText(FEEDBACK_IMMEDIATE);
            }
        } catch (Exception ignored) {
            // 快照缺省=IMMEDIATE
        }
        return FEEDBACK_IMMEDIATE;
    }

    private Object extractAnswer(JsonNode snapshot) {
        if (snapshot == null) {
            return null;
        }
        JsonNode answer = snapshot.get("answer");
        return answer == null ? null : plain(answer);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> remapRefs(JsonNode blocks, List<String> perm) {
        if (blocks == null || !blocks.isArray()) {
            return List.of();
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (JsonNode b : blocks) {
            Map<String, Object> m = new LinkedHashMap<>();
            b.fields().forEachRemaining(en -> m.put(en.getKey(), plain(en.getValue())));
            if (perm != null && "OPTION_REF".equals(m.get("ref")) && m.get("key") != null) {
                m.put("displayLabel", OptionPermutation.displayLabelOf(perm, String.valueOf(m.get("key"))));
            }
            out.add(m);
        }
        return out;
    }

    // ---------- 隔离与状态 ----------

    /** P5：设置限时（模考组卷后调用）。 */
    @org.springframework.transaction.annotation.Transactional
    public void setDuration(Long sessionId, Integer minutes) {
        PracticeSession s = sessionMapper.selectById(sessionId);
        if (s == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        s.setDeadlineAt(LocalDateTime.now().plusMinutes(minutes));
        sessionMapper.updateById(s);
    }

    private PracticeSession owned(Long userId, Long sessionId) {
        PracticeSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        if (!session.getUserId().equals(userId)) {
            // 数据隔离红线（指令 §14）：不区分"不存在/无权"以免枚举
            throw new ApiException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        return session;
    }

    private void requireRunning(PracticeSession session) {
        if (!PracticeSession.STATUS_RUNNING.equals(session.getStatus())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "会话不在进行中：" + session.getStatus());
        }
    }

    private void requireActive(PracticeSession session) {
        if (!PracticeSession.STATUS_RUNNING.equals(session.getStatus())
                && !PracticeSession.STATUS_PAUSED.equals(session.getStatus())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "会话不可继续作答：" + session.getStatus());
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "JSON 序列化失败");
        }
    }

    private JsonNode readTree(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    /** TD-013 修复：JsonNode 直接进响应会被 Jackson3 序列化成 bean 元数据——必须转普通对象。 */
    private Object plain(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            return objectMapper.convertValue(node, Object.class);
        } catch (Exception e) {
            return null;
        }
    }

    private static List<Object> plainList(JsonNode array) {
        List<Object> out = new ArrayList<>();
        if (array != null && array.isArray()) {
            for (JsonNode n : array) {
                out.add(n.isValueNode() ? n.asText() : n.toString());
            }
        }
        return out;
    }

    private static java.util.Optional<GradingAttempt> attemptById(List<GradingAttempt> attempts, Long instanceId) {
        return attempts.stream()
                .filter(a -> instanceId.equals(a.getInstanceId()))
                .findFirst();
    }

    private Long jdbcLikeAttemptId(Long instanceId) {
        // gr_attempt 无独立业务 id 暴露给前端，用 instanceId 引用即可
        return instanceId;
    }
}
