package com.yanxi.question.internal.entity;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 题目宽内容（qb_question_content，1:1）。
 * JSON 以字符串存储：内容块为多态结构，序列化/校验统一在服务层经受控 ObjectMapper 完成。
 */
@Getter
@Setter
@TableName("qb_question_content")
public class QuestionContent {

    @TableId(type = IdType.ASSIGN_ID)
    private Long questionId;

    private String contentBlocks;

    private String options;

    private String answer;

    private String explanationBlocks;

    private String originalOptions;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
