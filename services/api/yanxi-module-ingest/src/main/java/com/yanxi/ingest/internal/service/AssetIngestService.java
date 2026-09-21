package com.yanxi.ingest.internal.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.ingest.internal.entity.AiTask;
import com.yanxi.ingest.internal.entity.AssetEvidence;
import com.yanxi.ingest.internal.entity.PipelineRun;
import com.yanxi.ingest.internal.entity.PipelineStage;
import com.yanxi.ingest.internal.entity.Source;
import com.yanxi.ingest.internal.entity.SourceAsset;
import com.yanxi.ingest.internal.mapper.AiTaskMapper;
import com.yanxi.ingest.internal.mapper.AssetEvidenceMapper;
import com.yanxi.ingest.internal.mapper.PipelineRunMapper;
import com.yanxi.ingest.internal.mapper.PipelineStageMapper;
import com.yanxi.ingest.internal.mapper.SourceAssetMapper;
import com.yanxi.ingest.internal.mapper.SourceMapper;

/**
 * 资产入库（计划书 14.3 / 第六节）：
 * 魔数校验 → 大小限制 → SHA256 → 去重（复用 asset 不复制对象）→ 对象存储 → 建 run → 投递。
 * 无 source 的文件禁止入库（入口红线）。
 */
@Service
public class AssetIngestService {

    public static final long MAX_BYTES = 50L * 1024 * 1024;

    private static final List<Signature> SIGNATURES =
            List.of(new Signature("application/pdf", "PDF", new byte[] {0x25, 0x50, 0x44, 0x46}));

    private final SourceMapper sourceMapper;

    private final SourceAssetMapper assetMapper;

    private final AssetEvidenceMapper evidenceMapper;

    private final PipelineRunMapper runMapper;

    private final PipelineStageMapper stageMapper;

    private final AiTaskMapper taskMapper;

    private final ObjectStorage storage;

    private final TaskDispatcher dispatcher;

    public AssetIngestService(
            SourceMapper sourceMapper,
            SourceAssetMapper assetMapper,
            AssetEvidenceMapper evidenceMapper,
            PipelineRunMapper runMapper,
            PipelineStageMapper stageMapper,
            AiTaskMapper taskMapper,
            ObjectStorage storage,
            TaskDispatcher dispatcher) {
        this.sourceMapper = sourceMapper;
        this.assetMapper = assetMapper;
        this.evidenceMapper = evidenceMapper;
        this.runMapper = runMapper;
        this.stageMapper = stageMapper;
        this.taskMapper = taskMapper;
        this.storage = storage;
        this.dispatcher = dispatcher;
    }

    public record UploadResult(SourceAsset asset, boolean duplicated, PipelineRun run) {}

