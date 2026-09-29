package com.yanxi.user.internal.security;

import java.nio.charset.StandardCharsets;
import java.util.List;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.user.internal.service.JwtService;

/**
 * 安全链（计划书 39 章）：
 * - 无状态 JWT；CSRF 关闭（非 Cookie 认证）；
 * - 公开：健康检查/文档/认证入口/考试体系只读；
 * - /api/v1/admin/**：REVIEWER 及以上（RBAC 39.2）；
 * - 密码 Argon2id；401/403 统一返回 Result JSON。
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        // Security 7 移除无参构造：OWASP 推荐（盐 16B/哈希 32B/并行 1/内存 16MB/迭代 2）
        return new Argon2PasswordEncoder(16, 32, 1, 16384, 2);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtService jwtService,
            ObjectMapper objectMapper,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource corsSource)
            throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsSource))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.requestMatchers(
                                "/healthz",
                                "/version",
                                "/actuator/**",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/error")
                        .permitAll()
                        .requestMatchers("/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/refresh")
                        .permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/v1/app/version")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET, "/api/v1/exams/**", "/api/v1/schemes/**", "/api/v1/question-types")
                        .permitAll()
                        // 头像公开只读（展示资产；uuid v4 不可枚举，AvatarController 校验格式）
                        .requestMatchers(HttpMethod.GET, "/api/v1/avatar/*")
                        .permitAll()
                        // 内置默认头像公开只读（注册随机分配；内容不变长缓存）
                        .requestMatchers(HttpMethod.GET, "/api/v1/avatar-default/*")
                        .permitAll()
                        // 内容图公开只读（题目 image 块：公式保真截图等，键服务端生成）
                        .requestMatchers(HttpMethod.GET, "/api/v1/content-images/**")
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**")
                        .hasAnyRole("REVIEWER", "ADMIN", "SUPER_ADMIN")
                        .anyRequest()
                        .authenticated())
                .exceptionHandling(handling -> handling.authenticationEntryPoint((request, response, ex) ->
                                writeResult(response, HttpServletResponse.SC_UNAUTHORIZED, objectMapper))
                        .accessDeniedHandler((request, response, ex) ->
                                writeResult(response, HttpServletResponse.SC_FORBIDDEN, objectMapper)))
                .addFilterBefore(new JwtAuthFilter(jwtService), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${yanxi.cors.allowed-origins:http://localhost:5173}") List<String> allowedOrigins) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of(
                HttpMethod.GET.name(),
                HttpMethod.POST.name(),
                HttpMethod.PUT.name(),
                HttpMethod.PATCH.name(),
                HttpMethod.DELETE.name(),
                HttpMethod.OPTIONS.name()));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    private static void writeResult(HttpServletResponse response, int status, ObjectMapper objectMapper)
            throws java.io.IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ErrorCode code = status == HttpServletResponse.SC_UNAUTHORIZED ? ErrorCode.UNAUTHORIZED : ErrorCode.FORBIDDEN;
        response.getWriter().write(objectMapper.writeValueAsString(Result.error(code)));
    }
}
