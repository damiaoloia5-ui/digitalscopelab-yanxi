package com.yanxi.user.internal.service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Access JWT（HS256，15 min，含 uid/role/jti；计划书 39.1）。
 * 密钥只从环境变量注入（YANXI_JWT_SECRET，>=32 字节），不足即启动失败——不留默认口令。
 */
@Service
public class JwtService {

    public static final long TTL_SECONDS = Duration.ofMinutes(15).toSeconds();

    private static final String ISSUER = "yanxi";

    private final SecretKey key;

    public JwtService(@Value("${yanxi.jwt.secret:}") String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("yanxi.jwt.secret 未配置或长度不足 32 字节（请经 YANXI_JWT_SECRET 环境变量注入）");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String issue(long userId, String role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("role", role)
                .id(UUID.randomUUID().toString())
                .issuer(ISSUER)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(TTL_SECONDS)))
                .signWith(key)
                .compact();
    }

    /** 校验并解析；签名错误/过期/非本系统签发均抛 JwtException → 调用方按未认证处理。 */
    public ParsedToken verify(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(ISSUER)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return new ParsedToken(Long.valueOf(claims.getSubject()), claims.get("role", String.class));
    }

    /** 防误用：显式声明校验失败如何转为业务异常（过滤器内仅静默跳过）。 */
    public ParsedToken verifyOrThrow(String token) {
        try {
            return verify(token);
        } catch (RuntimeException e) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "访问令牌无效或已过期");
        }
    }

    public record ParsedToken(long userId, String role) {}
}
