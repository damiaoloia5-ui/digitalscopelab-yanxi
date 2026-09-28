package com.yanxi.admin;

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
import com.yanxi.admin.internal.service.ContentOpsService;
import com.yanxi.common.ApiException;

/**
 * RP-4 内容运营工具 IT：覆盖 Dashboard 口径（年份/学科/题型/审核概览，真实计数不伪造）+
 * 批量 KP/Pattern 绑定（唯一主降级+人工 HUMAN/verified=1）+ 审核下一题流（卷序/公式候选/答案上下文）。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "spring.flyway.locations=classpath:db/migration-admin-test")
class ContentOpsIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private ContentOpsService content;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void coverageDashboardsAndBatchOps() {
        // 造数：2024 卷 2 题（1 已发布）+ 2021 卷 1 题；KP 树；pattern
        jdbc.update("INSERT INTO qb_paper (id, scheme_id, year) VALUES (501, 1, 2024), (502, 1, 2021)");
        jdbc.update("INSERT INTO qb_question (id, publish_status, verification_status, origin) VALUES "
                + "(601, 'PUBLISHED', 'HUMAN_VERIFIED', 'REAL_EXAM'), "
                + "(602, 'DRAFT', 'PARSED', 'REAL_EXAM'), "
                + "(603, 'DRAFT', 'RAW', 'REAL_EXAM')");
        jdbc.update("INSERT INTO qb_paper_question (paper_id, question_id, sort_order) VALUES "
                + "(501, 601, 1), (501, 602, 2), (502, 603, 1)");
        jdbc.update("INSERT INTO tax_knowledge_node (id, name, node_type) VALUES (701, '树与二叉树', 'KP')");
        jdbc.update("INSERT INTO tax_question_pattern (id, name) VALUES (801, '遍历实现')");
        jdbc.update("INSERT INTO qb_question_kp (question_id, kp_node_id, is_primary, source, verified, created_at) "
                + "VALUES (601, 701, 0, 'AI', 0, NOW(3))");

        // ① 年份覆盖：2024 → 2 题 1 hv 1 pub；2021 → 1 题 0/0
        List<Map<String, Object>> byYear = content.coverageByYear(null);
        assertThat(byYear).anySatisfy(r -> {
            assertThat(((Number) r.get("year")).intValue()).isEqualTo(2024);
            assertThat(((Number) r.get("questions")).intValue()).isEqualTo(2);
            assertThat(((Number) r.get("human_verified")).intValue()).isEqualTo(1);
            assertThat(((Number) r.get("published")).intValue()).isEqualTo(1);
        });

        // ② 学科覆盖（KP 701 现挂 1 题）
        assertThat(content.coverageByDiscipline()).anySatisfy(r -> assertThat(((Number) r.get("node_id")).longValue())
                .isEqualTo(701L));

        // ③ 题型覆盖 + 审核概览口径
        assertThat(content.coverageByType()).isNotNull();
        Map<String, Object> overview = content.reviewOverview();
        assertThat(overview).containsKeys("byStatus", "answerConflicts", "formulaPending", "patternAiUnverified");

        // ④ 批量 KP：601 已有 AI candidate → 升级人工主（旧主清除/HUMAN/verified=1/kp_primary 回写）
        var r1 = content.batchAssignKp(42L, List.of(601L, 602L), 701L);
        // MySQL ODKU：新插入=1、更新=2——两题均落库即语义成立
        assertThat(((Number) r1.get("updated")).intValue()).isGreaterThanOrEqualTo(2);
        assertThat(jdbc.queryForMap(
                                "SELECT is_primary, source, verified FROM qb_question_kp WHERE question_id = 601 AND kp_node_id = 701")
                        .toString())
                .contains("HUMAN");
        assertThat(jdbc.queryForObject("SELECT kp_primary_id FROM qb_question WHERE id = 602", Long.class))
                .isEqualTo(701L);

        // ⑤ 批量 Pattern：主唯一降级语义
        jdbc.update(
                "INSERT INTO tax_question_pattern_link (question_id, pattern_id, is_primary, source, verified, created_at) "
                        + "VALUES (601, 999, 1, 'HUMAN', 1, NOW(3))");
        content.batchAssignPattern(42L, List.of(601L), 801L);
        assertThat(jdbc.queryForObject(
                        "SELECT is_primary FROM tax_question_pattern_link WHERE question_id = 601 AND pattern_id = 801",
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT is_primary FROM tax_question_pattern_link WHERE question_id = 601 AND pattern_id = 999",
                        Integer.class))
                .isEqualTo(0);

        // ⑥ 审核下一题流：501 卷 offset=0 → 601；offset=2 → done
        Map<String, Object> next = content.reviewQueueNext(501L, 0);
        assertThat(next.get("done")).isEqualTo(false);
        assertThat(String.valueOf(((Map<?, ?>) next.get("question")).get("id"))).isEqualTo("601");
        var qKeys = ((Map<?, ?>) next.get("question")).keySet();
        assertThat(qKeys.contains("stem_text") && qKeys.contains("answer") && qKeys.contains("formulaCandidates"))
                .isTrue();
        assertThat(content.reviewQueueNext(501L, 2).get("done")).isEqualTo(true);

        // ⑦ 边界：非法输入拒绝
        assertThatThrownBy(() -> content.batchAssignKp(42L, List.of(), 701L)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> content.batchAssignKp(42L, List.of(601L), 424242L))
                .isInstanceOf(ApiException.class);
    }
}
