package com.yanxi.ingest.internal.service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * 公式治理（计划书 15.1/48.P7）：候选 → qb_formula（VALIDATED/SUSPECT/FAILED）。
 *
 * 信号（可解释、落 signals JSON）：A=KaTeX 服务端可渲染（管线已验）；B=raw/normalized
 * 规范化相似度（识别稳定性）；C=引擎置信度。综合 conf=0.5A+0.3B+0.2C。
 * 判定：KaTeX 失败→FAILED（原图兜底红线 15.4）；AUTO 高分（≥0.90）→VALIDATED；
 * 中段→SUSPECT（人工抽检队列）；低分→FAILED。人工裁决（HUMAN）永远覆盖 AUTO。
 * 多模态视觉比对属 P8 Gateway（D1 后）——当前以「信号分层+人工抽检」兑现人机协同（ADR-0002）。
 */
@Service
public class FormulaGovernanceService {

    private final JdbcTemplate jdbc;

    public FormulaGovernanceService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 批量治理：把候选（CONFIRMED 全部 + CANDIDATE）信号初判写入 qb_formula。幂等（candidate UQ）。 */
    @Transactional
    public Map<String, Object> governAll() {
        List<Map<String, Object>> candidates = jdbc.queryForList(
                "SELECT id, question_id, crop_key, latex_raw, latex_normalized, katex_ok, confidence, status "
                        + "FROM ai_formula_candidate WHERE status IN ('CANDIDATE','CONFIRMED') AND crop_key IS NOT NULL");
        int created = 0;
        int updated = 0;
        Map<String, Integer> verdicts = new LinkedHashMap<>();
        for (Map<String, Object> c : candidates) {
            // 人工已裁决（HUMAN）的不覆盖
            Long candidateId = ((Number) c.get("id")).longValue();
            List<Map<String, Object>> existing =
                    jdbc.queryForList("SELECT id, verdict_source FROM qb_formula WHERE candidate_id = ?", candidateId);
            String verdict = classify(c);
            if (existing.isEmpty()) {
                insertFormula(candidateId, c, verdict);
                created++;
            } else if (!"HUMAN".equals(existing.get(0).get("verdict_source"))) {
                jdbc.update(
                        "UPDATE qb_formula SET status = ?, confidence = ?, signals = ?, ocr_raw = ?, "
                                + "latex = ?, updated_at = ? WHERE id = ?",
                        verdict,
                        confidenceOf(c),
                        signalsJson(c),
                        str(c.get("latex_raw")),
                        normalizedLatex(c),
                        Timestamp.valueOf(LocalDateTime.now()),
                        existing.get(0).get("id"));
                updated++;
            } else {
                continue;
            }
            verdicts.merge(verdict, 1, Integer::sum);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("scanned", candidates.size());
        out.put("created", created);
        out.put("updated", updated);
        out.put("verdicts", verdicts);
        return out;
    }

    /** 人工裁决（审核台/治理台）：覆盖 AUTO；同时回写候选状态（FAILED/FALLBACK → 原图）。 */
    @Transactional
    public Map<String, Object> verdict(Long formulaId, String status, Long operatorId) {
        if (!List.of("VALIDATED", "SUSPECT", "FAILED").contains(status)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法公式状态：" + status);
        }
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM qb_formula WHERE id = ?", formulaId);
        if (rows.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "公式记录不存在");
        }
        jdbc.update(
                "UPDATE qb_formula SET status = ?, verdict_source = 'HUMAN', governed_by = ?, updated_at = ? "
                        + "WHERE id = ?",
                status,
                operatorId,
                Timestamp.valueOf(LocalDateTime.now()),
                formulaId);
        Object candidateId = rows.get(0).get("candidate_id");
        if (candidateId != null) {
            String candidateStatus = "FAILED".equals(status) ? "FALLBACK_IMAGE" : "CONFIRMED";
            jdbc.update(
                    "UPDATE ai_formula_candidate SET status = ?, updated_at = ? WHERE id = ?",
                    candidateStatus,
                    Timestamp.valueOf(LocalDateTime.now()),
                    candidateId);
        }
        return Map.of("formulaId", formulaId, "status", status, "verdictSource", "HUMAN");
    }

    /** 治理台列表（按状态过滤，含候选比对信息）。 */
    public List<Map<String, Object>> list(String status, long page, long size) {
        StringBuilder where = new StringBuilder("WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            where.append(" AND f.status = ?");
            params.add(status);
        }
        params.add((page - 1) * size);
        params.add(size);
        return jdbc.queryForList(
                "SELECT f.id, f.question_id, f.latex, f.status, f.confidence, f.signals, f.source_image_key, "
                        + "f.verdict_source, f.updated_at, c.latex_raw, c.katex_ok, c.katex_error "
                        + "FROM qb_formula f LEFT JOIN ai_formula_candidate c ON c.id = f.candidate_id "
                        + where + " ORDER BY f.status = 'SUSPECT' DESC, f.confidence ASC LIMIT ?, ?",
                params.toArray());
    }

