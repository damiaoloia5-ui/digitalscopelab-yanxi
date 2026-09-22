package com.yanxi.question.internal.web;

import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.question.internal.service.AiAssistService;

/**
 * AI 助教端点（48.P8；用户指令 §八/§九）。
 * 用户侧：explain（做题/错题场景即时讲解）；管理侧：标注/起草/变式（REVIEWER+）。
 * Flag 关闭 → AI_FEATURE_DISABLED（1601）；Provider 未配置 → AI_PROVIDER_NOT_CONFIGURED（1600）。
 */
@RestController
@RequestMapping("/api/v1")
public class AiAssistController {

    private final AiAssistService aiAssist;

    public AiAssistController(AiAssistService aiAssist) {
        this.aiAssist = aiAssist;
    }

    /** 学习解释（受限上下文；用户作答不落库）。 */
    @PostMapping("/questions/{questionId}/explain")
    public Result<Map<String, Object>> explain(
            Authentication auth, @PathVariable Long questionId, @RequestBody Map<String, String> body) {
        return Result.ok(aiAssist.explain(operator(auth), questionId, body.get("kind"), body.get("userAnswer")));
    }

    /** 错因标签建议（错题本）。 */
    @PostMapping("/questions/{questionId}/wrong-reason-suggest")
    public Result<Map<String, Object>> wrongReason(
            Authentication auth, @PathVariable Long questionId, @RequestBody Map<String, Object> body) {
        Long timeSpent = null;
        if (body.get("timeSpentMs") instanceof Number n) {
            timeSpent = n.longValue();
        }
        return Result.ok(aiAssist.suggestWrongReason(
                operator(auth), questionId, String.valueOf(body.get("userAnswer")), timeSpent));
    }

    /** 知识点 AI 初标（candidate）。 */
    @PostMapping("/admin/questions/{questionId}/ai-tag/kp")
    public Result<Map<String, Object>> tagKp(
            Authentication auth, @PathVariable Long questionId, @RequestBody List<Long> kpCandidateIds) {
        return Result.ok(aiAssist.tagKnowledgePoints(operator(auth), questionId, kpCandidateIds));
    }

    /** 考法 AI 初标（candidate）。 */
    @PostMapping("/admin/questions/{questionId}/ai-tag/pattern")
    public Result<Map<String, Object>> tagPattern(
            Authentication auth, @PathVariable Long questionId, @RequestBody List<Long> patternCandidateIds) {
        return Result.ok(aiAssist.tagPatterns(operator(auth), questionId, patternCandidateIds));
    }

    /** 解析起草（DRAFT 独立表，人工审核后采纳）。 */
    @PostMapping("/admin/questions/{questionId}/explanation-draft")
    public Result<Map<String, Object>> draftExplanation(Authentication auth, @PathVariable Long questionId) {
        return Result.ok(aiAssist.draftExplanation(operator(auth), questionId));
    }

    /** 变式题生成（Flag 默认关；预览形态，入库待审核流完善）。 */
    @PostMapping("/admin/questions/{questionId}/variants")
    public Result<Map<String, Object>> variants(Authentication auth, @PathVariable Long questionId) {
        return Result.ok(aiAssist.generateVariant(operator(auth), questionId));
    }

    /** 成本看板（与 ai_call_log 汇总一致）。 */
    @GetMapping("/admin/ai/costs")
    public Result<Map<String, Object>> costs() {
        return Result.ok(aiAssist.costDashboard());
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
