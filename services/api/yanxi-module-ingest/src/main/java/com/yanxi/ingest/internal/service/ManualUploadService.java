package com.yanxi.ingest.internal.service;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import com.yanxi.aibridge.internal.service.AiBridgeClient;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.ingest.internal.entity.Source;
import com.yanxi.ingest.internal.entity.SourceAsset;
import com.yanxi.ingest.internal.mapper.SourceAssetMapper;
import com.yanxi.question.internal.dto.QuestionDtos.PaperUpsertRequest;
import com.yanxi.question.internal.entity.Paper;
import com.yanxi.question.internal.service.PaperAdminService;

/**
 * 人工上传通道（内容导入指南·通道五）：操作者自带真题/答案 PDF——
 * 拖入/选择文件 → 落对象存储 + 建 Source/Asset 溯源（无来源不入库红线）→
 * 同步调 Worker 提取（文字版直取/公式切图/答案配对）→ 自动建卷（年份过滤依赖卷，
 * 无卷题会被年份条件静默排除）→ 返回题目包+paperId（导入仍走批量导入 DRAFT）。
 */
@Service
public class ManualUploadService {

    private static final long MAX_BYTES = 50L * 1024 * 1024;

    private static final int EXTRACT_TIMEOUT_SECONDS = 240;

    private final ObjectStorage storage;

    private final SourceAdminService sourceAdmin;

    private final SourceAssetMapper assetMapper;

    private final AiBridgeClient worker;

    private final PaperAdminService paperAdmin;

    public ManualUploadService(
            ObjectStorage storage,
            SourceAdminService sourceAdmin,
            SourceAssetMapper assetMapper,
            AiBridgeClient worker,
            PaperAdminService paperAdmin) {
        this.storage = storage;
        this.sourceAdmin = sourceAdmin;
        this.assetMapper = assetMapper;
        this.worker = worker;
        this.paperAdmin = paperAdmin;
    }

    public Map<String, Object> uploadAndExtract(
            Long operatorId, String filename, byte[] bytes, Long examId, Long schemeId, Integer year) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "文件为空或超过 50MB 上限");
        }
        if (!startsWith(bytes, "%PDF".getBytes())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "仅支持 PDF 文件");
        }
        if (examId == null || schemeId == null || year == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "examId/schemeId/year 必填（决定卷归属与年份过滤）");
        }
        // 溯源三件套：来源（人工上传·操作者声明）→ 对象存储 → 资产（sha256 去重锚点：
        // 同一文件重复上传复用既有资产，不重复落存储——与 AssetIngestService 语义一致）
        String sha = sha256Hex(bytes);
        SourceAsset existing =
                assetMapper.selectOne(com.baomidou.mybatisplus.core.toolkit.Wrappers.<SourceAsset>lambdaQuery()
                        .eq(SourceAsset::getSha256, sha)
                        .last("LIMIT 1"));
        SourceAsset asset;
        String key;
        if (existing != null) {
            asset = existing;
            key = existing.getStorageKey();
        } else {
            Source source = sourceAdmin.create(
                    operatorId,
                    new SourceAdminService.SourceUpsert(
                            "人工上传·" + safeName(filename),
                            null,
                            "MANUAL",
                            "AUTHORITATIVE",
                            "FAIR_USE_TBD",
                            "操作者人工上传并声明可用于本平台；正式商用前法务复核（D8 决策点）",
                            Boolean.TRUE,
                            "人工上传通道"));
            key = "manual/" + UUID.randomUUID() + ".pdf";
            try {
                storage.put(key, new ByteArrayInputStream(bytes), bytes.length, "application/pdf");
            } catch (Exception e) {
                throw new ApiException(ErrorCode.INTERNAL_ERROR, "文件保存失败");
            }
            asset = new SourceAsset();
            asset.setSourceId(source.getId());
            asset.setFileType("PDF");
            asset.setStorageKey(key);
            asset.setSha256(sha);
            asset.setMime("application/pdf");
            asset.setSizeBytes((long) bytes.length);
            asset.setUploadedBy(operatorId);
            asset.setRemark("人工上传通道：" + safeName(filename));
            assetMapper.insert(asset);
        }
        // 同步解析（Worker 文字版提取：题号切题/公式行切图/答案配对）
        Map<String, Object> pkg =
                worker.postFile("/acquisition/extract-file", bytes, safeName(filename), EXTRACT_TIMEOUT_SECONDS);
        // 自动建卷（"[上传] {year} 真题"）：年份过滤依赖卷——无卷题会被年份条件静默排除
        Paper paper = paperAdmin.create(new PaperUpsertRequest(
                examId,
                schemeId,
                null,
                year,
                "[上传] " + year + " 真题（" + safeName(filename) + "）",
                Boolean.TRUE,
                "PUBLISHED"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sourceId", asset.getSourceId());
        out.put("sourceAssetId", asset.getId());
        out.put("storageKey", key);
        out.put("paperId", paper.getId());
        out.put("package", pkg);
        return out;
    }

    private static String safeName(String name) {
        String safe = name == null ? "" : name.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        return safe.isBlank() ? "upload.pdf" : safe;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            StringBuilder sb = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "摘要计算失败");
        }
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
}
