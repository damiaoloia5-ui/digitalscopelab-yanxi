package com.yanxi.practice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.yanxi.common.ApiException;
import com.yanxi.grading.api.GradingApi;
import com.yanxi.practice.internal.mapper.PracticeSessionMapper;
import com.yanxi.practice.internal.service.PracticeSessionService;
import com.yanxi.question.internal.dto.QuestionDtos.PaperQuestionUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.PaperUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.SectionUpsertRequest;
import com.yanxi.question.internal.model.ContentBlock;
import com.yanxi.question.internal.model.OptionBlock;
import com.yanxi.question.internal.service.PaperAdminService;
import com.yanxi.question.internal.service.QuestionEntryFacade;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeUpsertRequest;
import com.yanxi.taxonomy.internal.service.KnowledgeTreeService;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/**
 * Practice 域集成测试（Phase3 指令 §15）：
 * Session 生命周期 / Instance 创建（快照+洗牌映射）/ Answer Event（幂等+修改计数）/
 * 规则评分（单选/多选/填空）/ 数据隔离（他人会话 404）/ 未发布题不可入训练。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = "spring.flyway.locations=classpath:db/migration-taxonomy,"
                + "classpath:db/migration-question,classpath:db/migration-ingest,classpath:db/migration-practice,"
                + "classpath:db/migration-grading")
class PracticeFlowIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private PracticeSessionService sessionService;

    @Autowired
    private PracticeSessionMapper sessionMapper;

    @Autowired
    private GradingApi gradingApi;

    @Autowired
    private TaxonomyAdminService taxonomyAdminService;

    @Autowired
    private KnowledgeTreeService treeService;

    @Autowired
    private QuestionEntryFacade entryFacade;

    @Autowired
    private PaperAdminService paperAdminService;

    private static Long cachedTypeId;

    private static Long cachedKpId;

    private static final Long USER_A = 9001L;

    private static final Long USER_B = 9002L;

    private Long ensureTypeAndKp() {
        if (cachedTypeId == null) {
            var exam = taxonomyAdminService.createExam(new ExamUpsertRequest("P3TEST", "P3测试考试", null, null));
            var scheme = taxonomyAdminService.createScheme(
                    new SchemeUpsertRequest(exam.getId(), "P3-STD", "P3标准", null, null, null));
            cachedTypeId = taxonomyAdminService
                    .createQuestionType(new QuestionTypeUpsertRequest(
                            "SINGLE_CHOICE_P3", "单选", Map.of("correctKeys", List.of("A-D")), "RULE_CHOICE", null, null))
                    .getId();
            cachedKpId = treeService
                    .createNode(new NodeUpsertRequest(null, "SUBJECT", "P3学科", null, null, null, null, null))
                    .getId();
            var paper = paperAdminService.create(
                    new PaperUpsertRequest(exam.getId(), scheme.getId(), null, 2026, "P3测试卷", null, null));
            cachedPaperId = paper.getId();
            paperAdminService.addSection(paper.getId(), new SectionUpsertRequest(1, "一、单选题", cachedTypeId, null));
        }
        return cachedTypeId;
    }

    private static Long cachedPaperId;

    private static int nextSort = 1;

    private Long publishQuestion(String stem, String correctKey) {
        ensureTypeAndKp();
        var q = entryFacade.create(new QuestionUpsertRequest(
                "REAL_EXAM",
                null,
                cachedTypeId,
                3,
                null,
                List.of(new ContentBlock.TextBlock(stem)),
                stem,
                "raw",
                List.of(
                        new OptionBlock("A", List.of(new ContentBlock.TextBlock("甲")), 1, false),
                        new OptionBlock("B", List.of(new ContentBlock.TextBlock("乙")), 1, false),
                        new OptionBlock("C", List.of(new ContentBlock.TextBlock("丙")), 1, false),
                        new OptionBlock("D", List.of(new ContentBlock.TextBlock("丁")), 1, false)),
                Map.of("type", "choice", "correctKeys", List.of(correctKey)),
                null,
                true,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));
        entryFacade.setPublish(q.getId(), true);
        paperAdminService.linkQuestion(cachedPaperId, new PaperQuestionUpsertRequest(q.getId(), null, nextSort++, 2.5));
        return q.getId();
    }

    @Test
    void sessionLifecycleSnapshotGradingAndIsolation() {
        Long q1 = publishQuestion("P3 第一题", "B");
        Long q2 = publishQuestion("P3 第二题", "A");

        // 创建原卷会话 → 2 实例（原顺序原分值）
        var created = sessionService.create(
                USER_A,
                new PracticeSessionService.CreateRequest("PAPER", cachedPaperId, null, null, null, false, null));
        Long sessionId = (Long) created.get("sessionId");
        assertThat(created.get("questionCount")).isEqualTo(2);

        var detail = sessionService.detail(USER_A, sessionId);
        assertThat(detail.get("status")).isEqualTo("CREATED");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) detail.get("questions");
        assertThat(questions).hasSize(2);
        // 快照含完整训练数据（blocks/options/answer），洗牌未开启→无映射
        assertThat(questions.get(0).get("snapshot")).isNotNull();
        assertThat(questions.get(0).get("optionPermutation")).isNull();

        // 数据隔离：USER_B 访问 USER_A 会话 → 404
        assertThatThrownBy(() -> sessionService.detail(USER_B, sessionId)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> sessionService.start(USER_B, sessionId)).isInstanceOf(ApiException.class);

        // 未开始不可作答
        Long instance1 = (Long) questions.get(0).get("instanceId");
        assertThatThrownBy(() -> sessionService.saveAnswer(
                        USER_A, sessionId, new PracticeSessionService.SaveAnswerRequest(instance1, "B", 1000, null)))
                .isInstanceOf(ApiException.class);

        // 开始 → 作答（q1 正确 B；q2 错误 C）
        sessionService.start(USER_A, sessionId);
        var q1View = sessionService.questionAt(USER_A, sessionId, 1);
        assertThat(q1View.get("snapshot")).isNotNull();
        sessionService.saveAnswer(
                USER_A, sessionId, new PracticeSessionService.SaveAnswerRequest(instance1, "B", 1200, "op-1"));
        // 幂等：同 clientOpId 重放不产生新事件
        var dup = sessionService.saveAnswer(
                USER_A, sessionId, new PracticeSessionService.SaveAnswerRequest(instance1, "B", 1200, "op-1"));
        assertThat(dup.get("deduplicated")).isEqualTo(true);
        // 修改答案 → 事件 2 条（editCount=1）
        sessionService.saveAnswer(
                USER_A, sessionId, new PracticeSessionService.SaveAnswerRequest(instance1, "B", 1500, "op-2"));
        Long instance2 = (Long) questions.get(1).get("instanceId");
        sessionService.saveAnswer(
                USER_A, sessionId, new PracticeSessionService.SaveAnswerRequest(instance2, "C", 800, "op-3"));

        // 暂停/恢复
        var paused = sessionService.pause(USER_A, sessionId);
        assertThat(paused.get("status")).isEqualTo("PAUSED");
        sessionService.start(USER_A, sessionId);

        // 交卷 → 1 对 1 错，总分 = 2.5
        var submitted = sessionService.submit(USER_A, sessionId);
        assertThat(submitted.get("correct")).isEqualTo(1);
        assertThat(submitted.get("wrong")).isEqualTo(1);
        assertThat(new BigDecimal(String.valueOf(submitted.get("totalScore")))).isEqualByComparingTo("2.5");

        // 结果报告
        var result = sessionService.result(USER_A, sessionId);
        assertThat(result.get("accuracy")).isEqualTo(0.5d);
        assertThat((List<?>) result.get("items")).hasSize(2);

        // 交卷后不可再作答
        assertThatThrownBy(() -> sessionService.saveAnswer(
                        USER_A, sessionId, new PracticeSessionService.SaveAnswerRequest(instance1, "A", 1, null)))
                .isInstanceOf(ApiException.class);

        // 隔离再验证：USER_B 看不到结果
        assertThatThrownBy(() -> sessionService.result(USER_B, sessionId)).isInstanceOf(ApiException.class);
    }

    @Test
    void unpublishedQuestionNeverEntersTraining() {
        ensureTypeAndKp();
        var q = entryFacade.create(new QuestionUpsertRequest(
                "REAL_EXAM",
                null,
                cachedTypeId,
                3,
                null,
                List.of(new ContentBlock.TextBlock("未发布题")),
                "未发布题",
                "raw",
                List.of(
                        new OptionBlock("A", List.of(new ContentBlock.TextBlock("x")), 1, false),
                        new OptionBlock("B", List.of(new ContentBlock.TextBlock("y")), 1, false)),
                Map.of("type", "choice", "correctKeys", List.of("A")),
                null,
                true,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));
        // 不 publish —— SPECIAL 模式筛选不到它
        assertThatThrownBy(() -> sessionService.create(
                        USER_A,
                        new PracticeSessionService.CreateRequest(
                                "SPECIAL", null, cachedTypeId, cachedKpId, null, false, null)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void ruleGradingCoversChoiceMultiBlankAndSubjective() {
        // 单选
        var single = gradingApi.grade("RULE_CHOICE", Map.of("correctKeys", List.of("B")), "B", bd(2));
        assertThat(single.result()).isEqualTo("CORRECT");
        assertThat(single.score()).isEqualByComparingTo(bd(2));
        assertThat(gradingApi
                        .grade("RULE_CHOICE", Map.of("correctKeys", List.of("B")), "A", bd(2))
                        .result())
                .isEqualTo("WRONG");
        // 多选：完全对 / 部分（子集按比例）/ 错
        assertThat(gradingApi
                        .grade(
                                "RULE_CHOICE",
                                Map.of("correctKeys", List.of("A", "B", "C")),
                                List.of("A", "B", "C"),
                                bd(3))
                        .result())
                .isEqualTo("CORRECT");
        var partial = gradingApi.grade(
                "RULE_CHOICE", Map.of("correctKeys", List.of("A", "B", "C")), List.of("A", "B"), bd(3));
        assertThat(partial.result()).isEqualTo("PARTIAL");
        assertThat(partial.score()).isEqualByComparingTo(bd(2));
        assertThat(gradingApi
                        .grade("RULE_CHOICE", Map.of("correctKeys", List.of("A", "B")), List.of("A", "C"), bd(2))
                        .result())
                .isEqualTo("WRONG");
        // 填空：exact + accepted 别名 + 大小写
        var blank = gradingApi.grade("RULE_BLANK", Map.of("answer", "1/2", "accepted", List.of("0.5")), " 0.5 ", bd(2));
        assertThat(blank.result()).isEqualTo("CORRECT");
        assertThat(gradingApi
                        .grade("RULE_BLANK", Map.of("answer", "abc"), "abd", bd(2))
                        .result())
                .isEqualTo("WRONG");
        // 主观 → UNGRADED（P9 预留）
        assertThat(gradingApi.grade("RULE_SUBJECTIVE", Map.of(), "任意", bd(10)).result())
                .isEqualTo("UNGRADED");
    }

    private static BigDecimal bd(double v) {
        return BigDecimal.valueOf(v);
    }
}
