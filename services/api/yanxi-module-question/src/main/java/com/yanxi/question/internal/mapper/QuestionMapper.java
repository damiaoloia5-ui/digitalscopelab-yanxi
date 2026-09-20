package com.yanxi.question.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.question.internal.entity.Question;

/** 题目 Mapper。 */
@Mapper
public interface QuestionMapper extends BaseMapper<Question> {}
