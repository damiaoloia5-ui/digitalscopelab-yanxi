package com.yanxi.practice.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/** 作答事件（pr_answer_event）：一次提交一个事件（保留修改轨迹，is_final 标记最终）。 */
@Getter
@Setter
@TableName("pr_answer_event")
public class AnswerEvent {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long instanceId;

    private Long userId;

    private String userAnswer;

    private Boolean isFinal;

    private Integer editCount;

    private LocalDateTime startedAt;

    private Integer dwellMs;

    private Boolean hintUsed;

    private Boolean revealed;

    private String clientOpId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
