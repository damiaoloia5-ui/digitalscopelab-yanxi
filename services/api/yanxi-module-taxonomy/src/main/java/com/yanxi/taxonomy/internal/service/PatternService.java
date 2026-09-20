package com.yanxi.taxonomy.internal.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.PatternResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.PatternUpsertRequest;
import com.yanxi.taxonomy.internal.entity.QuestionPattern;
import com.yanxi.taxonomy.internal.mapper.QuestionPatternMapper;

/** 考法管理（计划书 13 章；Phase 1 最小 CRUD，治理与灌数据 Phase 4）。 */
@Service
public class PatternService {

    private final QuestionPatternMapper patternMapper;

    private final KnowledgeTreeService treeService;

    public PatternService(QuestionPatternMapper patternMapper, KnowledgeTreeService treeService) {
        this.patternMapper = patternMapper;
        this.treeService = treeService;
    }

    @Transactional
    public QuestionPattern create(PatternUpsertRequest request) {
        ensureSlugFree(request.slug(), null);
        treeService.requireNode(request.disciplineNodeId());
        QuestionPattern pattern = new QuestionPattern();
        apply(pattern, request);
        patternMapper.insert(pattern);
        return pattern;
    }

    @Transactional
    public QuestionPattern update(Long id, PatternUpsertRequest request) {
        QuestionPattern pattern = require(id);
        ensureSlugFree(request.slug(), id);
        treeService.requireNode(request.disciplineNodeId());
        apply(pattern, request);
        patternMapper.updateById(pattern);
        return pattern;
    }

    public QuestionPattern require(Long id) {
        QuestionPattern pattern = patternMapper.selectById(id);
        if (pattern == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "考法不存在：" + id);
        }
        return pattern;
    }

    public List<QuestionPattern> list(Long disciplineNodeId) {
        return patternMapper.selectList(new LambdaQueryWrapper<QuestionPattern>()
                .eq(disciplineNodeId != null, QuestionPattern::getDisciplineNodeId, disciplineNodeId)
                .orderByAsc(QuestionPattern::getSlug));
    }

    public PatternResponse toResponse(QuestionPattern pattern) {
        return new PatternResponse(
                pattern.getId(),
                pattern.getDisciplineNodeId(),
                pattern.getSlug(),
                pattern.getName(),
                pattern.getDescription(),
                pattern.getSolutionModel(),
                pattern.getCommonTraps(),
                pattern.getTypicalDifficulty(),
                pattern.getStatus());
    }

    private void ensureSlugFree(String slug, Long excludeId) {
        QuestionPattern existed =
                patternMapper.selectOne(new LambdaQueryWrapper<QuestionPattern>().eq(QuestionPattern::getSlug, slug));
        if (existed != null && !existed.getId().equals(excludeId)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "考法 slug 已存在：" + slug);
        }
    }

    private void apply(QuestionPattern pattern, PatternUpsertRequest request) {
        pattern.setDisciplineNodeId(request.disciplineNodeId());
        pattern.setSlug(request.slug());
        pattern.setName(request.name());
        pattern.setDescription(request.description());
        pattern.setSolutionModel(request.solutionModel());
        pattern.setCommonTraps(request.commonTraps());
        pattern.setTypicalDifficulty(request.typicalDifficulty());
        pattern.setStatus(request.status() == null ? "DRAFT" : request.status());
    }
}
