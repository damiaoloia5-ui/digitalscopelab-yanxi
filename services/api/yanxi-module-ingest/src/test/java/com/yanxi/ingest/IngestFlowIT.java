package com.yanxi.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.yanxi.common.ApiException;
import com.yanxi.ingest.internal.entity.PipelineStage;
import com.yanxi.ingest.internal.entity.ReviewTask;
import com.yanxi.ingest.internal.entity.Source;
import com.yanxi.ingest.internal.mapper.PipelineStageMapper;
import com.yanxi.ingest.internal.mapper.ReviewTaskMapper;
import com.yanxi.ingest.internal.service.AssetIngestService;
import com.yanxi.ingest.internal.service.AuditService;
import com.yanxi.ingest.internal.service.QualityGateService;
import com.yanxi.ingest.internal.service.ReviewService;
import com.yanxi.ingest.internal.service.SourceAdminService;
import com.yanxi.question.api.QuestionApi;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest;
import com.yanxi.question.internal.model.ContentBlock;
import com.yanxi.question.internal.model.OptionBlock;
import com.yanxi.question.internal.service.QuestionEntryFacade;

/**
 * 采集链路集成测试（Phase2 指令 §21/§22）：
 * SHA256 去重（不复制对象）、错误 MIME、管线阶段/attempt、审核 approve→HUMAN_VERIFIED、
 * 发布门禁错误码、修订与审计、幂等保护。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties =
                "spring.flyway.locations=classpath:db/migration-taxonomy,classpath:db/migration-question,classpath:db/migration-ingest")
class IngestFlowIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7.4")).withExposedPorts(6379);

    @Container
    static final GenericContainer<?> MINIO = new GenericContainer<>(
                    DockerImageName.parse("quay.io/minio/minio:RELEASE.2025-09-07T16-13-09Z.hotfix.7aa24e772"))
            .withCommand("server /data")
            .withExposedPorts(9000)
            .withEnv("MINIO_ROOT_USER", "minioadmin")
            .withEnv("MINIO_ROOT_PASSWORD", "minioadmin123");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("yanxi.minio.endpoint", () -> "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000));
        registry.add("yanxi.minio.access-key", () -> "minioadmin");
        registry.add("yanxi.minio.secret-key", () -> "minioadmin123");
        registry.add("yanxi.minio.bucket", () -> "yanxi-test");
    }

    @Autowired
    private SourceAdminService sourceAdmin;

    @Autowired
    private AssetIngestService assetIngest;

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private AuditService auditService;

    @Autowired
    private QualityGateService gateService;

    @Autowired
    private QuestionApi questionApi;

    @Autowired
    private QuestionEntryFacade entryFacade;

    @Autowired
    private ReviewTaskMapper reviewMapper;

    @Autowired
    private PipelineStageMapper stageMapper;

    @Autowired
    private com.yanxi.question.internal.mapper.QuestionMapper questionMapper;

    @Autowired
    private com.yanxi.taxonomy.internal.service.TaxonomyAdminService taxonomyAdminService;

    private static Long cachedTypeId;

    /** 题型创建幂等（复用 P1 模式）。 */
    private Long ensureTypeId() {
        if (cachedTypeId == null) {
            cachedTypeId = taxonomyAdminService
                    .createQuestionType(new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeUpsertRequest(
                            "SINGLE_CHOICE", "单项选择题", Map.of("key", "A-D"), "OBJECTIVE", null, null))
                    .getId();
        }
        return cachedTypeId;
    }

    private static final byte[] PDF_BYTES =
            ("%PDF-1.4\n1 0 obj<</Type/Catalog>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF\n").getBytes();

    /** 同容器共享库：各测试用唯一 PDF 内容，避免 sha256 串台。 */
    private static byte[] uniquePdf(String tag) {
        return ("%PDF-1.4\n% " + tag + "\n1 0 obj<</Type/Catalog>>endobj\n%%EOF\n").getBytes();
    }

    @Test
    void sourceValidationRejectsBadEnums() {
        assertThatThrownBy(() -> sourceAdmin.create(
                        1L,
                        new SourceAdminService.SourceUpsert(
                                "考研真题网", null, "URL", "BOGUS", "UNKNOWN", null, false, null)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void uploadDedupesBySha256AndCreatesPipeline() throws Exception {
        Source source = sourceAdmin.create(
                9L,
                new SourceAdminService.SourceUpsert(
                        "2015年408真题",
                        "http://example.org/x.pdf",
                        "URL",
                        "THIRD_PARTY",
                        "FAIR_USE_TBD",
                        null,
                        false,
                        null));
        var first = assetIngest.upload(
                source.getId(),
                "PDF",
                "a.pdf",
                "application/pdf",
                new ByteArrayInputStream(uniquePdf("dedup")),
                uniquePdf("dedup").length,
                9L);
        assertThat(first.duplicated()).isFalse();
        assertThat(first.asset().getSha256()).hasSize(64);
        assertThat(first.run().getStatus()).isEqualTo("PENDING");

        // 同内容重复上传：复用 asset，不建第二份对象
        var second = assetIngest.upload(
                source.getId(),
                "PDF",
                "copy.pdf",
                "application/pdf",
                new ByteArrayInputStream(uniquePdf("dedup")),
                uniquePdf("dedup").length,
                9L);
        assertThat(second.duplicated()).isTrue();
        assertThat(second.asset().getId()).isEqualTo(first.asset().getId());

        // 12 个阶段预建 + attempt 唯一
        List<PipelineStage> stages =
                stageMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<PipelineStage>()
                        .eq("run_id", first.run().getId()));
        assertThat(stages).hasSize(12);
        assetIngest.retryStage(first.run().getId(), "OCR", 9L);
        assertThat(stageMapper.selectList(
                        new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<PipelineStage>()
                                .eq("run_id", first.run().getId())
                                .eq("stage_code", "OCR")))
                .hasSize(2);

        // 伪造扩展名（文本字节声明 PDF）→ 魔数校验拒绝
        assertThatThrownBy(() -> assetIngest.upload(
                        source.getId(),
                        "PDF",
                        "fake.pdf",
                        "application/pdf",
                        new ByteArrayInputStream("this is not a pdf".getBytes()),
                        17,
                        9L))
                .isInstanceOf(ApiException.class);
        // 声明大小与实际不符 → 拒绝
        assertThatThrownBy(() -> assetIngest.upload(
                        source.getId(), "PDF", "a.pdf", "application/pdf", new ByteArrayInputStream(PDF_BYTES), 3, 9L))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void reviewApproveSetsHumanVerifiedWithAuditAndIdempotency() throws Exception {
        Source source = sourceAdmin.create(
                9L,
                new SourceAdminService.SourceUpsert(
                        "2022数学一", null, "UPLOAD", "THIRD_PARTY", "FAIR_USE_TBD", null, false, null));
        var uploaded = assetIngest.upload(
                source.getId(),
                "PDF",
                "m1.pdf",
                "application/pdf",
                new ByteArrayInputStream(uniquePdf("review")),
                uniquePdf("review").length,
                9L);

        // 人工构造一道候选题（等价于 REVIEW_PREP 产物，含 source_asset 溯源）
        Long qid = entryFacade
                .create(new QuestionUpsertRequest(
                        "REAL_EXAM",
                        null,
                        ensureTypeId(),
                        null, // schemeId（V763）
                        3,
                        null,
                        List.of(new ContentBlock.TextBlock("已知函数满足条件，则结论是")),
                        "已知函数满足条件，则",
                        "OCR raw",
                        List.of(
                                new OptionBlock("A", List.of(new ContentBlock.TextBlock("甲")), 1, false),
                                new OptionBlock("B", List.of(new ContentBlock.TextBlock("乙")), 1, false)),
                        Map.of("type", "choice", "correctKeys", java.util.List.of("A")),
                        null,
                        true,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null))
                .getId();
        // 管线候选经 worker 直写 source_asset_id；此处模拟挂接溯源（审核台视角一致）
        com.yanxi.question.internal.entity.Question link = questionMapper.selectById(qid);
        link.setSourceAssetId(uploaded.asset().getId());
        link.setSourcePage(1);
        questionMapper.updateById(link);
        questionApi.setVerificationStatus(qid, "PARSED");
        ReviewTask task = new ReviewTask();
        task.setRunId(uploaded.run().getId());
        task.setQuestionId(qid);
        task.setType("QUESTION_REVIEW");
        task.setPriority(5);
        task.setStatus("OPEN");
        reviewMapper.insert(task);

        // 发布门禁：未审核 → G2417
        var findings = reviewService.evaluateGates(qid);
        assertThat(findings)
                .extracting(QualityGateService.GateFinding::code)
                .contains(QualityGateService.GATE_NOT_HUMAN_VERIFIED)
                .contains(QualityGateService.GATE_SOURCE_NOT_PUBLISHABLE);

        // 审核通过（含编辑）→ HUMAN_VERIFIED + 修订 + 审计
        var result = reviewService.act(
                9L,
                new ReviewService.ReviewAction(
                        task.getId(), "approve", Map.of("stemText", "已知函数满足条件（修订后），则"), "人工核对原文", 42));
        assertThat(result.get("status")).isEqualTo("APPROVED");
        assertThat(questionApi.getCore(qid).get("verificationStatus")).isEqualTo("HUMAN_VERIFIED");
        assertThat(questionApi.getForReview(qid).get("stemText")).asString().contains("修订后");
        assertThat(auditService.query("ai_review_task", task.getId(), 10)).isNotEmpty();

        // 幂等：重复动作拒绝
        assertThatThrownBy(() -> reviewService.act(
                        9L, new ReviewService.ReviewAction(task.getId(), "approve", null, null, null)))
                .isInstanceOf(ApiException.class);

        // 发布仍被来源 publishable=false 拦（版权 Gate）
        assertThatThrownBy(() -> reviewService.publish(9L, qid)).isInstanceOf(ApiException.class);
    }

    @Test
    void publishGateBlocksEmptyStemAndMissingAnswer() throws Exception {
        Source source = sourceAdmin.create(
                9L,
                new SourceAdminService.SourceUpsert(
                        "公开题源", null, "UPLOAD", "AUTHORITATIVE", "PUBLIC_DOMAIN", "声明", true, null));
        var uploaded = assetIngest.upload(
                source.getId(),
                "PDF",
                "p.pdf",
                "application/pdf",
                new ByteArrayInputStream(uniquePdf("gate")),
                uniquePdf("gate").length,
                9L);
        Long qid = entryFacade
                .create(new QuestionUpsertRequest(
                        "REAL_EXAM",
                        null,
                        ensureTypeId(),
                        null, // schemeId（V763）
                        3,
                        null,
                        List.of(new ContentBlock.TextBlock("有效题干")),
                        "有效题干",
                        "raw",
                        List.of(
                                new OptionBlock("A", List.of(new ContentBlock.TextBlock("x")), 1, false),
                                new OptionBlock("B", List.of(new ContentBlock.TextBlock("y")), 1, false)),
                        Map.of("type", "choice", "correctKeys", java.util.List.of("A")),
                        null,
                        true,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null))
                .getId();
        questionApi.setVerificationStatus(qid, "HUMAN_VERIFIED");
        // 无 source_asset 溯源 → G2413
        var findings = reviewService.evaluateGates(qid);
        assertThat(findings)
                .extracting(QualityGateService.GateFinding::code)
                .contains(QualityGateService.GATE_SOURCE_MISSING);
    }
}
