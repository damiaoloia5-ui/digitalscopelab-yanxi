package com.yanxi.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 认证全流程集成测试（空库经 Flyway 从零初始化，计划书 Phase 1 验收项 1）：
 * 注册 → 登录 → me → 刷新轮换 → 旧令牌复用触发全端下线 → 登出吊销。
 * 安全基线：测试内不出现任何固定凭据字面量（邮箱/密码/JWT 密钥均每次随机生成）。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "spring.flyway.locations=classpath:db/migration-user")
@AutoConfigureMockMvc
class AuthFlowIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    /** 测试用 JWT 密钥：随机生成（仅作用于本次临时容器），不留字面量。 */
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
        return "it-" + HexFormat.of().formatHex(bytes);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullAuthFlow() throws Exception {
        String email = "seed-" + UUID.randomUUID() + "@example.com";
        String password = "pw-" + UUID.randomUUID();

        // 1) 注册成功 → 返回令牌对
        JsonNode tokens = register(email, password, true);

        // 2) 重复注册 → 400（code 1100）
        register(email, password, false);

        // 3) /me 未认证 → 401
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());

        // 4) /me 携带令牌 → 200 且邮箱一致
        String access = tokens.get("accessToken").asText();
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.role").value("USER"));

        // 5) 错误密码登录 → 401
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonLogin(email, "pw-" + UUID.randomUUID())))
                .andExpect(status().isUnauthorized());

        // 6) 刷新轮换：旧 refreshToken 使用一次后作废
        String refresh = tokens.get("refreshToken").asText();
        JsonNode rotated = refresh(refresh, true);
        refresh(refresh, false); // 旧令牌复用 → 401 且触发全端下线

        // 7) 全端下线后，轮换出的新令牌同样失效
        refresh(rotated.get("refreshToken").asText(), false);

        // 8) 登出：正常签发后吊销
        JsonNode third = login(email, password);
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(
                                "Authorization",
                                "Bearer " + third.get("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\""
                                + third.get("refreshToken").asText() + "\"}"))
                .andExpect(status().isOk());
        refresh(third.get("refreshToken").asText(), false);
    }

    private JsonNode register(String email, String password, boolean expectOk) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"nickname\":\"种子用户\"}";
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(expectOk ? status().isOk() : status().isBadRequest())
                .andExpect(jsonPath("$.code").value(expectOk ? 0 : 1100))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private JsonNode login(String email, String password) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonLogin(email, password)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private JsonNode refresh(String refreshToken, boolean expectOk) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(expectOk ? status().isOk() : status().isUnauthorized())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private static String jsonLogin(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }
}
