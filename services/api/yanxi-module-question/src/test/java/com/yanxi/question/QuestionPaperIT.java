package com.yanxi.question;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.yanxi.common.ApiException;
import com.yanxi.question.internal.dto.QuestionDtos.PaperQuestionUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.PaperUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.SectionUpsertRequest;
import com.yanxi.question.internal.entity.Question;
import com.yanxi.question.internal.mapper.QuestionMapper;
import com.yanxi.question.internal.model.ContentBlock;
import com.yanxi.question.internal.model.OptionBlock;
import com.yanxi.question.internal.service.PaperAdminService;
import com.yanxi.question.internal.service.QuestionAdminService;
import com.yanxi.question.internal.service.QuestionEntryFacade;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeUpsertRequest;
import com.yanxi.taxonomy.internal.entity.KnowledgeNode;
import com.yanxi.taxonomy.internal.service.KnowledgeTreeService;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/**
 * 题目/试卷核心模型集成测试（Phase 1 验收项 12–16）：
 * 内容块无损往返、origin 红线、AI 变式母题约束、选择题答案 ⊆ 选项、
 * 卷内唯一顺序、分值合计、用户侧可见性过滤（REAL_EXAM+PUBLISHED）。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "spring.flyway.locations=classpath:db/migration-taxonomy,classpath:db/migration-question")
class QuestionPaperIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private QuestionAdminService questionAdminService;

    @Autowired
    private QuestionEntryFacade entryFacade;

    @Autowired
    private PaperAdminService paperAdminService;

    @Autowired
    private TaxonomyAdminService taxonomyAdminService;

    @Autowired
    private KnowledgeTreeService treeService;

    @Autowired
    private QuestionMapper questionMapper;

    /** JUnit 每方法新建实例，缓存必须静态；题型创建幂等（存在即复用）。 */
    private static Long questionTypeId;

    private static Long kpId;

    private Long setupTypeAndKp() {
        if (questionTypeId == null) {
            questionTypeId = taxonomyAdminService.listQuestionTypes(false).stream()
                    .filter(type -> "SINGLE_CHOICE".equals(type.getCode()))
                    .findFirst()
                    .map(type -> type.getId())
                    .orElseGet(() -> taxonomyAdminService
                            .createQuestionType(
                                    new QuestionTypeUpsertRequest("SINGLE_CHOICE", "单项选择题", null, null, null, null))
                            .getId());
            KnowledgeNode subject =
                    treeService.createNode(new NodeUpsertRequest(null, "SUBJECT", "测试树", null, null, null, null, null));
            KnowledgeNode discipline = treeService.createNode(
                    new NodeUpsertRequest(subject.getId(), "DISCIPLINE", "操作系统", null, null, null, null, null));
            KnowledgeNode chapter = treeService.createNode(
                    new NodeUpsertRequest(discipline.getId(), "CHAPTER", "内存管理", null, null, null, null, null));
            kpId = treeService
                    .createNode(new NodeUpsertRequest(
                            chapter.getId(), "KNOWLEDGE_POINT", "LRU", null, null, null, null, null))
                    .getId();
        }
        return questionTypeId;
    }

    @Test
    void questionRoundtripIsLossless() {
        Long typeId = setupTypeAndKp();
        QuestionUpsertRequest request = new QuestionUpsertRequest(
                "REAL_EXAM",
                null,
                typeId,
                null, // schemeId（V763：科目归属，本用例不涉及）
                3,
                120,
                List.of(
                        new ContentBlock.TextBlock("下列关于 LRU 页面置换的说法，正确的是"),
                        new ContentBlock.LatexBlock("T_{hit} = \\frac{h}{1+h}"),
                        new ContentBlock.ImageBlock("papers/fixture/lru.png", 320, 180, "LRU 示意图")),
                "LRU 页面置换 单选",
                "原始文本（只读）",
                List.of(
                        new OptionBlock("A", List.of(new ContentBlock.TextBlock("LRU 属于贪心算法")), null, null),
                        new OptionBlock("B", List.of(new ContentBlock.TextBlock("LRU 利用局部性原理")), null, null),
                        new OptionBlock("C", List.of(new ContentBlock.TextBlock("LRU 需要未来信息")), null, null),
                        new OptionBlock("D", List.of(new ContentBlock.TextBlock("LRU 无 Belady 异常")), null, null)),
                Map.of("correctKeys", List.of("B")),
                List.of(new ContentBlock.TextBlock("利用时间局部性，淘汰最久未访问的页。")),
                false,
                null,
                kpId,
                List.of(kpId),
                null,
                null,
                null,
                null,
                null);
        Question created = entryFacade.create(request);
        var detail = questionAdminService.detail(created.getId());

        assertThat(detail.origin()).isEqualTo("REAL_EXAM");
        assertThat(detail.stemBlocks()).hasSize(3);
        assertThat(detail.stemBlocks().get(1)).isInstanceOf(ContentBlock.LatexBlock.class);
        assertThat(((ContentBlock.LatexBlock) detail.stemBlocks().get(1)).latex())
                .isEqualTo("T_{hit} = \\frac{h}{1+h}");
        assertThat(detail.options()).hasSize(4);
        assertThat(detail.options().get(1).key()).isEqualTo("B");
        assertThat(detail.answer()).containsEntry("correctKeys", List.of("B"));
        assertThat(detail.kpNodeIds()).containsExactly(kpId);
        assertThat(detail.kpPrimaryNodeId()).isEqualTo(kpId);
        // 原始选项快照 = 当前选项（首次创建）
        assertThat(detail.publishStatus()).isEqualTo("DRAFT");
        assertThat(detail.verificationStatus()).isEqualTo("RAW");

        // 更新不改 originalContent（只读证据）
        QuestionUpsertRequest updated = new QuestionUpsertRequest(
                request.origin(),
                null,
                typeId,
                null, // schemeId（V763）
                4,
                100,
                request.stemBlocks(),
                request.stemText(),
                "不应生效的覆盖",
                request.options(),
                request.answer(),
                request.explanationBlocks(),
                false,
                null,
                kpId,
                List.of(kpId),
                null,
                null,
                null,
                null,
                null);
        questionAdminService.update(created.getId(), updated);
        assertThat(questionAdminService.detail(created.getId()).originalContent())
                .isEqualTo("原始文本（只读）");
    }

    @Test
    void originRedLinesEnforced() {
        Long typeId = setupTypeAndKp();
        // AI_VARIANT 必须有母题
        assertThatThrownBy(() -> questionAdminService.create(baseRequest(typeId, "AI_VARIANT", null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("variantOfQuestionId");
        // 母题必须真实存在
        assertThatThrownBy(() -> questionAdminService.create(baseRequest(typeId, "AI_VARIANT", 987654321L)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("母题不存在");
        // 知识点不存在 → 拒绝
        QuestionUpsertRequest badKp = baseRequest(typeId, "REAL_EXAM", null);
        assertThatThrownBy(() -> questionAdminService.create(new QuestionUpsertRequest(
                        badKp.origin(),
                        null,
                        typeId,
                        null, // schemeId（V763）
                        null, // difficulty
                        null, // expectedSeconds
                        badKp.stemBlocks(),
                        null,
                        null,
                        badKp.options(),
                        Map.of("correctKeys", List.of("A")),
                        null,
                        false,
                        null,
                        999999L,
                        List.of(999999L),
                        null,
                        null,
                        null,
                        null,
                        null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("知识点");
    }

    @Test
    void choiceAnswerMustBeSubsetOfOptions() {
        Long typeId = setupTypeAndKp();
        QuestionUpsertRequest request = baseRequest(typeId, "REAL_EXAM", null);
        QuestionUpsertRequest badAnswer = new QuestionUpsertRequest(
                request.origin(),
                null,
                typeId,
                null, // schemeId（V763）
                null, // difficulty
                null, // expectedSeconds
                request.stemBlocks(),
                null,
                null,
                request.options(),
                Map.of("correctKeys", List.of("E")),
                null,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
        assertThatThrownBy(() -> questionAdminService.create(badAnswer))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("correctKeys");
    }

    @Test
    void originColumnIsNotNullAtDatabaseLevel() {
        Long typeId = setupTypeAndKp();
        Question question = new Question();
        question.setUuid("origin-null-test");
        question.setQuestionTypeId(typeId); // origin 留空 → DB 约束拦截
        question.setVerificationStatus("RAW");
        question.setPublishStatus("DRAFT");
        question.setOptionShuffleAllowed(false);
        assertThatThrownBy(() -> questionMapper.insert(question)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void paperStructureAndRedLineVisibility() {
        Long typeId = setupTypeAndKp();
        Long examId = taxonomyAdminService
                .createExam(new ExamUpsertRequest("CS_FIXTURE", "计算机（夹具）", null, null))
                .getId();
        Long schemeId = taxonomyAdminService
                .createScheme(new SchemeUpsertRequest(examId, "FIX", "方案（夹具）", null, null, null))
                .getId();
        Long paperId = paperAdminService
                .create(new PaperUpsertRequest(examId, schemeId, null, 2024, "夹具卷", null, null))
                .getId();
        Long sectionId = paperAdminService
                .addSection(paperId, new SectionUpsertRequest(1, "一、单项选择题", typeId, null))
                .getId();
        Question q1 = questionAdminService.create(baseRequest(typeId, "REAL_EXAM", null));
        Question q2 = questionAdminService.create(baseRequest(typeId, "AI_GENERATED", null));
        paperAdminService.linkQuestion(paperId, new PaperQuestionUpsertRequest(q1.getId(), sectionId, 1, 2.0));
        // 卷内题号唯一
        assertThatThrownBy(() -> paperAdminService.linkQuestion(
                        paperId, new PaperQuestionUpsertRequest(q2.getId(), sectionId, 1, 2.0)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("题号重复");
        paperAdminService.linkQuestion(paperId, new PaperQuestionUpsertRequest(q2.getId(), sectionId, 2, 2.0));
        var detail = paperAdminService.detail(paperId);
        assertThat(detail.sections()).hasSize(1);
        assertThat(detail.questions()).hasSize(2);
        assertThat(detail.totalScore()).isEqualTo(4.0);

        // 红线：仅将 q1 模拟置为 PUBLISHED（发布流 P2），可见查询只含 q1
        Question published = questionMapper.selectById(q1.getId());
        published.setPublishStatus("PUBLISHED");
        questionMapper.updateById(published);
        var visible = questionAdminService.visiblePage(null, null, 1, 10);
        assertThat(visible.records()).extracting("id").containsExactly(q1.getId());
        assertThat(visible.records()).extracting("origin").containsOnly("REAL_EXAM");
    }

    private QuestionUpsertRequest baseRequest(Long typeId, String origin, Long variantOf) {
        return new QuestionUpsertRequest(
                origin,
                variantOf,
                typeId,
                null, // schemeId（V763）
                null, // difficulty
                null, // expectedSeconds
                List.of(new ContentBlock.TextBlock("夹具题干")),
                null,
                null,
                List.of(
                        new OptionBlock("A", List.of(new ContentBlock.TextBlock("甲")), null, null),
                        new OptionBlock("B", List.of(new ContentBlock.TextBlock("乙")), null, null)),
                Map.of("correctKeys", List.of("A")),
                null,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
    }
}
