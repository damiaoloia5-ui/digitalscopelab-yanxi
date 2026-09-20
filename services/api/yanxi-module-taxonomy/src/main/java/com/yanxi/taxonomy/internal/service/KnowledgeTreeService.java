package com.yanxi.taxonomy.internal.service;

import static com.yanxi.taxonomy.internal.entity.KnowledgeNode.CHAPTER;
import static com.yanxi.taxonomy.internal.entity.KnowledgeNode.DISCIPLINE;
import static com.yanxi.taxonomy.internal.entity.KnowledgeNode.KNOWLEDGE_POINT;
import static com.yanxi.taxonomy.internal.entity.KnowledgeNode.SUBJECT;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yanxi.common.ApiException;
import com.yanxi.common.ErrorCode;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeMoveRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeUpsertRequest;
import com.yanxi.taxonomy.internal.entity.KnowledgeNode;
import com.yanxi.taxonomy.internal.mapper.KnowledgeNodeMapper;
import com.yanxi.taxonomy.internal.mapper.KnowledgePathMapper;

/**
 * 知识树服务（计划书 7/12 章）：闭包表与节点同事务维护；
 * 层级强约束 SUBJECT → DISCIPLINE → CHAPTER → KNOWLEDGE_POINT。
 */
@Service
public class KnowledgeTreeService {

    /** 期望的父节点类型（SUBJECT 的父为 null——Map.of 不允许 null 值，故手工构建） */
    private static final Map<String, String> EXPECTED_PARENT_TYPE;

    static {
        Map<String, String> map = new HashMap<>();
        map.put(SUBJECT, null);
        map.put(DISCIPLINE, SUBJECT);
        map.put(CHAPTER, DISCIPLINE);
        map.put(KNOWLEDGE_POINT, CHAPTER);
        EXPECTED_PARENT_TYPE = java.util.Collections.unmodifiableMap(map);
    }

    private final KnowledgeNodeMapper nodeMapper;

    private final KnowledgePathMapper pathMapper;

    public KnowledgeTreeService(KnowledgeNodeMapper nodeMapper, KnowledgePathMapper pathMapper) {
        this.nodeMapper = nodeMapper;
        this.pathMapper = pathMapper;
    }

    @Transactional
    public KnowledgeNode createNode(NodeUpsertRequest request) {
        validateType(request.nodeType());
        if (request.parentId() == null) {
            // 多科目根：全局树为超集，数学/计算机等各考试族的 SUBJECT 并列（计划书 7/9 章）
            requireParentType(request.nodeType(), null);
        } else {
            KnowledgeNode parent = requireNode(request.parentId());
            requireParentType(request.nodeType(), parent.getNodeType());
        }
        KnowledgeNode node = new KnowledgeNode();
        node.setParentId(request.parentId());
        node.setNodeType(request.nodeType());
        node.setName(request.name());
        node.setAlias(request.alias());
        node.setDescription(request.description());
        node.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        node.setStatus(request.status() == null ? "ACTIVE" : request.status());
        node.setMetadata(request.metadata());
        nodeMapper.insert(node);
        pathMapper.insertPathsForNewNode(node.getId(), node.getParentId());
        return node;
    }

