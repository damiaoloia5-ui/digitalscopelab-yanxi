package com.yanxi.ingest.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.ingest.internal.entity.PipelineRun;

/** ai_pipeline_run Mapper。 */
@Mapper
public interface PipelineRunMapper extends BaseMapper<PipelineRun> {}
