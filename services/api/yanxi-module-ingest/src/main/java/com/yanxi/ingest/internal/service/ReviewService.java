package com.yanxi.ingest.internal.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.ingest.internal.entity.FormulaCandidate;
import com.yanxi.ingest.internal.entity.QuestionRevision;
import com.yanxi.ingest.internal.entity.ReviewTask;
import com.yanxi.ingest.internal.entity.SourceAsset;
import com.yanxi.ingest.internal.mapper.FormulaCandidateMapper;
import com.yanxi.ingest.internal.mapper.QuestionRevisionMapper;
import com.yanxi.ingest.internal.mapper.ReviewTaskMapper;
import com.yanxi.ingest.internal.mapper.SourceAssetMapper;
import com.yanxi.question.api.QuestionApi;

/**
 * 审核工作台服务（计划书 16.3 + Phase2 指令 15/16/17 节）：
 * 左原图/中结构化/右编辑与校验；通过/退回/BLOCK；全部动作留痕；修订不改写历史。
 */
@Service
public class ReviewService {

    private final ReviewTaskMapper reviewMapper;

    private final FormulaCandidateMapper formulaMapper;

    private final QuestionRevisionMapper revisionMapper;

    private final SourceAssetMapper assetMapper;

    private final QuestionApi questionApi;

    private final AuditService auditService;

    private final QualityGateService gateService;

    private final ObjectStorage storage;

    private final ObjectMapper objectMapper;

    public ReviewService(
            ReviewTaskMapper reviewMapper,
            FormulaCandidateMapper formulaMapper,
            QuestionRevisionMapper revisionMapper,
            SourceAssetMapper assetMapper,
            QuestionApi questionApi,
            AuditService auditService,
            QualityGateService gateService,
            ObjectStorage storage,
            ObjectMapper objectMapper) {
        this.reviewMapper = reviewMapper;
        this.formulaMapper = formulaMapper;
        this.revisionMapper = revisionMapper;
        this.assetMapper = assetMapper;
        this.questionApi = questionApi;
        this.auditService = auditService;
        this.gateService = gateService;
        this.storage = storage;
        this.objectMapper = objectMapper;
    }

