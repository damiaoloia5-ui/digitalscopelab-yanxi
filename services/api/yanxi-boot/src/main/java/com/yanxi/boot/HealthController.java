package com.yanxi.boot;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 健康检查 + 版本信息（RP-6 · 总指令 §二十三）：
 * 所有端统一可查 Product Version / Build Commit / Build Time / Environment——
 * 排查问题时不知道用户跑的是哪个构建即终结。
 * Build 信息经环境变量注入（CI/构建脚本写入；缺省 dev 占位）。
 */
@RestController
public class HealthController {

    @Value("${yanxi.build.version:${YANXI_BUILD_VERSION:0.1.0-dev}}")
    private String version;

    @Value("${yanxi.build.commit:${YANXI_BUILD_COMMIT:unknown}}")
    private String commit;

    @Value("${yanxi.build.time:${YANXI_BUILD_TIME:unknown}}")
    private String buildTime;

    @Value("${yanxi.build.env:${YANXI_BUILD_ENV:dev}}")
    private String environment;

    @GetMapping("/healthz")
    public Map<String, Object> healthz() {
        return Map.of("status", "UP", "service", "yanxi-api");
    }

    @GetMapping("/version")
    public Map<String, Object> version() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("product", "yanxi");
        out.put("version", version);
        out.put("commit", commit);
        out.put("buildTime", buildTime);
        out.put("environment", environment);
        return out;
    }
}
