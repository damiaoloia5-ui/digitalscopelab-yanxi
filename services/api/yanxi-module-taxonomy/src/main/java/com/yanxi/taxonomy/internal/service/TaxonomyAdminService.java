package com.yanxi.taxonomy.internal.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.QuestionTypeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeVersionUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ScopeSetRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.VersionResponse;
import com.yanxi.taxonomy.internal.entity.Exam;
import com.yanxi.taxonomy.internal.entity.ExamScheme;
import com.yanxi.taxonomy.internal.entity.QuestionType;
import com.yanxi.taxonomy.internal.entity.SchemeScope;
import com.yanxi.taxonomy.internal.entity.SchemeVersion;
import com.yanxi.taxonomy.internal.mapper.ExamMapper;
import com.yanxi.taxonomy.internal.mapper.ExamSchemeMapper;
import com.yanxi.taxonomy.internal.mapper.QuestionTypeMapper;
import com.yanxi.taxonomy.internal.mapper.SchemeScopeMapper;
import com.yanxi.taxonomy.internal.mapper.SchemeVersionMapper;

/**
 * 考试/方案/版本/Scope/题型管理（计划书 7/9 章：范围差异纯配置，禁止代码分支）。
 */
@Service
public class TaxonomyAdminService {

    private final ExamMapper examMapper;

    private final ExamSchemeMapper schemeMapper;

    private final SchemeVersionMapper versionMapper;

    private final SchemeScopeMapper scopeMapper;

    private final QuestionTypeMapper questionTypeMapper;

    private final KnowledgeTreeService treeService;

    public TaxonomyAdminService(
            ExamMapper examMapper,
            ExamSchemeMapper schemeMapper,
            SchemeVersionMapper versionMapper,
            SchemeScopeMapper scopeMapper,
            QuestionTypeMapper questionTypeMapper,
            KnowledgeTreeService treeService) {
        this.examMapper = examMapper;
        this.schemeMapper = schemeMapper;
        this.versionMapper = versionMapper;
        this.scopeMapper = scopeMapper;
        this.questionTypeMapper = questionTypeMapper;
        this.treeService = treeService;
    }

    // ---------- Exam ----------

    @Transactional
    public Exam createExam(ExamUpsertRequest request) {
        ensureExamCodeFree(request.code(), null);
        Exam exam = new Exam();
        applyExam(exam, request);
        examMapper.insert(exam);
        return exam;
    }

    @Transactional
    public Exam updateExam(Long id, ExamUpsertRequest request) {
        Exam exam = requireExam(id);
        ensureExamCodeFree(request.code(), id);
        applyExam(exam, request);
        examMapper.updateById(exam);
        return exam;
    }

