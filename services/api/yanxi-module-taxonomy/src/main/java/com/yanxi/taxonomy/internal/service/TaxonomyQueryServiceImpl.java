package com.yanxi.taxonomy.internal.service;

import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yanxi.taxonomy.api.TaxonomyQueryApi;
import com.yanxi.taxonomy.internal.entity.Exam;
import com.yanxi.taxonomy.internal.entity.ExamScheme;
import com.yanxi.taxonomy.internal.entity.KnowledgeNode;
import com.yanxi.taxonomy.internal.entity.QuestionType;
import com.yanxi.taxonomy.internal.mapper.ExamMapper;
import com.yanxi.taxonomy.internal.mapper.ExamSchemeMapper;
import com.yanxi.taxonomy.internal.mapper.KnowledgeNodeMapper;
import com.yanxi.taxonomy.internal.mapper.QuestionTypeMapper;

/** TaxonomyQueryApi 实现：其他模块获取体系信息的唯一通道（计划书 32 章模块纪律）。 */
@Service
public class TaxonomyQueryServiceImpl implements TaxonomyQueryApi {

    private final KnowledgeNodeMapper nodeMapper;

    private final QuestionTypeMapper questionTypeMapper;

    private final ExamMapper examMapper;

    private final ExamSchemeMapper schemeMapper;

    public TaxonomyQueryServiceImpl(
            KnowledgeNodeMapper nodeMapper,
            QuestionTypeMapper questionTypeMapper,
            ExamMapper examMapper,
            ExamSchemeMapper schemeMapper) {
        this.nodeMapper = nodeMapper;
        this.questionTypeMapper = questionTypeMapper;
        this.examMapper = examMapper;
        this.schemeMapper = schemeMapper;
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
}
