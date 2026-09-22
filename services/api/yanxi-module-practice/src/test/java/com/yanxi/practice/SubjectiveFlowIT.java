package com.yanxi.practice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.yanxi.common.ApiException;
import com.yanxi.grading.internal.service.SubjectiveGradingService;
import com.yanxi.practice.internal.service.PracticeSessionService;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest;
import com.yanxi.question.internal.model.ContentBlock;
import com.yanxi.question.internal.service.QuestionEntryFacade;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeUpsertRequest;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/**
 * P9 主观题闭环 IT（22 章；AI=DEFERRED，人工路径全量）：
 * 提交→PENDING_MANUAL（Flag 关）→ manualGrade（版本链）→ 申诉→复核改判（版本链 2 条）；
 * 无 rubric→NEEDS_RUBRIC（22.3 红线）；hint 逐级+计数；填空三级 L1 端到端。
 * Mock 低置信进复核由 E2E（真实 worker）覆盖；IT 以预置 review 行验证 resolve 语义。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = {
            "spring.flyway.locations=classpath:db/migration-taxonomy,classpath:db/migration-question,"
                    + "classpath:db/migration-ingest,classpath:db/migration-practice,classpath:db/migration-grading",
            "yanxi.ai.worker-url=http://localhost:59999",
            "yanxi.ai.timeout-seconds=2"
        })
class SubjectiveFlowIT {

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
    private SubjectiveGradingService subjective;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TaxonomyAdminService taxonomyAdminService;

    @Autowired
    private QuestionEntryFacade entryFacade;

    private static final Long USER = 9701L;

    private static Long paperId;

    private static Long subjTypeId;

    private static Long blankTypeId;

    private static Long examId;

    private static Long schemeId;

    private Long createSubjectivePaper() throws Exception {
        if (examId == null) {
            examId = taxonomyAdminService
                    .createExam(new ExamUpsertRequest("P9TEST", "P9考试", null, null))
                    .getId();
            schemeId = taxonomyAdminService
                    .createScheme(new SchemeUpsertRequest(examId, "P9-STD", "P9标准", null, null, null))
                    .getId();
            subjTypeId = taxonomyAdminService
                    .createQuestionType(
                            new QuestionTypeUpsertRequest("SUBJ_P9", "主观", null, "RULE_SUBJECTIVE", null, null))
                    .getId();
            blankTypeId = taxonomyAdminService
                    .createQuestionType(new QuestionTypeUpsertRequest("BLANK_P9", "填空", null, "RULE_BLANK", null, null))
                    .getId();
        }
        var paperAdmin = contextPaperAdmin;
        var paper = paperAdmin.create(new com.yanxi.question.internal.dto.QuestionDtos.PaperUpsertRequest(
                examId, schemeId, null, 2026, "P9卷-" + System.nanoTime(), null, null));
        paperAdmin.addSection(
                paper.getId(),
                new com.yanxi.question.internal.dto.QuestionDtos.SectionUpsertRequest(1, "主观题", subjTypeId, null));
        return paper.getId();
    }

    @Autowired
    private com.yanxi.question.internal.service.PaperAdminService contextPaperAdmin;

    private Long publishSubjective(Long paper, String stem, Map<String, Object> answer) {
        var q = entryFacade.create(new QuestionUpsertRequest(
                "REAL_EXAM",
                null,
                subjTypeId,
                3,
                null,
                List.of(new ContentBlock.TextBlock(stem)),
                stem,
                "raw",
                null,
                answer,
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
        contextPaperAdmin.linkQuestion(
                paper,
                new com.yanxi.question.internal.dto.QuestionDtos.PaperQuestionUpsertRequest(q.getId(), null, 1, 10.0));
        return q.getId();
    }

    private Long submitAnswerOn(Long paper, String answer) {
        var created = sessionService.create(
                USER, new PracticeSessionService.CreateRequest("PAPER", paper, null, null, null, false, null));
        Long sessionId = (Long) created.get("sessionId");
        var detail = sessionService.detail(USER, sessionId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) detail.get("questions");
        sessionService.start(USER, sessionId);
        sessionService.saveAnswer(
                USER,
                sessionId,
                new PracticeSessionService.SaveAnswerRequest(
                        (Long) questions.get(0).get("instanceId"), answer, 3000, null));
        sessionService.submit(USER, sessionId);
        return jdbc.queryForObject(
                "SELECT id FROM gr_attempt WHERE session_id = ? ORDER BY id DESC LIMIT 1", Long.class, sessionId);
    }

    @Test
    void subjectiveManualAppealResolveClosedLoop() throws Exception {
        Long paper = createSubjectivePaper();
        Long qid =
                publishSubjective(paper, "求极限 lim_{x→0} sin x / x", Map.of("type", "subjective", "reference", "极限=1"));
        // rubric Σ=10
        insertRubric(qid, 1, "识别极限类型", "2.00", 0);
        insertRubric(qid, 2, "等价无穷小替换（关键）", "3.00", 1);
        insertRubric(qid, 3, "过程无运算错误", "3.00", 0);
        insertRubric(qid, 4, "结果正确", "2.00", 0);

        // 1) Flag 关：submit 触发 → PENDING_MANUAL（不 500，不影响交卷）
        Long attemptId = submitAnswerOn(paper, "用洛必达法则，分子分母求导后得 cos x / 1，代入 x=0 得 1");
        assertThat(jdbc.queryForObject("SELECT result FROM gr_attempt WHERE id = ?", String.class, attemptId))
                .isEqualTo("PENDING_MANUAL");

        // 2) 人工评分（§十七：无 AI 完整可用）→ 版本链
        var manual = subjective.manualGrade(42L, attemptId, new BigDecimal("7.50"), "步骤分");
        assertThat(manual.get("status")).isEqualTo("GRADED");
        assertThat(countRevisions(attemptId)).isEqualTo(1);
        assertThatThrownBy(() -> subjective.manualGrade(42L, attemptId, new BigDecimal("11"), "越界"))
                .isInstanceOf(ApiException.class); // clamp 拒绝越界

        // 3) 无 rubric 红线（22.3）：另一题无 rubric → NEEDS_RUBRIC
        Long paper2 = createSubjectivePaper();
        publishSubjective(paper2, "证明题（无 rubric）", Map.of("type", "subjective"));
        Long attempt2 = submitAnswerOn(paper2, "证明过程……");
        var needs = subjective.gradeSubjective(attempt2);
        assertThat(needs.get("status")).isEqualTo("NEEDS_RUBRIC");

        // 4) 申诉 → APPEALED；复核改判 → 版本链 + 复核状态
        subjective.appeal(USER, attemptId, "第 2 步应得满分");
        assertThat(jdbc.queryForObject("SELECT result FROM gr_attempt WHERE id = ?", String.class, attemptId))
                .isEqualTo("APPEALED");
        Long reviewId =
                jdbc.queryForObject("SELECT id FROM gr_subjective_review WHERE attempt_id = ?", Long.class, attemptId);
        var resolved = subjective.resolveReview(42L, reviewId, new BigDecimal("9.00"), "申诉成立：关键步骤分补足");
        assertThat(resolved.get("resolvedTotal")).isEqualTo(new BigDecimal("9.00"));
        assertThat(countRevisions(attemptId)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT status FROM gr_subjective_review WHERE id = ?", String.class, reviewId))
                .isEqualTo("RESOLVED");
        // attemptDetail：rubric + revisions + review 可见
        var detail = subjective.attemptDetail(USER, attemptId);
        assertThat((List<?>) detail.get("rubric")).hasSize(4);
        assertThat((List<?>) detail.get("revisions")).hasSize(2);
        // 他人不可见
        assertThatThrownBy(() -> subjective.attemptDetail(999L, attemptId)).isInstanceOf(ApiException.class);
    }

    @Test
    void blankThreeLevelEndToEndAndHintLadder() throws Exception {
        Long paper = createSubjectivePaper();
        // 填空题：answer 0.5，用户答 50%（L1 数值归一命中）
        var q = entryFacade.create(new QuestionUpsertRequest(
                "REAL_EXAM",
                null,
                blankTypeId,
                3,
                null,
                List.of(new ContentBlock.TextBlock("lim 的值为____")),
                "填空",
                "raw",
                null,
                Map.of("type", "blank", "answer", "0.5"),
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
        contextPaperAdmin.linkQuestion(
                paper,
                new com.yanxi.question.internal.dto.QuestionDtos.PaperQuestionUpsertRequest(q.getId(), null, 1, 10.0));
        Long attempt = submitAnswerOn(paper, "50%");
        assertThat(jdbc.queryForObject("SELECT result FROM gr_attempt WHERE id = ?", String.class, attempt))
                .isEqualTo("CORRECT");

        // hint 阶梯：配置 1-4 级；跳级拒绝；使用计数累计
        for (int lv = 1; lv <= 4; lv++) {
            jdbc.update(
                    "INSERT INTO qb_question_hint (id, question_id, level, content_blocks, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, NOW(3), NOW(3))",
                    System.nanoTime() + lv,
                    q.getId(),
                    lv,
                    "[{\"type\":\"text\",\"text\":\"提示" + lv + "\"}]");
        }
        var hintSvc = hintService();
        // 跳级：used=0 时 level 2/3 均拒绝；逐级解锁后可达 3
        assertThatThrownBy(() -> hintSvc.getHint(USER, q.getId(), 3, attempt)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> hintSvc.getHint(USER, q.getId(), 2, attempt)).isInstanceOf(ApiException.class);
        hintSvc.getHint(USER, q.getId(), 1, attempt); // used → 1
        hintSvc.getHint(USER, q.getId(), 2, attempt); // used → 2
        hintSvc.getHint(USER, q.getId(), 3, attempt); // used → 3
        Integer used =
                jdbc.queryForObject("SELECT hint_used_count FROM gr_attempt WHERE id = ?", Integer.class, attempt);
        assertThat(used).isEqualTo(3);
    }

    private com.yanxi.grading.internal.service.HintService hintService() {
        return new com.yanxi.grading.internal.service.HintService(jdbc);
    }

    private void insertRubric(Long questionId, int order, String desc, String score, int critical) {
        jdbc.update(
                "INSERT INTO qb_scoring_rubric (id, question_id, sub_question_id, item_order, description, "
                        + "score, critical, status, created_at, updated_at) VALUES (?, ?, NULL, ?, ?, ?, ?, "
                        + "'ACTIVE', NOW(3), NOW(3))",
                System.nanoTime() + order,
                questionId,
                order,
                desc,
                score,
                critical);
    }

    private int countRevisions(Long attemptId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM gr_score_revision WHERE attempt_id = ?", Integer.class, attemptId);
    }
}
