package com.yanxi.admin.internal.web;

import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.admin.internal.service.ContentOpsService;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;

/**
 * 内容运营端点（RP-4 · 总指令 §四/五；REVIEWER+）：
 * 覆盖 Dashboard（年份/学科/题型/审核概览）+ 批量元数据绑定 + 审核下一题流。
 * 红线：不降低 HUMAN_VERIFIED 标准、不绕过发布门禁。
 */
@RestController
@RequestMapping("/api/v1/admin/content")
public class ContentOpsController {

    private final ContentOpsService content;

    public ContentOpsController(ContentOpsService content) {
        this.content = content;
    }

    // ---------- 覆盖 Dashboard ----------

    @GetMapping("/coverage/year")
    public Result<List<Map<String, Object>>> coverageByYear(@RequestParam(required = false) Long schemeId) {
        return Result.ok(content.coverageByYear(schemeId));
    }

    @GetMapping("/coverage/discipline")
    public Result<List<Map<String, Object>>> coverageByDiscipline() {
        return Result.ok(content.coverageByDiscipline());
    }

    @GetMapping("/coverage/type")
    public Result<List<Map<String, Object>>> coverageByType() {
        return Result.ok(content.coverageByType());
    }

    @GetMapping("/review/overview")
    public Result<Map<String, Object>> reviewOverview() {
        return Result.ok(content.reviewOverview());
    }

    // ---------- 批量元数据（低风险字段） ----------

    @PostMapping("/batch/kp")
    public Result<Map<String, Object>> batchKp(Authentication auth, @RequestBody Map<String, Object> body) {
        return Result.ok(
                content.batchAssignKp(operator(auth), longList(body.get("questionIds")), longOf(body.get("kpNodeId"))));
    }

    @PostMapping("/batch/pattern")
    public Result<Map<String, Object>> batchPattern(Authentication auth, @RequestBody Map<String, Object> body) {
        return Result.ok(content.batchAssignPattern(
                operator(auth), longList(body.get("questionIds")), longOf(body.get("patternId"))));
    }

    // ---------- 审核下一题流 ----------

    @GetMapping("/review/next")
    public Result<Map<String, Object>> reviewNext(
            @RequestParam Long paperId, @RequestParam(defaultValue = "0") long offset) {
        return Result.ok(content.reviewQueueNext(paperId, offset));
    }

    private static List<Long> longList(Object raw) {
        if (!(raw instanceof List<?> list)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "questionIds 必须为数组");
        }
        return list.stream().map(v -> Long.valueOf(String.valueOf(v))).toList();
    }

    private static Long longOf(Object v) {
        return v == null ? null : Long.valueOf(String.valueOf(v));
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
