package com.yanxi.practice.internal.web;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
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
import com.yanxi.practice.internal.service.PatternLibraryService;
import com.yanxi.practice.internal.service.SpecialTrainingService;
import com.yanxi.question.api.QuestionApi;

/** P4 专项训练端点（用户侧；数据隔离同 P3 红线）。 */
@RestController
@RequestMapping("/api/v1/special")
public class SpecialTrainingController {

    private final SpecialTrainingService specialService;

    private final PatternLibraryService patternLibrary;

    private final QuestionApi questionApi;

    private final JdbcTemplate jdbc;

    public SpecialTrainingController(
            SpecialTrainingService specialService,
            PatternLibraryService patternLibrary,
            QuestionApi questionApi,
            JdbcTemplate jdbc) {
        this.specialService = specialService;
        this.patternLibrary = patternLibrary;
        this.questionApi = questionApi;
        this.jdbc = jdbc;
    }

    /** 专项会话创建（§11 统一入口：nodeId=学科/章节/KP 皆可；patternId=考法专练）。 */
    @PostMapping("/sessions")
    public Result<Map<String, Object>> createSession(
            Authentication auth,
            @RequestParam(required = false) Long schemeId,
            @RequestParam(required = false) Long nodeId,
            @RequestParam(required = false) Long patternId,
            @RequestParam(required = false) Integer count,
            @RequestParam(defaultValue = "ASC") String order) {
        return Result.ok(specialService.createSession(operator(auth), schemeId, nodeId, patternId, count, order));
    }

    /** 节点统计（题量/已做/首次与最近正确率——§19 双口径）。 */
    @GetMapping("/nodes/{nodeId}/stats")
    public Result<Map<String, Object>> nodeStats(Authentication auth, @PathVariable Long nodeId) {
        return Result.ok(specialService.nodeStats(operator(auth), nodeId));
    }

    /** 考法库：按节点（学科/章节/KP 的祖先链）列出考法+真实统计。 */
    @GetMapping("/patterns")
    public Result<List<Map<String, Object>>> patterns(@RequestParam Long nodeId) {
        return Result.ok(patternLibrary.listByNode(nodeId));
    }

    /** 考法详情（定义/统计/代表真题）。 */
    @GetMapping("/patterns/{id}")
    public Result<Map<String, Object>> patternDetail(@PathVariable Long id) {
        return Result.ok(patternLibrary.detail(id));
    }

    /** 相似真题 v1（同 Primary Pattern → KP 降级；不含自身；去重）。 */
    @GetMapping("/questions/{id}/similar")
    public Result<List<Map<String, Object>>> similar(
            @PathVariable Long id, @RequestParam(defaultValue = "5") int limit) {
        return Result.ok(questionApi.similarQuestions(id, Math.min(Math.max(limit, 1), 20)));
    }

    /** 方案学科列表（Scope 数据自然产生——数二无概率论入口，§4 红线）。 */
    @GetMapping("/schemes/{schemeId}/disciplines")
    public Result<List<Map<String, Object>>> disciplines(@PathVariable Long schemeId) {
        List<Map<String, Object>> roots = jdbc.queryForList(
                "SELECT n.id, n.name, n.node_type FROM tax_scheme_scope s "
                        + "JOIN tax_knowledge_node n ON n.id = s.node_id "
                        + "JOIN tax_exam_scheme es ON es.current_version_id = s.scheme_version_id "
                        + "WHERE es.id = ? AND n.node_type = 'SUBJECT' ORDER BY n.sort_order",
                schemeId);
        if (roots.isEmpty()) {
            // scope 根可能直接是学科（node_type=DISCIPLINE）或其子节点——回退取根的直属学科
            roots = jdbc.queryForList(
                    "SELECT DISTINCT n.id, n.name, n.node_type FROM tax_scheme_scope s "
                            + "JOIN tax_knowledge_path ph ON ph.ancestor_id = s.node_id "
                            + "JOIN tax_knowledge_node n ON n.id = ph.descendant_id AND n.node_type = 'SUBJECT' "
                            + "JOIN tax_exam_scheme es ON es.current_version_id = s.scheme_version_id "
                            + "WHERE es.id = ? ORDER BY n.sort_order",
                    schemeId);
        }
        return Result.ok(roots);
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
