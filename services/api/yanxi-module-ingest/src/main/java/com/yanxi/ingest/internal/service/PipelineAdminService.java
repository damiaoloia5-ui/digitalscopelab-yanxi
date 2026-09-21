package com.yanxi.ingest.internal.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.ingest.internal.entity.AssetEvidence;
import com.yanxi.ingest.internal.entity.PipelineRun;
import com.yanxi.ingest.internal.entity.PipelineStage;
import com.yanxi.ingest.internal.entity.SourceAsset;
import com.yanxi.ingest.internal.mapper.AssetEvidenceMapper;
import com.yanxi.ingest.internal.mapper.PipelineRunMapper;
import com.yanxi.ingest.internal.mapper.PipelineStageMapper;
import com.yanxi.ingest.internal.mapper.SourceAssetMapper;

/** 管线监控查询（28.2 任务台：阶段状态可视化 / 失败重跑入口数据）。 */
@Service
public class PipelineAdminService {

    private final PipelineRunMapper runMapper;

    private final PipelineStageMapper stageMapper;

    private final SourceAssetMapper assetMapper;

    private final AssetEvidenceMapper evidenceMapper;

    private final ObjectStorage storage;

    public PipelineAdminService(
            PipelineRunMapper runMapper,
            PipelineStageMapper stageMapper,
            SourceAssetMapper assetMapper,
            AssetEvidenceMapper evidenceMapper,
            ObjectStorage storage) {
        this.runMapper = runMapper;
        this.stageMapper = stageMapper;
        this.assetMapper = assetMapper;
        this.evidenceMapper = evidenceMapper;
        this.storage = storage;
    }

    public List<Map<String, Object>> runs(String status, Long assetId, long page, long size) {
        List<PipelineRun> runs = runMapper.selectList(Wrappers.<PipelineRun>lambdaQuery()
                .eq(status != null, PipelineRun::getStatus, status)
                .eq(assetId != null, PipelineRun::getAssetId, assetId)
                .orderByDesc(PipelineRun::getId)
                .last("LIMIT " + ((page - 1) * Math.min(size, 100)) + "," + Math.min(size, 100)));
        List<Map<String, Object>> out = new ArrayList<>();
        for (PipelineRun r : runs) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("uuid", r.getUuid());
            m.put("assetId", r.getAssetId());
            m.put("paperId", r.getPaperId());
            m.put("status", r.getStatus());
            m.put("currentStage", r.getCurrentStage());
            m.put("error", r.getError());
            m.put("createdAt", r.getCreatedAt());
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> runDetail(Long runId) {
        PipelineRun run = runMapper.selectById(runId);
        if (run == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "run 不存在");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", run.getId());
        out.put("uuid", run.getUuid());
        out.put("assetId", run.getAssetId());
        out.put("paperId", run.getPaperId());
        out.put("status", run.getStatus());
        out.put("currentStage", run.getCurrentStage());
        out.put("engineVersions", run.getEngineVersions());
        out.put("error", run.getError());
        List<PipelineStage> stages = stageMapper.selectList(Wrappers.<PipelineStage>lambdaQuery()
                .eq(PipelineStage::getRunId, runId)
                .orderByAsc(PipelineStage::getId));
        List<Map<String, Object>> sv = new ArrayList<>();
        for (PipelineStage s : stages) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("stageCode", s.getStageCode());
            m.put("attempt", s.getAttempt());
            m.put("status", s.getStatus());
            m.put("engine", s.getEngine());
            m.put("engineVersion", s.getEngineVersion());
            m.put("seconds", s.getSeconds());
            m.put("error", s.getError());
            m.put("artifactKeys", s.getArtifactKeys());
            sv.add(m);
        }
        out.put("stages", sv);
        return out;
    }

    public List<Map<String, Object>> assets(Long sourceId, long page, long size) {
        List<SourceAsset> assets = assetMapper.selectList(Wrappers.<SourceAsset>lambdaQuery()
                .eq(sourceId != null, SourceAsset::getSourceId, sourceId)
                .orderByDesc(SourceAsset::getId)
                .last("LIMIT " + ((page - 1) * Math.min(size, 100)) + "," + Math.min(size, 100)));
        List<Map<String, Object>> out = new ArrayList<>();
        for (SourceAsset a : assets) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("sourceId", a.getSourceId());
            m.put("fileType", a.getFileType());
            m.put("sha256", a.getSha256());
            m.put("mime", a.getMime());
            m.put("sizeBytes", a.getSizeBytes());
            m.put("pageCount", a.getPageCount());
            m.put("createdAt", a.getCreatedAt());
            List<AssetEvidence> ev = evidenceMapper.selectList(
                    Wrappers.<AssetEvidence>lambdaQuery().eq(AssetEvidence::getAssetId, a.getId()));
            m.put("evidenceCount", ev.size());
            try {
                m.put("downloadUrl", storage.presignGet(a.getStorageKey(), 1800));
            } catch (Exception e) {
                m.put("downloadUrl", null);
            }
            out.add(m);
        }
        return out;
    }
}
