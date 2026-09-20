package com.yanxi.user.internal.web;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.Result;
import com.yanxi.user.internal.dto.AuthDtos.LoginRequest;
import com.yanxi.user.internal.dto.AuthDtos.RefreshRequest;
import com.yanxi.user.internal.dto.AuthDtos.RegisterRequest;
import com.yanxi.user.internal.dto.AuthDtos.TokenPairResponse;
import com.yanxi.user.internal.dto.AuthDtos.UserSummary;
import com.yanxi.user.internal.service.AuthService;

/** 认证端点（/api/v1/auth，契约见 docs/api/openapi.yaml）。 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public Result<TokenPairResponse> register(@Valid @RequestBody RegisterRequest request) {
        return Result.ok(authService.register(request));
    }

    @PostMapping("/login")
    public Result<TokenPairResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(authService.login(request.email(), request.password()));
    }

    @PostMapping("/refresh")
    public Result<TokenPairResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return Result.ok(authService.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    public Result<Void> logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request.refreshToken());
        return Result.ok();
    }

    @GetMapping("/me")
    public Result<UserSummary> me(Authentication authentication) {
        long userId = (Long) authentication.getPrincipal();
        return Result.ok(authService.summaryOf(userId));
    }
}
