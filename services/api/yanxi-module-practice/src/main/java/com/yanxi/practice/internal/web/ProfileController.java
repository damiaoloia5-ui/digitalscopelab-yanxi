package com.yanxi.practice.internal.web;

import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.practice.internal.service.MasteryService;

/**
 * P10 画像 v2 端点（21.3 / 48.P10）：热力图 / KP 下钻（五因子）/ 高分值薄弱点；
 * admin：全量重算（参数校准后）。
 */
@RestController
@RequestMapping("/api/v1")
public class ProfileController {

    private final MasteryService mastery;

    public ProfileController(MasteryService mastery) {
        this.mastery = mastery;
    }

    @GetMapping("/stats/v2/heatmap")
    public Result<List<Map<String, Object>>> heatmap(Authentication auth) {
        return Result.ok(mastery.heatmap(operator(auth)));
    }

    @GetMapping("/stats/kp/{kpId}/drilldown")
    public Result<Map<String, Object>> drilldown(Authentication auth, @PathVariable Long kpId) {
        return Result.ok(mastery.drilldown(operator(auth), kpId));
    }

    @GetMapping("/stats/v2/weak-hotspots")
    public Result<List<Map<String, Object>>> weakHotspots(
            Authentication auth, @RequestParam(defaultValue = "10") int limit) {
        return Result.ok(mastery.weakHotspots(operator(auth), Math.max(1, Math.min(50, limit))));
    }

    /** 参数校准后全量重算（REVIEWER+ 由 SecurityConfig 前缀放行）。 */
    @PostMapping("/admin/stats/recompute")
    public Result<Map<String, Object>> recompute(Authentication auth, @RequestParam Long userId) {
        operator(auth);
        return Result.ok(mastery.recomputeUser(userId));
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
