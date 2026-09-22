package com.yanxi.practice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import com.yanxi.practice.internal.service.FavoriteService;
import com.yanxi.practice.internal.service.PracticeSessionService;
import com.yanxi.practice.internal.service.WrongBookService;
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
 * 错题闭环 E2E（Phase6 DoD）：
 * 交卷 → 错题档案 → SM-2 复习（1/3/7 梯度）→ 连续 3 对 MASTERED → 再错回归 UNMASTERED；
 * 对账：pf_daily_stat / pf_kp_mastery 与 attempt 重算一致；隔离：他人错题本不可见/不可改。
 * 二组：重练/详情/薄弱点/收藏/模考历史入口。三组：对/半对/未判分统计口径。
 * 各方法独立用户——pf_daily_stat 按 user+date 累计，禁止跨方法污染。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = "spring.flyway.locations=classpath:db/migration-taxonomy,"
                + "classpath:db/migration-question,classpath:db/migration-ingest,classpath:db/migration-practice,"
                + "classpath:db/migration-grading")
class WrongBookFlowIT {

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
    private WrongBookService wrongBook;

    @Autowired
    private FavoriteService favoriteService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TaxonomyAdminService taxonomyAdminService;

    @Autowired
    private KnowledgeTreeService treeService;

    @Autowired
    private QuestionEntryFacade entryFacade;

    @Autowired
    private PaperAdminService paperAdminService;

    private static final Long USER_LOOP = 9601L;

    private static final Long USER_ENTRY = 9603L;

    private static final Long USER_COUNT = 9604L;

    private static final Long USER_OTHER = 9602L;

    private static Long typeId;

    private static Long kpId;

    private static Long examId;

    private static Long schemeId;

    private static int nextSort = 1;

    private void ensureTaxonomy() {
        if (typeId == null) {
            examId = taxonomyAdminService
                    .createExam(new ExamUpsertRequest("P6TEST", "P6测试考试", null, null))
                    .getId();
            schemeId = taxonomyAdminService
                    .createScheme(new SchemeUpsertRequest(examId, "P6-STD", "P6标准", null, null, null))
                    .getId();
            typeId = taxonomyAdminService
                    .createQuestionType(new QuestionTypeUpsertRequest(
                            "SINGLE_CHOICE_P6", "单选", Map.of("correctKeys", List.of("A-D")), "RULE_CHOICE", null, null))
                    .getId();
            kpId = treeService
                    .createNode(new NodeUpsertRequest(null, "SUBJECT", "P6学科", null, null, null, null, null))
                    .getId();
        }
    }

    /** 发布带主知识点的单选题（correctKey 即正确选项）。 */
    private Long publishQuestion(String stem, String correctKey, Long targetPaper) {
        ensureTaxonomy();
        var q = entryFacade.create(new QuestionUpsertRequest(
                "REAL_EXAM",
                null,
                typeId,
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
                kpId,
                null,
                null,
                null,
                null,
                null,
                null));
        entryFacade.setPublish(q.getId(), true);
        if (targetPaper != null) {
            paperAdminService.linkQuestion(
                    targetPaper, new PaperQuestionUpsertRequest(q.getId(), null, nextSort++, 2.5));
        }
        return q.getId();
    }

    /** 发布多选题（correctKeys 集合判分：子集 PARTIAL）。 */
    private Long publishMulti(Long targetPaper) {
        ensureTaxonomy();
        var multi = taxonomyAdminService.createQuestionType(new QuestionTypeUpsertRequest(
                "MULTI_P6", "多选", Map.of("correctKeys", List.of("A-D")), "RULE_CHOICE", null, null));
        var q = entryFacade.create(new QuestionUpsertRequest(
                "REAL_EXAM",
                null,
                multi.getId(),
                3,
                null,
                List.of(new ContentBlock.TextBlock("P6 多选")),
                "P6 多选",
                "raw",
                List.of(
                        new OptionBlock("A", List.of(new ContentBlock.TextBlock("甲")), 1, false),
                        new OptionBlock("B", List.of(new ContentBlock.TextBlock("乙")), 1, false),
                        new OptionBlock("C", List.of(new ContentBlock.TextBlock("丙")), 1, false),
                        new OptionBlock("D", List.of(new ContentBlock.TextBlock("丁")), 1, false)),
                Map.of("type", "choice", "correctKeys", List.of("A", "B")),
                null,
                true,
                null,
                kpId,
                null,
                null,
                null,
                null,
                null,
                null));
        entryFacade.setPublish(q.getId(), true);
        paperAdminService.linkQuestion(targetPaper, new PaperQuestionUpsertRequest(q.getId(), null, nextSort++, 2.5));
        return q.getId();
    }

