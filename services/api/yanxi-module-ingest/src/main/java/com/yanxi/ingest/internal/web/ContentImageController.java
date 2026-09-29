package com.yanxi.ingest.internal.web;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.ingest.internal.service.ObjectStorage;

/**
 * 内容图公开只读端点（GET /api/v1/content-images/**）：
 * 服务题目内容里的 image 块（自动采集公式保真截图等）。
 * 键由服务端生成（avatar/acq 内容寻址），经统一 sanitize——客户端不可指定越界键。
 */
@RestController
@RequestMapping("/api/v1/content-images")
public class ContentImageController {

    private final ObjectStorage storage;

    public ContentImageController(ObjectStorage storage) {
        this.storage = storage;
    }

    @GetMapping("/**")
    public ResponseEntity<byte[]> image(jakarta.servlet.http.HttpServletRequest request) {
        String key = request.getRequestURI()
                .substring(request.getRequestURI().indexOf("/api/v1/content-images/")
                        + "/api/v1/content-images/".length());
        if (key.isBlank() || key.contains("..")) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法内容图键");
        }
        String lower = key.toLowerCase();
        MediaType type = lower.endsWith(".png")
                ? MediaType.IMAGE_PNG
                : lower.endsWith(".gif")
                        ? MediaType.IMAGE_GIF
                        : lower.endsWith(".webp") ? MediaType.parseMediaType("image/webp") : MediaType.IMAGE_JPEG;
        byte[] bytes;
        try (var in = storage.stream(key);
                var out = new java.io.ByteArrayOutputStream()) {
            in.transferTo(out);
            bytes = out.toByteArray();
        } catch (Exception e) {
            throw new ApiException(ErrorCode.NOT_FOUND, "内容图不存在");
        }
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(
                        CacheControl.maxAge(java.time.Duration.ofHours(12)).cachePublic())
                .body(bytes);
    }
}
