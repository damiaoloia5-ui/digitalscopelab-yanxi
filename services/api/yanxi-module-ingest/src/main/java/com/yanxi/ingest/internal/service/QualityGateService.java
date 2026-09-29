package com.yanxi.ingest.internal.service;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.ingest.internal.entity.FormulaCandidate;
import com.yanxi.ingest.internal.entity.PipelineStage;
import com.yanxi.ingest.internal.entity.ReviewTask;
import com.yanxi.ingest.internal.entity.Source;
import com.yanxi.ingest.internal.entity.SourceAsset;
import com.yanxi.ingest.internal.mapper.FormulaCandidateMapper;
import com.yanxi.ingest.internal.mapper.PipelineStageMapper;
import com.yanxi.ingest.internal.mapper.ReviewTaskMapper;
import com.yanxi.ingest.internal.mapper.SourceAssetMapper;
import com.yanxi.ingest.internal.mapper.SourceMapper;

import lombok.RequiredArgsConstructor;

/**
 * 质量门禁（计划书 16.2 / Phase2 指令 14 节）：输出明确错误码，不是布尔。
 * 错误码分段 24xx（题库质量门禁）。
 */
@Service
@RequiredArgsConstructor
public class QualityGateService {

    /** 门禁规则码 —— 审核员据此知道"为什么不能发布"。 */
    public static final String GATE_LOW_OCR_CONFIDENCE = "G2401_LOW_OCR_CONFIDENCE";

    public static final String GATE_LOW_FORMULA_CONFIDENCE = "G2402_LOW_FORMULA_CONFIDENCE";
    public static final String GATE_KATEX_FAILED = "G2403_KATEX_FAILED";
    public static final String GATE_ANSWER_MISSING = "G2404_ANSWER_MISSING";
    public static final String GATE_ANSWER_CONFLICT_OPEN = "G2405_ANSWER_CONFLICT_OPEN";
    public static final String GATE_STEM_EMPTY = "G2406_STEM_EMPTY";
    public static final String GATE_STEM_SUSPECT_TRUNCATED = "G2407_STEM_SUSPECT_TRUNCATED";
    public static final String GATE_OPTION_COUNT_ABNORMAL = "G2408_OPTION_COUNT_ABNORMAL";
    public static final String GATE_ANSWER_REF_UNKNOWN_OPTION = "G2409_ANSWER_REF_UNKNOWN_OPTION";
    public static final String GATE_SUB_SCORE_MISMATCH = "G2410_SUB_SCORE_MISMATCH";
    public static final String GATE_IMAGE_ASSET_MISSING = "G2411_IMAGE_ASSET_MISSING";
    public static final String GATE_FORMULA_CROP_MISSING = "G2412_FORMULA_CROP_MISSING";
    public static final String GATE_SOURCE_MISSING = "G2413_SOURCE_MISSING";
    public static final String GATE_PAPER_META_MISSING = "G2414_PAPER_META_MISSING";
    public static final String GATE_SOURCE_REF_MISSING = "G2415_SOURCE_REF_MISSING";
    public static final String GATE_PIPELINE_INCOMPLETE = "G2416_PIPELINE_INCOMPLETE";
    public static final String GATE_NOT_HUMAN_VERIFIED = "G2417_NOT_HUMAN_VERIFIED";
    public static final String GATE_SOURCE_NOT_PUBLISHABLE = "G2418_SOURCE_NOT_PUBLISHABLE";
    public static final String GATE_HIGH_RISK_FORMULA_UNCONFIRMED = "G2419_HIGH_RISK_FORMULA_UNCONFIRMED";

    private final ObjectMapper objectMapper;
    private final SourceMapper sourceMapper;
    private final SourceAssetMapper assetMapper;
    private final PipelineStageMapper stageMapper;
    private final ReviewTaskMapper reviewTaskMapper;
    private final FormulaCandidateMapper formulaMapper;

    public record GateFinding(String code, String message) {}

