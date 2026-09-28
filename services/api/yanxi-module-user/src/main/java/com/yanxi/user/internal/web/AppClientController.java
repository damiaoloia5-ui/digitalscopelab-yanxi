package com.yanxi.user.internal.web;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;

/**
 * P11 客户端支持（48.P11）：
 * - GET /app/version?platform=&channel=&current=：更新检查（op_app_release 最新版 + mandatory 提示；
 *   未发布记录 = 无更新——桌面端 404 不弹错）；
 * - POST /app/devices：设备注册（upsert last_seen）；GET /app/devices：设备列表；
 *   DELETE /app/devices/{id}：下线设备（登录设备管理）。
 * 公开性：version 检查公开（安装前可用）；devices 需登录。
 */
@RestController
@RequestMapping("/api/v1/app")
public class AppClientController {

    private final JdbcTemplate jdbc;

    public AppClientController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/version")
    public Result<Map<String, Object>> checkVersion(
            @RequestParam(defaultValue = "WIN") String platform,
            @RequestParam(defaultValue = "stable") String channel,
            @RequestParam(required = false) String current) {
        if (!platform.matches("WIN|ANDROID") || !channel.matches("stable|beta")) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法平台/渠道");
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT version, mandatory, notes, download_url, published_at FROM op_app_release "
                        + "WHERE platform = ? AND channel = ? AND published_at IS NOT NULL "
                        + "ORDER BY published_at DESC LIMIT 1",
                platform,
                channel);
        Map<String, Object> out = new LinkedHashMap<>();
        if (rows.isEmpty()) {
            out.put("updateAvailable", false);
            out.put("reason", "NO_RELEASE");
            return Result.ok(out);
        }
        Map<String, Object> latest = rows.get(0);
        String latestVersion = String.valueOf(latest.get("version"));
        out.put("latestVersion", latestVersion);
        // TINYINT(1) 经 JDBC 部分驱动映射为 Boolean（P6 同坑——双形态兼容）
        Object mandatory = latest.get("mandatory");
        out.put("mandatory", mandatory instanceof Boolean b ? b : ((Number) mandatory).intValue() == 1);
        out.put("notes", latest.get("notes"));
        out.put("downloadUrl", latest.get("download_url"));
        out.put("publishedAt", String.valueOf(latest.get("published_at")));
        out.put("updateAvailable", current == null || !current.equals(latestVersion));
        return Result.ok(out);
    }

    @PostMapping("/devices")
    public Result<Map<String, Object>> registerDevice(Authentication auth, @RequestBody Map<String, String> body) {
        Long userId = operator(auth);
        String uuid = body.get("deviceUuid");
        if (uuid == null || !uuid.matches("[A-Za-z0-9-]{8,64}")) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "deviceUuid 非法（8-64 位字母数字连字符）");
        }
        String platform = body.getOrDefault("platform", "WIN");
        if (!platform.matches("WIN|ANDROID")) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法平台");
        }
        jdbc.update(
                "INSERT INTO sys_user_device (user_id, device_uuid, platform, device_name, last_seen_at, "
                        + "created_at) VALUES (?, ?, ?, ?, ?, ?) AS new "
                        + "ON DUPLICATE KEY UPDATE last_seen_at = new.last_seen_at, "
                        + "device_name = new.device_name, revoked_at = NULL",
                userId,
                uuid,
                platform,
                body.get("deviceName"),
                Timestamp.valueOf(LocalDateTime.now()),
                Timestamp.valueOf(LocalDateTime.now()));
        return Result.ok(Map.of("registered", true));
    }

    @GetMapping("/devices")
    public Result<List<Map<String, Object>>> devices(Authentication auth) {
        return Result.ok(jdbc.queryForList(
                "SELECT id, platform, device_name, last_seen_at, created_at, revoked_at FROM sys_user_device "
                        + "WHERE user_id = ? ORDER BY last_seen_at DESC",
                operator(auth)));
    }

    @DeleteMapping("/devices/{id}")
    public Result<Map<String, Object>> revokeDevice(Authentication auth, @PathVariable Long id) {
        int n = jdbc.update(
                "UPDATE sys_user_device SET revoked_at = ? WHERE id = ? AND user_id = ? AND revoked_at IS NULL",
                Timestamp.valueOf(LocalDateTime.now()),
                id,
                operator(auth));
        if (n == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND, "设备不存在或已下线");
        }
        return Result.ok(Map.of("revoked", true));
    }

    private static Long operator(Authentication auth) {
        Object principal = auth.getPrincipal();
        if (principal instanceof Number num) {
            return num.longValue();
        }
        try {
            return Long.valueOf(String.valueOf(principal));
        } catch (NumberFormatException e) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "无法识别操作者");
        }
    }
}
