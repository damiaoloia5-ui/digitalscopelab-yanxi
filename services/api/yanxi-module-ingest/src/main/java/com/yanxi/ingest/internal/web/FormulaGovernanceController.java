package com.yanxi.ingest.internal.web;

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
import com.yanxi.ingest.internal.service.FormulaGovernanceService;

/**
 * P7 公式治理台 + 原题视图（计划书 15.1/15.4/48.P7）。
 * /admin/formula/**：REVIEWER+（SecurityConfig 前缀规则）；
 * /questions/{id}/original-image：登录用户（原题截图切换视图的数据面）。
 */
@RestController
@RequestMapping("/api/v1")
public class FormulaGovernanceController {

    private final FormulaGovernanceService governance;

    public FormulaGovernanceController(FormulaGovernanceService governance) {
        this.governance = governance;
    }

    @PostMapping("/admin/formula/govern")
    public Result<Map<String, Object>> governAll(Authentication auth) {
        operator(auth);
        return Result.ok(governance.governAll());
    }

    @GetMapping("/admin/formula")
    public Result<List<Map<String, Object>>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(governance.list(status, page, size));
    }

    @PostMapping("/admin/formula/{id}/verdict")
    public Result<Map<String, Object>> verdict(
            Authentication auth, @PathVariable Long id, @RequestParam String status) {
        return Result.ok(governance.verdict(id, status, operator(auth)));
    }

    /** VALIDATED 比例报告（48.P7 验收）。 */
    @GetMapping("/admin/formula/report")
    public Result<Map<String, Object>> report() {
        return Result.ok(governance.report());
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
