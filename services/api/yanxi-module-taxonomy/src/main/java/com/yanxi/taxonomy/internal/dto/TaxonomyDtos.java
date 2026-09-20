package com.yanxi.taxonomy.internal.dto;

import java.util.List;
import java.util.Map;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Taxonomy 模块 DTO（与 docs/api/openapi.yaml 对齐）。 */
public final class TaxonomyDtos {

    private TaxonomyDtos() {}

    // ---------- 响应 ----------
    public record ExamResponse(Long id, String code, String name, String description, String status) {}

    public record SchemeResponse(
            Long id,
            Long examId,
            String code,
            String name,
            String description,
            Long currentVersionId,
            String status,
            List<VersionResponse> versions) {}

    public record VersionResponse(
            Long id, Long schemeId, String name, Integer yearFrom, Integer yearTo, String note, String status) {}

    public record NodeResponse(
            Long id,
            Long parentId,
            String nodeType,
            String name,
            List<String> alias,
            String description,
            Integer sortOrder,
            String status,
            Map<String, Object> metadata,
            List<NodeResponse> children) {}

    public record ScopeResponse(Long schemeVersionId, List<Long> nodeIds) {}

    public record QuestionTypeResponse(
            Long id,
            String code,
            String name,
            Map<String, Object> answerSchema,
            String gradingRoute,
            Integer sortOrder,
            String status) {}

    public record PatternResponse(
            Long id,
            Long disciplineNodeId,
            String slug,
            String name,
            String description,
            Map<String, Object> solutionModel,
            List<String> commonTraps,
            String typicalDifficulty,
            String status) {}

    // ---------- 请求 ----------
    public record ExamUpsertRequest(
            @NotBlank @jakarta.validation.constraints.Size(max = 64)
            String code,

            @NotBlank @jakarta.validation.constraints.Size(max = 128)
            String name,

            @jakarta.validation.constraints.Size(max = 512) String description,
            String status) {}

    public record SchemeUpsertRequest(
            @NotNull Long examId,

            @NotBlank @jakarta.validation.constraints.Size(max = 64)
            String code,

            @NotBlank @jakarta.validation.constraints.Size(max = 128)
            String name,

            @jakarta.validation.constraints.Size(max = 512) String description,
            Long currentVersionId,
            String status) {}

    public record SchemeVersionUpsertRequest(
            @NotBlank @jakarta.validation.constraints.Size(max = 128)
            String name,

            @NotNull Integer yearFrom,
            @Min(1900) @Max(2200) Integer yearTo,
            @jakarta.validation.constraints.Size(max = 512) String note,
            String status) {}

    public record ScopeSetRequest(@NotNull List<Long> nodeIds) {}

    public record NodeUpsertRequest(
            Long parentId,
            @NotBlank String nodeType,

            @NotBlank @jakarta.validation.constraints.Size(max = 191)
            String name,

            List<String> alias,
            @jakarta.validation.constraints.Size(max = 1024) String description,
            Integer sortOrder,
            String status,
            Map<String, Object> metadata) {}

    public record NodeMoveRequest(Long newParentId) {}

    public record QuestionTypeUpsertRequest(
            @NotBlank @jakarta.validation.constraints.Size(max = 64)
            String code,

            @NotBlank @jakarta.validation.constraints.Size(max = 128)
            String name,

            Map<String, Object> answerSchema,
            String gradingRoute,
            Integer sortOrder,
            String status) {}

    public record PatternUpsertRequest(
            @NotNull Long disciplineNodeId,

            @NotBlank @jakarta.validation.constraints.Size(max = 128)
            String slug,

            @NotBlank @jakarta.validation.constraints.Size(max = 191)
            String name,

            @jakarta.validation.constraints.Size(max = 1024) String description,
            Map<String, Object> solutionModel,
            List<String> commonTraps,
            String typicalDifficulty,
            String status) {}
}
