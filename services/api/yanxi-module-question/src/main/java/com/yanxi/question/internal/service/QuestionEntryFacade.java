package com.yanxi.question.internal.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.question.internal.dto.QuestionDtos.PaperQuestionUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionUpsertRequest;
import com.yanxi.question.internal.entity.Question;

/** 人工录入门面：创建题目 + 可选同步编入试卷（同一事务，避免服务间循环依赖）。 */
@Service
public class QuestionEntryFacade {

    private final QuestionAdminService questionAdminService;

    private final PaperAdminService paperAdminService;

    public QuestionEntryFacade(QuestionAdminService questionAdminService, PaperAdminService paperAdminService) {
        this.questionAdminService = questionAdminService;
        this.paperAdminService = paperAdminService;
    }

    @Transactional
    public Question create(QuestionUpsertRequest request) {
        Question question = questionAdminService.create(request);
        if (request.paperId() != null) {
            if (request.paperSortOrder() == null || request.paperScore() == null) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "编入试卷时必须提供 paperSortOrder 与 paperScore");
            }
            paperAdminService.linkQuestion(
                    request.paperId(),
                    new PaperQuestionUpsertRequest(
                            question.getId(),
                            request.paperSectionId(),
                            request.paperSortOrder(),
                            request.paperScore()));
        }
        return question;
    }

    /** 发布/下架委托（见 QuestionAdminService#setPublish 注释）。 */
    public void setPublish(Long id, boolean published) {
        questionAdminService.setPublish(id, published);
    }
}
