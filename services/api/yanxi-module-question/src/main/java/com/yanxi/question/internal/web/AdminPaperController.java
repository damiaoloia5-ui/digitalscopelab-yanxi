package com.yanxi.question.internal.web;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import com.yanxi.question.internal.dto.QuestionDtos.PaperDetailResponse;
import com.yanxi.question.internal.dto.QuestionDtos.PaperQuestionResponse;
import com.yanxi.question.internal.dto.QuestionDtos.PaperQuestionUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.PaperResponse;
import com.yanxi.question.internal.dto.QuestionDtos.PaperUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.SectionResponse;
import com.yanxi.question.internal.dto.QuestionDtos.SectionUpsertRequest;
import com.yanxi.question.internal.entity.Paper;
import com.yanxi.question.internal.entity.PaperQuestion;
import com.yanxi.question.internal.entity.PaperSection;
import com.yanxi.question.internal.service.PaperAdminService;

/** 试卷后台端点（/api/v1/admin/papers，契约见 openapi.yaml）。 */
@RestController
@RequestMapping("/api/v1/admin/papers")
public class AdminPaperController {

    private final PaperAdminService paperAdminService;

    public AdminPaperController(PaperAdminService paperAdminService) {
        this.paperAdminService = paperAdminService;
    }

    @GetMapping
    public Result<PageResponse<PaperResponse>> list(
            @RequestParam(required = false) Long schemeId,
            @RequestParam(required = false) Integer year,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(paperAdminService.page(schemeId, year, page, size));
    }

    @PostMapping
    public Result<PaperResponse> create(@Valid @RequestBody PaperUpsertRequest request) {
        return Result.ok(toResponse(paperAdminService.create(request)));
    }

    @GetMapping("/{id}")
    public Result<PaperDetailResponse> get(@PathVariable Long id) {
        return Result.ok(paperAdminService.detail(id));
    }

    @PutMapping("/{id}")
    public Result<PaperResponse> update(@PathVariable Long id, @Valid @RequestBody PaperUpsertRequest request) {
        return Result.ok(toResponse(paperAdminService.update(id, request)));
    }

    @PostMapping("/{id}/sections")
    public Result<SectionResponse> addSection(@PathVariable Long id, @Valid @RequestBody SectionUpsertRequest request) {
        return Result.ok(toSection(paperAdminService.addSection(id, request)));
    }

    @PutMapping("/{id}/sections/{sectionId}")
    public Result<SectionResponse> updateSection(
            @PathVariable Long id, @PathVariable Long sectionId, @Valid @RequestBody SectionUpsertRequest request) {
        return Result.ok(toSection(paperAdminService.updateSection(id, sectionId, request)));
    }

    @DeleteMapping("/{id}/sections/{sectionId}")
    public Result<Void> deleteSection(@PathVariable Long id, @PathVariable Long sectionId) {
        paperAdminService.deleteSection(id, sectionId);
        return Result.ok();
    }

    @PostMapping("/{id}/questions")
    public Result<PaperQuestionResponse> linkQuestion(
            @PathVariable Long id, @Valid @RequestBody PaperQuestionUpsertRequest request) {
        return Result.ok(toLink(paperAdminService.linkQuestion(id, request)));
    }

    @PutMapping("/{id}/questions/{linkId}")
    public Result<PaperQuestionResponse> updateLinkedQuestion(
            @PathVariable Long id, @PathVariable Long linkId, @Valid @RequestBody PaperQuestionUpsertRequest request) {
        return Result.ok(toLink(paperAdminService.updateLinkedQuestion(id, linkId, request)));
    }

    @DeleteMapping("/{id}/questions/{linkId}")
    public Result<Void> unlinkQuestion(@PathVariable Long id, @PathVariable Long linkId) {
        paperAdminService.unlinkQuestion(id, linkId);
        return Result.ok();
    }

    private PaperResponse toResponse(Paper paper) {
        return new PaperResponse(
                paper.getId(),
                paper.getUuid(),
                paper.getExamId(),
                paper.getSchemeId(),
                paper.getSchemeVersionId(),
                paper.getYear(),
                paper.getName(),
                paper.getStructureConfirmed(),
                paper.getStatus());
    }

    private SectionResponse toSection(PaperSection section) {
        return new SectionResponse(
                section.getId(),
                section.getSortOrder(),
                section.getTitle(),
                section.getQuestionTypeId(),
                section.getNote());
    }

    private PaperQuestionResponse toLink(PaperQuestion link) {
        return new PaperQuestionResponse(
                link.getId(),
                link.getQuestionId(),
                link.getSectionId(),
                link.getSortOrder(),
                link.getScore(),
                link.getSubScoreSum());
    }
}
