package com.yanxi.taxonomy.internal.web;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.Result;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeResponse;
import com.yanxi.taxonomy.internal.entity.ExamScheme;
import com.yanxi.taxonomy.internal.service.KnowledgeTreeService;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/**
 * 考试体系公开只读端点（匿名可访问，计划书 36.2）。
 * 方案树按 Scope 裁剪——数二不出现概率论子树是数据结果（计划书 9.1 红线）。
 */
@RestController
public class PublicTaxonomyController {

    private final TaxonomyAdminService adminService;

    private final KnowledgeTreeService treeService;

    public PublicTaxonomyController(TaxonomyAdminService adminService, KnowledgeTreeService treeService) {
        this.adminService = adminService;
        this.treeService = treeService;
    }

    @GetMapping("/api/v1/exams")
    public Result<List<ExamResponse>> listExams(
            @RequestParam(defaultValue = "1") long page, @RequestParam(defaultValue = "100") long size) {
        long safeSize = Math.min(Math.max(size, 1), 200);
        return Result.ok(adminService.listExams(true).stream()
                .skip((page - 1) * safeSize)
                .limit(safeSize)
                .map(adminService::toExamResponse)
                .toList());
    }

    @GetMapping("/api/v1/exams/{examId}/schemes")
    public Result<List<SchemeResponse>> listSchemes(
            @PathVariable Long examId,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "100") long size) {
        adminService.requireExam(examId);
        long safeSize = Math.min(Math.max(size, 1), 200);
        return Result.ok(adminService.listSchemes(examId).stream()
                .skip((page - 1) * safeSize)
                .limit(safeSize)
                .map(adminService::toSchemeResponse)
                .toList());
    }

    /** 全部方案扁平列表（随机训练等跨考试选择用；此前前端误调此路径返回 500）。 */
    @GetMapping("/api/v1/schemes")
    public Result<List<SchemeResponse>> allSchemes() {
        return Result.ok(adminService.listExams(true).stream()
                .flatMap(e -> adminService.listSchemes(e.getId()).stream())
                .map(adminService::toSchemeResponse)
                .toList());
    }

    @GetMapping("/api/v1/schemes/{schemeId}")
    public Result<SchemeResponse> getScheme(@PathVariable Long schemeId) {
        return Result.ok(adminService.toSchemeResponse(adminService.requireScheme(schemeId)));
    }

    @GetMapping("/api/v1/schemes/{schemeId}/tree")
    public Result<List<NodeResponse>> schemeTree(
            @PathVariable Long schemeId, @RequestParam(required = false) Long versionId) {
        ExamScheme scheme = adminService.requireScheme(schemeId);
        Long resolvedVersionId = versionId != null ? versionId : scheme.getCurrentVersionId();
        if (resolvedVersionId == null) {
            return Result.ok(List.of());
        }
        List<NodeResponse> tree = treeService.scopedTree(adminService.scopeRootIds(resolvedVersionId));
        return Result.ok(tree);
    }

    @GetMapping("/api/v1/question-types")
    public Result<List<QuestionTypeResponse>> listQuestionTypes() {
        return Result.ok(adminService.listQuestionTypes(true).stream()
                .map(adminService::toQuestionTypeResponse)
                .toList());
    }
}
