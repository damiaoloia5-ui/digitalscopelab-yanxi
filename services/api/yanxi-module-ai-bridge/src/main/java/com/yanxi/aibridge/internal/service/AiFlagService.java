package com.yanxi.aibridge.internal.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * AI Feature Flags（用户指令 §二十三）：默认全部关闭。
 * 存 op_config（ai.flag.*）；60s 内存缓存（无 Redis 依赖的轻量读）。
 * 未配置 Provider 时普通核心功能完全不受影响（§九/§十：AI 是增强层）。
 */
@Service
public class AiFlagService {

    /** §二十三清单（与 worker app/flags.py FLAG_NAMES 对齐）。 */
    public static final List<String> FLAG_NAMES = List.of(
            "AI_ENABLED",
            "AI_EXPLANATION_ENABLED",
            "AI_TAGGING_ENABLED",
            "AI_VARIANT_ENABLED",
            "AI_GRADING_ENABLED",
            "VECTOR_SEARCH_ENABLED");

    private final JdbcTemplate jdbc;

    private volatile Map<String, Boolean> cached;

    private volatile long cachedAt;

    public AiFlagService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isEnabled(String flag) {
        return snapshot().getOrDefault(flag, Boolean.FALSE);
    }

    /** 开关 + 总闸：AI_ENABLED 关闭时细分开关一律视为关。 */
    public boolean isFeatureEnabled(String featureFlag) {
        Map<String, Boolean> snap = snapshot();
        return Boolean.TRUE.equals(snap.get("AI_ENABLED")) && Boolean.TRUE.equals(snap.get(featureFlag));
    }

    /** 测试/运维强制刷新缓存。 */
    public void invalidate() {
        cached = null;
        cachedAt = 0;
    }

    public Map<String, Boolean> snapshot() {
        long now = System.currentTimeMillis();
        Map<String, Boolean> snap = cached;
        if (snap == null || now - cachedAt > 60_000) {
            snap = load();
            cached = snap;
            cachedAt = now;
        }
        return snap;
    }

    private Map<String, Boolean> load() {
        Map<String, Boolean> out = new LinkedHashMap<>();
        for (String name : FLAG_NAMES) {
            out.put(name, Boolean.FALSE);
        }
        try {
            for (String name : FLAG_NAMES) {
                List<String> vals = jdbc.queryForList(
                        "SELECT cfg_value FROM op_config WHERE cfg_key = ?", String.class, "ai.flag." + name);
                if (!vals.isEmpty() && ("1".equals(vals.get(0)) || "true".equals(vals.get(0)))) {
                    out.put(name, Boolean.TRUE);
                }
            }
        } catch (org.springframework.dao.DataAccessException e) {
            // op_config 未建（低配环境）——保持默认关
        }
        return out;
    }
}
