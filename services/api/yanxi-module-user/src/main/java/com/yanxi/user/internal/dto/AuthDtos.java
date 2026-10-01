package com.yanxi.user.internal.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 认证相关请求/响应 DTO（Phase 1）。 */
public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(min = 1, max = 64) String nickname) {}

    public record LoginRequest(
            @NotBlank @Email String email, @NotBlank String password) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record TokenPairResponse(String accessToken, String refreshToken, long expiresIn) {}

    public record UserSummary(
            Long id,
            String uuid,
            String email,
            String nickname,
            String role,
            String status,
            /** 头像签名 URL（短时效；未设置=null，客户端回落首字圆标）。 */
            String avatarUrl,
            /** 备考科目方案 ID（未选科=空数组；科目体系数据驱动，未来加科目零改动）。 */
            java.util.List<Long> targetSchemeIds) {}
}
