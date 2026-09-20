package com.yanxi.boot;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * healthz 端点单元级验证（Web 切片，不依赖数据库/Redis）。
 * 注：Spring Boot 4 将 @WebMvcTest 迁移至 webmvc-test 模块（ADR-0001）。
 */
@WebMvcTest(HealthController.class)
class HealthControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthzShouldReturnUp() throws Exception {
        mockMvc.perform(get("/healthz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("yanxi-api"));
    }
}
