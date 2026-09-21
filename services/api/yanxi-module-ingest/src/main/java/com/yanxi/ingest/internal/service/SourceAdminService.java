package com.yanxi.ingest.internal.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.ingest.internal.entity.Source;
import com.yanxi.ingest.internal.entity.SourceAsset;
import com.yanxi.ingest.internal.mapper.SourceAssetMapper;
import com.yanxi.ingest.internal.mapper.SourceMapper;

/** 来源登记与管理（10.2：可信度分级/license/publishable；全部写操作审计）。 */
@Service
public class SourceAdminService {

    private static final List<String> CREDIBILITY = List.of("OFFICIAL", "AUTHORITATIVE", "THIRD_PARTY", "UNKNOWN");

    private static final List<String> LICENSE =
            List.of("PUBLIC_DOMAIN", "LICENSED", "FAIR_USE_TBD", "RESTRICTED", "UNKNOWN");

    private final SourceMapper sourceMapper;

    private final SourceAssetMapper assetMapper;

    private final AuditService auditService;

    public SourceAdminService(SourceMapper sourceMapper, SourceAssetMapper assetMapper, AuditService auditService) {
        this.sourceMapper = sourceMapper;
        this.assetMapper = assetMapper;
        this.auditService = auditService;
    }

    public record SourceUpsert(
            String name,
            String url,
            String type,
            String credibility,
            String licenseStatus,
            String authorizationNote,
            Boolean publishable,
            String note) {}

    @Transactional
    public Source create(Long operatorId, SourceUpsert req) {
        validate(req);
        Source s = new Source();
        apply(s, req);
        s.setCreatedBy(operatorId);
        sourceMapper.insert(s);
        auditService.record(operatorId, "CREATE", "qb_source", s.getId(), null, view(s), null);
        return s;
    }

    @Transactional
    public Source update(Long operatorId, Long id, SourceUpsert req) {
        validate(req);
        Source s = sourceMapper.selectById(id);
        if (s == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "source 不存在");
        }
        String before = view(s);
        apply(s, req);
        sourceMapper.updateById(s);
        auditService.record(operatorId, "UPDATE", "qb_source", id, before, view(s), null);
        return s;
    }

    public List<Map<String, Object>> list(Long page, long size) {
        List<Source> sources = sourceMapper.selectList(Wrappers.<Source>lambdaQuery()
                .orderByDesc(Source::getId)
                .last("LIMIT " + ((page - 1) * Math.min(size, 100)) + "," + Math.min(size, 100)));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Source s : sources) {
            Map<String, Object> m = viewMap(s);
            Long assets = assetMapper.selectCount(
                    Wrappers.<SourceAsset>lambdaQuery().eq(SourceAsset::getSourceId, s.getId()));
            m.put("assetCount", assets);
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> get(Long id) {
        Source s = sourceMapper.selectById(id);
        if (s == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "source 不存在");
        }
        return viewMap(s);
    }

    private void validate(SourceUpsert req) {
        if (req.name() == null || req.name().isBlank()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "来源名称必填");
        }
        if (!CREDIBILITY.contains(req.credibility())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法 credibility");
        }
        if (!LICENSE.contains(req.licenseStatus())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法 license_status");
        }
    }

    private void apply(Source s, SourceUpsert req) {
        s.setName(req.name());
        s.setUrl(req.url());
        s.setType(req.type() == null ? "UPLOAD" : req.type());
        s.setCredibility(req.credibility());
        s.setLicenseStatus(req.licenseStatus());
        s.setAuthorizationNote(req.authorizationNote());
        s.setPublishable(Boolean.TRUE.equals(req.publishable()));
        s.setNote(req.note());
    }

    private String view(Source s) {
        return "{\"name\":\"" + s.getName() + "\",\"publishable\":" + s.getPublishable() + "}";
    }

    private Map<String, Object> viewMap(Source s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("name", s.getName());
        m.put("url", s.getUrl());
        m.put("type", s.getType());
        m.put("credibility", s.getCredibility());
        m.put("licenseStatus", s.getLicenseStatus());
        m.put("publishable", s.getPublishable());
        m.put("note", s.getNote());
        return m;
    }
}
