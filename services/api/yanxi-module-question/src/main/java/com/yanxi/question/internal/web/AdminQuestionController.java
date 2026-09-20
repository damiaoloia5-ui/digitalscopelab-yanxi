package com.yanxi.question.internal.web;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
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

    private final QuestionAdminService questionAdminService;

    private final QuestionEntryFacade entryFacade;

    public AdminQuestionController(QuestionAdminService questionAdminService, QuestionEntryFacade entryFacade) {
        this.questionAdminService = questionAdminService;
        this.entryFacade = entryFacade;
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
}
