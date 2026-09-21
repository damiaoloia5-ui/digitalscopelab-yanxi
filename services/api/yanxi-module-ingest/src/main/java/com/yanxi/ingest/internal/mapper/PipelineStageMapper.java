package com.yanxi.ingest.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.ingest.internal.entity.PipelineStage;

/** ai_pipeline_stage Mapper（run+stage+attempt 唯一）。 */
@Mapper
public interface PipelineStageMapper extends BaseMapper<PipelineStage> {}
