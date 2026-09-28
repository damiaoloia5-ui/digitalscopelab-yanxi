package com.yanxi.admin.internal.web;

import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.admin.internal.service.OpsCommandService;
import com.yanxi.admin.internal.service.OpsReportService;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;

/**
 * 运营后台端点（48.P14 / 26.3；/admin/** → REVIEWER+，/api/v1/announcements 用户侧只读）。
 */
@RestController
@RequestMapping("/api/v1")
public class OpsController {

    private final OpsReportService reports;

    private final OpsCommandService commands;

    public OpsController(OpsReportService reports, OpsCommandService commands) {
        this.reports = reports;
        this.commands = commands;
    }

    // ---------- 用户侧（公告只读） ----------

    @GetMapping("/announcements")
    public Result<List<Map<String, Object>>> announcements(Authentication auth) {
        return Result.ok(reports.activeAnnouncements(roleOf(auth)));
    }

    // ---------- admin：Dashboard 与报表 ----------

    @GetMapping("/admin/ops/dashboard")
    public Result<Map<String, Object>> dashboard() {
        return Result.ok(reports.dashboard("ADMIN"));
    }

    @GetMapping("/admin/ops/question-health")
    public Result<Map<String, Object>> questionHealth() {
        return Result.ok(reports.questionHealth());
    }

    // ---------- admin：公告 ----------

    @PostMapping("/admin/ops/announcements")
    public Result<Map<String, Object>> createAnnouncement(Authentication auth, @RequestBody Map<String, Object> body) {
        Integer hours = body.get("hours") instanceof Number n ? n.intValue() : null;
        return Result.ok(commands.createAnnouncement(
                operator(auth),
                (String) body.get("title"),
                (String) body.get("body"),
                (String) body.get("level"),
                (String) body.get("audience"),
                hours));
    }

    @DeleteMapping("/admin/ops/announcements/{id}")
    public Result<Map<String, Object>> unpublish(@PathVariable Long id) {
        return Result.ok(commands.unpublishAnnouncement(id));
    }

    // ---------- admin：Feature Flag ----------

    @GetMapping("/admin/ops/flags")
    public Result<List<Map<String, Object>>> flags() {
        return Result.ok(commands.listFlags());
    }

    @PostMapping("/admin/ops/flags")
    public Result<Map<String, Object>> updateFlag(
            Authentication auth,
            @RequestParam String key,
            @RequestParam boolean enabled,
            @RequestParam(required = false) String rule) {
        return Result.ok(commands.updateFlag(operator(auth), key, enabled, rule));
    }

    @GetMapping("/admin/ops/flags/check")
    public Result<Map<String, Object>> checkFlag(@RequestParam String key, @RequestParam Long userId) {
        return Result.ok(Map.of("key", key, "userId", userId, "enabled", commands.flagEnabledFor(key, userId)));
    }

    // ---------- admin：反馈闭环 ----------

    @GetMapping("/admin/ops/feedback")
    public Result<List<Map<String, Object>>> feedback(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(commands.listFeedback(status, page, size));
    }

    @PostMapping("/admin/ops/feedback/{id}/resolve")
    public Result<Map<String, Object>> resolveFeedback(
            Authentication auth, @PathVariable Long id, @RequestBody Map<String, String> body) {
        return Result.ok(commands.resolveFeedback(operator(auth), id, body.get("resolution")));
    }

    private static String roleOf(Authentication auth) {
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", ""))
                .filter(r -> r.equals("ADMIN") || r.equals("REVIEWER") || r.equals("SUPER_ADMIN"))
                .findFirst()
                .orElse("ALL");
    }

    private static Long operator(Authentication auth) {
        Object principal = auth.getPrincipal();
        if (principal instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.valueOf(String.valueOf(principal));
        } catch (NumberFormatException e) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "无法识别操作者");
        }
    }
}