    /** 发布主观题（无规则判分路线 → 交卷后 UNGRADED）。 */
    private Long publishSubjective(Long targetPaper) {
        ensureTaxonomy();
        var subj = taxonomyAdminService.createQuestionType(
                new QuestionTypeUpsertRequest("SUBJ_P6", "主观", null, "RULE_SUBJECTIVE", null, null));
        var q = entryFacade.create(new QuestionUpsertRequest(
                "REAL_EXAM",
                null,
                subj.getId(),
                3,
                null,
                List.of(new ContentBlock.TextBlock("P6 主观题：简述过程")),
                "P6 主观题",
                "raw",
                null,
                Map.of("type", "subjective", "reference", "要点"),
                null,
                true,
                null,
                kpId,
                null,
                null,
                null,
                null,
                null,
                null));
        entryFacade.setPublish(q.getId(), true);
        paperAdminService.linkQuestion(targetPaper, new PaperQuestionUpsertRequest(q.getId(), null, nextSort++, 2.5));
        return q.getId();
    }

    private Long newPaper() {
        ensureTaxonomy();
        var paper = paperAdminService.create(
                new PaperUpsertRequest(examId, schemeId, null, 2026, "P6卷-" + nextSort, null, null));
        paperAdminService.addSection(paper.getId(), new SectionUpsertRequest(1, "一、单选题", typeId, null));
        return paper.getId();
    }

    private Map<String, Object> answerAndSubmit(Long userId, Long paperId, String firstAnswer) {
        var created = sessionService.create(
                userId, new PracticeSessionService.CreateRequest("PAPER", paperId, null, null, null, false, null));
        Long sessionId = (Long) created.get("sessionId");
        var detail = sessionService.detail(userId, sessionId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) detail.get("questions");
        sessionService.start(userId, sessionId);
        for (Map<String, Object> q : questions) {
            Long instanceId = (Long) q.get("instanceId");
            String ans = q.equals(questions.get(0)) ? firstAnswer : "B";
            sessionService.saveAnswer(
                    userId, sessionId, new PracticeSessionService.SaveAnswerRequest(instanceId, ans, 1000, null));
        }
        return sessionService.submit(userId, sessionId);
    }

    private Map<String, Object> entryRow(Long userId, Long questionId) {
        return jdbc.queryForMap("SELECT * FROM wb_entry WHERE user_id = ? AND question_id = ?", userId, questionId);
    }

