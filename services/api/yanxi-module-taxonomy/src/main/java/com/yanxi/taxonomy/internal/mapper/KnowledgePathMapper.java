package com.yanxi.taxonomy.internal.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.taxonomy.internal.entity.KnowledgeNode;
import com.yanxi.taxonomy.internal.entity.KnowledgePath;

/**
 * 闭包表 Mapper（计划书 7.1/12.3）：全部参数绑定。
 * 维护操作与祖先/后代/子树查询均基于 tax_knowledge_path。
 */
@Mapper
public interface KnowledgePathMapper extends BaseMapper<KnowledgePath> {

    /** 新建节点：父链全部 +1 深度指向新节点，并补自环。 */
    @Insert("INSERT INTO tax_knowledge_path (ancestor_id, descendant_id, depth) "
            + "SELECT ancestor_id, #{nodeId}, depth + 1 FROM tax_knowledge_path WHERE descendant_id = #{parentId} "
            + "UNION ALL SELECT #{nodeId}, #{nodeId}, 0")
    int insertPathsForNewNode(@Param("nodeId") Long nodeId, @Param("parentId") Long parentId);

    /** 移动子树第一步：删除「旧严格祖先 × 子树」的全部链接。 */
    @Delete(
            "DELETE FROM tax_knowledge_path WHERE descendant_id IN "
                    + "(SELECT descendant_id FROM (SELECT descendant_id FROM tax_knowledge_path WHERE ancestor_id = #{nodeId}) AS sub) "
                    + "AND ancestor_id IN "
                    + "(SELECT ancestor_id FROM (SELECT ancestor_id FROM tax_knowledge_path WHERE descendant_id = #{nodeId} AND depth > 0) AS anc)")
    int detachSubtreeFromOldAncestors(@Param("nodeId") Long nodeId);

    /** 移动子树第二步：以新父链 × 子树 重建链接（深度 = 祖先链 + 子链 + 1）。 */
    @Insert("INSERT INTO tax_knowledge_path (ancestor_id, descendant_id, depth) "
            + "SELECT sup.ancestor_id, sub.descendant_id, sup.depth + sub.depth + 1 "
            + "FROM tax_knowledge_path sup CROSS JOIN tax_knowledge_path sub "
            + "WHERE sup.descendant_id = #{newParentId} AND sub.ancestor_id = #{nodeId}")
    int attachSubtreeToNewParent(@Param("nodeId") Long nodeId, @Param("newParentId") Long newParentId);

    /** 严格祖先（由近及远）。 */
    @Select("SELECT n.* FROM tax_knowledge_node n JOIN tax_knowledge_path p ON p.ancestor_id = n.id "
            + "WHERE p.descendant_id = #{nodeId} AND p.depth > 0 ORDER BY p.depth")
    List<KnowledgeNode> ancestors(@Param("nodeId") Long nodeId);

    /** 子树全部节点 id（含自身）。 */
    @Select("SELECT descendant_id FROM tax_knowledge_path WHERE ancestor_id = #{nodeId}")
    List<Long> subtreeIds(@Param("nodeId") Long nodeId);

    /** 删除子树的全部路径行（测试/维护用）。 */
    @Delete(
            "DELETE FROM tax_knowledge_path WHERE descendant_id IN "
                    + "(SELECT descendant_id FROM (SELECT descendant_id FROM tax_knowledge_path WHERE ancestor_id = #{nodeId}) AS sub)")
    int deleteSubtreePaths(@Param("nodeId") Long nodeId);
}