    /**
     * 发布门禁评估（16.1）：PUBLISHED 必须满足 HUMAN_VERIFIED + 来源可发布 + 无未决冲突 +
     * 内容完整 + 高风险公式已确认。任何一条不满足即返回对应错误码列表。
     */
    public List<GateFinding> evaluatePublish(
            Long questionId,
            Long sourceAssetId,
            String verificationStatus,
            String stemText,
            JsonNode content,
            JsonNode options,
            JsonNode answer,
            JsonNode sourceRef) {
        List<GateFinding> findings = new ArrayList<>();
        if (!"HUMAN_VERIFIED".equals(verificationStatus)) {
            findings.add(
                    new GateFinding(GATE_NOT_HUMAN_VERIFIED, "未达到 HUMAN_VERIFIED（自动状态仅 RAW/PARSED/AI_CHECKED，不可发布）"));
        }
        if (sourceAssetId == null) {
            findings.add(new GateFinding(GATE_SOURCE_MISSING, "缺少 source_asset（无来源不入库）"));
        } else {
            SourceAsset asset = assetMapper.selectById(sourceAssetId);
            Source source = asset == null ? null : sourceMapper.selectById(asset.getSourceId());
            if (source == null || !Boolean.TRUE.equals(source.getPublishable())) {
                findings.add(new GateFinding(
                        GATE_SOURCE_NOT_PUBLISHABLE, "来源 publishable=false 或缺失，禁止正式发布（可停在 HUMAN_VERIFIED+DRAFT）"));
            }
        }
        // 未决答案冲突
        Long openConflicts = reviewTaskMapper.selectCount(Wrappers.<ReviewTask>lambdaQuery()
                .eq(ReviewTask::getQuestionId, questionId)
                .eq(ReviewTask::getType, "ANSWER_CONFLICT")
                .notIn(ReviewTask::getStatus, "RESOLVED", "REJECTED", "BLOCKED"));
        if (openConflicts != null && openConflicts > 0) {
            findings.add(new GateFinding(GATE_ANSWER_CONFLICT_OPEN, "存在未决答案冲突（14.4：冲突未决不允许发布）"));
        }
        // 内容完整性
        if (stemText == null || stemText.isBlank()) {
            findings.add(new GateFinding(GATE_STEM_EMPTY, "题干为空"));
        } else if (stemText.length() <= 4) {
            findings.add(new GateFinding(GATE_STEM_SUSPECT_TRUNCATED, "题干疑似截断（长度≤4）"));
        }
        if (content != null) {
            int imageBlocks = countBlocks(content, "image");
            if (imageBlocks > 0 && (sourceRef == null || !sourceRef.has("page"))) {
                findings.add(new GateFinding(GATE_IMAGE_ASSET_MISSING, "含图片块但 source_ref 缺页码/裁剪引用"));
            }
        }
        // 选择题选项与答案引用
        if (options != null && options.isArray() && !options.isEmpty()) {
            if (options.size() < 2 || options.size() > 6) {
                findings.add(new GateFinding(GATE_OPTION_COUNT_ABNORMAL, "选项数量异常（<2 或 >6）"));
            }
            String key = firstAnswerKey(answer);
            if (key != null) {
                boolean known = false;
                for (JsonNode opt : options) {
                    if (opt.has("key") && opt.get("key").asText().equals(key)) {
                        known = true;
                        break;
                    }
                }
                if (!known) {
                    findings.add(new GateFinding(GATE_ANSWER_REF_UNKNOWN_OPTION, "答案引用了不存在的选项：" + key));
                }
            } else {
                findings.add(new GateFinding(GATE_ANSWER_MISSING, "答案缺失"));
            }
        } else if (!hasAnswerContent(answer)) {
            // 无选项题（填空/解答/综合）：按题型 answer_schema 各自的合法形状判定——
            // 填空 {blanks:[{standard}]} / 解答 {reference|steps|rubric} / 旧式 {answer:"x"}
            findings.add(new GateFinding(GATE_ANSWER_MISSING, "答案缺失"));
        }
        // 公式：KaTeX 失败或未确认的高风险候选挂在本题上
        List<FormulaCandidate> formulas = formulaMapper.selectList(
                Wrappers.<FormulaCandidate>lambdaQuery().eq(FormulaCandidate::getQuestionId, questionId));
        for (FormulaCandidate f : formulas) {
            if (Boolean.FALSE.equals(f.getKatexOk())) {
                findings.add(new GateFinding(GATE_KATEX_FAILED, "公式 KaTeX 渲染失败：candidate#" + f.getId()));
            }
            if (f.getCropKey() == null || f.getCropKey().isBlank()) {
                findings.add(new GateFinding(GATE_FORMULA_CROP_MISSING, "公式缺少原始截图：candidate#" + f.getId()));
            }
            if (!"FALLBACK_IMAGE".equals(f.getStatus()) && !"CONFIRMED".equals(f.getStatus())) {
                findings.add(new GateFinding(
                        GATE_HIGH_RISK_FORMULA_UNCONFIRMED, "公式候选未人工确认且未降级为原图块：candidate#" + f.getId()));
            }
        }
        return findings;
    }

