package com.yanxi.taxonomy.internal.web;

import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.Result;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeMoveRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.PatternResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.PatternUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeVersionUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ScopeResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ScopeSetRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.VersionResponse;
import com.yanxi.taxonomy.internal.entity.KnowledgeNode;
import com.yanxi.taxonomy.internal.service.KnowledgeTreeService;
import com.yanxi.taxonomy.internal.service.PatternService;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/** 后台管理端点（/api/v1/admin/taxonomy，REVIEWER+，契约见 openapi.yaml）。 */
@RestController
@RequestMapping("/api/v1/admin/taxonomy")
public class AdminTaxonomyController {

    private final TaxonomyAdminService adminService;

    private final KnowledgeTreeService treeService;

    private final PatternService patternService;

    private final com.yanxi.taxonomy.internal.service.PatternGovernanceService patternGovernance;

    public AdminTaxonomyController(
            TaxonomyAdminService adminService,
            KnowledgeTreeService treeService,
            PatternService patternService,
            com.yanxi.taxonomy.internal.service.PatternGovernanceService patternGovernance) {
        this.adminService = adminService;
        this.treeService = treeService;
        this.patternService = patternService;
        this.patternGovernance = patternGovernance;
    }

    // ---------- 考试 ----------
    @GetMapping("/exams")
    public Result<List<ExamResponse>> listExams() {
        return Result.ok(adminService.listExams(false).stream()
                .map(adminService::toExamResponse)
                .toList());
    }

    @PostMapping("/exams")
    public Result<ExamResponse> createExam(@Valid @RequestBody ExamUpsertRequest request) {
        return Result.ok(adminService.toExamResponse(adminService.createExam(request)));
    }

    @GetMapping("/exams/{id}")
    public Result<ExamResponse> getExam(@PathVariable Long id) {
        return Result.ok(adminService.toExamResponse(adminService.requireExam(id)));
    }

    @PutMapping("/exams/{id}")
    public Result<ExamResponse> updateExam(@PathVariable Long id, @Valid @RequestBody ExamUpsertRequest request) {
        return Result.ok(adminService.toExamResponse(adminService.updateExam(id, request)));
    }

    // ---------- 方案/版本/Scope ----------
    @GetMapping("/schemes")
    public Result<List<SchemeResponse>> listSchemes(@RequestParam(required = false) Long examId) {
        return Result.ok(adminService.listSchemes(examId).stream()
                .map(adminService::toSchemeResponse)
                .toList());
    }

    @PostMapping("/schemes")
    public Result<SchemeResponse> createScheme(@Valid @RequestBody SchemeUpsertRequest request) {
        return Result.ok(adminService.toSchemeResponse(adminService.createScheme(request)));
    }

    @GetMapping("/schemes/{id}")
    public Result<SchemeResponse> getScheme(@PathVariable Long id) {
        return Result.ok(adminService.toSchemeResponse(adminService.requireScheme(id)));
    }

    @PutMapping("/schemes/{id}")
    public Result<SchemeResponse> updateScheme(@PathVariable Long id, @Valid @RequestBody SchemeUpsertRequest request) {
        return Result.ok(adminService.toSchemeResponse(adminService.updateScheme(id, request)));
    }

    @GetMapping("/schemes/{id}/versions")
    public Result<List<VersionResponse>> listVersions(@PathVariable Long id) {
        return Result.ok(adminService.listVersions(id).stream()
                .map(adminService::toVersionResponse)
                .toList());
    }

    @PostMapping("/schemes/{id}/versions")
    public Result<VersionResponse> createVersion(
            @PathVariable Long id, @Valid @RequestBody SchemeVersionUpsertRequest request) {
        return Result.ok(adminService.toVersionResponse(adminService.createVersion(id, request)));
    }

    @GetMapping("/versions/{id}")
    public Result<VersionResponse> getVersion(@PathVariable Long id) {
        return Result.ok(adminService.toVersionResponse(adminService.requireVersion(id)));
    }

    @PutMapping("/versions/{id}")
    public Result<VersionResponse> updateVersion(
            @PathVariable Long id, @Valid @RequestBody SchemeVersionUpsertRequest request) {
        return Result.ok(adminService.toVersionResponse(adminService.updateVersion(id, request)));
    }

    @GetMapping("/versions/{id}/scope")
    public Result<ScopeResponse> getScope(@PathVariable Long id) {
        return Result.ok(new ScopeResponse(id, adminService.scopeRootIds(id)));
    }

    @PutMapping("/versions/{id}/scope")
    public Result<ScopeResponse> setScope(@PathVariable Long id, @Valid @RequestBody ScopeSetRequest request) {
        adminService.setScope(id, request);
        return Result.ok(new ScopeResponse(id, adminService.scopeRootIds(id)));
    }

    // ---------- 知识树 ----------
    @GetMapping("/nodes")
    public Result<List<NodeResponse>> listNodes(
            @RequestParam(required = false) Long parentId, @RequestParam(required = false) String nodeType) {
        if (parentId == null) {
            return Result.ok(treeService.fullTree());
        }
        return Result.ok(treeService.childrenOf(parentId).stream()
                .filter(node -> nodeType == null || node.getNodeType().equals(nodeType))
                .map(this::toFlatNode)
                .toList());
    }

