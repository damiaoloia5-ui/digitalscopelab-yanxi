package com.yanxi.question;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import com.yanxi.aibridge.internal.service.AiBridgeClient;
import com.yanxi.aibridge.internal.service.AiFlagService;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * P8 AI 降级语义 IT（用户指令 §九：系统不因 AI 未配置而失败）：
 * ① Flag 默认全关（V722 种子）→ AI_FEATURE_DISABLED；
 * ② 总闸语义：只开细分开关无效；
 * ③ Worker 不可达 → AI_PROVIDER_NOT_CONFIGURED（bridge.task 直测，绝无真实外呼）；
 * ④ 成本看板 SQL 与 ai_call_log 聚合口径可用（空表不报错）。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = {
            "spring.flyway.locations=classpath:db/migration-taxonomy,classpath:db/migration-question,"
                    + "classpath:db/migration-aitest",
            // Worker 指向必然不存在的端口（验证不可达降级，不发任何真实请求）
            "yanxi.ai.worker-url=http://localhost:59999",
            "yanxi.ai.timeout-seconds=2"
        })
class AiAssistDegradationIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private AiFlagService flags;

    @Autowired
    private AiBridgeClient bridge;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Autowired
    private com.yanxi.question.internal.service.AiAssistService aiAssist;

    @Test
    void flagOffYieldsFeatureDisabledAndMasterGateSemantics() {
        // 默认全关（V722 种子）
        assertThat(flags.isEnabled("AI_ENABLED")).isFalse();
        assertThatThrownBy(() -> aiAssist.explain(1L, 1L, "CONCEPT", null))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo(ErrorCode.AI_FEATURE_DISABLED));

        // 只开细分开关、总闸仍关 → 依然拒绝（总闸语义）
        setFlag("AI_EXPLANATION_ENABLED", true);
        assertThat(flags.isFeatureEnabled("AI_EXPLANATION_ENABLED")).isFalse();
        // 双开 → 生效
        setFlag("AI_ENABLED", true);
        setFlag("AI_EXPLANATION_ENABLED", true);
        assertThat(flags.isFeatureEnabled("AI_EXPLANATION_ENABLED")).isTrue();
    }

    @Test
    void workerUnreachableYieldsProviderNotConfiguredNot500() {
        assertThat(bridge.ping()).isFalse();
        assertThatThrownBy(() -> bridge.task("LEARN_EXPLAIN", Map.of("k", "v")))
                .isInstanceOf(ApiException.class)
                .satisfies(e ->
                        assertThat(((ApiException) e).getErrorCode()).isEqualTo(ErrorCode.AI_PROVIDER_NOT_CONFIGURED));
    }

    @Test
    void costDashboardOnEmptyLedger() {
        Map<String, Object> dash = aiAssist.costDashboard();
        assertThat(dash).containsKeys("byPurpose", "byStatus", "flags");
    }

    private void setFlag(String name, boolean on) {
        jdbc.update(
                "INSERT INTO op_config (cfg_key, cfg_value, description, updated_at) "
                        + "VALUES (?, ?, 'test', NOW(3)) AS new "
                        + "ON DUPLICATE KEY UPDATE cfg_value = new.cfg_value, updated_at = NOW(3)",
                "ai.flag." + name,
                on ? "1" : "0");
        flags.invalidate(); // 测试专用刷新
    }
}