    @Test
    void wrongBookClosedLoopWithSm2MasteryAndRegression() {
        Long paperBoth = newPaper();
        Long q1 = publishQuestion("P6 错题目标题", "B", paperBoth);
        Long q2 = publishQuestion("P6 干扰题", "B", paperBoth);
        Long paperSolo = newPaper();
        paperAdminService.linkQuestion(paperSolo, new PaperQuestionUpsertRequest(q1, null, 1, 2.5));

        // 1) 首考：q1 错（答 C）、q2 对
        var submitted = answerAndSubmit(USER_LOOP, paperBoth, "C");
        assertThat(submitted.get("wrong")).isEqualTo(1);
        assertThat(submitted.get("correct")).isEqualTo(1);

        // 错题建档：q1 有档案，q2（新做对）无档案
        Map<String, Object> e1 = entryRow(USER_LOOP, q1);
        assertThat(e1.get("wrong_count")).isEqualTo(1);
        assertThat(e1.get("consecutive_wrong")).isEqualTo(1);
        assertThat(e1.get("status")).isEqualTo("UNMASTERED");
        assertThat(((Number) e1.get("sm_repetitions")).intValue()).isZero();
        assertThat(((Number) e1.get("sm_interval")).intValue()).isEqualTo(1);
        assertThat(wrongBook.list(USER_LOOP, null, null, null, 1, 50)).hasSize(1);
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM wb_entry WHERE user_id = ? AND question_id = ?",
                        Long.class,
                        USER_LOOP,
                        q2))
                .isZero();

        // 新错题 next_review = 明天 → 今日队列为空（当日不重做）
        assertThat(wrongBook.todayReview(USER_LOOP)).isEmpty();

        // 2) 次日到期 → 进入今日待复习
        jdbc.update(
                "UPDATE wb_entry SET next_review_at = DATE_SUB(NOW(3), INTERVAL 1 MINUTE) "
                        + "WHERE user_id = ? AND question_id = ?",
                USER_LOOP,
                q1);
        List<Map<String, Object>> due = wrongBook.todayReview(USER_LOOP);
        assertThat(due).hasSize(1);
        assertThat(((Number) due.get(0).get("question_id")).longValue()).isEqualTo(q1);

        // 3) 复习 3 连对（CORRECT→quality 4）：reps 1/2/3，间隔 1/3，第三次 MASTERED
        answerAndSubmit(USER_LOOP, paperSolo, "B");
        Map<String, Object> after1 = entryRow(USER_LOOP, q1);
        assertThat(((Number) after1.get("sm_repetitions")).intValue()).isEqualTo(1);
        assertThat(((Number) after1.get("sm_interval")).intValue()).isEqualTo(1);
        assertThat(((Number) after1.get("consecutive_wrong")).intValue()).isZero();

        answerAndSubmit(USER_LOOP, paperSolo, "B");
        assertThat(((Number) entryRow(USER_LOOP, q1).get("sm_interval")).intValue())
                .isEqualTo(3);

        answerAndSubmit(USER_LOOP, paperSolo, "B");
        Map<String, Object> mastered = entryRow(USER_LOOP, q1);
        assertThat(mastered.get("status")).isEqualTo("MASTERED");
        assertThat(((Number) mastered.get("sm_repetitions")).intValue()).isEqualTo(3);
        assertThat(((Number) mastered.get("sm_interval")).intValue()).isEqualTo(7);
        // MASTERED 不再进入待复习队列
        assertThat(wrongBook.todayReview(USER_LOOP)).isEmpty();

        // 4) 已掌握再错 → 回归：UNMASTERED、reps 清零、明天再见
        answerAndSubmit(USER_LOOP, paperSolo, "C");
        Map<String, Object> regressed = entryRow(USER_LOOP, q1);
        assertThat(regressed.get("status")).isEqualTo("UNMASTERED");
        assertThat(((Number) regressed.get("sm_repetitions")).intValue()).isZero();
        assertThat(((Number) regressed.get("sm_interval")).intValue()).isEqualTo(1);
        assertThat(((Number) regressed.get("wrong_count")).intValue()).isEqualTo(2);

        // 5) SM-2 日志链：1 错建档 + 3 对 + 1 错回归 = 5 条，间隔轨迹 1→3→7→1
        List<Map<String, Object>> logs = jdbc.queryForList(
                "SELECT quality, interval_before, interval_after FROM wb_review_log "
                        + "WHERE entry_id = ? ORDER BY id",
                e1.get("id"));
        assertThat(logs).hasSize(5);
        assertThat(((Number) logs.get(2).get("interval_after")).intValue()).isEqualTo(3);
        assertThat(((Number) logs.get(3).get("interval_after")).intValue()).isEqualTo(7);
        assertThat(((Number) logs.get(4).get("quality")).intValue()).isEqualTo(1);

        // 6) 对账：pf_daily_stat = 2+1+1+1+1 = 6 题 4 对；pf_kp_mastery sample=6 correct=4
        Map<String, Object> daily = jdbc.queryForMap(
                "SELECT questions_count, correct_count FROM pf_daily_stat WHERE user_id = ?", USER_LOOP);
        assertThat(((Number) daily.get("questions_count")).intValue()).isEqualTo(6);
        assertThat(((Number) daily.get("correct_count")).intValue()).isEqualTo(4);
        Map<String, Object> mastery = jdbc.queryForMap(
                "SELECT sample_count, correct_count, mastery_display, mastery_raw, components "
                        + "FROM pf_kp_mastery WHERE user_id = ? AND kp_node_id = ?",
                USER_LOOP,
                kpId);
        assertThat(((Number) mastery.get("sample_count")).intValue()).isEqualTo(6);
        assertThat(((Number) mastery.get("correct_count")).intValue()).isEqualTo(4);
        // P10 v2：多因子公式（4/6 对、无提示、近期混合）——断言语义而非固定值
        assertThat(((Number) mastery.get("mastery_display")).intValue()).isBetween(0, 100);
        assertThat(((Number) mastery.get("mastery_raw")).doubleValue()).isBetween(0.0, 1.0);
        assertThat(String.valueOf(mastery.get("components"))).contains("recentAcc");

        // 7) statsOverview 与明细一致
        var overview = wrongBook.statsOverview(USER_LOOP);
        assertThat(((Number) overview.get("totalQuestions")).longValue()).isEqualTo(6);
        assertThat(((Number) overview.get("totalCorrect")).longValue()).isEqualTo(4);
        assertThat((Double) overview.get("accuracy")).isCloseTo(4.0 / 6.0, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(((Number) overview.get("wrongEntries")).longValue()).isEqualTo(1);
        assertThat(((Number) overview.get("unmasteredCount")).longValue()).isEqualTo(1);
        assertThat((List<?>) overview.get("recentDaily")).hasSize(1);
        assertThat((List<?>) overview.get("masteryWeak")).isNotEmpty();

        // 8) 错误类型自评 + 筛选
        wrongBook.updateErrorTypes(USER_LOOP, q1, List.of("概念混淆", "计算失误"));
        assertThat(wrongBook.list(USER_LOOP, null, "概念混淆", null, 1, 50)).hasSize(1);
        assertThat(wrongBook.list(USER_LOOP, null, "审题失误", null, 1, 50)).isEmpty();
        assertThat(wrongBook.list(USER_LOOP, "MASTERED", null, null, 1, 50)).isEmpty();
        assertThat(wrongBook.list(USER_LOOP, "UNMASTERED", null, null, 1, 50)).hasSize(1);

        // 9) 隔离：他人不可见、不可改
        assertThat(wrongBook.list(USER_OTHER, null, null, null, 1, 50)).isEmpty();
        assertThat(wrongBook.todayReview(USER_OTHER)).isEmpty();
        assertThatThrownBy(() -> wrongBook.updateErrorTypes(USER_OTHER, q1, List.of("偷改")))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void reviewSessionDetailWeaknessFavoritesAndMockHistory() {
        Long paperA = newPaper();
        Long q1 = publishQuestion("P6 重练目标题", "B", paperA);
        Long q2 = publishQuestion("P6 重练干扰题", "B", paperA);

        // 两题各错一次建档（q2 单独卷）
        answerAndSubmit(USER_ENTRY, paperA, "C"); // q1 错（q2 对）
        Long paperB = newPaper();
        paperAdminService.linkQuestion(paperB, new PaperQuestionUpsertRequest(q2, null, 1, 2.5));
        answerAndSubmit(USER_ENTRY, paperB, "C"); // q2 错
        assertThat(wrongBook.list(USER_ENTRY, null, null, null, 1, 50)).hasSize(2);

        // 高频错题榜（FREQ 排序可用）
        var freq = wrongBook.list(USER_ENTRY, null, null, "FREQ", 1, 50);
        assertThat(freq).hasSize(2);

        // 显式题集错题重练 → WRONGBOOK 会话；非本人档案题被拒绝
        var review = wrongBook.reviewSession(USER_ENTRY, List.of(q1), null, null);
        Long reviewSessionId = (Long) review.get("sessionId");
        assertThat(review.get("questionCount")).isEqualTo(1);
        assertThatThrownBy(() -> wrongBook.reviewSession(USER_ENTRY, List.of(999999L), null, null))
                .isInstanceOf(ApiException.class);

        // 完成复习会话（做对）→ SM-2 推进 reps=1（重练回写闭环）
        var detail = sessionService.detail(USER_ENTRY, reviewSessionId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rq = (List<Map<String, Object>>) detail.get("questions");
        sessionService.start(USER_ENTRY, reviewSessionId);
        sessionService.saveAnswer(
                USER_ENTRY,
                reviewSessionId,
                new PracticeSessionService.SaveAnswerRequest((Long) rq.get(0).get("instanceId"), "B", 900, null));
        sessionService.submit(USER_ENTRY, reviewSessionId);
        assertThat(((Number) entryRow(USER_ENTRY, q1).get("sm_repetitions")).intValue())
                .isEqualTo(1);

        // 今日队列模式：到期后建会话（q2 到期）
        jdbc.update(
                "UPDATE wb_entry SET next_review_at = DATE_SUB(NOW(3), INTERVAL 1 MINUTE) "
                        + "WHERE user_id = ? AND question_id = ?",
                USER_ENTRY,
                q2);
        var todaySession = wrongBook.reviewSession(USER_ENTRY, null, null, null);
        assertThat(todaySession.get("questionCount")).isEqualTo(1);

        // 错题详情：档案 + 复习日志 + 重做记录 + 相似题占位
        var d = wrongBook.detail(USER_ENTRY, q1);
        assertThat(d.get("sm_repetitions")).isNotNull();
        assertThat((List<?>) d.get("reviewLogs")).isNotEmpty();
        assertThat((List<?>) d.get("redoAttempts")).isNotEmpty();
        assertThat(d.get("similarAvailable")).isEqualTo(true);
        assertThatThrownBy(() -> wrongBook.detail(USER_OTHER, q1)).isInstanceOf(ApiException.class);

        // 薄弱点规则版：有画像数据 → WEAKNESS 会话（覆盖两题）；无数据用户明确报错（不伪造）
        var weakness = wrongBook.weaknessSession(USER_ENTRY, 3, 15);
        // 共享库下同 KP 可能有其他测试发布的题——断言语义：覆盖本人两道错题（>=2）
        assertThat((Integer) weakness.get("questionCount")).isGreaterThanOrEqualTo(2);
        assertThatThrownBy(() -> wrongBook.weaknessSession(USER_OTHER, 3, 15)).isInstanceOf(ApiException.class);

        // 收藏训练：收藏 q1 → FAVORITE 会话；空收藏报错
        favoriteService.toggle(USER_ENTRY, q1, null);
        var fav = wrongBook.favoriteSession(USER_ENTRY, null, null);
        assertThat(fav.get("questionCount")).isEqualTo(1);
        assertThatThrownBy(() -> wrongBook.favoriteSession(USER_OTHER, null, null))
                .isInstanceOf(ApiException.class);

        // 模考历史：RANDOM+config.mode=MOCK 会话入列，普通会话不入
        sessionService.createFromIds(USER_ENTRY, "RANDOM", List.of(q1), Map.of("mode", "MOCK", "blueprintId", 7L));
        var history = wrongBook.mockHistory(USER_ENTRY, 1, 20);
        assertThat(history).hasSize(1);
        assertThat(String.valueOf(history.get(0).get("blueprint_id"))).isEqualTo("7");
        assertThat(wrongBook.mockHistory(USER_OTHER, 1, 20)).isEmpty();
    }

    @Test
    void countingRuleForCorrectPartialAndUngraded() {
        // 统计口径（P6 验收）：questions=全部判分题；correct=仅 CORRECT；PARTIAL/UNGRADED 计做不计对
        Long paper = newPaper();
        publishQuestion("口径-单选对", "B", paper);
        Long multi = publishMulti(paper);
        publishSubjective(paper);

        var created = sessionService.create(
                USER_COUNT, new PracticeSessionService.CreateRequest("PAPER", paper, null, null, null, false, null));
        Long sessionId = (Long) created.get("sessionId");
        assertThat(created.get("questionCount")).isEqualTo(3);
        var detail = sessionService.detail(USER_COUNT, sessionId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> qs = (List<Map<String, Object>>) detail.get("questions");
        sessionService.start(USER_COUNT, sessionId);
        // q1 单选对；q2 多选部分对（正确 AB 只答 A）；q3 主观不答
        sessionService.saveAnswer(
                USER_COUNT,
                sessionId,
                new PracticeSessionService.SaveAnswerRequest((Long) qs.get(0).get("instanceId"), "B", 500, null));
        sessionService.saveAnswer(
                USER_COUNT,
                sessionId,
                new PracticeSessionService.SaveAnswerRequest((Long) qs.get(1).get("instanceId"), "[\"A\"]", 500, null));
        var submitted = sessionService.submit(USER_COUNT, sessionId);
        assertThat(submitted.get("correct")).isEqualTo(1);
        assertThat(submitted.get("wrong")).isEqualTo(1);
        assertThat(submitted.get("ungraded")).isEqualTo(1);

        Map<String, Object> daily = jdbc.queryForMap(
                "SELECT questions_count, correct_count FROM pf_daily_stat WHERE user_id = ?", USER_COUNT);
        assertThat(((Number) daily.get("questions_count")).intValue()).isEqualTo(3);
        assertThat(((Number) daily.get("correct_count")).intValue()).isEqualTo(1);

        // PARTIAL 不算掌握贡献：多选题保守建档为错题
        assertThat(((Number) entryRow(USER_COUNT, multi).get("wrong_count")).intValue())
                .isEqualTo(1);
        // 主观题 UNGRADED 不建错题档案（未判分 ≠ 做错）
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM wb_entry WHERE user_id = ? AND question_id IN "
                                + "(SELECT question_id FROM pr_question_instance WHERE session_id = ? "
                                + "AND display_order = 3)",
                        Long.class,
                        USER_COUNT,
                        sessionId))
                .isZero();
    }
}
