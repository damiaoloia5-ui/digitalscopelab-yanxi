package com.yanxi.practice.internal.web;

import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.practice.internal.service.WrongBookService;

/**
 * P6 错题本 + 学习数据端点（计划书 20 章 / 36.2 WRONGBOOK+PROFILE 组）。
 * 17.I 错题重练 / 17.M 收藏训练 / 17.J 薄弱点规则版 复用 P3 训练引擎建会话。
 */
@RestController
@RequestMapping("/api/v1")
public class WrongBookController {

    private final WrongBookService wrongBook;

    public WrongBookController(WrongBookService wrongBook) {
        this.wrongBook = wrongBook;
    }

    @GetMapping("/wrongbook")
    public Result<List<Map<String, Object>>> list(
            Authentication auth,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String errorType,
            @RequestParam(required = false, defaultValue = "RECENT") String sort,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(wrongBook.list(operator(auth), status, errorType, sort, page, size));
    }

    @GetMapping("/wrongbook/today-review")
    public Result<List<Map<String, Object>>> todayReview(Authentication auth) {
        return Result.ok(wrongBook.todayReview(operator(auth)));
    }

    @GetMapping("/wrongbook/{questionId}")
    public Result<Map<String, Object>> detail(Authentication auth, @PathVariable Long questionId) {
        return Result.ok(wrongBook.detail(operator(auth), questionId));
    }

    @PatchMapping("/wrongbook/{questionId}/error-types")
    public Result<Void> updateErrorTypes(
            Authentication auth, @PathVariable Long questionId, @RequestBody List<String> types) {
        wrongBook.updateErrorTypes(operator(auth), questionId, types);
        return Result.ok(null);
    }

    /** 17.I 错题重练：今日队列（默认）或显式题集 → WRONGBOOK 会话。 */
    @PostMapping("/wrongbook/review-session")
    public Result<Map<String, Object>> reviewSession(
            Authentication auth, @RequestBody(required = false) Map<String, Object> body) {
        Long user = operator(auth);
        List<Long> questionIds = null;
        if (body != null && body.get("questionIds") instanceof List<?> raw) {
            questionIds = raw.stream().map(v -> Long.valueOf(String.valueOf(v))).toList();
        }
        Integer limit = intOrNull(body, "limit");
        Integer duration = intOrNull(body, "durationMinutes");
        return Result.ok(wrongBook.reviewSession(user, questionIds, limit, duration));
    }

    /** 17.M 收藏训练。 */
    @PostMapping("/favorites/session")
    public Result<Map<String, Object>> favoriteSession(
            Authentication auth,
            @RequestParam(required = false) String groupName,
            @RequestParam(required = false) Integer durationMinutes) {
        return Result.ok(wrongBook.favoriteSession(operator(auth), groupName, durationMinutes));
    }

    /** 17.J 薄弱点训练规则版（P10 升级完整掌握度模型）。 */
    @PostMapping("/weakness/session")
    public Result<Map<String, Object>> weaknessSession(
            Authentication auth,
            @RequestParam(required = false) Integer kpCount,
            @RequestParam(required = false) Integer questionCount) {
        return Result.ok(wrongBook.weaknessSession(operator(auth), kpCount, questionCount));
    }

    @GetMapping("/stats/overview")
    public Result<Map<String, Object>> overview(Authentication auth) {
        return Result.ok(wrongBook.statsOverview(operator(auth)));
    }

    /** 模考历史（PROFILE 组 36.2：GET /stats/mock-history）。 */
    @GetMapping("/stats/mock-history")
    public Result<List<Map<String, Object>>> mockHistory(
            Authentication auth,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(wrongBook.mockHistory(operator(auth), page, size));
    }

    private static Integer intOrNull(Map<String, Object> body, String key) {
        if (body == null || body.get(key) == null) {
            return null;
        }
        try {
            return Integer.valueOf(String.valueOf(body.get(key)));
        } catch (NumberFormatException e) {
            return null;
        }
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
