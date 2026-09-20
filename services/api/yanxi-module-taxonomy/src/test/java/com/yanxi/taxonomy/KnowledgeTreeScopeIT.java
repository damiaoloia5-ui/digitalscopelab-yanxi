package com.yanxi.taxonomy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.yanxi.common.ApiException;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeResponse;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeUpsertRequest;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ScopeSetRequest;
import com.yanxi.taxonomy.internal.entity.Exam;
import com.yanxi.taxonomy.internal.entity.KnowledgeNode;
import com.yanxi.taxonomy.internal.service.KnowledgeTreeService;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/**
 * 知识树闭包表 + Scheme Scope 集成测试（Phase 1 重点验收项 6–10）：
 * 空库 Flyway 初始化；构造「数学超集树」，验证数二 Scope 不含概率论、数一含全树、
 * 闭包表祖先/后代/子树/移动正确性、层级约束。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "spring.flyway.locations=classpath:db/migration-taxonomy")
class KnowledgeTreeScopeIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private KnowledgeTreeService treeService;

    @Autowired
    private TaxonomyAdminService adminService;

    @Test
    void closureTableSupportsAncestorsDescendantsAndMove() {
        KnowledgeNode subject = node(null, "SUBJECT", "数学");
        KnowledgeNode advanced = node(subject.getId(), "DISCIPLINE", "高等数学");
        KnowledgeNode limit = node(advanced.getId(), "CHAPTER", "一元函数微分学");
        KnowledgeNode equivalent = node(limit.getId(), "KNOWLEDGE_POINT", "等价无穷小");
        KnowledgeNode lhopital = node(limit.getId(), "KNOWLEDGE_POINT", "洛必达法则");

        // 祖先：等价无穷小 → 微分学 → 高数 → 数学（由近及远）
        List<String> ancestors = treeService.ancestorsOf(equivalent.getId()).stream()
                .map(KnowledgeNode::getName)
                .toList();
        assertThat(ancestors).containsExactly("一元函数微分学", "高等数学", "数学");

        // 子树：高数子树含全部 4 个后代 + 自身
        assertThat(treeService.ancestorsOrSelfIds(advanced.getId()))
                .containsExactlyInAnyOrder(advanced.getId(), limit.getId(), equivalent.getId(), lhopital.getId());

        // 移动：把「洛必达」移到另一章节下，闭包随之正确重算
        KnowledgeNode anotherChapter = node(advanced.getId(), "CHAPTER", "一元函数积分学");
        treeService.moveNode(
                lhopital.getId(),
                new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeMoveRequest(anotherChapter.getId()));
        List<String> movedAncestors = treeService.ancestorsOf(lhopital.getId()).stream()
                .map(KnowledgeNode::getName)
                .toList();
        assertThat(movedAncestors).containsExactly("一元函数积分学", "高等数学", "数学");
        // 原父的祖先集合不再包含被移走节点
        assertThat(treeService.ancestorsOrSelfIds(limit.getId())).doesNotContain(lhopital.getId());

        // 层级约束：KP 不能直接挂 SUBJECT
        assertThatThrownBy(() -> node(subject.getId(), "KNOWLEDGE_POINT", "非法节点"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("父节点类型");
        // 自移/移入后代禁止
        assertThatThrownBy(() -> treeService.moveNode(
                        advanced.getId(),
                        new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeMoveRequest(equivalent.getId())))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("自身后代");
    }

    @Test
    void schemeScopeExpressesMathDifferencesByData() {
        // 数学超集树：高数 / 线代 / 概率论（种子中的真实结构在此重建迷你版）
        KnowledgeNode subject = ensureFreshSubject("数学-SCOPE");
        KnowledgeNode advanced = node(subject.getId(), "DISCIPLINE", "高等数学-S");
        KnowledgeNode linear = node(subject.getId(), "DISCIPLINE", "线性代数-S");
        KnowledgeNode probability = node(subject.getId(), "DISCIPLINE", "概率论与数理统计-S");
        node(probability.getId(), "CHAPTER", "随机事件与概率-S");

        Exam exam = adminService.createExam(
                new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.ExamUpsertRequest("MATH_S", "数学-S", null, null));
        var schemeReq = new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeUpsertRequest(
                exam.getId(), "M1_S", "数一-S", null, null, null);
        Long schemeId = adminService.createScheme(schemeReq).getId();
        Long v1 = adminService
                .createVersion(
                        schemeId,
                        new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeVersionUpsertRequest(
                                "v1", 2024, null, null, null))
                .getId();
        Long v2 = adminService
                .createVersion(
                        schemeId,
                        new com.yanxi.taxonomy.internal.dto.TaxonomyDtos.SchemeVersionUpsertRequest(
                                "v2", 2024, null, null, null))
                .getId();

        // 数一：全树（subject 根）
        adminService.setScope(v1, new ScopeSetRequest(List.of(subject.getId())));
        // 数二：仅高数+线代（概率论根未登记 → 天然不可见）
        adminService.setScope(v2, new ScopeSetRequest(List.of(advanced.getId(), linear.getId())));

        List<NodeResponse> treeV1 = treeService.scopedTree(adminService.scopeRootIds(v1));
        List<NodeResponse> treeV2 = treeService.scopedTree(adminService.scopeRootIds(v2));

        // 数一含概率论；数二不含——数据表达，零代码分支
        assertThat(flatNames(treeV1)).contains("概率论与数理统计-S", "随机事件与概率-S");
        assertThat(flatNames(treeV2)).contains("高等数学-S", "线性代数-S").doesNotContain("概率论与数理统计-S", "随机事件与概率-S");

        // Scope 含不存在的节点 → 拒绝（防脏配置）
        assertThatThrownBy(() -> adminService.setScope(v1, new ScopeSetRequest(List.of(999999999L))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("不存在");
    }

    // ---------- helpers ----------

    private KnowledgeNode node(Long parentId, String type, String name) {
        return treeService.createNode(new NodeUpsertRequest(parentId, type, name, null, null, null, null, null));
    }

    /** 建独立 SUBJECT 根（全局树为超集：各考试族科目根并列）。 */
    private KnowledgeNode ensureFreshSubject(String name) {
        return node(null, "SUBJECT", name);
    }

    private List<String> flatNames(List<NodeResponse> tree) {
        return flatten(tree).map(NodeResponse::name).toList();
    }

    private Stream<NodeResponse> flatten(List<NodeResponse> tree) {
        return tree.stream().flatMap(n -> Stream.concat(Stream.of(n), flatten(n.children())));
    }
}
