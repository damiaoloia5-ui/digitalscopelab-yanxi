package com.yanxi.question.internal.service;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.question.internal.dto.QuestionDtos.PageResponse;
import com.yanxi.question.internal.dto.QuestionDtos.PaperDetailResponse;
import com.yanxi.question.internal.dto.QuestionDtos.PaperQuestionResponse;
import com.yanxi.question.internal.dto.QuestionDtos.PaperQuestionUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.PaperResponse;
import com.yanxi.question.internal.dto.QuestionDtos.PaperUpsertRequest;
import com.yanxi.question.internal.dto.QuestionDtos.SectionResponse;
import com.yanxi.question.internal.dto.QuestionDtos.SectionUpsertRequest;
import com.yanxi.question.internal.entity.Paper;
import com.yanxi.question.internal.entity.PaperQuestion;
import com.yanxi.question.internal.entity.PaperSection;
import com.yanxi.question.internal.mapper.PaperMapper;
import com.yanxi.question.internal.mapper.PaperQuestionMapper;
import com.yanxi.question.internal.mapper.PaperSectionMapper;
import com.yanxi.question.internal.mapper.QuestionMapper;
import com.yanxi.taxonomy.api.TaxonomyQueryApi;

/** 试卷与卷面结构管理（计划书 11/35.2）：section 编排、分值、卷内唯一顺序。 */
@Service
public class PaperAdminService {

    private final PaperMapper paperMapper;

    private final PaperSectionMapper sectionMapper;

    private final PaperQuestionMapper paperQuestionMapper;

    private final QuestionMapper questionMapper;

    private final TaxonomyQueryApi taxonomyQueryApi;

    public PaperAdminService(
            PaperMapper paperMapper,
            PaperSectionMapper sectionMapper,
            PaperQuestionMapper paperQuestionMapper,
            QuestionMapper questionMapper,
            TaxonomyQueryApi taxonomyQueryApi) {
        this.paperMapper = paperMapper;
        this.sectionMapper = sectionMapper;
        this.paperQuestionMapper = paperQuestionMapper;
        this.questionMapper = questionMapper;
        this.taxonomyQueryApi = taxonomyQueryApi;
    }

    @Transactional
    public Paper create(PaperUpsertRequest request) {
        validateReferences(request);
        Paper paper = new Paper();
        apply(paper, request);
        paper.setUuid(UUID.randomUUID().toString());
        paper.setStatus(request.status() == null ? "DRAFT" : request.status());
        paperMapper.insert(paper);
        return paper;
    }

    @Transactional
    public Paper update(Long id, PaperUpsertRequest request) {
        Paper paper = require(id);
        validateReferences(request);
        apply(paper, request);
        paperMapper.updateById(paper);
        return paper;
    }

