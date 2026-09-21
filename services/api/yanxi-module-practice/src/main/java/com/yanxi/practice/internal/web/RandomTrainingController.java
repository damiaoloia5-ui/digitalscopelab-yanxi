package com.yanxi.practice.internal.web;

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
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.practice.internal.service.MockAssemblyService;
import com.yanxi.practice.internal.service.PracticeSessionService;
import com.yanxi.practice.internal.service.RandomTrainingService;

/** P5 随机训练/反记忆/组卷/预设/Reveal 端点。 */
@RestController
@RequestMapping("/api/v1")
public class RandomTrainingController {

    private final RandomTrainingService randomService;

    private final MockAssemblyService assemblyService;

    private final PracticeSessionService sessionService;

    public RandomTrainingController(
            RandomTrainingService randomService,
            MockAssemblyService assemblyService,
            PracticeSessionService sessionService) {
        this.randomService = randomService;
        this.assemblyService = assemblyService;
        this.sessionService = sessionService;
    }

    @PostMapping("/quiz/preview")
    public Result<Map<String, Object>> preview(
            Authentication auth, @RequestBody RandomTrainingService.RandomRequest req) {
        return Result.ok(randomService.preview(operator(auth), req));
    }

    @PostMapping("/quiz/generate")
    public Result<Map<String, Object>> generate(
            Authentication auth, @RequestBody RandomTrainingService.RandomRequest req) {
        return Result.ok(randomService.createSession(operator(auth), req));
    }

    @PostMapping("/mocks/assemble")
    public Result<Map<String, Object>> assemble(
            Authentication auth,
            @RequestParam Long blueprintId,
            @RequestParam(required = false) Integer yearFrom,
            @RequestParam(required = false) Integer yearTo,
            @RequestParam(required = false) Long seed,
            @RequestParam(defaultValue = "AFTER_SUBMIT") String feedbackPolicy,
            @RequestParam(required = false) Integer durationMinutes) {
        Long userId = operator(auth);
        var result = assemblyService.assemble(blueprintId, userId, seed, yearFrom, yearTo);
        // 组卷结果 → 建模考会话（AFTER_SUBMIT 反馈 + 限时）
        var created = sessionService.createFromIds(
                userId,
                "RANDOM",
                result.questionIds(),
                Map.of(
                        "mode",
                        "MOCK",
                        "blueprintId",
                        blueprintId,
                        "feedbackPolicy",
                        feedbackPolicy,
                        "sections",
                        result.sections(),
                        "seed",
                        seed == null ? 0 : seed));
        if (durationMinutes != null) {
            sessionService.setDuration((Long) created.get("sessionId"), durationMinutes);
        }
        Map<String, Object> out = new java.util.LinkedHashMap<>(created);
        out.put("sections", result.sections());
        out.put("totalScore", result.totalScore());
        return Result.ok(out);
    }

    @GetMapping("/sessions/{id}/questions/{order}/reveal")
    public Result<Map<String, Object>> reveal(Authentication auth, @PathVariable Long id, @PathVariable int order) {
        return Result.ok(sessionService.reveal(operator(auth), id, order));
    }

    @PostMapping("/quiz/presets")
    public Result<Map<String, Object>> savePreset(
            Authentication auth, @RequestParam String name, @RequestBody RandomTrainingService.RandomRequest req) {
        return Result.ok(randomService.savePreset(operator(auth), name, req));
    }

    @GetMapping("/quiz/presets")
    public Result<List<Map<String, Object>>> listPresets(Authentication auth) {
        return Result.ok(randomService.listPresets(operator(auth)));
    }

    @DeleteMapping("/quiz/presets/{presetId}")
    public Result<Void> deletePreset(Authentication auth, @PathVariable Long presetId) {
        randomService.deletePreset(operator(auth), presetId);
        return Result.ok(null);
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
