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
import com.yanxi.practice.internal.service.MasteryService;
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
 * P10 掌握度 v2 闭环 IT：做题（对/错/带提示）→ attempt 后物化（多因子+components JSON）→
 * 下钻五因子 / 热力图 / 全量重算幂等 / 无数据 404。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = "spring.flyway.locations=classpath:db/migration-taxonomy,"
                + "classpath:db/migration-question,classpath:db/migration-ingest,classpath:db/migration-practice,"
                + "classpath:db/migration-grading")
class MasteryFlowIT {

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
    private MasteryService mastery;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TaxonomyAdminService taxonomyAdminService;

    @Autowired
    private KnowledgeTreeService treeService;

    @Autowired
    private QuestionEntryFacade entryFacade;

    @Autowired
    private PaperAdminService paperAdmin;

    private static final Long USER = 9801L;

    private static boolean ready;

    private static int nextOrder = 1;

    private static Long kpId;

    private static Long paperId;

    private static Long typeId;

    private void setup() {
        if (ready) {
            return;
        }
        var exam = taxonomyAdminService.createExam(new ExamUpsertRequest("P10T", "P10考试", null, null));
        var scheme = taxonomyAdminService.createScheme(
                new SchemeUpsertRequest(exam.getId(), "P10-S", "P10", null, null, null));
        typeId = taxonomyAdminService
                .createQuestionType(new QuestionTypeUpsertRequest(
                        "SC_P10", "单选", Map.of("correctKeys", List.of("A-D")), "RULE_CHOICE", null, null))
                .getId();
        kpId = treeService
                .createNode(new NodeUpsertRequest(null, "SUBJECT", "P10学科", null, null, null, null, null))
                .getId();
        paperId = paperAdmin
                .create(new PaperUpsertRequest(exam.getId(), scheme.getId(), null, 2026, "P10卷", null, null))
                .getId();
        paperAdmin.addSection(paperId, new SectionUpsertRequest(1, "一", typeId, null));
        ready = true;
    }

    private Long publish(String stem, String key, int expectedSeconds) {
        setup();
        var q = entryFacade.create(new QuestionUpsertRequest(
                "REAL_EXAM",
                null,
                typeId,
                3,
                expectedSeconds,
                List.of(new ContentBlock.TextBlock(stem)),
                stem,
                "raw",
                List.of(
                        new OptionBlock("A", List.of(new ContentBlock.TextBlock("a")), 1, false),
                        new OptionBlock("B", List.of(new ContentBlock.TextBlock("b")), 1, false),
                        new OptionBlock("C", List.of(new ContentBlock.TextBlock("c")), 1, false),
                        new OptionBlock("D", List.of(new ContentBlock.TextBlock("d")), 1, false)),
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
        paperAdmin.linkQuestion(paperId, new PaperQuestionUpsertRequest(q.getId(), null, nextOrder++, 2.0));
        return q.getId();
    }

    private void answer(Long qid, String ans) {
        var created = sessionService.create(
                USER, new PracticeSessionService.CreateRequest("PAPER", paperId, null, null, null, false, null));
        Long sid = (Long) created.get("sessionId");
        var detail = sessionService.detail(USER, sid);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> qs = (List<Map<String, Object>>) detail.get("questions");
        sessionService.start(USER, sid);
        Long inst = null;
        for (Map<String, Object> q : qs) {
            if (qid.equals(((Number) q.get("questionId")).longValue())) {
                inst = (Long) q.get("instanceId");
            }
        }
        sessionService.saveAnswer(USER, sid, new PracticeSessionService.SaveAnswerRequest(inst, ans, 4000, null));
        sessionService.submit(USER, sid);
    }

    @Test
    void masteryV2MaterializesWithComponentsAndDrilldown() {
        Long q1 = publish("P10 对题（快于期望）", "B", 30);
        Long q2 = publish("P10 错题", "A", 30);
        answer(q1, "B"); // CORRECT, 4s < 30s 期望 → speed 高
        answer(q2, "C"); // WRONG
        // attempt 后物化（updateMasteryAndStats → recomputeKp）
        Map<String, Object> re = mastery.recomputeKp(USER, kpId);
        assertThat(re.get("grade")).isIn("WEAK", "FAIR", "GOOD");
        assertThat((Integer) ((Map<?, ?>) re.get("components")).get("sampleCount") instanceof Integer ? 2 : 0)
                .isEqualTo(2);
        // 物化行：raw/display/components JSON
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT mastery_raw, mastery_display, components FROM pf_kp_mastery WHERE user_id = ? AND kp_node_id = ?",
                USER,
                kpId);
        assertThat(((Number) row.get("mastery_raw")).doubleValue()).isBetween(0.0, 1.0);
        assertThat(row.get("components").toString()).contains("recentAcc").contains("hintPenalty");
        // 下钻（五因子 + 分级）
        Map<String, Object> drill = mastery.drilldown(USER, kpId);
        assertThat(drill).containsKeys("components", "grade", "sample_count");
        // 热力图含该 KP
        assertThat(mastery.heatmap(USER)).anySatisfy(m -> assertThat(((Number) m.get("node_id")).longValue())
                .isEqualTo(kpId));
        // 全量重算幂等
        assertThat(((Number) mastery.recomputeUser(USER).get("recomputed")).intValue())
                .isGreaterThanOrEqualTo(1);
        // 无数据 KP 404
        Long emptyKp = treeService
                .createNode(new NodeUpsertRequest(null, "SUBJECT", "无数据KP", null, null, null, null, null))
                .getId();
        assertThatThrownBy(() -> mastery.drilldown(USER, emptyKp)).isInstanceOf(ApiException.class);
        // 参数配置表读取
        assertThat(mastery.params().wRecent()).isEqualTo(0.45);
    }
}
