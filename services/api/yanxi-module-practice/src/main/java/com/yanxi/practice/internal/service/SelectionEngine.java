package com.yanxi.practice.internal.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.springframework.stereotype.Service;
import com.yanxi.question.api.QuestionApi;

/**
 * 随机抽题引擎（指令 §4-5/§12-13，计划书 18 章）：
 * PracticeFilter → Candidate Pool → Eligibility（冷却）→ Dedup → Weighting →
 * Seeded Selection → Ordering。同 Pool+Config+Seed 复现同结果（§5）。
 * 应用层 Seeded Shuffle 替代 ORDER BY RAND()（§27 性能）。
 */
@Service
public class SelectionEngine {

    public enum Strategy {
        UNIFORM,
        UNSEEN_FIRST,
        WEAKNESS_BIASED
    }

    public record SelectionConfig(
            QuestionApi.PracticeFilter filter,
            int count,
            Strategy strategy,
            boolean shuffleOrder,
            boolean shuffleOptions,
            Integer cooldownDays,
            Long seed) {}

    public record SelectionResult(
            List<Long> selectedIds,
            int poolSize,
            String strategy,
            Long seed,
            boolean relaxedCooldown,
            List<Long> excludedByCooldown) {}

    private final QuestionApi questionApi;

    private final ExposureHistory exposure;

    public SelectionEngine(QuestionApi questionApi, ExposureHistory exposure) {
        this.questionApi = questionApi;
        this.exposure = exposure;
    }

    /**
     * 执行选择。冷却不满足数量时按放宽阶梯降级（先去冷却再报告；不静默放宽其他条件——§15）。
     * 种子缺省服务端生成；相同 seed+pool+config 确定性复现。
     */
    public SelectionResult select(Long userId, SelectionConfig config) {
        List<Long> pool = questionApi.selectByFilter(config.filter());
        if (pool.isEmpty()) {
            return new SelectionResult(List.of(), 0, config.strategy().name(), config.seed(), false, List.of());
        }
        Set<Long> unique = new java.util.LinkedHashSet<>(pool);
        List<Long> candidates = new ArrayList<>(unique);
        // 冷却排除（§12：降低短周期重复，非永久）
        List<Long> excluded = new ArrayList<>();
        boolean relaxed = false;
        if (config.cooldownDays() != null && config.cooldownDays() > 0 && userId != null) {
            Set<Long> recent = exposure.recentlyExposed(userId, config.cooldownDays());
            List<Long> afterCooldown = new ArrayList<>();
            for (Long id : candidates) {
                if (recent.contains(id)) {
                    excluded.add(id);
                } else {
                    afterCooldown.add(id);
                }
            }
            if (afterCooldown.size() >= Math.min(config.count(), candidates.size())
                    || afterCooldown.isEmpty() && !candidates.isEmpty()) {
                if (!afterCooldown.isEmpty()) {
                    candidates = afterCooldown;
                } else {
                    relaxed = true; // 全被冷却 → 放宽（报告）
                }
            } else if (!afterCooldown.isEmpty()) {
                candidates = afterCooldown;
            }
        }
        int n = Math.min(config.count(), candidates.size());
        Long seed = config.seed() != null ? config.seed() : System.currentTimeMillis();
        List<Long> selected;
        switch (config.strategy()) {
            case UNSEEN_FIRST -> selected = weightedSample(candidates, n, seed, userId, true);
            case WEAKNESS_BIASED -> selected = weightedSample(candidates, n, seed, userId, false);
            default -> selected = uniformSample(candidates, n, seed);
        }
        if (config.shuffleOrder()) {
            // 题序乱序（§6A 跨年份混合）——seeded
            Collections.shuffle(selected, new Random(seed ^ 0x5EEDL));
        } else {
            Collections.sort(selected);
        }
        return new SelectionResult(selected, pool.size(), config.strategy().name(), seed, relaxed, excluded);
    }

    /** 等权无放回（Fisher-Yates 前 N，seeded）。 */
    private List<Long> uniformSample(List<Long> candidates, int n, long seed) {
        List<Long> copy = new ArrayList<>(candidates);
        Random rnd = new Random(seed);
        for (int i = 0; i < n && i < copy.size(); i++) {
            int j = i + rnd.nextInt(copy.size() - i);
            Collections.swap(copy, i, j);
        }
        return copy.subList(0, Math.min(n, copy.size()));
    }

    /**
     * 加权无放回（Efraimidis-Spirakis：key = random^(1/w) 取 topN，计划书 18.3）。
     * unseenFirst：未做 w=3、做错 w=2、做对 w=1；
     * weakness：未做 w=2、最近错 w=3、最近对 w=0.5（§13 简单权重——P10 掌握度不做）。
     */
    private List<Long> weightedSample(List<Long> candidates, int n, long seed, Long userId, boolean unseenFirst) {
        Map<Long, Double> weights = exposure.weights(userId, candidates, unseenFirst);
        Random rnd = new Random(seed);
        record Keyed(long id, double key) {}
        List<Keyed> keyed = new ArrayList<>();
        for (Long id : candidates) {
            double w = weights.getOrDefault(id, 1.0);
            keyed.add(new Keyed(id, Math.pow(rnd.nextDouble(), 1.0 / w)));
        }
        keyed.sort((a, b) -> Double.compare(b.key(), a.key()));
        List<Long> out = new ArrayList<>();
        for (Keyed k : keyed) {
            out.add(k.id());
        }
        return out.subList(0, Math.min(n, out.size()));
    }

    /** 预览（§15）：不建会话，仅报 pool 规模与分布提示。 */
    public Map<String, Object> preview(Long userId, SelectionConfig config) {
        List<Long> pool = questionApi.selectByFilter(config.filter());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("poolSize", pool.size());
        out.put("requested", config.count());
        out.put("shortage", pool.size() < config.count());
        return out;
    }
}