    public Exam requireExam(Long id) {
        Exam exam = examMapper.selectById(id);
        if (exam == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "考试不存在：" + id);
        }
        return exam;
    }

    public List<Exam> listExams(boolean activeOnly) {
        return examMapper.selectList(activeOnly ? new LambdaQueryWrapper<Exam>().eq(Exam::getStatus, "ACTIVE") : null);
    }

    // ---------- Scheme / Version / Scope ----------

    @Transactional
    public ExamScheme createScheme(SchemeUpsertRequest request) {
        requireExam(request.examId());
        ExamScheme existed = schemeMapper.selectOne(new LambdaQueryWrapper<ExamScheme>()
                .eq(ExamScheme::getExamId, request.examId())
                .eq(ExamScheme::getCode, request.code()));
        if (existed != null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "同一考试下方案代码已存在：" + request.code());
        }
        ExamScheme scheme = new ExamScheme();
        applyScheme(scheme, request);
        schemeMapper.insert(scheme);
        return scheme;
    }

    @Transactional
    public ExamScheme updateScheme(Long id, SchemeUpsertRequest request) {
        ExamScheme scheme = requireScheme(id);
        applyScheme(scheme, request);
        schemeMapper.updateById(scheme);
        return scheme;
    }

    public ExamScheme requireScheme(Long id) {
        ExamScheme scheme = schemeMapper.selectById(id);
        if (scheme == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "方案不存在：" + id);
        }
        return scheme;
    }

    public List<ExamScheme> listSchemes(Long examId) {
        return schemeMapper.selectList(new LambdaQueryWrapper<ExamScheme>()
                .eq(examId != null, ExamScheme::getExamId, examId)
                .orderByAsc(ExamScheme::getCode));
    }

    @Transactional
    public SchemeVersion createVersion(Long schemeId, SchemeVersionUpsertRequest request) {
        requireScheme(schemeId);
        SchemeVersion version = new SchemeVersion();
        applyVersion(version, schemeId, request);
        versionMapper.insert(version);
        return version;
    }

    @Transactional
    public SchemeVersion updateVersion(Long id, SchemeVersionUpsertRequest request) {
        SchemeVersion version = requireVersion(id);
        applyVersion(version, version.getSchemeId(), request);
        versionMapper.updateById(version);
        return version;
    }

    public SchemeVersion requireVersion(Long id) {
        SchemeVersion version = versionMapper.selectById(id);
        if (version == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "方案版本不存在：" + id);
        }
        return version;
    }

    public List<SchemeVersion> listVersions(Long schemeId) {
        return versionMapper.selectList(new LambdaQueryWrapper<SchemeVersion>()
                .eq(SchemeVersion::getSchemeId, schemeId)
                .orderByDesc(SchemeVersion::getYearFrom));
    }

    public List<Long> scopeRootIds(Long versionId) {
        requireVersion(versionId);
        return scopeMapper
                .selectList(new LambdaQueryWrapper<SchemeScope>().eq(SchemeScope::getSchemeVersionId, versionId))
                .stream()
                .map(SchemeScope::getNodeId)
                .toList();
    }

    /** 整体替换式设置 Scope；nodeIds 中任一节点不存在即拒绝（防脏配置）。 */
    @Transactional
    public void setScope(Long versionId, ScopeSetRequest request) {
        requireVersion(versionId);
        List<Long> nodeIds = request.nodeIds().stream().distinct().toList();
        for (Long nodeId : nodeIds) {
            treeService.requireNode(nodeId);
        }
        scopeMapper.delete(new LambdaQueryWrapper<SchemeScope>().eq(SchemeScope::getSchemeVersionId, versionId));
        for (Long nodeId : nodeIds) {
            SchemeScope scope = new SchemeScope();
            scope.setSchemeVersionId(versionId);
            scope.setNodeId(nodeId);
            scopeMapper.insert(scope);
        }
    }

    // ---------- QuestionType ----------

    @Transactional
    public QuestionType createQuestionType(QuestionTypeUpsertRequest request) {
        QuestionType existed = questionTypeMapper.selectOne(
                new LambdaQueryWrapper<QuestionType>().eq(QuestionType::getCode, request.code()));
        if (existed != null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "题型代码已存在：" + request.code());
        }
        QuestionType type = new QuestionType();
        applyQuestionType(type, request);
        questionTypeMapper.insert(type);
        return type;
    }

    @Transactional
    public QuestionType updateQuestionType(Long id, QuestionTypeUpsertRequest request) {
        QuestionType type = requireQuestionType(id);
        applyQuestionType(type, request);
        questionTypeMapper.updateById(type);
        return type;
    }

    public QuestionType requireQuestionType(Long id) {
        QuestionType type = questionTypeMapper.selectById(id);
        if (type == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "题型不存在：" + id);
        }
        return type;
    }

    public List<QuestionType> listQuestionTypes(boolean activeOnly) {
        return questionTypeMapper.selectList(new LambdaQueryWrapper<QuestionType>()
                .eq(activeOnly, QuestionType::getStatus, "ACTIVE")
                .orderByAsc(QuestionType::getSortOrder));
    }

    // ---------- 组装 ----------

    public ExamResponse toExamResponse(Exam exam) {
        return new ExamResponse(exam.getId(), exam.getCode(), exam.getName(), exam.getDescription(), exam.getStatus());
    }

    public SchemeResponse toSchemeResponse(ExamScheme scheme) {
        List<VersionResponse> versions = listVersions(scheme.getId()).stream()
                .map(this::toVersionResponse)
                .toList();
        return new SchemeResponse(
                scheme.getId(),
                scheme.getExamId(),
                scheme.getCode(),
                scheme.getName(),
                scheme.getDescription(),
                scheme.getCurrentVersionId(),
                scheme.getStatus(),
                versions);
    }

    public VersionResponse toVersionResponse(SchemeVersion version) {
        return new VersionResponse(
                version.getId(),
                version.getSchemeId(),
                version.getName(),
                version.getYearFrom(),
                version.getYearTo(),
                version.getNote(),
                version.getStatus());
    }

    public QuestionTypeResponse toQuestionTypeResponse(QuestionType type) {
        return new QuestionTypeResponse(
                type.getId(),
                type.getCode(),
                type.getName(),
                type.getAnswerSchema(),
                type.getGradingRoute(),
                type.getSortOrder(),
                type.getStatus());
    }

    // ---------- 私有 ----------

    private void ensureExamCodeFree(String code, Long excludeId) {
        Exam existed = examMapper.selectOne(new LambdaQueryWrapper<Exam>().eq(Exam::getCode, code));
        if (existed != null && !existed.getId().equals(excludeId)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "考试代码已存在：" + code);
        }
    }

    private void applyExam(Exam exam, ExamUpsertRequest request) {
        exam.setCode(request.code());
        exam.setName(request.name());
        exam.setDescription(request.description());
        exam.setStatus(request.status() == null ? "ACTIVE" : request.status());
    }

    private void applyScheme(ExamScheme scheme, SchemeUpsertRequest request) {
        scheme.setExamId(request.examId());
        scheme.setCode(request.code());
        scheme.setName(request.name());
        scheme.setDescription(request.description());
        scheme.setStatus(request.status() == null ? scheme.getStatus() : request.status());
        if (request.currentVersionId() != null) {
            SchemeVersion version = requireVersion(request.currentVersionId());
            if (!version.getSchemeId().equals(scheme.getId()) && scheme.getId() != null) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "currentVersionId 不属于该方案");
            }
            scheme.setCurrentVersionId(request.currentVersionId());
        }
    }

    private void applyVersion(SchemeVersion version, Long schemeId, SchemeVersionUpsertRequest request) {
        version.setSchemeId(schemeId);
        version.setName(request.name());
        version.setYearFrom(request.yearFrom());
        version.setYearTo(request.yearTo());
        version.setNote(request.note());
        version.setStatus(request.status() == null ? "ACTIVE" : request.status());
    }

    private void applyQuestionType(QuestionType type, QuestionTypeUpsertRequest request) {
        type.setCode(request.code());
        type.setName(request.name());
        type.setAnswerSchema(request.answerSchema());
        type.setGradingRoute(request.gradingRoute() == null ? "RULE" : request.gradingRoute());
        type.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        type.setStatus(request.status() == null ? "ACTIVE" : request.status());
    }
}
