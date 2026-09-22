package com.yanxi.practice.internal.service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.practice.internal.service.MasteryFormula.AttemptFact;
import com.yanxi.practice.internal.service.MasteryFormula.Params;
import com.yanxi.practice.internal.service.MasteryFormula.Result;

/**
 * 掌握度 v2 物化（21.2/21.3）：attempt 后按 KP 全量重算（facts 可追溯）→
 * pf_kp_mastery（mastery_raw/display + components 五因子 JSON）。
 * 上卷：KP → 节点聚合（题量加权）；下钻：因子构成；高分值薄弱点：薄弱 ∩ 历年高频。
 */
@Service
public class MasteryService {

    private final JdbcTemplate jdbc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public MasteryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 参数（pf_mastery_config 覆盖默认；缺表/缺行兜底默认）。 */
    public Params params() {
        Params d = Params.defaults();
        try {
            Map<String, String> cfg = new LinkedHashMap<>();
            for (Map<String, Object> r : jdbc.queryForList("SELECT cfg_key, cfg_value FROM pf_mastery_config")) {
                cfg.put(String.valueOf(r.get("cfg_key")), String.valueOf(r.get("cfg_value")));
            }
            return new Params(
                    dbl(cfg, "w_recent", d.wRecent()),
                    dbl(cfg, "w_long", d.wLong()),
                    dbl(cfg, "w_speed", d.wSpeed()),
                    dbl(cfg, "w_hint", d.wHint()),
                    dbl(cfg, "w_retention", d.wRetention()),
                    (int) dbl(cfg, "recent_window_days", d.recentWindowDays()),
                    dbl(cfg, "recent_half_life_days", d.recentHalfLifeDays()),
                    dbl(cfg, "speed_cap", d.speedCap()),
                    dbl(cfg, "consec_floor", d.consecFloor()),
                    dbl(cfg, "consec_step", d.consecStep()),
                    dbl(cfg, "decay_tau_days", d.decayTauDays()),
                    dbl(cfg, "decay_floor", d.decayFloor()));
        } catch (Exception e) {
            return d;
        }
    }

    private static double dbl(Map<String, String> cfg, String key, double def) {
        String v = cfg.get(key);
        return v == null ? def : Double.parseDouble(v);
    }

    /** KP facts（该用户在该 KP 的全部 attempt：对错/提示/期望与实际耗时）。 */
    private List<AttemptFact> facts(Long userId, Long kpId) {
        return jdbc.query(
                "SELECT a.created_at, a.result, a.hint_used_count, q.expected_seconds, a.time_spent_ms "
                        + "FROM gr_attempt a JOIN qb_question_kp k ON k.question_id = a.question_id "
                        + "JOIN qb_question q ON q.id = a.question_id "
                        + "WHERE a.user_id = ? AND k.kp_node_id = ? ORDER BY a.created_at",
                (rs, i) -> new AttemptFact(
                        rs.getTimestamp(1).toLocalDateTime(),
                        "CORRECT".equals(rs.getString(2)),
                        rs.getInt(3) > 0,
                        rs.getObject(4) == null ? null : rs.getInt(4),
                        rs.getObject(5) == null ? null : rs.getLong(5)),
                userId,
                kpId);
    }

    /** 重算并物化一个 user×KP（attempt 后增量入口；幂等全量）。 */
    @Transactional
    public Map<String, Object> recomputeKp(Long userId, Long kpId) {
        List<AttemptFact> f = facts(userId, kpId);
        Result r = MasteryFormula.compute(f, LocalDateTime.now(), params());
        String components;
        try {
            components = objectMapper.writeValueAsString(MasteryFormula.components(r));
        } catch (Exception e) {
            components = "{}";
        }
        long correct = f.stream().filter(AttemptFact::correct).count();
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbc.update(
                "INSERT INTO pf_kp_mastery (user_id, kp_node_id, mastery_raw, mastery_display, sample_count, "
                        + "correct_count, components, last_attempt_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) "
                        + "AS new ON DUPLICATE KEY UPDATE mastery_raw = new.mastery_raw, "
                        + "mastery_display = new.mastery_display, sample_count = new.sample_count, "
                        + "correct_count = new.correct_count, components = new.components, "
                        + "last_attempt_at = new.last_attempt_at, updated_at = new.updated_at",
                userId,
                kpId,
                r.mastery(),
                (int) Math.round(100 * r.mastery()),
                f.size(),
                correct,
                components,
                now,
                now);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kpNodeId", kpId);
        out.put("mastery", Math.round(r.mastery() * 1000) / 1000.0);
        out.put("grade", MasteryFormula.grade(r.mastery()));
        out.put("components", MasteryFormula.components(r));
        return out;
    }

    /** 用户全部有画像的 KP 重算（校准/参数变更后）。 */
    @Transactional
    public Map<String, Object> recomputeUser(Long userId) {
        List<Long> kps = jdbc.queryForList(
                "SELECT DISTINCT k.kp_node_id FROM gr_attempt a JOIN qb_question_kp k "
                        + "ON k.question_id = a.question_id WHERE a.user_id = ?",
                Long.class,
                userId);
        int n = 0;
        for (Long kp : kps) {
            recomputeKp(userId, kp);
            n++;
        }
        return Map.of("recomputed", n);
    }

    /** 下钻：单 KP 五因子构成 + 分级 + 样本（21.3 可解释性）。 */
    public Map<String, Object> drilldown(Long userId, Long kpId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT mastery_raw, mastery_display, sample_count, correct_count, components, last_attempt_at "
                        + "FROM pf_kp_mastery WHERE user_id = ? AND kp_node_id = ?",
                userId,
                kpId);
        if (rows.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "该知识点暂无画像数据");
        }
        Map<String, Object> r = rows.get(0);
        Map<String, Object> out = new LinkedHashMap<>(r);
        out.put("grade", MasteryFormula.grade(((Number) r.get("mastery_raw")).doubleValue()));
        return out;
    }

    /** 画像节点聚合（21.3 上卷：用户有数据的知识节点，按样本量加权平均）。 */
    public List<Map<String, Object>> heatmap(Long userId) {
        return jdbc.queryForList(
                "SELECT n.id node_id, n.name, n.node_type, m.mastery_display, m.sample_count, "
                        + "m.mastery_raw, m.components "
                        + "FROM pf_kp_mastery m JOIN tax_knowledge_node n ON n.id = m.kp_node_id "
                        + "WHERE m.user_id = ? AND m.sample_count > 0 "
                        + "ORDER BY m.mastery_display ASC LIMIT 300",
                userId);
    }

    /** 高分值薄弱点（21.3：薄弱 ∩ 历年高频 → 备考优先级）。 */
    public List<Map<String, Object>> weakHotspots(Long userId, int limit) {
        return jdbc.queryForList(
                "SELECT m.kp_node_id, m.mastery_display, m.sample_count, "
                        + "COUNT(DISTINCT pq.paper_id) paper_span, COUNT(DISTINCT q.id) question_count "
                        + "FROM pf_kp_mastery m "
                        + "JOIN qb_question_kp k ON k.kp_node_id = m.kp_node_id "
                        + "JOIN qb_question q ON q.id = k.question_id AND q.publish_status = 'PUBLISHED' "
                        + "JOIN qb_paper_question pq ON pq.question_id = q.id "
                        + "WHERE m.user_id = ? AND m.sample_count >= 2 AND m.mastery_display < 40 "
                        + "GROUP BY m.kp_node_id, m.mastery_display, m.sample_count "
                        + "ORDER BY paper_span DESC, m.mastery_display ASC LIMIT ?",
                userId,
                limit);
    }
}
