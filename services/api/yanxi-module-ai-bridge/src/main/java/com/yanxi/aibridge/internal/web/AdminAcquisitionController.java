package com.yanxi.aibridge.internal.web;

import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.aibridge.internal.service.AiBridgeClient;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;

/**
 * 自动采集代理（/api/v1/admin/acquisition，REVIEWER+ 门禁由 SecurityConfig 统一覆盖）。
 * 内容红线：只代理「搜索候选」与「提取打包」——入库仍走批量导入（全 DRAFT），
 * 发布仍走审核工作台；本控制器不提供任何直接发布/直接入库能力。
 */
@RestController
@RequestMapping("/api/v1/admin/acquisition")
public class AdminAcquisitionController {

    /** 提取耗时（下载+逐题切图+对象存储上传）显著高于 AI 调用，独立放宽。 */
    private static final int EXTRACT_TIMEOUT_SECONDS = 180;

    private final AiBridgeClient worker;

    public AdminAcquisitionController(AiBridgeClient worker) {
        this.worker = worker;
    }

    public record SearchRequest(String exam, Integer year, String extra) {}

    public record ExtractRequest(String url) {}

    @PostMapping("/search")
    public Result<Map<String, Object>> search(@RequestBody SearchRequest req) {
        if (req.exam() == null || req.exam().isBlank() || req.year() == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "exam 与 year 必填");
        }
        Map<String, Object> body = new java.util.LinkedHashMap<>(Map.of("exam", req.exam(), "year", req.year()));
        if (req.extra() != null && !req.extra().isBlank()) {
            body.put("extra", req.extra());
        }
        return Result.ok(worker.postJson("/acquisition/search", body, 30));
    }

    @PostMapping("/extract")
    public Result<Map<String, Object>> extract(@RequestBody ExtractRequest req) {
        if (req.url() == null || !req.url().startsWith(("http"))) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "url 必须为 http/https 公网链接");
        }
        return Result.ok(worker.postJson("/acquisition/extract", Map.of("url", req.url()), EXTRACT_TIMEOUT_SECONDS));
    }
}
