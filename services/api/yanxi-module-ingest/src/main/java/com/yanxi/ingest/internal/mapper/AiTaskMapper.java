package com.yanxi.ingest.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.ingest.internal.entity.AiTask;

/** ai_task Mapper（任务投递账本）。 */
@Mapper
public interface AiTaskMapper extends BaseMapper<AiTask> {}