    @Transactional
    public UploadResult upload(
            Long sourceId,
            String declaredFileType,
            String filename,
            String contentType,
            InputStream in,
            long size,
            Long operatorId) {
        Source source = sourceMapper.selectById(sourceId);
        if (source == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "source 不存在：无来源文件禁止进入流水线");
        }
        if (size <= 0 || size > MAX_BYTES) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "文件大小非法（上限 50MB）");
        }
        byte[] bytes;
        try (in) {
            bytes = in.readAllBytes();
        } catch (IOException e) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "读取上传内容失败");
        }
        if (bytes.length != size) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "声明大小与实际不符");
        }
        String detectedMime = detectMime(bytes);
        if (detectedMime == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "不支持的文件类型（魔数校验失败）");
        }
        String sha256;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            sha256 = HexFormat.of().formatHex(md.digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException("sha256 failed", e);
        }

        // 去重：同 sha256 复用既有 asset（不复制对象），仅追加来源证据
        SourceAsset existing =
                assetMapper.selectOne(Wrappers.<SourceAsset>lambdaQuery().eq(SourceAsset::getSha256, sha256));
        boolean duplicated = existing != null;
        SourceAsset asset;
        if (duplicated) {
            asset = existing;
            AssetEvidence ev = new AssetEvidence();
            ev.setAssetId(asset.getId());
            ev.setSourceId(sourceId);
            ev.setNote("重复上传，复用 asset " + existing.getId());
            try {
                evidenceMapper.insert(ev);
            } catch (org.springframework.dao.DuplicateKeyException ignored) {
                // 同 (asset, source) 证据已存在，幂等
            }
        } else {
            asset = new SourceAsset();
            asset.setSourceId(sourceId);
            asset.setFileType(normalizeFileType(declaredFileType, filename, detectedMime));
            asset.setStorageKey("source-asset/" + sha256.substring(0, 2) + "/" + sha256);
            asset.setSha256(sha256);
            asset.setMime(detectedMime);
            asset.setSizeBytes((long) bytes.length);
            asset.setUploadedBy(operatorId);
            try {
                storage.put(asset.getStorageKey(), new ByteArrayInputStream(bytes), bytes.length, detectedMime);
            } catch (Exception e) {
                throw new IllegalStateException("对象存储写入失败", e);
            }
            assetMapper.insert(asset);
        }

        PipelineRun run = createRun(asset, operatorId);
        return new UploadResult(asset, duplicated, run);
    }

    @Transactional
    public PipelineRun createRun(SourceAsset asset, Long operatorId) {
        PipelineRun run = new PipelineRun();
        run.setUuid(UUID.randomUUID().toString());
        run.setAssetId(asset.getId());
        run.setStatus("PENDING");
        run.setCreatedBy(operatorId);
        runMapper.insert(run);
        for (String code : PipelineStage.STAGE_CODES) {
            PipelineStage stage = new PipelineStage();
            stage.setRunId(run.getId());
            stage.setStageCode(code);
            stage.setAttempt(1);
            stage.setStatus("PENDING");
            stageMapper.insert(stage);
        }
        AiTask task = new AiTask();
        task.setTaskType("PIPELINE_RUN");
        task.setPayload("{\"runId\":" + run.getId() + "}");
        task.setStatus("PENDING");
        task.setRunId(run.getId());
        taskMapper.insert(task);
        dispatcher.dispatch("PIPELINE_RUN", Map.of("taskId", task.getId(), "runId", run.getId()));
        return run;
    }

    @Transactional
    public void retryStage(Long runId, String stageCode, Long operatorId) {
        PipelineRun run = runMapper.selectById(runId);
        if (run == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "run 不存在");
        }
        PipelineStage last = stageMapper.selectOne(Wrappers.<PipelineStage>lambdaQuery()
                .eq(PipelineStage::getRunId, runId)
                .eq(PipelineStage::getStageCode, stageCode)
                .orderByDesc(PipelineStage::getAttempt)
                .last("LIMIT 1"));
        if (last == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "stage 不存在");
        }
        PipelineStage next = new PipelineStage();
        next.setRunId(runId);
        next.setStageCode(stageCode);
        next.setAttempt(last.getAttempt() + 1);
        next.setStatus("PENDING");
        stageMapper.insert(next);
        AiTask task = new AiTask();
        task.setTaskType("STAGE_RETRY");
        task.setPayload("{\"runId\":" + runId + ",\"stageId\":" + next.getId() + "}");
        task.setStatus("PENDING");
        task.setRunId(runId);
        task.setStageId(next.getId());
        taskMapper.insert(task);
        dispatcher.dispatch("STAGE_RETRY", Map.of("taskId", task.getId(), "runId", runId, "stageId", next.getId()));
    }

    /** 魔数检测：PDF 头（伪造扩展名/Content-Type 无效）。 */
    static String detectMime(byte[] bytes) {
        for (Signature sig : SIGNATURES) {
            if (startsWith(bytes, sig.prefix)) {
                return sig.mime;
            }
        }
        // 图片：JPEG / PNG（最小头）
        if (bytes.length > 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8) {
            return "image/jpeg";
        }
        if (bytes.length > 8 && bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return "image/png";
        }
        return null;
    }

    private static String normalizeFileType(String declared, String filename, String mime) {
        String ft = declared != null && !declared.isBlank()
                ? declared
                : (filename != null && filename.toLowerCase(Locale.ROOT).endsWith(".pdf") ? "PDF" : "");
        if (ft.isBlank()) {
            ft = mime.startsWith("image/") ? "IMAGE" : "PDF";
        }
        return ft.toUpperCase(Locale.ROOT);
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private record Signature(String mime, String fileType, byte[] prefix) {}
}