    @Transactional
    public KnowledgeNode updateNode(Long id, NodeUpsertRequest request) {
        KnowledgeNode node = requireNode(id);
        if (request.nodeType() != null && !request.nodeType().equals(node.getNodeType())) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "nodeType 不允许修改（需移动/重建）");
        }
        node.setName(request.name());
        node.setAlias(request.alias());
        node.setDescription(request.description());
        node.setSortOrder(request.sortOrder() == null ? node.getSortOrder() : request.sortOrder());
        if (request.status() != null) {
            if (!"ACTIVE".equals(request.status()) && !"DEPRECATED".equals(request.status())) {
                throw new ApiException(ErrorCode.BAD_REQUEST, "状态仅允许 ACTIVE/DEPRECATED");
            }
            node.setStatus(request.status());
        }
        node.setMetadata(request.metadata());
        nodeMapper.updateById(node);
        return node;
    }

    /** 移动子树：闭包表两步重算；禁止移到自身或自身后代下。 */
    @Transactional
    public void moveNode(Long id, NodeMoveRequest request) {
        KnowledgeNode node = requireNode(id);
        Long newParentId = request.newParentId();
        if (newParentId == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "仅 SUBJECT 可为根，其他节点必须挂父节点");
        }
        if (newParentId.equals(id) || pathMapper.subtreeIds(id).contains(newParentId)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "不允许移动到自身或自身后代之下");
        }
        KnowledgeNode newParent = requireNode(newParentId);
        requireParentType(node.getNodeType(), newParent.getNodeType());
        if (newParentId.equals(node.getParentId())) {
            return;
        }
        pathMapper.detachSubtreeFromOldAncestors(id);
        pathMapper.attachSubtreeToNewParent(id, newParentId);
        node.setParentId(newParentId);
        nodeMapper.updateById(node);
    }

    public KnowledgeNode requireNode(Long id) {
        KnowledgeNode node = nodeMapper.selectById(id);
        if (node == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "知识节点不存在：" + id);
        }
        return node;
    }

    /** 直接子节点（后台编辑器列表）。 */
    public List<KnowledgeNode> childrenOf(Long parentId) {
        return nodeMapper.selectList(new LambdaQueryWrapper<KnowledgeNode>()
                .eq(parentId == null, KnowledgeNode::getParentId, null)
                .eq(parentId != null, KnowledgeNode::getParentId, parentId)
                .orderByAsc(KnowledgeNode::getSortOrder));
    }

    /** 严格祖先链（由近及远）。 */
    public List<KnowledgeNode> ancestorsOf(Long nodeId) {
        requireNode(nodeId);
        return pathMapper.ancestors(nodeId);
    }

    /** 子树全部节点 id（含自身）——"祖先或自身"判定同用。 */
    public List<Long> ancestorsOrSelfIds(Long nodeId) {
        requireNode(nodeId);
        return pathMapper.subtreeIds(nodeId);
    }

    /** 全量树（后台维护视图；方案无关）。 */
    public List<NodeResponse> fullTree() {
        List<KnowledgeNode> all =
                nodeMapper.selectList(new LambdaQueryWrapper<KnowledgeNode>().orderByAsc(KnowledgeNode::getSortOrder));
        return assemble(
                all,
                all.stream()
                        .filter(n -> n.getParentId() == null)
                        .map(KnowledgeNode::getId)
                        .toList());
    }

    /** 方案范围树：Scope 根的子树并集（数二不含概率论=未登记其根，计划书 9.1）。 */
    public List<NodeResponse> scopedTree(List<Long> scopeRootIds) {
        if (scopeRootIds.isEmpty()) {
            return List.of();
        }
        Set<Long> scopedIds = new HashSet<>();
        for (Long rootId : scopeRootIds) {
            scopedIds.addAll(pathMapper.subtreeIds(rootId));
        }
        List<KnowledgeNode> nodes = scopedIds.isEmpty()
                ? List.of()
                : nodeMapper.selectList(new LambdaQueryWrapper<KnowledgeNode>()
                        .in(KnowledgeNode::getId, scopedIds)
                        .orderByAsc(KnowledgeNode::getSortOrder));
        return assemble(nodes, scopeRootIds);
    }

    /** 将节点集合组装为树；顶层为给定的根 id 列表。 */
    private List<NodeResponse> assemble(List<KnowledgeNode> nodes, List<Long> topIds) {
        Map<Long, List<KnowledgeNode>> byParent = new HashMap<>();
        for (KnowledgeNode node : nodes) {
            byParent.computeIfAbsent(node.getParentId(), k -> new ArrayList<>()).add(node);
        }
        Map<Long, Integer> topOrder = new HashMap<>();
        for (int i = 0; i < topIds.size(); i++) {
            topOrder.put(topIds.get(i), i);
        }
        Comparator<KnowledgeNode> bySort =
                Comparator.comparing(KnowledgeNode::getSortOrder, Comparator.nullsLast(Integer::compareTo));
        return nodes.stream()
                .filter(n -> topOrder.containsKey(n.getId()))
                .sorted((a, b) -> {
                    int byTop = Integer.compare(topOrder.get(a.getId()), topOrder.get(b.getId()));
                    return byTop != 0 ? byTop : bySort.compare(a, b);
                })
                .map(node -> toResponse(node, byParent, bySort))
                .toList();
    }

    private NodeResponse toResponse(
            KnowledgeNode node, Map<Long, List<KnowledgeNode>> byParent, Comparator<KnowledgeNode> bySort) {
        List<NodeResponse> children = byParent.getOrDefault(node.getId(), List.of()).stream()
                .sorted(bySort)
                .map(child -> toResponse(child, byParent, bySort))
                .toList();
        return new NodeResponse(
                node.getId(),
                node.getParentId(),
                node.getNodeType(),
                node.getName(),
                node.getAlias(),
                node.getDescription(),
                node.getSortOrder(),
                node.getStatus(),
                node.getMetadata(),
                children);
    }

    private static void validateType(String nodeType) {
        if (!EXPECTED_PARENT_TYPE.containsKey(nodeType)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "非法 nodeType：" + nodeType);
        }
    }

    private void requireParentType(String nodeType, String parentType) {
        String expected = EXPECTED_PARENT_TYPE.get(nodeType);
        if (!java.util.Objects.equals(expected, parentType)) {
            throw new ApiException(
                    ErrorCode.BAD_REQUEST, nodeType + " 的父节点类型必须为 " + (expected == null ? "空（根）" : expected));
        }
    }
}
