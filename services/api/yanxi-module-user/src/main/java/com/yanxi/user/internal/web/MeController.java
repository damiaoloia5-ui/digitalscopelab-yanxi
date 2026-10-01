package com.yanxi.user.internal.web;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.user.internal.dto.AuthDtos.UserSummary;
import com.yanxi.user.internal.entity.SysUser;
import com.yanxi.user.internal.mapper.UserMapper;
import com.yanxi.user.internal.service.AuthService;
import com.yanxi.user.internal.service.AvatarStorage;
import com.yanxi.user.internal.service.TokenRevocationService;

/**
 * 个人中心（/api/v1/me）：昵称/头像/密码自助管理。
 * - PATCH /me：改昵称（1-32 字）；
 * - PUT  /me/password：改密码（校验原密码；成功后吊销全部刷新令牌=其他设备强制重新登录）；
 * - POST /me/avatar：上传头像（multipart；类型白名单 + ≤2MB；对象键服务端生成）；
 * - GET  /me/avatar：头像短时签名 URL（客户端刷新展示用）。
 */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    /** 头像约束：与主流站点一致的克制上限（原图直存，缩放交给客户端 object-fit）。 */
    private static final long AVATAR_MAX_BYTES = 2L * 1024 * 1024;

    private static final Set<String> AVATAR_TYPES =
            Set.of(MediaType.IMAGE_PNG_VALUE, "image/jpeg", "image/webp", "image/gif");

    private final UserMapper userMapper;

    private final AuthService authService;

    private final AvatarStorage avatarStorage;

    private final PasswordEncoder passwordEncoder;

    private final TokenRevocationService tokenRevocationService;

    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public MeController(
            UserMapper userMapper,
            AuthService authService,
            AvatarStorage avatarStorage,
            PasswordEncoder passwordEncoder,
            TokenRevocationService tokenRevocationService,
            org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.userMapper = userMapper;
        this.authService = authService;
        this.avatarStorage = avatarStorage;
        this.passwordEncoder = passwordEncoder;
        this.tokenRevocationService = tokenRevocationService;
        this.jdbc = jdbc;
    }

    public record NicknameRequest(
            @NotBlank @Size(min = 1, max = 32, message = "昵称长度 1-32")
            String nickname) {}

    public record PasswordRequest(
            @NotBlank String oldPassword,

            @NotBlank @Size(min = 8, max = 72, message = "新密码长度 8-72")
            String newPassword) {}

    /** 选科请求：科目方案 ID（可多选，去重；传空数组=清空选科）。 */
    public record TargetSchemesRequest(java.util.List<Long> schemeIds) {}

    /**
     * 设置备考科目（选科）：写入 sys_user.target_scheme_ids（JSON 数组）。
     * 校验：ID 必须存在于 tax_exam_scheme 且 ACTIVE（跨模块直查同库——practice 模块
     * WrongBookService JOIN taxonomy 表同款惯例）；上限 10 个防止恶意大 payload。
     */
    @PatchMapping("/schemes")
    public Result<UserSummary> updateTargetSchemes(Authentication auth, @RequestBody TargetSchemesRequest req) {
        SysUser user = requireUser(auth);
        java.util.List<Long> requested = req.schemeIds() == null
                ? java.util.List.of()
                : req.schemeIds().stream()
                        .filter(java.util.Objects::nonNull)
                        .distinct()
                        .toList();
        if (requested.size() > 10) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "备考科目最多选择 10 个");
        }
        java.util.List<Long> valid = requested.isEmpty()
                ? java.util.List.of()
                : jdbc.queryForList(
                        "SELECT id FROM tax_exam_scheme WHERE id IN ("
                                + String.join(",", java.util.Collections.nCopies(requested.size(), "?"))
                                + ") AND status = 'ACTIVE' ORDER BY id",
                        Long.class,
                        requested.toArray());
        user.setTargetSchemeIds(valid.isEmpty() ? null : toJson(valid));
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        return Result.ok(authService.summaryOf(user.getId()));
    }

    private String toJson(Object value) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "选科保存失败");
        }
    }

    @PatchMapping
    public Result<UserSummary> updateNickname(Authentication auth, @Valid @RequestBody NicknameRequest req) {
        SysUser user = requireUser(auth);
        user.setNickname(req.nickname().trim());
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        return Result.ok(authService.summaryOf(user.getId()));
    }

    @PutMapping("/password")
    public Result<Map<String, Object>> changePassword(Authentication auth, @Valid @RequestBody PasswordRequest req) {
        SysUser user = requireUser(auth);
        if (!passwordEncoder.matches(req.oldPassword(), user.getPasswordHash())) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "原密码错误");
        }
        if (passwordEncoder.matches(req.newPassword(), user.getPasswordHash())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "新密码不能与原密码相同");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        // 成熟软件行为：改密后吊销全部刷新令牌——其他设备强制重新登录（当前 access 最长再活 TTL）
        tokenRevocationService.revokeAllForUser(user.getId());
        return Result.ok(Map.of("changed", true, "note", "密码已修改，其他设备需重新登录"));
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<Map<String, Object>> uploadAvatar(Authentication auth, @RequestPart("file") MultipartFile file) {
        SysUser user = requireUser(auth);
        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "请选择图片文件");
        }
        if (file.getSize() > AVATAR_MAX_BYTES) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "头像不能超过 2MB");
        }
        String contentType = file.getContentType() == null
                ? ""
                : file.getContentType().toLowerCase(Locale.ROOT).split(";")[0];
        if (!AVATAR_TYPES.contains(contentType)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "仅支持 PNG/JPEG/WebP/GIF 图片");
        }
        String ext =
                switch (contentType) {
                    case "image/png" -> "png";
                    case "image/jpeg" -> "jpg";
                    case "image/webp" -> "webp";
                    case "image/gif" -> "gif";
                    default -> "bin";
                };
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "读取文件失败");
        }
        // 服务端生成键（内容寻址）：同图重复上传自然去重，客户端零控制
        String key = "avatar/u/" + user.getId() + "/" + sha256Hex(bytes) + "." + ext;
        try {
            avatarStorage.put(key, new ByteArrayInputStream(bytes), bytes.length, contentType);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "头像上传失败（对象存储不可用）");
        }
        user.setAvatarObjectKey(key);
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        return Result.ok(Map.of("avatarUrl", authService.avatarUrlOf(user.getUuid(), key)));
    }

    private SysUser requireUser(Authentication auth) {
        Object principal = auth.getPrincipal();
        long userId;
        if (principal instanceof Number n) {
            userId = n.longValue();
        } else {
            try {
                userId = Long.parseLong(String.valueOf(principal));
            } catch (NumberFormatException e) {
                throw new ApiException(ErrorCode.UNAUTHORIZED, "无法识别操作者");
            }
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "账号不存在");
        }
        return user;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
