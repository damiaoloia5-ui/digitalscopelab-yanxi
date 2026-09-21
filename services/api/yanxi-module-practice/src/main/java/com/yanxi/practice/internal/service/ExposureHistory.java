package com.yanxi.practice.internal.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 用户做题历史查询（SelectionEngine 冷却与权重数据源，§12-13）。
 * 一次查询取近期 attempt 聚合（防 N+1）；只读 gr_attempt（append-only 真实历史 §20）。
 */
@Service
public class ExposureHistory {

    private final JdbcTemplate jdbc;

    public ExposureHistory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 最近 N 天做过的题（冷却排除集）。 */
    public Set<Long> recentlyExposed(Long userId, int days) {
        if (userId == null) {
            return Set.of();
        }
        List<Long> ids = jdbc.queryForList(
                "SELECT DISTINCT question_id FROM gr_attempt WHERE user_id = ? AND created_at >= "
                        + "DATE_SUB(NOW(3), INTERVAL ? DAY)",
                Long.class,
                userId,
                days);
        return new HashSet<>(ids);
    }

    /**
     * 权重（§13 简单版，不做 P10 掌握度）：
     * 每题最近一次结果 + 是否做过。
     */
    public Map<Long, Double> weights(Long userId, List<Long> candidates, boolean unseenFirst) {
        Map<Long, Double> out = new HashMap<>();
        if (userId == null || candidates.isEmpty()) {
            return out;
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(candidates.size(), "?"));
        Object[] params = new Object[candidates.size() + 1];
        params[0] = userId;
        for (int i = 0; i < candidates.size(); i++) {
            params[i + 1] = candidates.get(i);
        }
        // 每题最新 attempt 的结果（子查询取 max(id)）
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT question_id, result FROM gr_attempt WHERE user_id = ? AND id IN "
                        + "(SELECT MAX(id) FROM gr_attempt WHERE user_id = ? GROUP BY question_id) "
                        + "AND question_id IN (" + placeholders + ")",
                params.length + 1 > params.length ? buildParams(userId, candidates) : params);
        Map<Long, String> latest = new HashMap<>();
        for (Map<String, Object> row : rows) {
            latest.put(((Number) row.get("question_id")).longValue(), (String) row.get("result"));
        }
        for (Long id : candidates) {
            String result = latest.get(id);
            if (result == null) {
                out.put(id, unseenFirst ? 3.0 : 2.0); // 未做：两种策略都加权
            } else if ("WRONG".equals(result)) {
                out.put(id, 2.5); // 最近错：薄弱加权
            } else if ("CORRECT".equals(result)) {
                out.put(id, unseenFirst ? 0.5 : 0.7); // 最近对：降权
            } else {
                out.put(id, 1.0);
            }
        }
        return out;
    }

    private Object[] buildParams(Long userId, List<Long> candidates) {
        Object[] params = new Object[candidates.size() + 2];
        params[0] = userId;
        params[1] = userId;
        for (int i = 0; i < candidates.size(); i++) {
            params[i + 2] = candidates.get(i);
        }
        return params;
    }
}
