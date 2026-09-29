package com.yanxi.question.internal.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.Result;
import com.yanxi.question.internal.dto.QuestionDtos.PageResponse;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionDetail;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionSummary;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest;
import com.yanxi.question.internal.entity.Question;
import com.yanxi.question.internal.service.QuestionAdminService;
import com.yanxi.question.internal.service.QuestionEntryFacade;

/** 题目后台端点（/api/v1/admin/questions，契约见 openapi.yaml）。 */
@RestController
@RequestMapping("/api/v1/admin/questions")
public class AdminQuestionController {

    /** 批量导入单批上限：逐题独立事务，防一次误导海量的题压垮审核队列。 */
    private static final int BATCH_MAX = 200;

    private final QuestionAdminService questionAdminService;

    private final QuestionEntryFacade entryFacade;

    private final Validator validator;

    public AdminQuestionController(
            QuestionAdminService questionAdminService, QuestionEntryFacade entryFacade, Validator validator) {
        this.questionAdminService = questionAdminService;
        this.entryFacade = entryFacade;
        this.validator = validator;
    }

    @GetMapping
    public Result<PageResponse<QuestionSummary>> list(
            @RequestParam(required = false) Long paperId,
            @RequestParam(required = false) Long questionTypeId,
            @RequestParam(required = false) String origin,
            @RequestParam(required = false) String publishStatus,
            @RequestParam(required = false) Long kpNodeId,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(
                questionAdminService.adminPage(paperId, questionTypeId, origin, publishStatus, kpNodeId, page, size));
    }

    @PostMapping
    public Result<QuestionSummary> create(@Valid @RequestBody QuestionUpsertRequest request) {
        Question question = entryFacade.create(request);
        return Result.ok(new QuestionSummary(
                question.getId(),
                question.getUuid(),
                question.getOrigin(),
                question.getQuestionTypeId(),
                question.getDifficulty(),
                question.getVerificationStatus(),
                question.getPublishStatus(),
                null,
                question.getKpPrimaryId()));
    }

    @GetMapping("/{id}")
    public Result<QuestionDetail> get(@PathVariable Long id) {
        return Result.ok(questionAdminService.detail(id));
    }

    @PutMapping("/{id}")
    public Result<QuestionSummary> update(@PathVariable Long id, @Valid @RequestBody QuestionUpsertRequest request) {
        Question question = questionAdminService.update(id, request);
        return Result.ok(new QuestionSummary(
                question.getId(),
                question.getUuid(),
                question.getOrigin(),
                question.getQuestionTypeId(),
                question.getDifficulty(),
                question.getVerificationStatus(),
                question.getPublishStatus(),
                null,
                question.getKpPrimaryId()));
    }

    /**
     * 批量导入（服务器运营主通道）：body = QuestionUpsertRequest 数组。
     * 语义：逐题独立校验+独立事务——单题失败不回滚整批，逐条返回
     * {index, ok, questionId?, error?}；全部以 DRAFT 入库，进入审核工作台
     * 统一发布（Content Gate 红线：批量导入不直接发布）。
     */
    public record BatchImportRequest(
            @NotEmpty(message = "items 不能为空") @Size(max = BATCH_MAX, message = "单批最多 200 题")
            List<QuestionUpsertRequest> items,
            /** 批次级溯源资产（人工上传通道：整批题目直挂上传文件，发布门禁 G2413 依据）。 */
            Long sourceAssetId) {}

    public record BatchItemResult(int index, boolean ok, Long questionId, String error) {}

    @PostMapping("/batch")
    public Result<Map<String, Object>> batchImport(@Valid @RequestBody BatchImportRequest request) {
        List<BatchItemResult> results = new ArrayList<>();
        int ok = 0;
        for (int i = 0; i < request.items().size(); i++) {
            QuestionUpsertRequest item = request.items().get(i);
            // 逐题手动校验（列表不加 @Valid——避免单题违规 400 掉整批）
            var violations = validator.validate(item);
            if (!violations.isEmpty()) {
                var v = violations.iterator().next();
                String msg = v.getPropertyPath() + " " + v.getMessage();
                results.add(new BatchItemResult(i, false, null, "校验失败：" + msg));
                continue;
            }
            try {
                QuestionUpsertRequest effective = request.sourceAssetId() == null || item.sourceAssetId() != null
                        ? item
                        : withAsset(item, request.sourceAssetId());
                Question q = entryFacade.create(effective);
                results.add(new BatchItemResult(i, true, q.getId(), null));
                ok++;
            } catch (Exception e) {
                String msg = e instanceof ApiException ae
                        ? ae.getMessage()
                        : (e.getMessage() != null
                                ? e.getMessage()
                                : e.getClass().getSimpleName());
                results.add(new BatchItemResult(i, false, null, msg));
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", request.items().size());
        out.put("ok", ok);
        out.put("failed", request.items().size() - ok);
        out.put("results", results);
        return Result.ok(out);
    }

    /** 批次级溯源注入（record 无 wither：重建带 sourceAssetId 的请求）。 */
    private static QuestionUpsertRequest withAsset(QuestionUpsertRequest i, Long assetId) {
        return new QuestionUpsertRequest(
                i.origin(),
                i.variantOfQuestionId(),
                i.questionTypeId(),
                i.schemeId(),
                i.difficulty(),
                i.expectedSeconds(),
                i.stemBlocks(),
                i.stemText(),
                i.originalContent(),
                i.options(),
                i.answer(),
                i.explanationBlocks(),
                i.optionShuffleAllowed(),
                i.shuffleRule(),
                i.kpPrimaryNodeId(),
                i.kpNodeIds(),
                i.subQuestions(),
                i.paperId(),
                i.paperSectionId(),
                i.paperSortOrder(),
                i.paperScore(),
                assetId);
    }
}
