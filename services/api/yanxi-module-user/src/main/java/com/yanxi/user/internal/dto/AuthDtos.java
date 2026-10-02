package com.yanxi.user.internal.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 认证相关请求/响应 DTO（Phase 1）。 */
public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(min = 1, max = 64) String nickname) {}

    /** 登录标识：注册学生的真实邮箱，或本地管理员账号（如 admin，无 @）。
     *  注册仍强制真实邮箱；此处放宽仅为管理员短账号可登录。 */
    public record LoginRequest(
            @NotBlank @Size(max = 254) @Pattern(regexp = "^[A-Za-z0-9._%+\\-]+(@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,})?$")
            String email,

            @NotBlank String password) {}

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
