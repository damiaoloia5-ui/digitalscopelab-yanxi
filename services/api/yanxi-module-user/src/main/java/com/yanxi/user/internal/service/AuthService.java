package com.yanxi.user.internal.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.user.internal.dto.AuthDtos.RegisterRequest;
import com.yanxi.user.internal.dto.AuthDtos.TokenPairResponse;
import com.yanxi.user.internal.dto.AuthDtos.UserSummary;
import com.yanxi.user.internal.entity.SysRefreshToken;
import com.yanxi.user.internal.entity.SysUser;
import com.yanxi.user.internal.mapper.RefreshTokenMapper;
import com.yanxi.user.internal.mapper.UserMapper;

/**
 * 认证服务（计划书 39.1）：
 * - Argon2id 哈希；日志与异常均不携带明文密码/令牌；
 * - Refresh Token 轮换式：刷新即作废旧令牌；旧令牌复用视为被盗 → 全端下线。
 */
@Service
public class AuthService {

    private static final Duration REFRESH_TTL = Duration.ofDays(30);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserMapper userMapper;

    private final RefreshTokenMapper refreshTokenMapper;

    private final PasswordEncoder passwordEncoder;

    private final JwtService jwtService;

    private final TokenRevocationService tokenRevocationService;

    public AuthService(
            UserMapper userMapper,
            RefreshTokenMapper refreshTokenMapper,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            TokenRevocationService tokenRevocationService) {
        this.userMapper = userMapper;
        this.refreshTokenMapper = refreshTokenMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenRevocationService = tokenRevocationService;
    }

    @Transactional
    public TokenPairResponse register(RegisterRequest request) {
        if (userMapper.findByEmail(request.email()) != null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "邮箱已注册");
        }
        SysUser user = new SysUser();
        user.setUuid(UUID.randomUUID().toString());
        user.setEmail(request.email());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setNickname(request.nickname());
        user.setRole("USER");
        user.setStatus("ACTIVE");
        user.setRegisteredAt(LocalDateTime.now());
        // 默认头像：随机分配一枚内置几何头像（上传自定义后覆盖）
        user.setAvatarObjectKey(com.yanxi.user.internal.web.AvatarDefaultsController.randomKey());
        userMapper.insert(user);
        return issueTokens(user);
    }

    @Transactional
    public TokenPairResponse login(String email, String password) {
        SysUser user = userMapper.findByEmail(email);
        if (user == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "邮箱或密码错误");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "账号不可用");
        }
        user.setLastLoginAt(LocalDateTime.now());
        userMapper.updateById(user);
        return issueTokens(user);
    }

    @Transactional
    public TokenPairResponse refresh(String rawRefreshToken) {
        SysRefreshToken stored = refreshTokenMapper.findByHash(sha256Hex(rawRefreshToken));
        if (stored == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "刷新令牌无效");
        }
        if (stored.getRevokedAt() != null) {
            // 复用已轮换/已吊销令牌 → 判定泄露，全端下线（计划书 39.1）。
            // 吊销须独立事务：本方法随后抛异常，同事务会被回滚。
            tokenRevocationService.revokeAllForUser(stored.getUserId());
            throw new ApiException(ErrorCode.UNAUTHORIZED, "检测到刷新令牌复用，已注销该用户全部会话");
        }
        if (stored.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "刷新令牌已过期");
        }
        SysUser user = userMapper.selectById(stored.getUserId());
        if (user == null || !"ACTIVE".equals(user.getStatus())) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "账号不可用");
        }
        SysRefreshToken rotated = insertRefreshToken(user.getId());
        stored.setRevokedAt(LocalDateTime.now());
        stored.setRotatedToId(rotated.getId());
        refreshTokenMapper.updateById(stored);
        return new TokenPairResponse(
                jwtService.issue(user.getId(), user.getRole()), rotated.getRawForResponse(), JwtService.TTL_SECONDS);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        SysRefreshToken stored = refreshTokenMapper.findByHash(sha256Hex(rawRefreshToken));
        if (stored != null && stored.getRevokedAt() == null) {
            stored.setRevokedAt(LocalDateTime.now());
            refreshTokenMapper.updateById(stored);
        }
    }

    public UserSummary summaryOf(long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return new UserSummary(
                user.getId(),
                user.getUuid(),
                user.getEmail(),
                user.getNickname(),
                user.getRole(),
                user.getStatus(),
                avatarUrlOf(user.getUuid(), user.getAvatarObjectKey()),
                parseSchemeIds(user.getTargetSchemeIds()));
    }

    /** 备考科目 JSON 列 → ID 列表（空/坏数据=空数组，不炸 /me）。 */
    public static java.util.List<Long> parseSchemeIds(String json) {
        if (json == null || json.isBlank()) {
            return java.util.List.of();
        }
        try {
            return JSON_MAPPER.readValue(
                    json, new com.fasterxml.jackson.core.type.TypeReference<java.util.List<Long>>() {});
        } catch (Exception e) {
            return java.util.List.of();
        }
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON_MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();

    /**
     * 头像展示路径（相对路径 /api/v1/avatar/{uuid}?v=内容散列）：
     * 不发 MinIO 预签名 URL——其 host 是容器内网段，浏览器/手机不可达；
     * 客户端以各自 API 基址拼接本路径，经 API 流式输出（端点公开只读）。
     */
    public String avatarUrlOf(String uuid, String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return null;
        }
        // 内置默认头像（builtin/NN.png → 公开静态端点，内容不变无需 v 参数）
        if (objectKey.startsWith("builtin/")) {
            return com.yanxi.user.internal.web.AvatarDefaultsController.urlOf(objectKey);
        }
        String hash8 = objectKey.substring(objectKey.lastIndexOf('/') + 1, objectKey.lastIndexOf('.'));
        return "/api/v1/avatar/" + uuid + "?v=" + hash8.substring(0, Math.min(8, hash8.length()));
    }

    private TokenPairResponse issueTokens(SysUser user) {
        SysRefreshToken refresh = insertRefreshToken(user.getId());
        return new TokenPairResponse(
                jwtService.issue(user.getId(), user.getRole()), refresh.getRawForResponse(), JwtService.TTL_SECONDS);
    }

    private SysRefreshToken insertRefreshToken(Long userId) {
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        SysRefreshToken token = new SysRefreshToken();
        token.setUserId(userId);
        token.setTokenHash(sha256Hex(rawToken));
        token.setExpiresAt(LocalDateTime.now().plus(REFRESH_TTL));
        // rawForResponse 不落库：仅本次响应携带，入库前置空
        token.setRawForResponse(rawToken);
        refreshTokenMapper.insert(token);
        return token;
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
