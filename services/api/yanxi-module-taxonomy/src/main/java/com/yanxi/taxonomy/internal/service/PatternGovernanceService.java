package com.yanxi.taxonomy.internal.service;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;

/**
 * P4 Pattern Link 治理（指令 §9）：一题多 Pattern 但唯一 Primary；
 * 设置新 Primary 自动降级旧 Primary（事务内）；verified 标记人工确认。
 */
@Service
public class PatternGovernanceService {

    private final JdbcTemplate jdbc;

    public PatternGovernanceService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Map<String, Object> linkPattern(Long operatorId, LinkRequest request) {
        if (request.questionId() == null || request.patternId() == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "questionId 与 patternId 必填");
        }
        Boolean isPrimary = Boolean.TRUE.equals(request.isPrimary());
        if (isPrimary) {
            // 唯一 Primary：新主置位时旧主降级
            jdbc.update(
                    "UPDATE tax_question_pattern_link SET is_primary = 0 WHERE question_id = ? AND is_primary = 1",
                    request.questionId());
        }
        jdbc.update(
                "INSERT INTO tax_question_pattern_link (question_id, pattern_id, is_primary, confidence, "
                        + "source, verified, created_at) VALUES (?, ?, ?, ?, ?, 0, NOW(3)) "
                        + "ON DUPLICATE KEY UPDATE is_primary = VALUES(is_primary), confidence = VALUES(confidence)",
                request.questionId(),
                request.patternId(),
                isPrimary ? 1 : 0,
                request.confidence() == null ? 0.8 : request.confidence(),
                request.source() == null ? "HUMAN" : request.source());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("questionId", request.questionId());
        out.put("patternId", request.patternId());
        out.put("isPrimary", isPrimary);
        return out;
    }

    @Transactional
    public void unlinkPattern(Long operatorId, Long questionId, Long patternId) {
        int n = jdbc.update(
                "DELETE FROM tax_question_pattern_link WHERE question_id = ? AND pattern_id = ?",
                questionId,
                patternId);
        if (n == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND, "关联不存在");
        }
    }

    public record LinkRequest(Long questionId, Long patternId, Boolean isPrimary, Double confidence, String source) {}
}
