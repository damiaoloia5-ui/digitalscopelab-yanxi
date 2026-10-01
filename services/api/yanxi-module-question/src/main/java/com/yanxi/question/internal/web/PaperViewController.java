package com.yanxi.question.internal.web;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;

/**
 * 套卷列表（用户侧，登录可读）：按科目列可练套卷——年份倒序、仅含有已发布题目的卷
 * （卷自身 status 是编辑口径，用户侧以「可做题目数>0」为准）。
 * 每行附可练题数与卷面总分，供整卷训练选择页展示。
 */
@RestController
@RequestMapping("/api/v1/papers")
public class PaperViewController {

    private final JdbcTemplate jdbc;

    public PaperViewController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public Result<List<Map<String, Object>>> list(
            @RequestParam Long schemeId,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "100") long size) {
        if (schemeId == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "schemeId 必填");
        }
        long safeSize = Math.min(Math.max(size, 1), 200);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT p.id, p.year, p.name, "
                        + "COUNT(CASE WHEN q.publish_status = 'PUBLISHED' THEN 1 END) AS question_count, "
                        + "SUM(CASE WHEN q.publish_status = 'PUBLISHED' THEN pq.score ELSE 0 END) AS total_score "
                        + "FROM qb_paper p "
                        + "JOIN qb_paper_question pq ON pq.paper_id = p.id "
                        + "JOIN qb_question q ON q.id = pq.question_id "
                        + "WHERE (p.scheme_id = ? OR q.scheme_id = ?) "
                        + "GROUP BY p.id, p.year, p.name "
                        + "HAVING question_count > 0 "
                        + "ORDER BY p.year DESC, p.id DESC "
                        + "LIMIT ?, ?",
                schemeId,
                schemeId,
                (page - 1) * safeSize,
                safeSize);
        return Result.ok(rows);
    }
}
