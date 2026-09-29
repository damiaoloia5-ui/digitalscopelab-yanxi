package com.yanxi.user.internal.web;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * 内置默认头像（公开只读）：classpath static/avatars/default-01..12.png。
 * 注册时随机分配一枚（avatar_object_key='builtin/NN.png'）；上传自定义头像后覆盖。
 * 内容不变——30 天公共缓存。
 */
@RestController
public class AvatarDefaultsController {

    public static final int COUNT = 12;

    public static String randomKey() {
        int n = 1 + java.util.concurrent.ThreadLocalRandom.current().nextInt(COUNT);
        return String.format("builtin/%02d.png", n);
    }

    /** 内置头像展示路径（avatarUrlOf 对 builtin 前缀的输出）。 */
    public static String urlOf(String objectKey) {
        return "/api/v1/avatar-default/" + objectKey.substring("builtin/".length(), objectKey.lastIndexOf('.'));
    }

    @GetMapping("/api/v1/avatar-default/{n}")
    public ResponseEntity<byte[]> avatar(@PathVariable int n) {
        if (n < 1 || n > COUNT) {
            throw new ApiException(ErrorCode.NOT_FOUND, "头像不存在");
        }
        String path = String.format("/static/avatars/default-%02d.png", n);
        try (var in = getClass().getResourceAsStream(path)) {
            if (in == null) {
                throw new ApiException(ErrorCode.NOT_FOUND, "头像不存在");
            }
            return ResponseEntity.ok()
                    .contentType(MediaType.IMAGE_PNG)
                    .cacheControl(
                            CacheControl.maxAge(java.time.Duration.ofDays(30)).cachePublic())
                    .body(in.readAllBytes());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "头像读取失败");
        }
    }
}
