package com.yanxi.boot;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.yanxi.question.internal.dto.QuestionDtos.PaperDetailResponse;
import com.yanxi.question.internal.dto.QuestionDtos.QuestionDetail;
import com.yanxi.question.internal.mapper.QuestionMapper;
import com.yanxi.question.internal.model.ContentBlock;
import com.yanxi.question.internal.service.PaperAdminService;
import com.yanxi.question.internal.service.QuestionAdminService;
import com.yanxi.taxonomy.internal.dto.TaxonomyDtos.NodeResponse;
import com.yanxi.taxonomy.internal.service.KnowledgeTreeService;
import com.yanxi.taxonomy.internal.service.TaxonomyAdminService;

/**
 * 种子数据验证（dev profile 含 db/seed；Phase 1 验收项 9/11 + 金集 50 题 + 红线演示）：
 * 408 四学科结构、数一/数二/数三 Scope 差异（概率论/级数仅按数据出现）、
 * 50 题金集内容块无损、卷面结构与分值合计、未发布题目对用户侧不可见。
 */
@ActiveProfiles("dev")
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SeedDataIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));

    private static final String TEST_JWT_SECRET = randomSecret();

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("yanxi.jwt.secret", () -> TEST_JWT_SECRET);
    }

    private static String randomSecret() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return "seed-it-" + HexFormat.of().formatHex(bytes);
    }

    @Autowired
    private TaxonomyAdminService taxonomyAdminService;

    @Autowired
    private KnowledgeTreeService treeService;

    @Autowired
    private QuestionAdminService questionAdminService;

    @Autowired
    private PaperAdminService paperAdminService;

    @Autowired
    private QuestionMapper questionMapper;

    @Test
    void cs408TreeHasFourDisciplines() {
        // 408-STD（版本 301，scope 根 1001）
        List<NodeResponse> tree = treeService.scopedTree(List.of(1001L));
        List<String> disciplines = tree.stream()
                .flatMap(subject -> subject.children().stream())
                .map(NodeResponse::name)
                .toList();
        assertThat(disciplines).containsExactly("数据结构", "计算机组成原理", "操作系统", "计算机网络");
    }

    @Test
    void mathSchemeScopeDifferencesArePureData() {
        // 数一 = 全树：含概率论与无穷级数
        List<String> math1 = flatNames(treeService.scopedTree(taxonomyAdminService.scopeRootIds(302L)));
        assertThat(math1).contains("高等数学", "线性代数", "概率论与数理统计", "全概率公式与贝叶斯公式", "无穷级数");

        // 数二 = 高数(不含级数)+线代：概率论与级数均不可见（数据表达，零代码分支）。
        // 数二 Scope 根为章节级（排除级数章），故树顶不含"高等数学"学科节点本身——按数据忠实断言。
        List<String> math2 = flatNames(treeService.scopedTree(taxonomyAdminService.scopeRootIds(303L)));
        assertThat(math2).contains("函数、极限、连续", "一元函数微分学", "常微分方程", "线性代数", "正定二次型与正定矩阵");
        assertThat(math2).doesNotContain("高等数学", "概率论与数理统计", "全概率公式与贝叶斯公式", "无穷级数", "傅里叶级数");

        // 数三 = 高数全(含级数)+线代+概率
        List<String> math3 = flatNames(treeService.scopedTree(taxonomyAdminService.scopeRootIds(304L)));
        assertThat(math3).contains("概率论与数理统计", "无穷级数");
    }

    @Test
    void goldenFiftyQuestionsAreStoredLosslessly() {
        assertThat(questionMapper.selectCount(null)).as("金集夹具应为 50 题").isEqualTo(50L);

        QuestionDetail detail = questionAdminService.detail(9001L);
        assertThat(detail.origin()).isEqualTo("REAL_EXAM");
        assertThat(detail.publishStatus()).isEqualTo("DRAFT");
        assertThat(detail.stemBlocks()).hasSize(2);
        assertThat(detail.stemBlocks().get(1)).isInstanceOf(ContentBlock.LatexBlock.class);
        assertThat(((ContentBlock.LatexBlock) detail.stemBlocks().get(1)).latex())
                .contains("lim", "frac");
        assertThat(detail.options()).hasSize(4);
        assertThat(detail.answer()).containsEntry("correctKeys", List.of("B"));
        assertThat(detail.kpPrimaryNodeId()).isEqualTo(2110102L);

        // 综合题含子题与图表块
        QuestionDetail comp = questionAdminService.detail(9121L);
        assertThat(comp.stemBlocks().get(1)).isInstanceOf(ContentBlock.ImageBlock.class);
        assertThat(comp.subQuestions()).hasSize(2);

        // 卷面结构与分值合计
        PaperDetailResponse paper = paperAdminService.detail(8001L);
        assertThat(paper.sections()).hasSize(3);
        assertThat(paper.questions()).hasSize(17);
        assertThat(paper.totalScore()).isEqualTo(100.0);

        // 红线：金集全部 DRAFT，用户侧可见查询必须为空
        assertThat(questionAdminService.visiblePage(null, null, 1, 10).total()).isZero();
    }

    private List<String> flatNames(List<NodeResponse> tree) {
        return flatten(tree).map(NodeResponse::name).toList();
    }

    private Stream<NodeResponse> flatten(List<NodeResponse> tree) {
        return tree.stream().flatMap(n -> Stream.concat(Stream.of(n), flatten(n.children())));
    }
}
