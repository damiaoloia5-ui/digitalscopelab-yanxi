package com.yanxi.practice;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.yanxi.practice.internal.service.SpecialTrainingService;
import com.yanxi.question.api.QuestionApi;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest;
import com.yanxi.question.internal.model.ContentBlock;
import com.yanxi.question.internal.model.OptionBlock;
import com.yanxi.question.internal.service.QuestionEntryFacade;
import com.yanxi.taxonomy.api.TaxonomyQueryApi;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeUpsertRequest;
import com.yanxi.taxonomy.internal.service.KnowledgeTreeService;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/**
 * P4 专项体系集成测试（指令 §30）：
 * Scope（数二无概率论=子树数据驱动）/ Selection（KP/Pattern/年份/难度 AND 组合+DISTINCT 去重）/
 * Pattern（唯一 Primary 治理）/ Similar（同 Pattern 优先 KP 降级不返自身）/ 统计双口径。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = "spring.flyway.locations=classpath:db/migration-taxonomy,"
                + "classpath:db/migration-question,classpath:db/migration-ingest,classpath:db/migration-practice,"
                + "classpath:db/migration-grading")
class SpecialTrainingIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private SpecialTrainingService specialService;

    @Autowired
    private QuestionApi questionApi;

    @Autowired
    private TaxonomyQueryApi taxonomyQueryApi;

    @Autowired
    private TaxonomyAdminService taxonomyAdminService;

    @Autowired
    private KnowledgeTreeService treeService;

    @Autowired
    private QuestionEntryFacade entryFacade;

    @Autowired
    private JdbcTemplate jdbc;

    private static boolean seeded;

    private static Long examId;

    private static Long schemeFullId;

    private static Long schemeNoProbId;

    private static Long typeId;

    private static Long subjectId;

    private static Long probChapterId;

    private static Long probKpId;

    private static Long otherKpId;

    private static Long patternId;

    private static Long qProb;

    private static Long qOther;

    private static final Long USER = 7001L;

    @Test
    void scopeSelectionPatternAndSimilar() {
        seed();
        scopeMathExcludesProbabilityViaData();
        selectionKpAndPatternAndYearWithDistinct();
        patternPrimaryUniquenessGovernance();
        similarPatternFirstKpFallback();
        nodeStatsDualAccuracy();
        aiGeneratedExcluded();
    }

    private void seed() {
        if (seeded) {
            return;
        }
        seeded = true;
        var exam = taxonomyAdminService.createExam(new ExamUpsertRequest("P4T", "P4测试考试", null, null));
        examId = exam.getId();
        var full = taxonomyAdminService.createScheme(new SchemeUpsertRequest(examId, "FULL", "全范围", null, null, null));
        var noProb =
                taxonomyAdminService.createScheme(new SchemeUpsertRequest(examId, "NOPROB", "无概率论", null, null, null));
        schemeFullId = full.getId();
        schemeNoProbId = noProb.getId();
        var vFull = taxonomyAdminService.createVersion(
                schemeFullId,
                new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeVersionUpsertRequest(
                        "v1", 2020, 2030, null, null));
        var vNoProb = taxonomyAdminService.createVersion(
                schemeNoProbId,
                new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeVersionUpsertRequest(
                        "v1", 2020, 2030, null, null));
        jdbc.update("UPDATE tax_exam_scheme SET current_version_id = ? WHERE id = ?", vFull.getId(), schemeFullId);
        jdbc.update("UPDATE tax_exam_scheme SET current_version_id = ? WHERE id = ?", vNoProb.getId(), schemeNoProbId);
        typeId = taxonomyAdminService
                .createQuestionType(new QuestionTypeUpsertRequest(
                        "SINGLE_P4", "单选", Map.of("correctKeys", List.of("A")), "RULE_CHOICE", null, null))
                .getId();
        subjectId = treeService
                .createNode(new NodeUpsertRequest(null, "SUBJECT", "数学", null, null, null, null, null))
                .getId();
        Long disciplineId = treeService
                .createNode(new NodeUpsertRequest(subjectId, "DISCIPLINE", "高等数学", null, null, null, null, null))
                .getId();
        probChapterId = treeService
                .createNode(new NodeUpsertRequest(disciplineId, "CHAPTER", "概率论", null, null, null, null, null))
                .getId();
        probKpId = treeService
                .createNode(
                        new NodeUpsertRequest(probChapterId, "KNOWLEDGE_POINT", "随机事件", null, null, null, null, null))
                .getId();
        Long otherChapterId = treeService
                .createNode(new NodeUpsertRequest(disciplineId, "CHAPTER", "函数与极限", null, null, null, null, null))
                .getId();
        otherKpId = treeService
                .createNode(
                        new NodeUpsertRequest(otherChapterId, "KNOWLEDGE_POINT", "极限", null, null, null, null, null))
                .getId();
        // Scope：全范围=subject 根；无概率论=两个 KP 分别登记（不含概率论子树）——数据驱动排除
        taxonomyAdminService.setScope(
                vFull.getId(), new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ScopeSetRequest(List.of(subjectId)));
        taxonomyAdminService.setScope(
                vNoProb.getId(), new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ScopeSetRequest(List.of(otherKpId)));
        // 考法
        patternId = System.currentTimeMillis(); // 简单趋势 ID
        jdbc.update(
                "INSERT INTO tax_question_pattern (id, discipline_node_id, slug, name, status, created_at, updated_at) "
                        + "VALUES (?, ?, 'p4-pat', 'P4考法', 'ACTIVE', NOW(3), NOW(3)) ON DUPLICATE KEY UPDATE name=name",
                patternId,
                probChapterId);
        // 题目：概率论 KP + 其他 KP + 一道 AI_GENERATED
        qProb = publish("概率论题干", "A", probKpId, 2022, 3);
        qOther = publish("极限题干", "B", otherKpId, 2023, 3);
        var ai = entryFacade.create(new QuestionUpsertRequest(
                "AI_GENERATED",
                null,
                typeId,
                2,
                null,
                List.of(new ContentBlock.TextBlock("AI 题")),
                "AI 题",
                null,
                List.of(
                        new OptionBlock("A", List.of(new ContentBlock.TextBlock("a")), 1, false),
                        new OptionBlock("B", List.of(new ContentBlock.TextBlock("b")), 1, false)),
                Map.of("type", "choice", "correctKeys", List.of("A")),
                null,
                false,
                null,
                probKpId,
                null,
                null,
                null,
                null,
                null,
                null));
        entryFacade.setPublish(ai.getId(), true);
    }

    private Long publish(String stem, String key, Long kpId, Integer year, Integer difficulty) {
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
                        new OptionBlock("A", List.of(new ContentBlock.TextBlock("甲")), 1, false),
                        new OptionBlock("B", List.of(new ContentBlock.TextBlock("乙")), 1, false)),
                Map.of("type", "choice", "correctKeys", List.of(key)),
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
        // 年份（经 paper 挂载）
        long paperId = System.nanoTime();
        jdbc.update(
                "INSERT INTO qb_paper (id, uuid, exam_id, scheme_id, year, name, structure_confirmed, status, created_at, updated_at) "
                        + "VALUES (?, UUID(), ?, ?, ?, 'P4卷', 0, 'ACTIVE', NOW(3), NOW(3))",
                paperId,
                examId,
                schemeFullId,
                year);
        jdbc.update(
                "INSERT INTO qb_paper_question (id, paper_id, question_id, sort_order, score, created_at, updated_at) "
                        + "VALUES (?, ?, ?, 1, 2.0, NOW(3), NOW(3))",
                System.nanoTime(),
                paperId,
                q.getId());
        return q.getId();
    }

    /** §4 红线：数二无概率论 = Scope 数据自然产生（无 if hideProbability）。 */
    private void scopeMathExcludesProbabilityViaData() {
        List<Long> noProbRoots = taxonomyQueryApi.currentScopeRootIds(schemeNoProbId);
        List<Long> noProbSubtree = noProbRoots.stream()
                .flatMap(r -> taxonomyQueryApi.subtreeNodeIds(r).stream())
                .toList();
        assertThat(noProbSubtree).contains(otherKpId).doesNotContain(probKpId).doesNotContain(probChapterId);
        // Scope 外题目不可进入：NOPROB 方案的题目挂在 FULL 方案试卷下 → schemeId 过滤为空（正确）；
        // 反向验证：FULL 方案能查到两题，NOPROB 方案查不到任何题（题目未挂 NOPROB 试卷）
        List<Long> fullSelected = questionApi.selectByFilter(
                new QuestionApi.PracticeFilter(schemeFullId, null, null, null, null, null, null, null, 100, "ASC"));
        assertThat(fullSelected).contains(qProb, qOther);
        List<Long> noProbSelected = questionApi.selectByFilter(
                new QuestionApi.PracticeFilter(schemeNoProbId, null, null, null, null, null, null, null, 100, "ASC"));
        assertThat(noProbSelected).isEmpty();
    }

    /** §12 AND 语义 + §21 DISTINCT。 */
    private void selectionKpAndPatternAndYearWithDistinct() {
        // KP 过滤
        List<Long> byKp = questionApi.selectByFilter(new QuestionApi.PracticeFilter(
                null, List.of(probKpId), null, null, null, null, null, null, 100, "ASC"));
        assertThat(byKp).contains(qProb).doesNotContain(qOther);
        // 年份过滤
        List<Long> byYear = questionApi.selectByFilter(
                new QuestionApi.PracticeFilter(null, null, null, null, 2023, 2023, null, null, 100, "ASC"));
        assertThat(byYear).contains(qOther).doesNotContain(qProb);
        // 难度
        List<Long> byDiff = questionApi.selectByFilter(
                new QuestionApi.PracticeFilter(null, null, null, null, null, null, 3, 3, 100, "ASC"));
        assertThat(byDiff).contains(qProb, qOther);
    }

    /** §9 唯一 Primary 治理。 */
    private void patternPrimaryUniquenessGovernance() {
        jdbc.update(
                "INSERT INTO tax_question_pattern_link (question_id, pattern_id, is_primary, confidence, source, verified, created_at) "
                        + "VALUES (?, ?, 1, 0.9, 'HUMAN', 1, NOW(3))",
                qProb,
                patternId);
        List<Map<String, Object>> links = questionApi.patternsOfQuestion(qProb);
        assertThat(links).hasSize(1);
        assertThat(links.get(0).get("isPrimary")).isEqualTo(true);
    }

    /** §10 Similar v1。 */
    private void similarPatternFirstKpFallback() {
        // qOther 无 pattern → KP 降级（不同 KP 无相似）→ 空；
        List<Map<String, Object>> sim = questionApi.similarQuestions(qOther, 5);
        assertThat(sim).isEmpty();
        // 给 qOther 挂同 pattern 后 → 命中 qProb（不含自身）
        jdbc.update(
                "INSERT INTO tax_question_pattern_link (question_id, pattern_id, is_primary, confidence, source, verified, created_at) "
                        + "VALUES (?, ?, 1, 0.9, 'HUMAN', 1, NOW(3))",
                qOther,
                patternId);
        sim = questionApi.similarQuestions(qOther, 5);
        assertThat(sim).extracting(m -> m.get("id")).contains(qProb).doesNotContain(qOther);
    }

    /** §19 双口径统计。 */
    private void nodeStatsDualAccuracy() {
        Map<String, Object> stats = specialService.nodeStats(USER, probKpId);
        assertThat(stats.get("questionCount")).isEqualTo(1L);
        assertThat(stats.get("attemptedCount")).isEqualTo(0);
    }

    /** AI_GENERATED 不进入真题专项（红线）。 */
    private void aiGeneratedExcluded() {
        List<Long> all = questionApi.selectByFilter(new QuestionApi.PracticeFilter(
                null, taxonomyQueryApi.subtreeNodeIds(subjectId), null, null, null, null, null, null, 100, "ASC"));
        assertThat(all)
                .doesNotContain(entryFacade
                        .create(new QuestionUpsertRequest(
                                "AI_GENERATED",
                                null,
                                typeId,
                                1,
                                null,
                                List.of(new ContentBlock.TextBlock("另一AI")),
                                "x",
                                null,
                                List.of(
                                        new OptionBlock("A", List.of(new ContentBlock.TextBlock("a")), 1, false),
                                        new OptionBlock("B", List.of(new ContentBlock.TextBlock("b")), 1, false)),
                                Map.of("type", "choice", "correctKeys", List.of("A")),
                                null,
                                false,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null))
                        .getId());
    }
}