    /** 阶段完整性（管线未完整跑完 → 不允许进入发布链）。 */
    public List<GateFinding> evaluatePipelineComplete(Long runId) {
        List<GateFinding> findings = new ArrayList<>();
        List<PipelineStage> stages =
                stageMapper.selectList(Wrappers.<PipelineStage>lambdaQuery().eq(PipelineStage::getRunId, runId));
        boolean allDone = true;
        for (String code : PipelineStage.STAGE_CODES) {
            PipelineStage last = stages.stream()
                    .filter(s -> code.equals(s.getStageCode()))
                    .reduce((a, b) -> b.getAttempt() > a.getAttempt() ? b : a)
                    .orElse(null);
            if (last == null || !("SUCCEEDED".equals(last.getStatus()) || "SKIPPED".equals(last.getStatus()))) {
                allDone = false;
                findings.add(new GateFinding(
                        GATE_PIPELINE_INCOMPLETE, "阶段未完成：" + code + " 状态=" + (last == null ? "缺失" : last.getStatus())));
            }
        }
        if (allDone) {
            findings.clear();
        }
        return findings;
    }

    /** 答案键解析：canonical correctKeys 数组，兼容旧 key 字段。 */
    private static String firstAnswerKey(JsonNode answer) {
        if (answer == null || answer.isNull()) {
            return null;
        }
        if (answer.has("correctKeys")
                && answer.get("correctKeys").isArray()
                && !answer.get("correctKeys").isEmpty()) {
            return answer.get("correctKeys").get(0).asText();
        }
        if (answer.has("key") && !answer.get("key").isNull()) {
            return answer.get("key").asText();
        }
        return null;
    }

    /**
     * 无选项题的答案内容判定（填空/解答/综合各自的合法 schema 形状）：
     * 填空 blanks[].standard；解答 reference/steps/rubric；旧式 answer 字符串。
     */
    private static boolean hasAnswerContent(JsonNode answer) {
        if (answer == null || answer.isNull() || !answer.isObject() || answer.isEmpty()) {
            return false;
        }
        if (firstAnswerKey(answer) != null) {
            return true;
        }
        if (answer.has("blanks") && answer.get("blanks").isArray()) {
            for (JsonNode b : answer.get("blanks")) {
                if (b.hasNonNull("standard") && !b.get("standard").asText().isBlank()) {
                    return true;
                }
            }
            return false;
        }
        if (answer.hasNonNull("answer") && !answer.get("answer").asText().isBlank()) {
            return true;
        }
        for (String k : new String[] {"reference", "steps", "rubric", "explanation"}) {
            if (answer.hasNonNull(k)) {
                JsonNode v = answer.get(k);
                if (v.isTextual() ? !v.asText().isBlank() : (v.isArray() ? !v.isEmpty() : true)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int countBlocks(JsonNode content, String type) {
        int n = 0;
        if (content != null
                && content.has("content_blocks")
                && content.get("content_blocks").isArray()) {
            for (JsonNode b : content.get("content_blocks")) {
                if (b.has("type") && type.equals(b.get("type").asText())) {
                    n++;
                }
            }
        }
        return n;
    }

    /** 断言式调用：任一门禁不过即抛 ApiException（发布接口用）。 */
    public void assertPublishable(List<GateFinding> findings) {
        if (!findings.isEmpty()) {
            StringBuilder sb = new StringBuilder("发布门禁未通过：");
            for (GateFinding f : findings) {
                sb.append('[').append(f.code()).append("] ").append(f.message()).append("; ");
            }
            throw new ApiException(ErrorCode.BAD_REQUEST, sb.toString());
        }
    }
}