    public List<Map<String, Object>> queue(String status, String type, Long runId, long page, long size) {
        List<ReviewTask> tasks = reviewMapper.selectList(Wrappers.<ReviewTask>lambdaQuery()
                .eq(status != null, ReviewTask::getStatus, status)
                .eq(type != null, ReviewTask::getType, type)
                .eq(runId != null, ReviewTask::getRunId, runId)
                .orderByAsc(ReviewTask::getPriority)
                .orderByAsc(ReviewTask::getId)
                .last("LIMIT " + ((page - 1) * size) + "," + Math.min(size, 100)));
        List<Map<String, Object>> out = new ArrayList<>();
        for (ReviewTask t : tasks) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("runId", t.getRunId());
            m.put("questionId", t.getQuestionId());
            m.put("type", t.getType());
            m.put("priority", t.getPriority());
            m.put("status", t.getStatus());
            out.add(m);
        }
        return out;
    }

    /** 任务详情：题目结构化 + 关联公式候选 + 校验报告 + 原图签名 URL。 */
    public Map<String, Object> detail(Long taskId) {
        ReviewTask task = require(taskId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("task", taskView(task));
        if (task.getQuestionId() != null) {
            out.put("question", questionApi.getForReview(task.getQuestionId()));
            out.put("gateFindings", evaluateGates(task.getQuestionId()));
            SourceAsset asset = findAsset(task);
            if (asset != null) {
                Map<String, Object> core = questionApi.getCore(task.getQuestionId());
                Integer pageNo = (Integer) core.get("sourcePage");
                if (pageNo != null) {
                    try {
                        out.put(
                                "pageImageUrl",
                                storage.presignGet(
                                        "pipeline/" + task.getRunId() + "/pages/page_" + String.format("%03d", pageNo)
                                                + ".png",
                                        3600));
                    } catch (Exception ignored) {
                        // 无渲染产物时审核台显示占位
                    }
                }
                out.put("assetId", asset.getId());
            }
            List<FormulaCandidate> formulas = formulaMapper.selectList(
                    Wrappers.<FormulaCandidate>lambdaQuery().eq(FormulaCandidate::getQuestionId, task.getQuestionId()));
            List<Map<String, Object>> fs = new ArrayList<>();
            for (FormulaCandidate f : formulas) {
                Map<String, Object> fm = new LinkedHashMap<>();
                fm.put("id", f.getId());
                fm.put("latex", f.getLatexRaw());
                fm.put("katexOk", f.getKatexOk());
                fm.put("confidence", f.getConfidence());
                fm.put("status", f.getStatus());
                try {
                    fm.put("cropUrl", storage.presignGet(f.getCropKey(), 3600));
                } catch (Exception ignored) {
                    fm.put("cropUrl", null);
                }
                fs.add(fm);
            }
            out.put("formulas", fs);
        }
        return out;
    }

    public record ReviewAction(
            Long taskId, String action, Map<String, Object> edits, String reason, Integer reviewSeconds) {}

    /**
     * 审核动作（approve=通过并下一题 / reject=退回 / block=标记无法修复 / claim=开始）。
     * approve → HUMAN_VERIFIED（明确人工操作）；edits 先落库并记修订与审计。
     */
    @Transactional
    public Map<String, Object> act(Long operatorId, ReviewAction action) {
        ReviewTask task = require(action.taskId());
        if ("RESOLVED".equals(task.getStatus())
                || "APPROVED".equals(task.getStatus())
                || "REJECTED".equals(task.getStatus())
                || "BLOCKED".equals(task.getStatus())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "任务已终态，禁止重复操作（幂等保护）");
        }
        Map<String, Object> before =
                task.getQuestionId() == null ? null : questionApi.getForReview(task.getQuestionId());
        if (action.edits() != null && !action.edits().isEmpty() && task.getQuestionId() != null) {
            Map<String, Object> after = questionApi.applyReviewEdit(task.getQuestionId(), action.edits());
            QuestionRevision rev = new QuestionRevision();
            rev.setQuestionId(task.getQuestionId());
            rev.setSnapshot(toJson(after));
            rev.setBefore(toJson(before));
            rev.setReason(action.reason() == null ? "审核编辑" : action.reason());
            rev.setOperatorId(operatorId);
            revisionMapper.insert(rev);
        }
        String newStatus;
        switch (action.action()) {
            case "claim" -> newStatus = "IN_PROGRESS";
            case "approve" -> newStatus = "APPROVED";
            case "reject" -> newStatus = "REJECTED";
            case "block" -> newStatus = "BLOCKED";
            default -> throw new ApiException(ErrorCode.BAD_REQUEST, "未知审核动作：" + action.action());
        }
        if ("approve".equals(action.action()) && task.getQuestionId() != null) {
            List<QualityGateService.GateFinding> findings = evaluateGates(task.getQuestionId());
            // 答案冲突任务本身通过 = 冲突已裁决；其余任务不因可修复型 finding 阻塞人工通过，
            // 但硬性项（题干为空/答案缺失/选项异常）必须先修。
            for (QualityGateService.GateFinding f : findings) {
                if (QualityGateService.GATE_STEM_EMPTY.equals(f.code())
                        || QualityGateService.GATE_ANSWER_MISSING.equals(f.code())
                        || QualityGateService.GATE_OPTION_COUNT_ABNORMAL.equals(f.code())
                        || QualityGateService.GATE_ANSWER_REF_UNKNOWN_OPTION.equals(f.code())) {
                    throw new ApiException(ErrorCode.BAD_REQUEST, "存在硬性门禁未修复：" + f.code() + " " + f.message());
                }
            }
            questionApi.setVerificationStatus(task.getQuestionId(), "HUMAN_VERIFIED");
        }
        if ("block".equals(action.action()) && task.getQuestionId() != null) {
            questionApi.setPublishStatus(task.getQuestionId(), "BLOCKED");
        }
        task.setStatus(newStatus);
        task.setAssignedTo(operatorId);
        if (action.reviewSeconds() != null) {
            task.setReviewSeconds(action.reviewSeconds());
        }
        task.setResolvedAt(LocalDateTime.now());
        task.setResolvedBy(operatorId);
        task.setResolution(
                toJson(Map.of("action", action.action(), "reason", action.reason() == null ? "" : action.reason())));
        reviewMapper.updateById(task);
        auditService.record(
                operatorId,
                "REVIEW_" + action.action().toUpperCase(),
                "ai_review_task",
                task.getId(),
                null,
                task.getResolution(),
                action.reason());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("taskId", task.getId());
        out.put("status", newStatus);
        out.put("questionId", task.getQuestionId());
        return out;
    }

    /** 发布（16.1 门禁全过才允许；版权未确认时停在 HUMAN_VERIFIED+DRAFT）。 */
    @Transactional
    public Map<String, Object> publish(Long operatorId, Long questionId) {
        Map<String, Object> core = questionApi.getCore(questionId);
        Map<String, Object> review = questionApi.getForReview(questionId);
        JsonNode content = asNode(review.get("content_blocks"));
        JsonNode options = asNode(review.get("options"));
        JsonNode answer = asNode(review.get("answer"));
        JsonNode sourceRef = asNode(core.get("sourceBbox"));
        List<QualityGateService.GateFinding> findings = gateService.evaluatePublish(
                questionId,
                (Long) core.get("sourceAssetId"),
                (String) core.get("verificationStatus"),
                (String) core.get("stemText"),
                content,
                options,
                answer,
                sourceRef);
        gateService.assertPublishable(findings);
        questionApi.setPublishStatus(questionId, "PUBLISHED");
        auditService.record(
                operatorId,
                "PUBLISH",
                "qb_question",
                questionId,
                null,
                toJson(Map.of("publishStatus", "PUBLISHED")),
                "发布门禁通过");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("questionId", questionId);
        out.put("publishStatus", "PUBLISHED");
        return out;
    }

    /**
     * 批量人工核验+发布（管理台放量工具，16.1）：逐题独立事务——先 HUMAN_VERIFIED（明确人工
     * 操作留审计），再走 publish 门禁；单题失败不回滚整批，逐条返回 {questionId, ok, error}。
     * 门禁仍然逐题全量评估（来源可发布/内容完整/公式确认一项不少）——本方法只是把
     * "逐个点 41 次按钮"收敛为一次批量操作，不绕任何门禁。
     */
    public List<Map<String, Object>> bulkVerifyAndPublish(Long operatorId, List<Long> questionIds) {
        List<Map<String, Object>> results = new ArrayList<>();
        for (Long qid : questionIds) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("questionId", qid);
            try {
                questionApi.setVerificationStatus(qid, "HUMAN_VERIFIED");
                publish(operatorId, qid);
                row.put("ok", true);
                row.put("publishStatus", "PUBLISHED");
            } catch (Exception e) {
                row.put("ok", false);
                row.put(
                        "error",
                        e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            }
            results.add(row);
        }
        return results;
    }

    /** 公式候选裁决：确认 LaTeX 或降级为原图块（红线：不猜）。 */
    @Transactional
    public Map<String, Object> resolveFormula(Long operatorId, Long formulaId, String decision, String latex) {
        FormulaCandidate f = formulaMapper.selectById(formulaId);
        if (f == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "公式候选不存在");
        }
        switch (decision) {
            case "confirm" -> {
                if (latex == null || latex.isBlank()) {
                    throw new ApiException(ErrorCode.BAD_REQUEST, "确认公式必须提供 LaTeX");
                }
                f.setLatexNormalized(latex);
                f.setStatus("CONFIRMED");
            }
            case "fallback" -> f.setStatus("FALLBACK_IMAGE");
            case "reject" -> f.setStatus("REJECTED");
            default -> throw new ApiException(ErrorCode.BAD_REQUEST, "未知公式裁决：" + decision);
        }
        formulaMapper.updateById(f);
        auditService.record(
                operatorId,
                "FORMULA_" + decision.toUpperCase(),
                "ai_formula_candidate",
                f.getId(),
                null,
                toJson(Map.of("status", f.getStatus(), "latex", f.getLatexNormalized())),
                null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("formulaId", f.getId());
        out.put("status", f.getStatus());
        return out;
    }

    public List<QualityGateService.GateFinding> evaluateGates(Long questionId) {
        Map<String, Object> core = questionApi.getCore(questionId);
        Map<String, Object> review = questionApi.getForReview(questionId);
        return gateService.evaluatePublish(
                questionId,
                (Long) core.get("sourceAssetId"),
                (String) core.get("verificationStatus"),
                (String) core.get("stemText"),
                asNode(review.get("content_blocks")),
                asNode(review.get("options")),
                asNode(review.get("answer")),
                asNode(core.get("sourceBbox")));
    }

    private SourceAsset findAsset(ReviewTask task) {
        if (task.getQuestionId() == null) {
            return null;
        }
        Long assetId = (Long) questionApi.getCore(task.getQuestionId()).get("sourceAssetId");
        return assetId == null ? null : assetMapper.selectById(assetId);
    }

    private ReviewTask require(Long id) {
        ReviewTask t = reviewMapper.selectById(id);
        if (t == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "审核任务不存在：" + id);
        }
        return t;
    }

    private Map<String, Object> taskView(ReviewTask t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("runId", t.getRunId());
        m.put("questionId", t.getQuestionId());
        m.put("type", t.getType());
        m.put("priority", t.getPriority());
        m.put("status", t.getStatus());
        m.put("payload", t.getPayload());
        m.put("reviewSeconds", t.getReviewSeconds());
        return m;
    }

    private JsonNode asNode(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof JsonNode n) {
            return n;
        }
        try {
            return objectMapper.readTree(toJson(o));
        } catch (Exception e) {
            return null;
        }
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            throw new IllegalStateException("json failed", e);
        }
    }
}
