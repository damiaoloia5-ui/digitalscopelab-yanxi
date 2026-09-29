package com.yanxi.ingest;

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
import com.yanxi.ingest.internal.service.FormulaGovernanceService;
import com.yanxi.question.api.QuestionApi;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest;
import com.yanxi.question.internal.model.ContentBlock;
import com.yanxi.question.internal.model.OptionBlock;
import com.yanxi.question.internal.service.QuestionEntryFacade;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeUpsertRequest;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/**
 * P7 公式治理闭环 IT（15.1/15.4）：
 * 候选 → governAll 信号初判（VALIDATED/SUSPECT/FAILED）→ HUMAN 裁决覆盖（AUTO 不再覆盖）→
 * verdict 回写候选状态 → fallbacks（题目 API 注入降级键）→ 报告比例。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties =
                "spring.flyway.locations=classpath:db/migration-taxonomy,classpath:db/migration-question,classpath:db/migration-ingest")
class FormulaGovernanceIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private FormulaGovernanceService governance;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TaxonomyAdminService taxonomyAdminService;

    @Autowired
    private QuestionEntryFacade entryFacade;

    @Autowired
    private QuestionApi questionApi;

    private static Long typeId;

    private static Long questionId;

    private Long ensureQuestion() {
        if (questionId == null) {
            typeId = taxonomyAdminService
                    .createQuestionType(new QuestionTypeUpsertRequest(
                            "SINGLE_P7", "单选", Map.of("correctKeys", List.of("A-D")), "RULE_CHOICE", null, null))
                    .getId();
            var q = entryFacade.create(new QuestionUpsertRequest(
                    "REAL_EXAM",
                    null,
                    typeId,
                    null, // schemeId（V763）
                    3,
                    null,
                    List.of(new ContentBlock.TextBlock("P7 公式治理目标题")),
                    "P7 公式治理目标题",
                    "raw",
                    List.of(
                            new OptionBlock("A", List.of(new ContentBlock.TextBlock("甲")), 1, false),
                            new OptionBlock("B", List.of(new ContentBlock.TextBlock("乙")), 1, false)),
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
            questionId = q.getId();
        }
        return questionId;
    }

    private Long insertCandidate(String latexRaw, String latexNorm, int katexOk, double confidence) {
        Long id = System.nanoTime();
        jdbc.update(
                "INSERT INTO ai_formula_candidate (id, run_id, page, bbox, crop_key, latex_raw, latex_normalized, "
                        + "katex_ok, confidence, status, question_id, created_at, updated_at) "
                        + "VALUES (?, 1, 1, '[1,2,3,4]', ?, ?, ?, ?, ?, 'CANDIDATE', ?, NOW(3), NOW(3))",
                id,
                "formula/test-" + id + ".png",
                latexRaw,
                latexNorm,
                katexOk,
                confidence,
                ensureQuestion());
        return id;
    }

    @Test
    void governClassifyVerdictAndFallbackFlow() {
        // 三类候选：高置信可渲染 / 中段（raw 漂移大） / KaTeX 失败
        Long okId = insertCandidate("\\frac{a}{b}", "\\frac{a}{b}", 1, 0.98);
        Long suspectId = insertCandidate("\\frac{x^{2}+1}{x-1}", "\\frac{y^{9}+z}{x-1}", 1, 0.62);
        Long failedId = insertCandidate("<<<bad", "<<<bad", 0, 0.30);

        var result = governance.governAll();
        assertThat(((Number) result.get("scanned")).intValue()).isGreaterThanOrEqualTo(3);

        Map<String, Object> okRow = formulaRow(okId);
        assertThat(okRow.get("status")).isEqualTo("VALIDATED");
        assertThat(((Number) okRow.get("confidence")).doubleValue()).isGreaterThanOrEqualTo(0.90);

        Map<String, Object> suspectRow = formulaRow(suspectId);
        assertThat(suspectRow.get("status")).isEqualTo("SUSPECT");

        Map<String, Object> failedRow = formulaRow(failedId);
        assertThat(failedRow.get("status")).isEqualTo("FAILED");
        assertThat(failedRow.get("signals")).asString().contains("katexOk");

        // HUMAN 裁决覆盖 AUTO → 候选状态回写（FAILED → FALLBACK_IMAGE）
        var verdict = governance.verdict(((Number) failedRow.get("id")).longValue(), "VALIDATED", 42L);
        assertThat(verdict.get("verdictSource")).isEqualTo("HUMAN");
        assertThat(formulaRow(failedId).get("status")).isEqualTo("VALIDATED");
        assertThat(candidateStatus(failedId)).isEqualTo("CONFIRMED");

        // HUMAN 之后 governAll 不覆盖
        insertCandidate("<<<bad", "<<<bad", 0, 0.10); // 同 candidate 幂等不重复；改 katex 再跑不适用
        governance.governAll();
        assertThat(formulaRow(failedId).get("status")).isEqualTo("VALIDATED");

        // 反向：SUSPECT 人工判失败 → 候选 FALLBACK_IMAGE
        governance.verdict(((Number) suspectRow.get("id")).longValue(), "FAILED", 42L);
        assertThat(candidateStatus(suspectId)).isEqualTo("FALLBACK_IMAGE");

        // 题目 API fallback 注入：SUSPECT/FAILED 的 latex → formulaId（15.4）
        jdbc.update("UPDATE qb_formula SET status = 'SUSPECT' WHERE candidate_id = ?", suspectId);
        Map<Long, Map<String, Long>> fallbacks = questionApi.formulaFallbacks(List.of(questionId));
        assertThat(fallbacks).containsKey(questionId);
        assertThat(fallbacks.get(questionId)).containsKey("\\frac{y^{9}+z}{x-1}");

        // 非法状态拒绝
        assertThatThrownBy(() -> governance.verdict(1L, "MAGIC", 1L)).isInstanceOf(ApiException.class);

        // 报告：VALIDATED 比例可计算
        var report = governance.report();
        assertThat(((Number) report.get("total")).longValue()).isGreaterThanOrEqualTo(3);
        assertThat((List<?>) report.get("byStatus")).isNotEmpty();
    }

    private Map<String, Object> formulaRow(Long candidateId) {
        return jdbc.queryForMap("SELECT * FROM qb_formula WHERE candidate_id = ?", candidateId);
    }

    private String candidateStatus(Long candidateId) {
        return jdbc.queryForObject("SELECT status FROM ai_formula_candidate WHERE id = ?", String.class, candidateId);
    }
}
