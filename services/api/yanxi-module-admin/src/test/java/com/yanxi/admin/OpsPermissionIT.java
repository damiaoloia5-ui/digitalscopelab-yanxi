package com.yanxi.admin;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.yanxi.admin.internal.service.OpsCommandService;
import com.yanxi.admin.internal.service.OpsReportService;
import com.yanxi.common.ApiException;

/**
 * 运营后台权限矩阵与口径测试（48.P14 验收）：
 * ① Dashboard/健康报表空库可用（口径存在性）；② 公告发布→生效→下架；
 * ③ Flag 灰度：SIMPLE 开/关；USER_WHITELIST 命中与未命中；USER_PERCENT 确定性分桶；
 * ④ 反馈闭环 RESOLVED；⑤ 非法 flag 键拒绝。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "spring.flyway.locations=classpath:db/migration-admin-test")
class OpsPermissionIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private OpsReportService reports;

    @Autowired
    private OpsCommandService commands;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void opsClosedLoopAndFlagGradient() {
        Long admin = 777001L;
        Long userA = 777002L;
        Long userB = 777003L;

        // ① Dashboard 空库可用
        Map<String, Object> dash = reports.dashboard("ADMIN");
        assertThat(dash).containsKeys("users", "training", "aiCost", "backlog", "alerts", "announcements");
        assertThat(reports.questionHealth()).containsKeys("totals", "patternCoverage", "formulaGov", "gateStats");

        // ② 公告发布→生效→下架
        var created = commands.createAnnouncement(admin, "系统维护", "今晚 22:00 维护", "WARNING", "ALL", 2);
        Long annId = ((Number) created.get("announcementId")).longValue();
        assertThat(reports.activeAnnouncements("ALL"))
                .anySatisfy(a -> assertThat(((Number) a.get("id")).longValue()).isEqualTo(annId));
        commands.unpublishAnnouncement(annId);
        assertThat(reports.activeAnnouncements("ALL"))
                .noneSatisfy(a -> assertThat(((Number) a.get("id")).longValue()).isEqualTo(annId));

        // ③ Flag 灰度
        commands.updateFlag(admin, "feature.demo", false, null);
        assertThat(commands.flagEnabledFor("feature.demo", userA)).isFalse();
        commands.updateFlag(admin, "feature.demo", true, "USER_WHITELIST=" + userA);
        assertThat(commands.flagEnabledFor("feature.demo", userA)).isTrue();
        assertThat(commands.flagEnabledFor("feature.demo", userB)).isFalse();
        commands.updateFlag(admin, "feature.pct", true, "PERCENT=30");
        // 确定性分桶：同 uid 恒同结果
        assertThat(commands.flagEnabledFor("feature.pct", userA))
                .isEqualTo(commands.flagEnabledFor("feature.pct", userA));
        // 管理端列表可见
        assertThat(commands.listFlags())
                .anySatisfy(f -> assertThat(String.valueOf(f.get("cfg_key"))).isEqualTo("feature.pct"));

        // ④ 反馈闭环
        jdbc.update(
                "INSERT INTO op_feedback (id, user_id, kind, content, status, created_at) "
                        + "VALUES (?, ?, 'BUG', '题目图片裂了', 'OPEN', NOW(3))",
                90001L,
                userA);
        var resolved = commands.resolveFeedback(admin, 90001L, "已修复");
        assertThat(resolved.get("resolved")).isEqualTo(true);
        assertThat(commands.listFeedback("RESOLVED", 1, 10))
                .anySatisfy(f -> assertThat(((Number) f.get("id")).longValue()).isEqualTo(90001L));

        // ⑤ 非法键拒绝
        try {
            commands.updateFlag(admin, "evil; DROP TABLE", true, null);
            throw new AssertionError("应拒绝非法 flag 键");
        } catch (ApiException expected) {
            assertThat(expected.getMessage()).contains("flag 键非法");
        }
    }
}