    /** VALIDATED 比例报告（48.P7 验收：已发布数学试卷公式 VALIDATED 比例）。 */
    public Map<String, Object> report() {
        Map<String, Object> overall = new LinkedHashMap<>();
        List<Map<String, Object>> byStatus = jdbc.queryForList(
                "SELECT status, COUNT(*) cnt, ROUND(AVG(confidence),4) avg_conf FROM qb_formula GROUP BY status");
        long total = byStatus.stream()
                .mapToLong(r -> ((Number) r.get("cnt")).longValue())
                .sum();
        long validated = byStatus.stream()
                .filter(r -> "VALIDATED".equals(r.get("status")))
                .mapToLong(r -> ((Number) r.get("cnt")).longValue())
                .sum();
        overall.put("total", total);
        overall.put("validated", validated);
        overall.put("validatedRatio", total == 0 ? 0d : (double) validated / total);
        overall.put("byStatus", byStatus);
        overall.put(
                "publishedQuestions",
                jdbc.queryForList("SELECT q.id, COUNT(f.id) formulas, SUM(f.status = 'VALIDATED') validated "
                        + "FROM qb_question q JOIN qb_formula f ON f.question_id = q.id "
                        + "WHERE q.publish_status = 'PUBLISHED' GROUP BY q.id"));
        return overall;
    }

    /** 题目维度的降级键（题目 API 用）：SUSPECT/FAILED 公式 latex 前缀 → 原图 key。 */
    public List<Map<String, Object>> fallbacksByQuestion(Long questionId) {
        return jdbc.queryForList(
                "SELECT latex, source_image_key, status FROM qb_formula "
                        + "WHERE question_id = ? AND status IN ('SUSPECT','FAILED')",
                questionId);
    }

    // ---------- 信号与判定 ----------

    private String classify(Map<String, Object> c) {
        Object katexOk = c.get("katex_ok");
        boolean renderable = katexOk != null && ((Number) katexOk).intValue() == 1;
        if (!renderable) {
            return "FAILED";
        }
        double conf = confidenceOf(c);
        if (conf >= 0.90) {
            return "VALIDATED";
        }
        if (conf >= 0.55) {
            return "SUSPECT";
        }
        return "FAILED";
    }

    private double confidenceOf(Map<String, Object> c) {
        double a = c.get("katex_ok") != null && ((Number) c.get("katex_ok")).intValue() == 1 ? 1.0 : 0.0;
        double b = similarity(str(c.get("latex_raw")), str(c.get("latex_normalized")));
        double raw = c.get("confidence") == null ? 0.5 : ((Number) c.get("confidence")).doubleValue();
        return Math.round((0.5 * a + 0.3 * b + 0.2 * raw) * 10000) / 10000.0;
    }

    private String signalsJson(Map<String, Object> c) {
        boolean renderable = c.get("katex_ok") != null && ((Number) c.get("katex_ok")).intValue() == 1;
        double sim = similarity(str(c.get("latex_raw")), str(c.get("latex_normalized")));
        String json = "{\"katexOk\":" + renderable
                + ",\"rawNormalizedSimilarity\":" + Math.round(sim * 1000) / 1000.0
                + ",\"engineConfidence\":" + (c.get("confidence") == null ? "null" : c.get("confidence"))
                + "}";
        return json;
    }

    /** 规范化相似度：去空白/\\left\\right/定界符差异后 3-gram Jaccard。 */
    static double similarity(String raw, String normalized) {
        String a = normalize(raw);
        String b = normalize(normalized);
        if (a.isEmpty() && b.isEmpty()) {
            return 1.0;
        }
        if (a.isEmpty() || b.isEmpty()) {
            return 0.0;
        }
        java.util.Set<String> ga = ngrams(a, 3);
        java.util.Set<String> gb = ngrams(b, 3);
        long inter = ga.stream().filter(gb::contains).count();
        return (double) inter / (ga.size() + gb.size() - inter);
    }

    private static String normalize(String s) {
        if (s == null) {
            return "";
        }
        return s.replaceAll("\\\\left|\\\\right", "").replaceAll("[\\s$]", "");
    }

    private static java.util.Set<String> ngrams(String s, int n) {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (int i = 0; i + n <= s.length(); i++) {
            out.add(s.substring(i, i + n));
        }
        return out;
    }

    private String normalizedLatex(Map<String, Object> c) {
        String n = str(c.get("latex_normalized"));
        return n.isBlank() ? str(c.get("latex_raw")) : n;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private void insertFormula(Long candidateId, Map<String, Object> c, String verdict) {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbc.update(
                "INSERT INTO qb_formula (id, question_id, candidate_id, latex, source_image_key, ocr_raw, "
                        + "status, confidence, signals, verdict_source, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'AUTO', ?, ?)",
                nextId(),
                c.get("question_id") == null ? null : ((Number) c.get("question_id")).longValue(),
                candidateId,
                normalizedLatex(c),
                str(c.get("crop_key")),
                str(c.get("latex_raw")),
                verdict,
                confidenceOf(c),
                signalsJson(c),
                now,
                now);
    }

    private static long seq = 0;

    private static synchronized Long nextId() {
        return (System.currentTimeMillis() << 16) | (++seq & 0xFFFF);
    }
}
