package com.yanxi.ingest.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.ingest.internal.entity.SourceAsset;

/** qb_source_asset Mapper（sha256 去重锚点）。 */
@Mapper
public interface SourceAssetMapper extends BaseMapper<SourceAsset> {}
