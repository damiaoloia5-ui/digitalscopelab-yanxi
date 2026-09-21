package com.yanxi.practice.internal.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.practice.internal.entity.GradingAttempt;
import com.yanxi.practice.internal.mapper.GradingAttemptMapper;
import com.yanxi.question.api.QuestionApi;
import com.yanxi.taxonomy.api.TaxonomyQueryApi;

/**
 * P4 专项训练服务（指令 §11-12/§19）：一切专项入口收敛为统一
 * PracticeFilter → Selection → PracticeSession（P3 引擎唯一底座）。
 * 统计口径（§19）：首次正确率（每题最早 attempt）+ 最近正确率（每题最新 attempt）双口径。
 */
@Service
public class SpecialTrainingService {

    private final QuestionApi questionApi;

    private final TaxonomyQueryApi taxonomyQueryApi;

    private final PracticeSessionService sessionService;

    private final GradingAttemptMapper attemptMapper;

    public SpecialTrainingService(
            QuestionApi questionApi,
            TaxonomyQueryApi taxonomyQueryApi,
            PracticeSessionService sessionService,
            GradingAttemptMapper attemptMapper) {
        this.questionApi = questionApi;
        this.taxonomyQueryApi = taxonomyQueryApi;
        this.sessionService = sessionService;
        this.attemptMapper = attemptMapper;
    }

    /** 专项会话创建：任意层级入口（学科/章节/KP/考法）都转成统一过滤再走 P3 创建。 */
    public Map<String, Object> createSession(
            Long userId, Long schemeId, Long nodeId, Long patternId, Integer count, String order) {
        List<Long> kpIds = null;
        if (nodeId != null) {
            // 学科/章节节点 → 子树展开（KP 集合内 OR 语义）
            kpIds = taxonomyQueryApi.subtreeNodeIds(nodeId);
            if (kpIds.isEmpty()) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "节点不存在或无子树");
            }
        }
        List<Long> patternIds = patternId == null ? null : List.of(patternId);
        QuestionApi.PracticeFilter filter = new QuestionApi.PracticeFilter(
                schemeId,
                kpIds,
                patternIds,
                null,
                null,
                null,
                null,
                null,
                count == null ? 200 : count,
                order == null ? "ASC" : order);
        List<Long> ids = questionApi.selectByFilter(filter);
        if (ids.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "筛选范围内没有可训练的已发布题目（开发数据集标注中）");
        }
        // 复用 P3 创建（SPECIAL 模式语义：按筛选集合直接建会话）
        return sessionService.createFromIds(
                userId,
                "SPECIAL",
                ids,
                Map.of(
                        "schemeId",
                        schemeId == null ? 0 : schemeId,
                        "nodeId",
                        nodeId == null ? 0 : nodeId,
                        "patternId",
                        patternId == null ? 0 : patternId,
                        "count",
                        ids.size()));
    }

    /**
     * 节点统计（§5-6：题量+已做+正确率；§27 防 N+1：一次聚合查询）。
     * 口径（§19）：首次正确率 = 每题最早 attempt 的正确占比；最近正确率 = 每题最新 attempt。
     */
    public Map<String, Object> nodeStats(Long userId, Long nodeId) {
        List<Long> subtree = taxonomyQueryApi.subtreeNodeIds(nodeId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("nodeId", nodeId);
        out.put("questionCount", 0);
        out.put("attemptedCount", 0);
        out.put("firstAttemptAccuracy", 0d);
        out.put("recentAttemptAccuracy", 0d);
        if (subtree.isEmpty()) {
            return out;
        }
        Long questionCount = countQuestions(subtree);
        out.put("questionCount", questionCount);
        if (userId == null) {
            return out;
        }
        // 用户在该子树范围的历史 attempt（一次查询；小规模内存分组）
        List<Long> questionIds = questionApi.selectByFilter(
                new QuestionApi.PracticeFilter(null, subtree, null, null, null, null, null, null, 500, "ASC"));
        if (questionIds.isEmpty()) {
            return out;
        }
        List<GradingAttempt> attempts = attemptMapper.selectList(Wrappers.<GradingAttempt>lambdaQuery()
                .eq(GradingAttempt::getUserId, userId)
                .in(GradingAttempt::getQuestionId, questionIds)
                .orderByAsc(GradingAttempt::getId));
        Map<Long, List<GradingAttempt>> byQuestion = new LinkedHashMap<>();
        for (GradingAttempt a : attempts) {
            byQuestion
                    .computeIfAbsent(a.getQuestionId(), k -> new ArrayList<>())
                    .add(a);
        }
        int firstCorrect = 0;
        int recentCorrect = 0;
        for (List<GradingAttempt> list : byQuestion.values()) {
            if ("CORRECT".equals(list.get(0).getResult())) {
                firstCorrect++;
            }
            if ("CORRECT".equals(list.get(list.size() - 1).getResult())) {
                recentCorrect++;
            }
        }
        int attempted = byQuestion.size();
        out.put("attemptedCount", attempted);
        out.put("firstAttemptAccuracy", attempted == 0 ? 0d : (double) firstCorrect / attempted);
        out.put("recentAttemptAccuracy", attempted == 0 ? 0d : (double) recentCorrect / attempted);
        return out;
    }

    private Long countQuestions(List<Long> kpIds) {
        return questionApi
                .selectByFilter(
                        new QuestionApi.PracticeFilter(null, kpIds, null, null, null, null, null, null, 500, "ASC"))
                .stream()
                .count();
    }
}
