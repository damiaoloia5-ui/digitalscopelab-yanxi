package com.yanxi.ingest.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.ingest.internal.entity.AssetEvidence;

/** qb_source_asset_evidence Mapper（同 asset 多来源证据）。 */
@Mapper
public interface AssetEvidenceMapper extends BaseMapper<AssetEvidence> {}
