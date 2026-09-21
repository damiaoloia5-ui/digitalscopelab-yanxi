package com.yanxi.taxonomy.internal.service;

import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yanxi.taxonomy.api.TaxonomyQueryApi;
import com.yanxi.taxonomy.internal.entity.Exam;
import com.yanxi.taxonomy.internal.entity.ExamScheme;
import com.yanxi.taxonomy.internal.entity.KnowledgeNode;
import com.yanxi.taxonomy.internal.entity.KnowledgePath;
import com.yanxi.taxonomy.internal.entity.QuestionType;
import com.yanxi.taxonomy.internal.entity.SchemeScope;
import com.yanxi.taxonomy.internal.mapper.ExamMapper;
import com.yanxi.taxonomy.internal.mapper.ExamSchemeMapper;
import com.yanxi.taxonomy.internal.mapper.KnowledgeNodeMapper;
import com.yanxi.taxonomy.internal.mapper.KnowledgePathMapper;
import com.yanxi.taxonomy.internal.mapper.QuestionTypeMapper;
import com.yanxi.taxonomy.internal.mapper.SchemeScopeMapper;

/** TaxonomyQueryApi 实现：其他模块获取体系信息的唯一通道（计划书 32 章模块纪律）。 */
@Service
public class TaxonomyQueryServiceImpl implements TaxonomyQueryApi {

    private final KnowledgeNodeMapper nodeMapper;

    private final QuestionTypeMapper questionTypeMapper;

    private final ExamMapper examMapper;

    private final ExamSchemeMapper schemeMapper;

    private final KnowledgePathMapper pathMapper;

    private final SchemeScopeMapper scopeMapper;

    public TaxonomyQueryServiceImpl(
            KnowledgeNodeMapper nodeMapper,
            QuestionTypeMapper questionTypeMapper,
            ExamMapper examMapper,
            ExamSchemeMapper schemeMapper,
            KnowledgePathMapper pathMapper,
            SchemeScopeMapper scopeMapper) {
        this.nodeMapper = nodeMapper;
        this.questionTypeMapper = questionTypeMapper;
        this.examMapper = examMapper;
        this.schemeMapper = schemeMapper;
        this.pathMapper = pathMapper;
        this.scopeMapper = scopeMapper;
    }

    @Override
    public List<NodeBrief> nodeBriefs(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return nodeMapper.selectList(new LambdaQueryWrapper<KnowledgeNode>().in(KnowledgeNode::getId, ids)).stream()
                .map(node -> new NodeBrief(node.getId(), node.getName(), node.getNodeType()))
                .toList();
    }

    @Override
    public boolean allNodesExist(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return true;
        }
        return nodeMapper.selectCount(new LambdaQueryWrapper<KnowledgeNode>().in(KnowledgeNode::getId, ids))
                == ids.stream().distinct().count();
    }

    @Override
    public String questionTypeCode(Long questionTypeId) {
        if (questionTypeId == null) {
            return null;
        }
        QuestionType type = questionTypeMapper.selectById(questionTypeId);
        return type == null ? null : type.getCode();
    }

    @Override
    public boolean examExists(Long examId) {
        return examId != null && examMapper.selectCount(new LambdaQueryWrapper<Exam>().eq(Exam::getId, examId)) > 0;
    }

    @Override
    public boolean schemeExists(Long schemeId) {
        return schemeId != null
                && schemeMapper.selectCount(new LambdaQueryWrapper<ExamScheme>().eq(ExamScheme::getId, schemeId)) > 0;
    }

    @Override
    public List<Long> subtreeNodeIds(Long nodeId) {
        if (nodeId == null) {
            return List.of();
        }
        return pathMapper.subtreeIds(nodeId);
    }

    @Override
    public List<Long> currentScopeRootIds(Long schemeId) {
        if (schemeId == null) {
            return List.of();
        }
        ExamScheme scheme = schemeMapper.selectById(schemeId);
        if (scheme == null || scheme.getCurrentVersionId() == null) {
            return List.of();
        }
        return scopeMapper
                .selectList(new LambdaQueryWrapper<SchemeScope>()
                        .eq(SchemeScope::getSchemeVersionId, scheme.getCurrentVersionId()))
                .stream()
                .map(SchemeScope::getNodeId)
                .toList();
    }

    @Override
    public List<NodeBrief> breadcrumb(Long nodeId) {
        if (nodeId == null) {
            return List.of();
        }
        List<KnowledgePath> chain = pathMapper.selectList(new LambdaQueryWrapper<KnowledgePath>()
                .eq(KnowledgePath::getDescendantId, nodeId)
                .orderByAsc(KnowledgePath::getDepth));
        if (chain.isEmpty()) {
            return List.of();
        }
        return nodeBriefs(chain.stream().map(KnowledgePath::getAncestorId).toList());
    }
}
