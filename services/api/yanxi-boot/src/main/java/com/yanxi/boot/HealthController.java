package com.yanxi.boot;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 基础设施健康检查端点（计划书 Phase 0 / docs/api/openapi.yaml）。
 * 非业务面：业务端点统一走 /api/v1 前缀（Phase 1 起）。
 */
@RestController
public class HealthController {

    @GetMapping("/healthz")
    public Map<String, Object> healthz() {
        return Map.of("status", "UP", "service", "yanxi-api");
    }
}
