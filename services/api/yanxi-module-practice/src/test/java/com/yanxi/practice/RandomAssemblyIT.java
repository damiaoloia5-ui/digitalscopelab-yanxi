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
import com.yanxi.practice.internal.service.MockAssemblyService;
import com.yanxi.practice.internal.service.PracticeSessionService;
import com.yanxi.practice.internal.service.RandomTrainingService;
import com.yanxi.practice.internal.service.SelectionEngine;
import com.yanxi.question.api.QuestionApi;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest;
import com.yanxi.question.internal.model.ContentBlock;
import com.yanxi.question.internal.model.OptionBlock;
import com.yanxi.question.internal.service.QuestionEntryFacade;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeUpsertRequest;
import com.yanxi.taxonomy.internal.service.KnowledgeTreeService;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/**
 * P5 集成测试（指令 §30/§34）：Seed 确定性 / 冷却 / 蓝图约束 / UNSATISFIABLE /
 * Feedback Policy / Reveal 安全 / Paper 模式回归（原序不变）/ qb_question 不被随机修改（§32）。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = "spring.flyway.locations=classpath:db/migration-taxonomy,"
                + "classpath:db/migration-question,classpath:db/migration-ingest,classpath:db/migration-practice,"
                + "classpath:db/migration-grading")
class RandomAssemblyIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private RandomTrainingService randomService;

    @Autowired
    private SelectionEngine selectionEngine;

    @Autowired
    private MockAssemblyService assemblyService;

    @Autowired
    private PracticeSessionService sessionService;

    @Autowired
    private TaxonomyAdminService taxonomyAdminService;

    @Autowired
    private KnowledgeTreeService treeService;

    @Autowired
    private QuestionEntryFacade entryFacade;

    @Autowired
    private QuestionApi questionApi;

    @Autowired
    private JdbcTemplate jdbc;

    private static boolean seeded;

    private static Long typeId;

    private static Long schemeId;

    private static Long subjectId;

    private static Long kpA;

    private static Long kpB;

    private static final Long USER = 8001L;

    @Test
    void randomSeedReproducibilityAndSafety() {
        seed();
        // Seed 确定性：同 pool+config+seed → 同结果；不同 seed → （大概率）不同
        var req1 = req(10L);
        var req2 = req(10L);
        var r1 = randomService.createSession(USER, req1);
        var r2 = randomService.createSession(USER, req2);
        assertThat(r1.get("seed")).isEqualTo(10L).isEqualTo(r2.get("seed"));
        List<Long> ids1 = sessionQuestionIds(r1);
        List<Long> ids2 = sessionQuestionIds(r2);
        assertThat(ids1).containsExactlyElementsOf(ids2); // 复现
        var r3 = randomService.createSession(USER, req(999L));
        assertThat(sessionQuestionIds(r3)).isNotEqualTo(ids1); // 不同 seed 不同

        // §32：随机不改 qb_question——内容 hash 前后一致
        String before = contentHash();
        randomService.createSession(USER, req(77L));
        randomService.createSession(USER, req(88L));
        assertThat(contentHash()).isEqualTo(before);

        // 题序乱序：shuffleOrder=true 时不等于 ID 升序（10 题、两 KP 混合，确定性 seed 下验证一次）
        var shuffled = randomService.createSession(
                USER,
                new RandomTrainingService.RandomRequest(
                        schemeId, subjectId, null, null, null, null, null, null, 10, "UNIFORM", true, false, null, null,
                        null, 4242L));
        List<Long> shuffledIds = sessionQuestionIds(shuffled);
        List<Long> sorted = new java.util.ArrayList<>(shuffledIds);
        java.util.Collections.sort(sorted);
        // 10 元素完全等于升序的概率极小（1/10!）；如相等换一个 seed 再验
        if (shuffledIds.equals(sorted)) {
            var alt = randomService.createSession(
                    USER,
                    new RandomTrainingService.RandomRequest(
                            schemeId, subjectId, null, null, null, null, null, null, 10, "UNIFORM", true, false, null,
                            null, null, 9191L));
            assertThat(sessionQuestionIds(alt)).isNotEqualTo(sorted);
        }

        // 安全洗牌：shuffleOptions=true → 实例带 option_permutation（人工 allowed 题）
        var withShuffle = randomService.createSession(
                USER,
                new RandomTrainingService.RandomRequest(
                        schemeId, null, null, null, null, null, null, null, 3, "UNIFORM", true, true, null, null, null,
                        5555L));
        Long sid = (Long) withShuffle.get("sessionId");
        Integer perms = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pr_question_instance WHERE session_id = ? AND option_permutation IS NOT NULL",
                Integer.class,
                sid);
        assertThat(perms).isGreaterThan(0); // allowed 题至少部分被洗
    }

    @Test
    void cooldownExcludesRecent() {
        seed();
        // USER_COOL 做 kpA 第一题并交卷 → 冷却 30 天应排除该题
        Long target = questionApi
                .selectByFilter(new QuestionApi.PracticeFilter(
                        schemeId, List.of(kpA), null, null, null, null, null, null, 10, "ASC"))
                .get(0);
        var s = sessionService.createFromIds(9002L, "RANDOM", List.of(target), Map.of("feedbackPolicy", "IMMEDIATE"));
        Long sid = (Long) s.get("sessionId");
        sessionService.start(9002L, sid);
        var inst = jdbc.queryForObject("SELECT id FROM pr_question_instance WHERE session_id = ?", Long.class, sid);
        sessionService.saveAnswer(9002L, sid, new PracticeSessionService.SaveAnswerRequest(inst, "A", 100, "cd-1"));
        sessionService.submit(9002L, sid);
        // 冷却选择：30 天 → 排除 target
        var result = selectionEngine.select(
                9002L,
                new SelectionEngine.SelectionConfig(
                        new QuestionApi.PracticeFilter(
                                schemeId, List.of(kpA), null, null, null, null, null, null, 50, "ASC"),
                        10,
                        SelectionEngine.Strategy.UNIFORM,
                        false,
                        false,
                        30,
                        null));
        assertThat(result.selectedIds()).doesNotContain(target);
        // 无冷却 → 可再出现
        var noCooldown = selectionEngine.select(
                9002L,
                new SelectionEngine.SelectionConfig(
                        new QuestionApi.PracticeFilter(
                                schemeId, List.of(kpA), null, null, null, null, null, null, 50, "ASC"),
                        10,
                        SelectionEngine.Strategy.UNIFORM,
                        false,
                        false,
                        null,
                        null));
        assertThat(noCooldown.selectedIds()).contains(target);
    }

    @Test
    void blueprintAssemblyAndUnsatisfiable() {
        seed();
        // 建蓝图：单选 4 题两学科各 2，每题 2 分
        Long blueprintId = System.currentTimeMillis();
        String bp = "{\"sections\":[{\"code\":\"CHOICE\",\"questionTypeId\":" + typeId
                + ",\"count\":4,\"scoreEach\":2,\"disciplineRatio\":{\"" + kpA + "\":0.5,\"" + kpB + "\":0.5}}],"
                + "\"totalScore\":8}";
        jdbc.update(
                "INSERT INTO tax_exam_blueprint (id, scheme_version_id, name, blueprint, status, created_at, updated_at) "
                        + "VALUES (?, (SELECT current_version_id FROM tax_exam_scheme WHERE id = ?), 'P5测试蓝图', ?, 'ACTIVE', NOW(3), NOW(3))",
                blueprintId,
                schemeId,
                bp);
        var result = assemblyService.assemble(blueprintId, USER, 42L, null, null);
        assertThat(result.questionIds()).hasSize(4);
        assertThat(result.totalScore()).isEqualTo(8.0);
        // 不可满足：count 超过库容
        Long badBp = System.currentTimeMillis() + 1;
        String bad = "{\"sections\":[{\"code\":\"CHOICE\",\"questionTypeId\":" + typeId
                + ",\"count\":999,\"scoreEach\":2,\"disciplineRatio\":{\"" + kpA + "\":1.0}}]}";
        jdbc.update(
                "INSERT INTO tax_exam_blueprint (id, scheme_version_id, name, blueprint, status, created_at, updated_at) "
                        + "VALUES (?, (SELECT current_version_id FROM tax_exam_scheme WHERE id = ?), '坏蓝图', ?, 'ACTIVE', NOW(3), NOW(3))",
                badBp,
                schemeId,
                bad);
        assertThatThrownBy(() -> assemblyService.assemble(badBp, USER, null, null, null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("ASSEMBLY_CONSTRAINT_UNSATISFIABLE");
    }

    @Test
    void feedbackPolicyControlsReveal() {
        seed();
        // AFTER_SUBMIT：未交卷 reveal 拒绝
        var s1 = randomService.createSession(
                USER,
                new RandomTrainingService.RandomRequest(
                        schemeId,
                        kpA,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        2,
                        "UNIFORM",
                        false,
                        false,
                        null,
                        "AFTER_SUBMIT",
                        null,
                        31L));
        Long sid1 = (Long) s1.get("sessionId");
        sessionService.start(USER, sid1);
        assertThatThrownBy(() -> sessionService.reveal(USER, sid1, 1))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("交卷后反馈");
        // IMMEDIATE：作答后可 reveal（含正确答案）
        var s2 = randomService.createSession(
                USER,
                new RandomTrainingService.RandomRequest(
                        schemeId,
                        kpA,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        2,
                        "UNIFORM",
                        false,
                        false,
                        null,
                        "IMMEDIATE",
                        null,
                        32L));
        Long sid2 = (Long) s2.get("sessionId");
        sessionService.start(USER, sid2);
        var rv = sessionService.reveal(USER, sid2, 1);
        assertThat(rv.get("correctAnswer")).isNotNull();
    }

    @Test
    void paperModeRegressionKeepsOriginalOrder() {
        seed();
        // Paper 模式（P3 create PAPER）不洗牌不乱序——回归红线 §22
        var questions = questionApi.selectByFilter(
                new QuestionApi.PracticeFilter(schemeId, null, null, null, null, null, null, null, 10, "ASC"));
        var created = sessionService.createFromIds(
                USER, "SPECIAL", questions, Map.of("mode", "SPECIAL", "feedbackPolicy", "IMMEDIATE"));
        Long sid = (Long) created.get("sessionId");
        List<Long> ids = sessionQuestionIds(created);
        List<Long> sorted = new java.util.ArrayList<>(ids);
        java.util.Collections.sort(sorted);
        assertThat(ids).isEqualTo(sorted); // 原序
        Integer perms = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pr_question_instance WHERE session_id = ? AND option_permutation IS NOT NULL",
                Integer.class,
                sid);
        assertThat(perms).isZero(); // 无洗牌
    }

    // ---------- helpers ----------

    private RandomTrainingService.RandomRequest req(Long seed) {
        return new RandomTrainingService.RandomRequest(
                schemeId, subjectId, null, null, null, null, null, null, 10, "UNIFORM", true, false, null, null, null,
                seed);
    }

    @SuppressWarnings("unchecked")
    private List<Long> sessionQuestionIds(Map<String, Object> created) {
        Long sid = (Long) created.get("sessionId");
        return jdbc.queryForList(
                "SELECT question_id FROM pr_question_instance WHERE session_id = ? ORDER BY display_order",
                Long.class,
                sid);
    }

    private String contentHash() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT q.id, q.stem_text, c.options FROM qb_question q LEFT JOIN qb_question_content c ON c.question_id = q.id ORDER BY q.id");
        StringBuilder sb = new StringBuilder();
        for (Map<String, Object> r : rows) {
            sb.append(r.get("id"))
                    .append(':')
                    .append(r.get("stem_text"))
                    .append(':')
                    .append(r.get("options"))
                    .append(';');
        }
        return String.valueOf(sb.toString().hashCode());
    }

    private void seed() {
        if (seeded) {
            return;
        }
        seeded = true;
        var exam = taxonomyAdminService.createExam(new ExamUpsertRequest("P5T", "P5测试", null, null));
        var scheme = taxonomyAdminService.createScheme(
                new SchemeUpsertRequest(exam.getId(), "P5-STD", "P5方案", null, null, null));
        schemeId = scheme.getId();
        var v = taxonomyAdminService.createVersion(
                schemeId,
                new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeVersionUpsertRequest(
                        "v1", 2020, 2030, null, null));
        jdbc.update("UPDATE tax_exam_scheme SET current_version_id = ? WHERE id = ?", v.getId(), schemeId);
        typeId = taxonomyAdminService
                .createQuestionType(new QuestionTypeUpsertRequest(
                        "SINGLE_P5", "单选", Map.of("correctKeys", List.of("A")), "RULE_CHOICE", null, null))
                .getId();
        subjectId = treeService
                .createNode(new NodeUpsertRequest(null, "SUBJECT", "P5学科", null, null, null, null, null))
                .getId();
        Long disc = treeService
                .createNode(new NodeUpsertRequest(subjectId, "DISCIPLINE", "P5学", null, null, null, null, null))
                .getId();
        Long chA = treeService
                .createNode(new NodeUpsertRequest(disc, "CHAPTER", "章A", null, null, null, null, null))
                .getId();
        Long chB = treeService
                .createNode(new NodeUpsertRequest(disc, "CHAPTER", "章B", null, null, null, null, null))
                .getId();
        kpA = treeService
                .createNode(new NodeUpsertRequest(chA, "KNOWLEDGE_POINT", "kpA", null, null, null, null, null))
                .getId();
        kpB = treeService
                .createNode(new NodeUpsertRequest(chB, "KNOWLEDGE_POINT", "kpB", null, null, null, null, null))
                .getId();
        taxonomyAdminService.setScope(
                v.getId(), new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ScopeSetRequest(List.of(subjectId)));
        // 12 题：6 挂 kpA 6 挂 kpB；option_shuffle_allowed=true（普通选项题——SAFE）
        for (int i = 0; i < 12; i++) {
            Long kp = i % 2 == 0 ? kpA : kpB;
            publish("P5题" + i, i % 4, kp, 2020 + i, 3, true);
        }
        // 2 题 FORBIDDEN 特征（"以上都正确"）
        publish("P5危险题A", 0, kpA, 2022, 3, true, "以上都正确");
        publish("P5危险题B", 1, kpB, 2023, 3, true, "从小到大排列");
    }

    private void publish(String stem, int correctIdx, Long kpId, int year, int difficulty, boolean shuffleAllowed) {
        publish(stem, correctIdx, kpId, year, difficulty, shuffleAllowed, null);
    }

    private void publish(
            String stem,
            int correctIdx,
            Long kpId,
            int year,
            int difficulty,
            boolean shuffleAllowed,
            String dangerousOption) {
        String correct = String.valueOf((char) ('A' + correctIdx));
        var q = entryFacade.create(new QuestionUpsertRequest(
                "REAL_EXAM",
                null,
                typeId,
                difficulty,
                null,
                List.of(new ContentBlock.TextBlock(stem)),
                stem,
                "raw",
                List.of(
                        new OptionBlock(
                                "A",
                                List.of(new ContentBlock.TextBlock(dangerousOption != null ? dangerousOption : "选项甲")),
                                1,
                                false),
                        new OptionBlock("B", List.of(new ContentBlock.TextBlock("选项乙")), 1, false),
                        new OptionBlock("C", List.of(new ContentBlock.TextBlock("选项丙")), 1, false),
                        new OptionBlock("D", List.of(new ContentBlock.TextBlock("选项丁")), 1, false)),
                Map.of("type", "choice", "correctKeys", List.of(correct)),
                null,
                shuffleAllowed,
                null,
                kpId,
                null,
                null,
                null,
                null,
                null,
                null));
        entryFacade.setPublish(q.getId(), true);
        long paperId = System.nanoTime();
        jdbc.update(
                "INSERT INTO qb_paper (id, uuid, exam_id, scheme_id, year, name, structure_confirmed, status, created_at, updated_at) "
                        + "VALUES (?, UUID(), (SELECT exam_id FROM tax_exam_scheme WHERE id = ?), ?, ?, 'P5卷', 0, 'ACTIVE', NOW(3), NOW(3))",
                paperId,
                schemeId,
                schemeId,
                year);
        jdbc.update(
                "INSERT INTO qb_paper_question (id, paper_id, question_id, sort_order, score, created_at, updated_at) "
                        + "VALUES (?, ?, ?, 1, 2.0, NOW(3), NOW(3))",
                System.nanoTime(),
                paperId,
                q.getId());
    }
}
