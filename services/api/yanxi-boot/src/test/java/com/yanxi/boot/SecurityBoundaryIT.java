package com.yanxi.boot;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * 权限边界集成测试（Phase 1 验收项 2）：
 * 匿名访问受保护接口 401；USER 角色访问 /api/v1/admin/** 403；公开只读端点匿名 200。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityBoundaryIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    private static final String TEST_JWT_SECRET = randomSecret();

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("yanxi.jwt.secret", () -> TEST_JWT_SECRET);
    }

    private static String randomSecret() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return "sec-it-" + HexFormat.of().formatHex(bytes);
    }

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${local.server.port}")
    private int port;

    @Test
    void anonymousAndUserRoleBoundaries() throws Exception {
        // 匿名 → 受保护 401
        assertThat(getStatus("/api/v1/admin/taxonomy/exams", null)).isEqualTo(401);
        assertThat(getStatus("/api/v1/auth/me", null)).isEqualTo(401);

        // 公开只读 → 匿名 200（空数据即可）
        assertThat(getStatus("/api/v1/exams", null)).isEqualTo(200);
        assertThat(getStatus("/api/v1/question-types", null)).isEqualTo(200);

        // 注册 USER 并取令牌
        ObjectNode register = objectMapper.createObjectNode();
        register.put("email", "boundary-" + UUID.randomUUID() + "@example.com");
        register.put("password", "pw-" + UUID.randomUUID());
        register.put("nickname", "边界测试");
        JsonNode tokens = objectMapper
                .readTree(post("/api/v1/auth/register", register.toString(), null))
                .path("data");
        String accessToken = tokens.path("accessToken").asText();
        assertThat(accessToken).isNotBlank();

        // /me 200；admin 接口 403（USER 角色）
        assertThat(getStatus("/api/v1/auth/me", accessToken)).isEqualTo(200);
        assertThat(getStatus("/api/v1/admin/taxonomy/exams", accessToken)).isEqualTo(403);
        assertThat(getStatus("/api/v1/admin/questions?page=1&size=5", accessToken))
                .isEqualTo(403);
    }

    private int getStatus(String path, String bearer) throws Exception {
        java.net.http.HttpRequest.Builder builder = java.net.http.HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + path))
                .GET();
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        return java.net.http.HttpClient.newHttpClient()
                .send(builder.build(), java.net.http.HttpResponse.BodyHandlers.ofString())
                .statusCode();
    }

    private String post(String path, String body, String bearer) throws Exception {
        java.net.http.HttpRequest.Builder builder = java.net.http.HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body));
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        return java.net.http.HttpClient.newHttpClient()
                .send(builder.build(), java.net.http.HttpResponse.BodyHandlers.ofString())
                .body();
    }
}
