package com.yanxi.question.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.question.internal.entity.QuestionPatternLink;

/** 题目-考法关联 Mapper。 */
@Mapper
public interface QuestionPatternLinkMapper extends BaseMapper<QuestionPatternLink> {}
