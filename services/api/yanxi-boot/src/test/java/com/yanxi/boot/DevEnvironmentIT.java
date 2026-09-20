package com.yanxi.boot;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Phase 0 开发环境集成测试（与 infra/docker/docker-compose.dev.yml 同版本矩阵）：
 * MySQL 8.4 + Redis 7.4 + Flyway 迁移 + /healthz + OpenAPI 契约一致性。
 * 无 Docker 环境自动跳过（CI ubuntu runner 强制真实执行）。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DevEnvironmentIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7.4")).withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379).toString());
    }

    /** 静态契约文件位置（相对模块目录；surefire/failsafe 工作目录=模块 basedir） */
    private static final Path OPENAPI_SPEC =
            Path.of(System.getProperty("yanxi.openapi.path", "../../docs/api/openapi.yaml"));

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayBaselineMigrationApplied() {
        Integer applied =
                jdbcTemplate.queryForObject("SELECT COUNT(*) FROM flyway_schema_history", Integer.class);
        assertThat(applied).as("Flyway 基线迁移应已应用").isGreaterThanOrEqualTo(1);
    }

    @Test
    void healthzReturnsUp() {
        JsonNode body = restTemplate.getForObject("/healthz", JsonNode.class);
        assertThat(body).isNotNull();
        assertThat(body.path("status").asText()).isEqualTo("UP");
        assertThat(body.path("service").asText()).isEqualTo("yanxi-api");
    }

    @Test
    void redisReadWriteRoundTrip() {
        redisTemplate.opsForValue().set("yanxi:phase0:ping", "pong");
        assertThat(redisTemplate.opsForValue().get("yanxi:phase0:ping")).isEqualTo("pong");
    }

    @Test
    void openApiContractPathsMatchLiveApiDocs() throws Exception {
        JsonNode live = new ObjectMapper().readTree(restTemplate.getForObject("/v3/api-docs", String.class));
        JsonNode spec = new YAMLMapper().readTree(OPENAPI_SPEC.toFile());

        JsonNode livePaths = live.path("paths");
        JsonNode specPaths = spec.path("paths");
        assertThat(specPaths.isObject()).as("契约文件应包含 paths：%s", OPENAPI_SPEC).isTrue();

        specPaths.fieldNames().forEachRemaining(path -> {
            assertThat(livePaths.has(path)).as("springdoc 导出缺少契约路径 %s", path).isTrue();
            specPaths.path(path)
                    .fieldNames()
                    .forEachRemaining(method -> assertThat(livePaths.path(path).has(method))
                            .as("springdoc 导出缺少 %s %s", path, method)
                            .isTrue());
        });
    }
}
