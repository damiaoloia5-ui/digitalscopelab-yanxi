package com.yanxi.grading.internal.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * 分层提示（计划书 22.8 / 36.2 HINT）：1 考点 / 2 总体思路 / 3 关键公式步骤 / 4 部分解法。
 * 使用记录 hint_used_count（进入 attempt → 掌握度 hint_penalty 与 SM q 值由 P6 闭环消费）。
 * 完整解析独立于提示（reveal 策略不变）。
 */
@Service
public class HintService {

    private final JdbcTemplate jdbc;

    public HintService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 取第 level 级提示（不可跳级：必须先看低级——模拟真实求助节奏）。 */
    public Map<String, Object> getHint(Long userId, Long questionId, int level, Long attemptId) {
        if (level < 1 || level > 4) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "提示层级 1-4");
        }
        if (level > 1) {
            // 跳级限制按用户使用进度：本 attempt 已用提示数须 ≥ level-1
            if (attemptId == null) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "分级提示需关联作答（attemptId）");
            }
            Integer used = jdbc.queryForObject(
                    "SELECT hint_used_count FROM gr_attempt WHERE id = ? AND user_id = ?",
                    Integer.class,
                    attemptId,
                    userId);
            if (used == null || used < level - 1) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "请先查看低层级提示");
            }
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT level, content_blocks FROM qb_question_hint WHERE question_id = ? AND level = ?",
                questionId,
                level);
        if (rows.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "该题未配置第 " + level + " 级提示");
        }
        if (attemptId != null) {
            // gr_attempt 无 updated_at（V500 结构）
            jdbc.update(
                    "UPDATE gr_attempt SET hint_used_count = hint_used_count + 1 WHERE id = ? AND user_id = ?",
                    attemptId,
                    userId);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("questionId", questionId);
        out.put("level", level);
        out.put("contentBlocks", rows.get(0).get("content_blocks"));
        return out;
    }
}
