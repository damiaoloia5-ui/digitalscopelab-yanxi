package com.yanxi.practice.internal.web;

import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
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
import com.yanxi.practice.internal.service.FavoriteService;
import com.yanxi.practice.internal.service.PracticeSessionService;

/**
 * 用户训练端点（/api/v1/sessions 等，36.2 PRACTICE 组；登录用户）。
 * 数据隔离：所有操作绑定 Authentication 中的 userId（§14 红线）。
 */
@RestController
@RequestMapping("/api/v1")
public class PracticeController {

    private final PracticeSessionService sessionService;

    private final FavoriteService favoriteService;

    public PracticeController(PracticeSessionService sessionService, FavoriteService favoriteService) {
        this.sessionService = sessionService;
        this.favoriteService = favoriteService;
    }

    // ---------- Session ----------

    @PostMapping("/sessions")
    public Result<Map<String, Object>> create(
            Authentication auth, @RequestBody PracticeSessionService.CreateRequest req) {
        return Result.ok(sessionService.create(operator(auth), req));
    }

    /** 最近会话列表（首页「最近训练」数据面——UI 检验实测补齐：此前该端点缺失返回 500）。 */
    @GetMapping("/sessions")
    public Result<List<Map<String, Object>>> list(Authentication auth, @RequestParam(defaultValue = "1") long page) {
        return Result.ok(sessionService.recentSessions(operator(auth), page));
    }

    @GetMapping("/sessions/{id}")
    public Result<Map<String, Object>> detail(Authentication auth, @PathVariable Long id) {
        return Result.ok(sessionService.detail(operator(auth), id));
    }

    @PostMapping("/sessions/{id}/start")
    public Result<Map<String, Object>> start(Authentication auth, @PathVariable Long id) {
        return Result.ok(sessionService.start(operator(auth), id));
    }

    @PostMapping("/sessions/{id}/pause")
    public Result<Map<String, Object>> pause(Authentication auth, @PathVariable Long id) {
        return Result.ok(sessionService.pause(operator(auth), id));
    }

    @PostMapping("/sessions/{id}/submit")
    public Result<Map<String, Object>> submit(Authentication auth, @PathVariable Long id) {
        return Result.ok(sessionService.submit(operator(auth), id));
    }

    /** 大题自评（结果页对照标准答案后确认 对/半对/错——AI 未配置时的人工兜底闭环）。 */
    @PostMapping("/sessions/{id}/instances/{instanceId}/self-grade")
    public Result<Map<String, Object>> selfGrade(
            Authentication auth,
            @PathVariable Long id,
            @PathVariable Long instanceId,
            @RequestBody Map<String, String> body) {
        return Result.ok(sessionService.selfGrade(operator(auth), id, instanceId, body.get("result")));
    }

    @GetMapping("/sessions/{id}/result")
    public Result<Map<String, Object>> result(Authentication auth, @PathVariable Long id) {
        return Result.ok(sessionService.result(operator(auth), id));
    }

    // ---------- Question / Answer ----------

    @GetMapping("/sessions/{id}/questions/{order}")
    public Result<Map<String, Object>> questionAt(Authentication auth, @PathVariable Long id, @PathVariable int order) {
        return Result.ok(sessionService.questionAt(operator(auth), id, order));
    }

    @PostMapping("/sessions/{id}/answers")
    public Result<Map<String, Object>> saveAnswer(
            Authentication auth, @PathVariable Long id, @RequestBody PracticeSessionService.SaveAnswerRequest req) {
        return Result.ok(sessionService.saveAnswer(operator(auth), id, req));
    }

    // ---------- Favorites ----------

    @PostMapping("/favorites/toggle")
    public Result<Map<String, Object>> toggleFavorite(
            Authentication auth, @RequestParam Long questionId, @RequestParam(required = false) String groupName) {
        return Result.ok(favoriteService.toggle(operator(auth), questionId, groupName));
    }

    @GetMapping("/favorites")
    public Result<List<Map<String, Object>>> favorites(Authentication auth) {
        return Result.ok(favoriteService.list(operator(auth)));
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
