package com.yanxi.practice.internal.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.question.api.QuestionApi;
import com.yanxi.taxonomy.api.TaxonomyQueryApi;

/**
 * 模拟组卷（指令 §17-22，计划书 18.4）：
 * 蓝图配置驱动（版本化），约束筛选 + 贪心 + 跨 section 无重复；
 * 不可满足时抛 ASSEMBLY_CONSTRAINT_UNSATISFIABLE 并指出缺口（禁止静默放宽）。
 */
@Service
public class MockAssemblyService {

    private final JdbcTemplate jdbc;

    private final QuestionApi questionApi;

    private final TaxonomyQueryApi taxonomyApi;

    private final ObjectMapper objectMapper;

    public MockAssemblyService(
            JdbcTemplate jdbc, QuestionApi questionApi, TaxonomyQueryApi taxonomyApi, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.questionApi = questionApi;
        this.taxonomyApi = taxonomyApi;
        this.objectMapper = objectMapper;
    }

    /** 蓝图 section 定义（从 JSON 解析）。 */
    public record SectionSpec(
            String code, Long questionTypeId, int count, double scoreEach, Map<Long, Double> disciplineRatio) {}

    public record AssemblyResult(List<Long> questionIds, List<Map<String, Object>> sections, double totalScore) {}

    /** 按蓝图组卷。constraintViolations 非空 = 不可满足（异常路径）。 */
    public AssemblyResult assemble(Long blueprintId, Long userId, Long seed, Integer yearFrom, Integer yearTo) {
        Map<String, Object> bp = jdbc
                .queryForList(
                        "SELECT id, scheme_version_id, name, blueprint FROM tax_exam_blueprint WHERE id = ? AND status='ACTIVE'",
                        blueprintId)
                .stream()
                .findFirst()
                .orElse(null);
        if (bp == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "蓝图不存在或已废弃");
        }
        JsonNode blueprint;
        try {
            blueprint = objectMapper.readTree(String.valueOf(bp.get("blueprint")));
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "蓝图 JSON 非法");
        }
        List<SectionSpec> specs = new ArrayList<>();
        for (JsonNode sec : blueprint.withArray("sections")) {
            Map<Long, Double> ratio = new LinkedHashMap<>();
            JsonNode dr = sec.get("disciplineRatio");
            if (dr != null && dr.isObject()) {
                dr.fields()
                        .forEachRemaining(en -> ratio.put(
                                Long.parseLong(en.getKey()), en.getValue().asDouble()));
            }
            specs.add(new SectionSpec(
                    sec.path("code").asText("SEC"),
                    sec.path("questionTypeId").asLong(),
                    sec.path("count").asInt(),
                    sec.path("scoreEach").asDouble(1),
                    ratio));
        }
        // 约束填充（贪心：每 section 按学科比例取候选，无放回共享池）
        List<Long> chosen = new ArrayList<>();
        List<Map<String, Object>> sectionOut = new ArrayList<>();
        List<String> gaps = new ArrayList<>();
        java.util.Random rnd = seed == null ? new java.util.Random() : new java.util.Random(seed);
        double totalScore = 0;
        for (SectionSpec spec : specs) {
            int taken = 0;
            Map<String, Integer> disciplineCount = new LinkedHashMap<>();
            if (spec.disciplineRatio().isEmpty()) {
                List<Long> pool = new java.util.ArrayList<>(questionApi.selectByFilter(new QuestionApi.PracticeFilter(
                        null,
                        null,
                        null,
                        spec.questionTypeId() == 0 ? null : List.of(spec.questionTypeId()),
                        yearFrom,
                        yearTo,
                        null,
                        null,
                        500,
                        "ASC")));
                pool.removeAll(chosen);
                java.util.Collections.shuffle(pool, rnd);
                int need = Math.min(spec.count(), pool.size());
                if (need < spec.count()) {
                    gaps.add(spec.code() + " 缺 " + (spec.count() - need) + " 题（候选 " + pool.size() + "）");
                }
                for (int i = 0; i < need; i++) {
                    chosen.add(pool.get(i));
                    taken++;
                }
            } else {
                for (var entry : spec.disciplineRatio().entrySet()) {
                    int quota = (int) Math.round(spec.count() * entry.getValue());
                    if (quota == 0) {
                        continue;
                    }
                    List<Long> subtree = taxonomyApi.subtreeNodeIds(entry.getKey());
                    List<Long> pool =
                            new java.util.ArrayList<>(questionApi.selectByFilter(new QuestionApi.PracticeFilter(
                                    null,
                                    subtree,
                                    null,
                                    spec.questionTypeId() == 0 ? null : List.of(spec.questionTypeId()),
                                    yearFrom,
                                    yearTo,
                                    null,
                                    null,
                                    500,
                                    "ASC")));
                    pool.removeAll(chosen);
                    java.util.Collections.shuffle(pool, rnd);
                    int need = Math.min(quota, pool.size());
                    if (need < quota) {
                        gaps.add(spec.code() + "@" + entry.getKey() + " 缺 " + (quota - need) + " 题");
                    }
                    for (int i = 0; i < need; i++) {
                        chosen.add(pool.get(i));
                        taken++;
                    }
                    disciplineCount.put(String.valueOf(entry.getKey()), need);
                }
            }
            Map<String, Object> secOut = new LinkedHashMap<>();
            secOut.put("code", spec.code());
            secOut.put("assembled", taken);
            secOut.put("expected", spec.count());
            if (!disciplineCount.isEmpty()) {
                secOut.put("disciplineCount", disciplineCount);
            }
            sectionOut.add(secOut);
            totalScore += taken * spec.scoreEach();
        }
        if (!gaps.isEmpty()) {
            // §21：明确不可满足 + 缺口明细，不静默放宽
            throw new ApiException(
                    ErrorCode.BAD_REQUEST, "ASSEMBLY_CONSTRAINT_UNSATISFIABLE：蓝图无法满足——" + String.join("；", gaps));
        }
        return new AssemblyResult(chosen, sectionOut, totalScore);
    }
}
