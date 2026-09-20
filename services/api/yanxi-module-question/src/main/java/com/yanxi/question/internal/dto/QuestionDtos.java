package com.yanxi.question.internal.dto;

import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import com.yanxi.question.internal.model.ContentBlock;
import com.yanxi.question.internal.model.OptionBlock;

/** Question 模块 DTO（与 docs/api/openapi.yaml 对齐）。 */
public final class QuestionDtos {

    private QuestionDtos() {}

    public static final String ORIGIN_PATTERN = "REAL_EXAM|DERIVED|AI_VARIANT|AI_GENERATED";

    // ---------- 请求 ----------
    public record QuestionUpsertRequest(
            @NotBlank @Pattern(regexp = ORIGIN_PATTERN) String origin,
            Long variantOfQuestionId,
            @NotNull Long questionTypeId,
            @Min(1) @Max(5) Integer difficulty,
            @Min(1) Integer expectedSeconds,
            @NotEmpty @Valid List<ContentBlock> stemBlocks,
            String stemText,
            String originalContent,
            @Valid List<OptionBlock> options,
            Map<String, Object> answer,
            @Valid List<ContentBlock> explanationBlocks,
            Boolean optionShuffleAllowed,
            Map<String, Object> shuffleRule,
            Long kpPrimaryNodeId,
            List<Long> kpNodeIds,
            @Valid List<SubQuestionUpsert> subQuestions,
            Long paperId,
            Long paperSectionId,
            Integer paperSortOrder,
            Double paperScore) {}

    public record SubQuestionUpsert(
            Integer sortOrder,
            String questionNoText,
            @NotEmpty @Valid List<ContentBlock> stemBlocks,
            Map<String, Object> answer,

            @NotNull @jakarta.validation.constraints.DecimalMin("0.5")
            Double score) {}

    public record PaperUpsertRequest(
            @NotNull Long examId,
            @NotNull Long schemeId,
            Long schemeVersionId,
            @NotNull Integer year,
            @NotBlank String name,
            Boolean structureConfirmed,
            String status) {}

    public record SectionUpsertRequest(
            @NotNull Integer sortOrder, @NotBlank String title, Long questionTypeId, String note) {}

    public record PaperQuestionUpsertRequest(
            @NotNull Long questionId,
            Long sectionId,
            @NotNull Integer sortOrder,

            @NotNull @jakarta.validation.constraints.DecimalMin("0.5")
            Double score) {}

    // ---------- 响应 ----------
    public record QuestionSummary(
            Long id,
            String uuid,
            String origin,
            Long questionTypeId,
            Integer difficulty,
            String verificationStatus,
            String publishStatus,
            String stemPreview,
            Long kpPrimaryId) {}

    public record QuestionDetail(
            Long id,
            String uuid,
            String origin,
            Long variantOfQuestionId,
            Long questionTypeId,
            Integer difficulty,
            String difficultySource,
            Integer expectedSeconds,
            String verificationStatus,
            String publishStatus,
            Boolean optionShuffleAllowed,
            Map<String, Object> shuffleRule,
            Long kpPrimaryNodeId,
            List<Long> kpNodeIds,
            String originalContent,
            String stemText,
            List<ContentBlock> stemBlocks,
            List<OptionBlock> options,
            Map<String, Object> answer,
            List<ContentBlock> explanationBlocks,
            List<SubQuestionResponse> subQuestions) {}

    public record SubQuestionResponse(
            Long id,
            Integer sortOrder,
            String questionNoText,
            List<ContentBlock> stemBlocks,
            Map<String, Object> answer,
            Double score) {}

    public record PaperResponse(
            Long id,
            String uuid,
            Long examId,
            Long schemeId,
            Long schemeVersionId,
            Integer year,
            String name,
            Boolean structureConfirmed,
            String status) {}

    public record PaperDetailResponse(
            PaperResponse paper,
            List<SectionResponse> sections,
            List<PaperQuestionResponse> questions,
            Double totalScore) {}

    public record SectionResponse(Long id, Integer sortOrder, String title, Long questionTypeId, String note) {}

    public record PaperQuestionResponse(
            Long linkId, Long questionId, Long sectionId, Integer sortOrder, Double score, Double subScoreSum) {}

    public record PageResponse<T>(List<T> records, long total, long page, long size) {}
}