    @PostMapping("/nodes")
    public Result<NodeResponse> createNode(@Valid @RequestBody NodeUpsertRequest request) {
        return Result.ok(toFlatNode(treeService.createNode(request)));
    }

    @GetMapping("/nodes/{id}")
    public Result<NodeResponse> getNode(@PathVariable Long id) {
        KnowledgeNode node = treeService.requireNode(id);
        List<NodeResponse> ancestors =
                treeService.ancestorsOf(id).stream().map(this::toFlatNode).toList();
        NodeResponse self = toFlatNode(node);
        return Result.ok(new NodeResponse(
                self.id(),
                self.parentId(),
                self.nodeType(),
                self.name(),
                self.alias(),
                self.description(),
                self.sortOrder(),
                self.status(),
                self.metadata(),
                ancestors));
    }

    @PutMapping("/nodes/{id}")
    public Result<NodeResponse> updateNode(@PathVariable Long id, @Valid @RequestBody NodeUpsertRequest request) {
        return Result.ok(toFlatNode(treeService.updateNode(id, request)));
    }

    @PostMapping("/nodes/{id}/move")
    public Result<Void> moveNode(@PathVariable Long id, @Valid @RequestBody NodeMoveRequest request) {
        treeService.moveNode(id, request);
        return Result.ok();
    }

    // ---------- 题型 ----------
    @GetMapping("/question-types")
    public Result<List<QuestionTypeResponse>> listQuestionTypes() {
        return Result.ok(adminService.listQuestionTypes(false).stream()
                .map(adminService::toQuestionTypeResponse)
                .toList());
    }

    @PostMapping("/question-types")
    public Result<QuestionTypeResponse> createQuestionType(@Valid @RequestBody QuestionTypeUpsertRequest request) {
        return Result.ok(adminService.toQuestionTypeResponse(adminService.createQuestionType(request)));
    }

    @GetMapping("/question-types/{id}")
    public Result<QuestionTypeResponse> getQuestionType(@PathVariable Long id) {
        return Result.ok(adminService.toQuestionTypeResponse(adminService.requireQuestionType(id)));
    }

    @PutMapping("/question-types/{id}")
    public Result<QuestionTypeResponse> updateQuestionType(
            @PathVariable Long id, @Valid @RequestBody QuestionTypeUpsertRequest request) {
        return Result.ok(adminService.toQuestionTypeResponse(adminService.updateQuestionType(id, request)));
    }

    // ---------- 考法 ----------
    @GetMapping("/patterns")
    public Result<List<PatternResponse>> listPatterns(@RequestParam(required = false) Long disciplineNodeId) {
        return Result.ok(patternService.list(disciplineNodeId).stream()
                .map(patternService::toResponse)
                .toList());
    }

    @PostMapping("/patterns")
    public Result<PatternResponse> createPattern(@Valid @RequestBody PatternUpsertRequest request) {
        return Result.ok(patternService.toResponse(patternService.create(request)));
    }

    @GetMapping("/patterns/{id}")
    public Result<PatternResponse> getPattern(@PathVariable Long id) {
        return Result.ok(patternService.toResponse(patternService.require(id)));
    }

    @PutMapping("/patterns/{id}")
    public Result<PatternResponse> updatePattern(
            @PathVariable Long id, @Valid @RequestBody PatternUpsertRequest request) {
        return Result.ok(patternService.toResponse(patternService.update(id, request)));
    }

    // ---------- P4 Pattern Link 治理（指令 §9） ----------

    @org.springframework.web.bind.annotation.PostMapping("/pattern-links")
    public Result<Map<String, Object>> linkPattern(
            Authentication auth, @org.springframework.web.bind.annotation.RequestBody PatternLinkRequest request) {
        return Result.ok(patternGovernance.linkPattern(
                operator(auth),
                new com.yanxi.taxonomy.internal.service.PatternGovernanceService.LinkRequest(
                        request.questionId(),
                        request.patternId(),
                        request.isPrimary(),
                        request.confidence(),
                        request.source())));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/pattern-links")
    public Result<Void> unlinkPattern(
            Authentication auth,
            @org.springframework.web.bind.annotation.RequestParam Long questionId,
            @org.springframework.web.bind.annotation.RequestParam Long patternId) {
        patternGovernance.unlinkPattern(operator(auth), questionId, patternId);
        return Result.ok(null);
    }

    public record PatternLinkRequest(
            Long questionId, Long patternId, Boolean isPrimary, Double confidence, String source) {}

    private Long operator(Authentication auth) {
        Object principal = auth.getPrincipal();
        if (principal instanceof Number n) {
            return n.longValue();
        }
        return Long.valueOf(String.valueOf(principal));
    }

    private NodeResponse toFlatNode(KnowledgeNode node) {
        return new NodeResponse(
                node.getId(),
                node.getParentId(),
                node.getNodeType(),
                node.getName(),
                node.getAlias(),
                node.getDescription(),
                node.getSortOrder(),
                node.getStatus(),
                node.getMetadata(),
                List.of());
    }
}
