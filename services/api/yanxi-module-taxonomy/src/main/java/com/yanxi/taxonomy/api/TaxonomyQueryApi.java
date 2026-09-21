package com.yanxi.taxonomy.api;

import java.util.Collection;
import java.util.List;

/**
 * Taxonomy 模块对外查询 API（跨模块唯一入口，计划书 32 章模块纪律）。
 * 其他模块（如 question 校验知识点挂载/试卷挂方案）只允许经由本接口，禁止触及 internal。
 */
public interface TaxonomyQueryApi {

    /** 批量取节点摘要（不存在的 id 不出现在结果中）。 */
    List<NodeBrief> nodeBriefs(Collection<Long> ids);

    /** 全部节点存在才返回 true。 */
    boolean allNodesExist(Collection<Long> ids);

    /** 题型 code（如 SINGLE_CHOICE）；不存在返回 null。 */
    String questionTypeCode(Long questionTypeId);

    /** 考试/方案存在性（试卷挂载校验用）。 */
    boolean examExists(Long examId);

    boolean schemeExists(Long schemeId);

    /** 节点摘要（跨模块传输的最小字段集）。 */
    record NodeBrief(Long id, String name, String nodeType) {}

    /** 子树全部节点 id（含自身；P4 专项抽题按章节/KP 展开用）。 */
    List<Long> subtreeNodeIds(Long nodeId);

    /** 方案当前版本的 scope 根 id 列表（数二不含概率论=未登记其根）。 */
    List<Long> currentScopeRootIds(Long schemeId);

    /** 节点及其祖先链（面包屑，根在前）。 */
    List<NodeBrief> breadcrumb(Long nodeId);
}
