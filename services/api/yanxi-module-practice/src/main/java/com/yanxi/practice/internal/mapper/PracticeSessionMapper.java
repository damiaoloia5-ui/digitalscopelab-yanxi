package com.yanxi.practice.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.practice.internal.entity.PracticeSession;

/** 训练会话（PracticeSession）Mapper。 */
@Mapper
public interface PracticeSessionMapper extends BaseMapper<PracticeSession> {}
