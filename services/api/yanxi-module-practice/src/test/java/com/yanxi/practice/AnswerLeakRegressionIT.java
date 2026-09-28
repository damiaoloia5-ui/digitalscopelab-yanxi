package com.yanxi.practice;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeUpsertRequest;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/**
 * RP-2 安全审计 HIGH-1 回归（36.3 红线）：任何未交卷会话视图
 * （detail/questions 列表、questionAt 当前题）**不得包含 answer 与 explanationBlocks**——
 * 正确答案与解析只能经 reveal()（feedbackPolicy 服务端控制）或交卷后结果页下发。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = "spring.flyway.locations=classpath:db/migration-taxonomy,"
                + "classpath:db/migration-question,classpath:db/migration-ingest,classpath:db/migration-practice,"
                + "classpath:db/migration-grading")
class AnswerLeakRegressionIT {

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
    private TaxonomyAdminService taxonomyAdminService;

    @Autowired
    private QuestionEntryFacade entryFacade;

    @Autowired
    private PaperAdminService paperAdmin;

    private static final Long USER = 9951L;

    private static boolean ready;

    private static Long paperId;

    @Test
    void sessionViewsNeverLeakAnswerOrExplanation() {
        if (!ready) {
            var exam = taxonomyAdminService.createExam(new ExamUpsertRequest("RP2T", "RP2考试", null, null));
            var scheme = taxonomyAdminService.createScheme(
                    new SchemeUpsertRequest(exam.getId(), "RP2-S", "RP2", null, null, null));
            Long type = taxonomyAdminService
                    .createQuestionType(new QuestionTypeUpsertRequest(
                            "SC_RP2", "单选", Map.of("correctKeys", List.of("A-D")), "RULE_CHOICE", null, null))
                    .getId();
            paperId = paperAdmin
                    .create(new PaperUpsertRequest(exam.getId(), scheme.getId(), null, 2026, "RP2 卷", null, null))
                    .getId();
            paperAdmin.addSection(paperId, new SectionUpsertRequest(1, "一", type, null));
            var q = entryFacade.create(new QuestionUpsertRequest(
                    "REAL_EXAM",
                    null,
                    type,
                    3,
                    null,
                    List.of(new ContentBlock.TextBlock("1+1=?")),
                    "1+1=?",
                    "raw",
                    List.of(
                            new OptionBlock("A", List.of(new ContentBlock.TextBlock("1")), 1, false),
                            new OptionBlock("B", List.of(new ContentBlock.TextBlock("2")), 1, false),
                            new OptionBlock("C", List.of(new ContentBlock.TextBlock("3")), 1, false),
                            new OptionBlock("D", List.of(new ContentBlock.TextBlock("4")), 1, false)),
                    Map.of("type", "choice", "correctKeys", List.of("B")),
                    List.of(new ContentBlock.TextBlock("因为 1+1=2，选 B")),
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
            paperAdmin.linkQuestion(paperId, new PaperQuestionUpsertRequest(q.getId(), null, 1, 2.0));
            ready = true;
        }

        var created = sessionService.create(
                USER, new PracticeSessionService.CreateRequest("PAPER", paperId, null, null, null, false, null));
        Long sid = (Long) created.get("sessionId");
        sessionService.start(USER, sid);

        // ① detail() 的 questions[].snapshot：无 answer / explanationBlocks
        var detail = sessionService.detail(USER, sid);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) detail.get("questions");
        assertThat(questions).isNotEmpty();
        for (Map<String, Object> q : questions) {
            @SuppressWarnings("unchecked")
            Map<String, Object> snapshot = (Map<String, Object>) q.get("snapshot");
            assertThat(snapshot).as("detail 快照").doesNotContainKey("answer");
            assertThat(snapshot).as("detail 快照").doesNotContainKey("explanationBlocks");
            assertThat(snapshot).containsKeys("contentBlocks", "options");
        }

        // ② questionAt()：同样无 answer / explanationBlocks
        var view = sessionService.questionAt(USER, sid, 1);
        @SuppressWarnings("unchecked")
        Map<String, Object> viewSnapshot = (Map<String, Object>) view.get("snapshot");
        assertThat(viewSnapshot).as("questionAt 快照").doesNotContainKey("answer");
        assertThat(viewSnapshot).as("questionAt 快照").doesNotContainKey("explanationBlocks");

        // ③ 作答后 questionAt 依旧不泄（savedAnswer 是用户自己的答案，允许）
        Long instanceId = (Long) questions.get(0).get("instanceId");
        sessionService.saveAnswer(USER, sid, new PracticeSessionService.SaveAnswerRequest(instanceId, "B", 1000, null));
        var after = sessionService.questionAt(USER, sid, 1);
        @SuppressWarnings("unchecked")
        Map<String, Object> afterSnapshot = (Map<String, Object>) after.get("snapshot");
        assertThat(afterSnapshot).doesNotContainKey("answer");
        assertThat(after.get("savedAnswer")).isEqualTo("B");

        // ④ reveal() 按 feedbackPolicy 提供（IMMEDIATE 默认——作答后可取）：这是唯一答案出口
        var reveal = sessionService.reveal(USER, sid, 1);
        assertThat(String.valueOf(reveal)).contains("B");
    }
}