    public Paper require(Long id) {
        Paper paper = paperMapper.selectById(id);
        if (paper == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "试卷不存在：" + id);
        }
        return paper;
    }

    public PageResponse<PaperResponse> page(Long schemeId, Integer year, long page, long size) {
        Page<Paper> result = paperMapper.selectPage(
                Page.of(page, size),
                new LambdaQueryWrapper<Paper>()
                        .eq(schemeId != null, Paper::getSchemeId, schemeId)
                        .eq(year != null, Paper::getYear, year)
                        .orderByDesc(Paper::getYear)
                        .orderByAsc(Paper::getId));
        return new PageResponse<>(
                result.getRecords().stream().map(this::toResponse).toList(),
                result.getTotal(),
                result.getCurrent(),
                result.getSize());
    }

    public PaperDetailResponse detail(Long id) {
        Paper paper = require(id);
        List<PaperSection> sections = sectionMapper.selectList(new LambdaQueryWrapper<PaperSection>()
                .eq(PaperSection::getPaperId, id)
                .orderByAsc(PaperSection::getSortOrder));
        List<PaperQuestion> links = paperQuestionMapper.selectList(new LambdaQueryWrapper<PaperQuestion>()
                .eq(PaperQuestion::getPaperId, id)
                .orderByAsc(PaperQuestion::getSortOrder));
        double total = links.stream()
                .mapToDouble(link -> link.getScore() == null ? 0d : link.getScore())
                .sum();
        return new PaperDetailResponse(
                toResponse(paper),
                sections.stream().map(this::toSectionResponse).toList(),
                links.stream()
                        .map(link -> new PaperQuestionResponse(
                                link.getId(),
                                link.getQuestionId(),
                                link.getSectionId(),
                                link.getSortOrder(),
                                link.getScore(),
                                link.getSubScoreSum()))
                        .toList(),
                total);
    }

    @Transactional
    public PaperSection addSection(Long paperId, SectionUpsertRequest request) {
        require(paperId);
        ensureSectionOrderFree(paperId, request.sortOrder(), null);
        PaperSection section = new PaperSection();
        applySection(section, paperId, request);
        sectionMapper.insert(section);
        return section;
    }

    @Transactional
    public PaperSection updateSection(Long paperId, Long sectionId, SectionUpsertRequest request) {
        PaperSection section = requireSection(paperId, sectionId);
        ensureSectionOrderFree(paperId, request.sortOrder(), sectionId);
        applySection(section, paperId, request);
        sectionMapper.updateById(section);
        return section;
    }

    @Transactional
    public void deleteSection(Long paperId, Long sectionId) {
        requireSection(paperId, sectionId);
        Long linked = paperQuestionMapper.selectCount(new LambdaQueryWrapper<PaperQuestion>()
                .eq(PaperQuestion::getPaperId, paperId)
                .eq(PaperQuestion::getSectionId, sectionId));
        if (linked > 0) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "section 下仍有题目，不能删除");
        }
        sectionMapper.deleteById(sectionId);
    }

    @Transactional
    public PaperQuestion linkQuestion(Long paperId, PaperQuestionUpsertRequest request) {
        require(paperId);
        if (questionMapper.selectById(request.questionId()) == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "题目不存在：" + request.questionId());
        }
        if (request.sectionId() != null) {
            requireSection(paperId, request.sectionId());
        }
        ensurePaperOrderFree(paperId, request.sortOrder(), null);
        PaperQuestion link = new PaperQuestion();
        applyLink(link, paperId, request);
        paperQuestionMapper.insert(link);
        return link;
    }

    @Transactional
    public PaperQuestion updateLinkedQuestion(Long paperId, Long linkId, PaperQuestionUpsertRequest request) {
        PaperQuestion link = paperQuestionMapper.selectById(linkId);
        if (link == null || !link.getPaperId().equals(paperId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "卷内题目不存在：" + linkId);
        }
        if (questionMapper.selectById(request.questionId()) == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "题目不存在：" + request.questionId());
        }
        if (request.sectionId() != null) {
            requireSection(paperId, request.sectionId());
        }
        ensurePaperOrderFree(paperId, request.sortOrder(), linkId);
        applyLink(link, paperId, request);
        paperQuestionMapper.updateById(link);
        return link;
    }

    @Transactional
    public void unlinkQuestion(Long paperId, Long linkId) {
        PaperQuestion link = paperQuestionMapper.selectById(linkId);
        if (link == null || !link.getPaperId().equals(paperId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "卷内题目不存在：" + linkId);
        }
        paperQuestionMapper.deleteById(linkId);
    }

    // ---------- 私有 ----------

    private void validateReferences(PaperUpsertRequest request) {
        if (!taxonomyQueryApi.examExists(request.examId())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "考试不存在：" + request.examId());
        }
        if (!taxonomyQueryApi.schemeExists(request.schemeId())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "方案不存在：" + request.schemeId());
        }
    }

    private void apply(Paper paper, PaperUpsertRequest request) {
        paper.setExamId(request.examId());
        paper.setSchemeId(request.schemeId());
        paper.setSchemeVersionId(request.schemeVersionId());
        paper.setYear(request.year());
        paper.setName(request.name());
        paper.setStructureConfirmed(Boolean.TRUE.equals(request.structureConfirmed()));
        if (request.status() != null) {
            paper.setStatus(request.status());
        }
    }

    private void applySection(PaperSection section, Long paperId, SectionUpsertRequest request) {
        section.setPaperId(paperId);
        section.setSortOrder(request.sortOrder());
        section.setTitle(request.title());
        section.setQuestionTypeId(request.questionTypeId());
        section.setNote(request.note());
    }

    private void applyLink(PaperQuestion link, Long paperId, PaperQuestionUpsertRequest request) {
        link.setPaperId(paperId);
        link.setQuestionId(request.questionId());
        link.setSectionId(request.sectionId());
        link.setSortOrder(request.sortOrder());
        link.setScore(request.score());
    }

    private PaperSection requireSection(Long paperId, Long sectionId) {
        PaperSection section = sectionMapper.selectById(sectionId);
        if (section == null || !Objects.equals(section.getPaperId(), paperId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "section 不存在或不属于该试卷：" + sectionId);
        }
        return section;
    }

    private void ensureSectionOrderFree(Long paperId, Integer sortOrder, Long excludeId) {
        PaperSection existed = sectionMapper.selectOne(new LambdaQueryWrapper<PaperSection>()
                .eq(PaperSection::getPaperId, paperId)
                .eq(PaperSection::getSortOrder, sortOrder));
        if (existed != null && !existed.getId().equals(excludeId)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "section sortOrder 重复：" + sortOrder);
        }
    }

    private void ensurePaperOrderFree(Long paperId, Integer sortOrder, Long excludeId) {
        PaperQuestion existed = paperQuestionMapper.selectOne(new LambdaQueryWrapper<PaperQuestion>()
                .eq(PaperQuestion::getPaperId, paperId)
                .eq(PaperQuestion::getSortOrder, sortOrder));
        if (existed != null && !existed.getId().equals(excludeId)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "卷内题号重复：" + sortOrder);
        }
    }

    private PaperResponse toResponse(Paper paper) {
        return new PaperResponse(
                paper.getId(),
                paper.getUuid(),
                paper.getExamId(),
                paper.getSchemeId(),
                paper.getSchemeVersionId(),
                paper.getYear(),
                paper.getName(),
                paper.getStructureConfirmed(),
                paper.getStatus());
    }

    private SectionResponse toSectionResponse(PaperSection section) {
        return new SectionResponse(
                section.getId(),
                section.getSortOrder(),
                section.getTitle(),
                section.getQuestionTypeId(),
                section.getNote());
    }
}
