package com.yanxi.user.internal.web;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.user.internal.entity.SysUser;
import com.yanxi.user.internal.mapper.UserMapper;
import com.yanxi.user.internal.service.AvatarStorage;

/**
 * 头像公开只读端点（GET /api/v1/avatar/{uuid}）：
 * 头像属展示资产（业界惯例公开 URL，uuid v4 不可枚举）；经 API 流式输出
 * MinIO 对象——签名 URL 的 host 是容器内网段，浏览器/手机不可达，故统一走此端点。
 * 响应带 Cache-Control + ?v=内容散列（上传新头像后 URL 变化自动刷新）。
 */
@RestController
public class AvatarController {

    private final UserMapper userMapper;

    private final AvatarStorage avatarStorage;

    public AvatarController(UserMapper userMapper, AvatarStorage avatarStorage) {
        this.userMapper = userMapper;
        this.avatarStorage = avatarStorage;
    }

    @GetMapping("/api/v1/avatar/{uuid}")
    public ResponseEntity<byte[]> avatar(@PathVariable String uuid) {
        if (!uuid.matches("[0-9a-fA-F-]{36}")) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法用户标识");
        }
        SysUser user = userMapper.findByUuid(uuid);
        if (user == null
                || user.getAvatarObjectKey() == null
                || user.getAvatarObjectKey().isBlank()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "头像不存在");
        }
        String key = user.getAvatarObjectKey();
        String ext = key.substring(key.lastIndexOf('.') + 1).toLowerCase();
        MediaType type =
                switch (ext) {
                    case "png" -> MediaType.IMAGE_PNG;
                    case "gif" -> MediaType.IMAGE_GIF;
                    case "webp" -> MediaType.parseMediaType("image/webp");
                    default -> MediaType.IMAGE_JPEG;
                };
        byte[] bytes;
        try (var in = avatarStorage.get(key);
                var out = new java.io.ByteArrayOutputStream()) {
            in.transferTo(out);
            bytes = out.toByteArray();
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "头像读取失败");
        }
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(
                        CacheControl.maxAge(java.time.Duration.ofHours(24)).cachePublic())
                .body(bytes);
    }
}
