package com.yanxi.question.internal.model;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

/** 题目选项（计划书 11.2）：key 原始标识；洗牌只重排显示顺序、绝不改 key（19 章）。 */
public record OptionBlock(
        @NotBlank String key,
        @NotEmpty @Valid List<ContentBlock> blocks,
        Integer shuffleGroup,
        Boolean positionLocked) {}
