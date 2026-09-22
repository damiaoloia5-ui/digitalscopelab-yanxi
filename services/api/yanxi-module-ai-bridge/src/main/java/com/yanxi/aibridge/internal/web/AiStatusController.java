package com.yanxi.aibridge.internal.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.aibridge.internal.service.AiBridgeClient;
import com.yanxi.aibridge.internal.service.AiFlagService;
import com.yanxi.common.Result;

/**
 * AI 能力状态（用户指令 §九/§二十二）：前端据此显示「AI 功能暂未配置」而非报错。
 * 登录即可看（不含任何凭据信息——仅布尔状态）。
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiStatusController {

    private final AiFlagService flags;

    private final AiBridgeClient client;

    public AiStatusController(AiFlagService flags, AiBridgeClient client) {
        this.flags = flags;
        this.client = client;
    }

    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> workerStatus;
        try {
            workerStatus = client.status();
        } catch (Exception e) {
            workerStatus = new LinkedHashMap<>();
            workerStatus.put("realProviderConfigured", false);
            workerStatus.put("mockAllowed", false);
        }
        boolean workerUp = !workerStatus.isEmpty();
        out.put("workerUp", workerUp);
        out.put("realProviderConfigured", Boolean.TRUE.equals(workerStatus.get("realProviderConfigured")));
        out.put("mockAllowed", Boolean.TRUE.equals(workerStatus.get("mockAllowed")));
        out.put("flags", flags.snapshot());
        return Result.ok(out);
    }
}
