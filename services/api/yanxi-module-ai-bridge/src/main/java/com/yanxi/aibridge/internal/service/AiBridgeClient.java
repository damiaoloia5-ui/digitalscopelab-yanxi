package com.yanxi.aibridge.internal.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * AI Worker 客户端（23.1：所有 AI 调用收敛到 Python Worker 的统一网关）。
 * Worker 地址仅来自配置（内网服务间调用）；Worker 不可达/未配置 → AI_PROVIDER_NOT_CONFIGURED
 * （用户指令 §九：不是 500）。业务模块禁止绕过本客户端直连任何厂商。
 */
@Service
public class AiBridgeClient {

    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final String baseUrl;

    private final int timeoutSeconds;

    public AiBridgeClient(
            @Value("${yanxi.ai.worker-url:http://localhost:8100}") String baseUrl,
            @Value("${yanxi.ai.timeout-seconds:45}") int timeoutSeconds) {
        // 仅 http/https（服务间内网地址经环境变量注入，非用户输入）
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            throw new IllegalStateException("yanxi.ai.worker-url 必须为 http/https");
        }
        this.baseUrl = baseUrl;
        this.timeoutSeconds = timeoutSeconds;
    }

    public boolean ping() {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/healthz"))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            return http.send(req, HttpResponse.BodyHandlers.ofString()).statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    public Map<String, Object> status() {
        JsonNode node = getJson("/ai/status");
        return objectMapper.convertValue(node, Map.class);
    }

    /** 业务统一入口：purpose + 模板变量 → Prompt 渲染 + Gateway（Mock 或真实 Provider）。 */
    public Map<String, Object> task(String purpose, Map<String, Object> variables) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("purpose", purpose);
        body.put("variables", variables);
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/ai/task"))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200) {
                JsonNode data = objectMapper.readTree(resp.body());
                return objectMapper.convertValue(data, Map.class);
            }
            // Worker 结构化错误透传（409 未配置 / 400 用途 / 429 预算 / 502 网关失败）
            int sc = resp.statusCode();
            if (sc == 409) {
                throw new ApiException(ErrorCode.AI_PROVIDER_NOT_CONFIGURED, "AI 功能暂未配置");
            }
            if (sc == 429) {
                throw new ApiException(ErrorCode.AI_BUDGET_EXCEEDED, "AI 预算已用尽");
            }
            if (sc == 400) {
                throw new ApiException(ErrorCode.AI_PURPOSE_NOT_ALLOWED, "AI 请求参数不合法");
            }
            throw new ApiException(ErrorCode.AI_CALL_FAILED, "AI 调用失败 HTTP " + sc);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            // Worker 不可达 = 未配置形态（不 500）
            throw new ApiException(ErrorCode.AI_PROVIDER_NOT_CONFIGURED, "AI 服务不可达");
        }
    }

    private JsonNode getJson(String path) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(3))
                    .GET()
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new ApiException(ErrorCode.AI_CALL_FAILED, "AI Worker HTTP " + resp.statusCode());
            }
            return objectMapper.readTree(resp.body());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(ErrorCode.AI_PROVIDER_NOT_CONFIGURED, "AI 服务不可达");
        }
    }
}
