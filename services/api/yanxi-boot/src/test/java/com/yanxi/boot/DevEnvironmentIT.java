package com.yanxi.boot;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;

/**
 * Phase 0 开发环境集成测试（与 infra/docker/docker-compose.dev.yml 同版本矩阵）：
 * MySQL 8.4 + Redis 7.4 + Flyway 迁移 + /healthz + OpenAPI 契约一致性。
 * 无 Docker 环境自动跳过（CI ubuntu runner 强制真实执行）。
 * 注：Spring Boot 4 移除了 TestRestTemplate 旧坐标，HTTP 探测改用 JDK HttpClient（ADR-0001）。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DevEnvironmentIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7.4")).withExposedPorts(6379);

    /** 测试用 JWT 密钥：随机生成（仅作用于本次临时容器）。 */
    private static final String TEST_JWT_SECRET = randomSecret();

    private static String randomSecret() {
        byte[] bytes = new byte[48];
        new java.security.SecureRandom().nextBytes(bytes);
        return "dev-it-" + java.util.HexFormat.of().formatHex(bytes);
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379).toString());
        registry.add("yanxi.jwt.secret", () -> TEST_JWT_SECRET);
    }

    /** 静态契约文件：从测试 classpath 向上遍历定位 docs/api/openapi.yaml（兼容不同构建布局与路径编码） */
    private static final Path OPENAPI_SPEC = resolveOpenApiSpec();

    private static Path resolveOpenApiSpec() {
        String override = System.getProperty("yanxi.openapi.path");
        if (override != null && !override.isBlank()) {
            return Path.of(override);
        }
        try {
            Path dir = Path.of(DevEnvironmentIT.class
                    .getProtectionDomain()
                    .getCodeSource()
                    .getLocation()
                    .toURI());
            for (int i = 0; i < 8 && dir != null; i++, dir = dir.getParent()) {
                Path candidate = dir.resolve("docs/api/openapi.yaml");
                if (Files.isRegularFile(candidate)) {
                    return candidate;
                }
            }
            throw new IllegalStateException("自 classpath 向上 8 级未找到 docs/api/openapi.yaml");
        } catch (URISyntaxException e) {
            throw new IllegalStateException("无法定位 OpenAPI 契约文件", e);
        }
    }

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String httpGet(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .GET()
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET %s 状态码", path).isEqualTo(200);
        return response.body();
    }

    @Test
    void flywayBaselineMigrationApplied() {
        Integer applied = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM flyway_schema_history", Integer.class);
        assertThat(applied).as("Flyway 基线迁移应已应用").isGreaterThanOrEqualTo(1);
    }

    @Test
    void healthzReturnsUp() throws Exception {
        JsonNode body = new ObjectMapper().readTree(httpGet("/healthz"));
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
        JsonNode live = new ObjectMapper().readTree(httpGet("/v3/api-docs"));
        JsonNode spec = new YAMLMapper().readTree(OPENAPI_SPEC.toFile());

        JsonNode livePaths = live.path("paths");
        JsonNode specPaths = spec.path("paths");
        assertThat(specPaths.isObject()).as("契约文件应包含 paths：%s", OPENAPI_SPEC).isTrue();

        specPaths.fieldNames().forEachRemaining(path -> {
            assertThat(livePaths.has(path)).as("springdoc 导出缺少契约路径 %s", path).isTrue();
            specPaths.path(path).fieldNames().forEachRemaining(method -> assertThat(
                            livePaths.path(path).has(method))
                    .as("springdoc 导出缺少 %s %s", path, method)
                    .isTrue());
        });
    }
}
