package com.yanxi.ingest.internal.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.ingest.internal.service.ObjectStorage;

/**
 * 原题视图（15.4：现代排版/原题截图切换 + 15.5 REDRAWN）：
 * 返回题目全部附件的短时签名 URL（服务端键、客户端不可指定 key——SSRF/遍历面=0）。
 * kind 过滤：ORIGINAL_CROP（原题裁剪，用户侧默认）/REDRAWN（重绘图）等。
 */
@RestController
@RequestMapping("/api/v1/questions/{questionId}")
public class AttachmentViewController {

    private final JdbcTemplate jdbc;

    private final ObjectStorage storage;

    public AttachmentViewController(JdbcTemplate jdbc, ObjectStorage storage) {
        this.jdbc = jdbc;
        this.storage = storage;
    }

    @GetMapping("/attachments")
    public Result<List<Map<String, Object>>> attachments(
            @PathVariable Long questionId, @RequestParam(required = false) String kind) {
        requirePublished(questionId);
        StringBuilder sql = new StringBuilder(
                "SELECT id, kind, storage_key, width, height, source_page FROM qb_attachment WHERE question_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(questionId);
        if (kind != null && !kind.isBlank()) {
            if (!kind.matches("STEM|SUB_STEM|OPTION|ORIGINAL_CROP|REDRAWN")) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "非法附件类型");
            }
            sql.append(" AND kind = ?");
            params.add(kind);
        }
        sql.append(" ORDER BY source_page, id");
        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("kind", r.get("kind"));
            m.put("width", r.get("width"));
            m.put("height", r.get("height"));
            m.put("sourcePage", r.get("source_page"));
            // 移动端：预签名 URL host 为容器内网段不可达，客户端可用 storageKey 走
            // /api/v1/content-images/** 公开流式端点（web 端不受影响，仍优先用 url）
            m.put("storageKey", r.get("storage_key"));
            try {
                m.put("url", storage.presignGet(String.valueOf(r.get("storage_key")), 600));
            } catch (Exception e) {
                throw new ApiException(ErrorCode.INTERNAL_ERROR, "签名 URL 生成失败");
            }
            out.add(m);
        }
        return Result.ok(out);
    }

    /** SUSPECT/FAILED 公式内嵌原图（15.4）：formulaId 必须归属该题——键服务端解析，客户端不可指定。 */
    @GetMapping("/formula-image/{formulaId}")
    public Result<Map<String, Object>> formulaImage(@PathVariable Long questionId, @PathVariable Long formulaId) {
        requirePublished(questionId);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT source_image_key, status FROM qb_formula WHERE id = ? AND question_id = ?",
                formulaId,
                questionId);
        if (rows.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "公式不存在或不属于该题");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("formulaId", formulaId);
        out.put("status", rows.get(0).get("status"));
        out.put("storageKey", rows.get(0).get("source_image_key"));
        try {
            out.put("url", storage.presignGet(String.valueOf(rows.get(0).get("source_image_key")), 600));
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "签名 URL 生成失败");
        }
        return Result.ok(out);
    }

    /**
     * RP-2 审计 MEDIUM-2：用户侧附件/公式原图只对 **PUBLISHED** 题开放——
     * 未发布题（DRAFT/版权未清权）的原图裁剪属于未公开内容，防止越权枚举拉取。
     * （管理员看原图走 /admin/** 审核台既有链路，不受影响。）
     */
    private void requirePublished(Long questionId) {
        Integer published = jdbc.queryForObject(
                "SELECT COUNT(*) FROM qb_question WHERE id = ? AND publish_status = 'PUBLISHED'",
                Integer.class,
                questionId);
        if (published == null || published == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题目不存在或未发布");
        }
    }
}
