package com.yanxi.ingest.internal.web;

import java.io.ByteArrayInputStream;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.ingest.internal.service.ObjectStorage;

/**
 * P7 附件治理（15.5：408 图示人工重绘 REDRAWN 上传；原图仍保留可查）。
 * 键服务端 sha256 派生（39.3）；仅图片 MIME + 10MB 上限。
 */
@RestController
@RequestMapping("/api/v1/admin/questions/{questionId}/attachments")
public class AdminAttachmentController {

    private static final Set<String> ALLOWED_KINDS = Set.of("STEM", "SUB_STEM", "OPTION", "REDRAWN");

    private static final long MAX_BYTES = 10L * 1024 * 1024;

    private final JdbcTemplate jdbc;

    private final ObjectStorage storage;

    public AdminAttachmentController(JdbcTemplate jdbc, ObjectStorage storage) {
        this.jdbc = jdbc;
        this.storage = storage;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<Map<String, Object>> upload(
            Authentication auth,
            @PathVariable Long questionId,
            @RequestParam String kind,
            @RequestParam Integer sourcePage,
            @RequestParam("file") MultipartFile file)
            throws Exception {
        if (!ALLOWED_KINDS.contains(kind)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法附件类型（REDRAWN 上传为主路径）");
        }
        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "文件为空");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "附件超过 10MB 上限");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType();
        if (!contentType.startsWith("image/")) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "仅支持图片附件");
        }
        Integer exists =
                jdbc.queryForObject("SELECT COUNT(*) FROM qb_question WHERE id = ?", Integer.class, questionId);
        if (exists == null || exists == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题目不存在");
        }
        byte[] bytes = file.getBytes();
        String sha = hex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        String ext =
                switch (contentType) {
                    case "image/png" -> "png";
                    case "image/gif" -> "gif";
                    case "image/webp" -> "webp";
                    default -> "jpg";
                };
        String key = "attachment/" + sha.substring(0, 2) + "/" + sha + "." + ext;
        try (var in = new ByteArrayInputStream(bytes)) {
            storage.put(key, in, bytes.length, contentType);
        }
        long id = nextId();
        jdbc.update(
                "INSERT INTO qb_attachment (id, question_id, kind, storage_key, source_page, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                id,
                questionId,
                kind,
                key,
                sourcePage,
                Timestamp.valueOf(LocalDateTime.now()));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("attachmentId", id);
        out.put("kind", kind);
        out.put("storageKey", key);
        out.put("sha256", sha);
        return Result.ok(out);
    }

    private static long seq = 0;

    private static synchronized Long nextId() {
        return (System.currentTimeMillis() << 16) | (++seq & 0xFFFF);
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
