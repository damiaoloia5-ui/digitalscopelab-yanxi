package com.yanxi.ingest.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.ingest.internal.entity.ReviewTask;

/** ai_review_task Mapper（人工审核任务）。 */
@Mapper
public interface ReviewTaskMapper extends BaseMapper<ReviewTask> {}
