package com.yanxi.ingest.internal.web;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.common.Result;
import com.yanxi.ingest.internal.service.AssetIngestService;
import com.yanxi.ingest.internal.service.AuditService;
import com.yanxi.ingest.internal.service.ManualUploadService;
import com.yanxi.ingest.internal.service.PipelineAdminService;
import com.yanxi.ingest.internal.service.ReviewService;
import com.yanxi.ingest.internal.service.SourceAdminService;

/**
 * 采集/审核后台端点（/api/v1/admin/...，REVIEWER+；契约见 openapi.yaml）。
 * 计划书 36.2 ADMIN 组 + Phase2 指令。
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminIngestController {

    private final SourceAdminService sourceAdmin;

    private final AssetIngestService assetIngest;

    private final PipelineAdminService pipelineAdmin;

    private final ReviewService reviewService;

    private final AuditService auditService;

    private final ManualUploadService manualUpload;

    public AdminIngestController(
            SourceAdminService sourceAdmin,
            AssetIngestService assetIngest,
            PipelineAdminService pipelineAdmin,
            ReviewService reviewService,
            AuditService auditService,
            ManualUploadService manualUpload) {
        this.sourceAdmin = sourceAdmin;
        this.assetIngest = assetIngest;
        this.pipelineAdmin = pipelineAdmin;
        this.reviewService = reviewService;
        this.auditService = auditService;
        this.manualUpload = manualUpload;
    }

    /**
     * 人工上传通道（拖入/选择 PDF）：落存储+建溯源+自动建卷后自动开始解析（同步提取，分钟级）。
     * 返回题目包（items 含答案）+paperId——入库仍由前端走批量导入（全 DRAFT→审核发布，内容门禁不绕过）。
     */
    @PostMapping("/acquisition/upload-extract")
    public Result<Map<String, Object>> uploadExtract(
            Authentication auth,
            @org.springframework.web.bind.annotation.RequestParam("file") MultipartFile file,
            @org.springframework.web.bind.annotation.RequestParam Long examId,
            @org.springframework.web.bind.annotation.RequestParam Long schemeId,
            @org.springframework.web.bind.annotation.RequestParam Integer year) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "文件为空");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "读取上传内容失败");
        }
        return Result.ok(manualUpload.uploadAndExtract(
                operator(auth), file.getOriginalFilename(), bytes, examId, schemeId, year));
    }

    // ---------- Source ----------

    @PostMapping("/sources")
    public Result<Map<String, Object>> createSource(
            Authentication auth, @Valid @RequestBody SourceAdminService.SourceUpsert req) {
        return Result.ok(from(sourceAdmin.create(operator(auth), req)));
    }

    @PutMapping("/sources/{id}")
    public Result<Map<String, Object>> updateSource(
            Authentication auth, @PathVariable Long id, @Valid @RequestBody SourceAdminService.SourceUpsert req) {
        return Result.ok(from(sourceAdmin.update(operator(auth), id, req)));
    }

    @GetMapping("/sources")
    public Result<List<Map<String, Object>>> listSources(
            @RequestParam(defaultValue = "1") long page, @RequestParam(defaultValue = "20") long size) {
        return Result.ok(sourceAdmin.list(page, size));
    }

    @GetMapping("/sources/{id}")
    public Result<Map<String, Object>> getSource(@PathVariable Long id) {
        return Result.ok(sourceAdmin.get(id));
    }

    // ---------- Asset 上传与去重 ----------

    @PostMapping("/assets/upload")
    public Result<Map<String, Object>> upload(
            Authentication auth,
            @RequestParam Long sourceId,
            @RequestParam(required = false) String fileType,
            @RequestParam("file") MultipartFile file)
            throws IOException {
        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "文件为空");
        }
        AssetIngestService.UploadResult result = assetIngest.upload(
                sourceId,
                fileType,
                file.getOriginalFilename(),
                file.getContentType(),
                file.getInputStream(),
                file.getSize(),
                operator(auth));
        return Result.ok(Map.of(
                "assetId", result.asset().getId(),
                "duplicated", result.duplicated(),
                "sha256", result.asset().getSha256(),
                "runId", result.run().getId(),
                "runUuid", result.run().getUuid()));
    }

    @GetMapping("/assets")
    public Result<List<Map<String, Object>>> listAssets(
            @RequestParam(required = false) Long sourceId,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(pipelineAdmin.assets(sourceId, page, size));
    }

    // ---------- Pipeline ----------

    @GetMapping("/pipeline/runs")
    public Result<List<Map<String, Object>>> runs(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long assetId,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(pipelineAdmin.runs(status, assetId, page, size));
    }

    @GetMapping("/pipeline/runs/{id}")
    public Result<Map<String, Object>> runDetail(@PathVariable Long id) {
        return Result.ok(pipelineAdmin.runDetail(id));
    }

    @PostMapping("/pipeline/runs/{id}/retry")
    public Result<Map<String, Object>> retryStage(
            Authentication auth, @PathVariable Long id, @RequestParam String stageCode) {
        assetIngest.retryStage(id, stageCode, operator(auth));
        return Result.ok(Map.of("runId", id, "stageCode", stageCode, "queued", true));
    }

    // ---------- Review 工作台 ----------

    @GetMapping("/review/tasks")
    public Result<List<Map<String, Object>>> reviewQueue(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Long runId,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(reviewService.queue(status == null ? "OPEN" : status, type, runId, page, size));
    }

    @GetMapping("/review/tasks/{id}")
    public Result<Map<String, Object>> reviewDetail(@PathVariable Long id) {
        return Result.ok(reviewService.detail(id));
    }

    @PostMapping("/review/act")
    public Result<Map<String, Object>> reviewAct(
            Authentication auth, @Valid @RequestBody ReviewService.ReviewAction action) {
        return Result.ok(reviewService.act(operator(auth), action));
    }

    @PostMapping("/review/formulas/{id}/resolve")
    public Result<Map<String, Object>> resolveFormula(
            Authentication auth,
            @PathVariable Long id,
            @RequestParam String decision,
            @RequestParam(required = false) String latex) {
        return Result.ok(reviewService.resolveFormula(operator(auth), id, decision, latex));
    }

    @PostMapping("/questions/{id}/publish")
    public Result<Map<String, Object>> publish(Authentication auth, @PathVariable Long id) {
        return Result.ok(reviewService.publish(operator(auth), id));
    }

    public record BulkPublishRequest(
            @jakarta.validation.constraints.NotEmpty List<Long> questionIds) {}

    /** 批量人工核验+发布（管理台放量工具）：逐题走全量门禁，单题失败不回滚整批。 */
    @PostMapping("/review/bulk-verify-publish")
    public Result<List<Map<String, Object>>> bulkVerifyPublish(
            Authentication auth, @Valid @RequestBody BulkPublishRequest req) {
        if (req.questionIds().size() > 200) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "单批最多 200 题");
        }
        return Result.ok(reviewService.bulkVerifyAndPublish(operator(auth), req.questionIds()));
    }

    // ---------- Audit ----------

    @GetMapping("/audit-logs")
    public Result<List<Map<String, Object>>> auditLogs(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Long entityId,
            @RequestParam(defaultValue = "50") long limit) {
        return Result.ok(fromList(auditService.query(entityType, entityId, limit)));
    }

    private static Long operator(Authentication auth) {
        Object principal = auth.getPrincipal();
        if (principal instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.valueOf(String.valueOf(principal));
        } catch (NumberFormatException e) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "无法识别操作者");
        }
    }

    private static Map<String, Object> from(com.yanxi.ingest.internal.entity.Source s) {
        return Map.of(
                "id",
                s.getId(),
                "name",
                s.getName(),
                "publishable",
                s.getPublishable(),
                "credibility",
                s.getCredibility(),
                "licenseStatus",
                s.getLicenseStatus());
    }

    private static List<Map<String, Object>> fromList(List<com.yanxi.ingest.internal.entity.AdminAuditLog> logs) {
        return logs.stream()
                .map(l -> Map.<String, Object>of(
                        "id", l.getId(),
                        "operatorId", l.getOperatorId(),
                        "action", l.getAction(),
                        "entityType", l.getEntityType(),
                        "entityId", l.getEntityId(),
                        "reason", String.valueOf(l.getReason()),
                        "createdAt", String.valueOf(l.getCreatedAt())))
                .toList();
    }
}
