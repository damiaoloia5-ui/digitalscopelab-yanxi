-- ============================================================
-- V900 · 种子：考试体系与知识树骨架（仅 dev profile 加载；计划书 Phase 1）
-- 408：学科→章节→知识点；数学：超集树 + 数一/数二/数三 Scope 差异
--   数一 = 全树；数二 = 高数(不含级数章)+线代（无概率论）；数三 = 高数全+线代+概率
-- 夹具说明：节点为大纲骨架的人工整理子集，后续在后台继续细化（12.1 人工+工具）
-- ============================================================

-- 考试与方案
INSERT INTO tax_exam (id, code, name, description, status, created_at, updated_at) VALUES
 (101, 'CS_408', '计算机学科专业基础综合', '408 统考', 'ACTIVE', NOW(3), NOW(3)),
 (102, 'MATH', '考研数学', '数学一/二/三', 'ACTIVE', NOW(3), NOW(3));

INSERT INTO tax_exam_scheme (id, exam_id, code, name, description, current_version_id, status, created_at, updated_at) VALUES
 (201, 101, 'CS_408_STD', '408 标准方案', '2009 起统考', NULL, 'ACTIVE', NOW(3), NOW(3)),
 (202, 102, 'MATH_1', '数学一', NULL, NULL, 'ACTIVE', NOW(3), NOW(3)),
 (203, 102, 'MATH_2', '数学二', NULL, NULL, 'ACTIVE', NOW(3), NOW(3)),
 (204, 102, 'MATH_3', '数学三', NULL, NULL, 'ACTIVE', NOW(3), NOW(3));

INSERT INTO tax_exam_scheme_version (id, scheme_id, name, year_from, year_to, note, status, created_at, updated_at) VALUES
 (301, 201, '2009 统考大纲起', 2009, NULL, NULL, 'ACTIVE', NOW(3), NOW(3)),
 (302, 202, '2024 大纲', 2024, NULL, NULL, 'ACTIVE', NOW(3), NOW(3)),
 (303, 203, '2024 大纲', 2024, NULL, '不考概率论与数理统计；高数不含无穷级数', 'ACTIVE', NOW(3), NOW(3)),
 (304, 204, '2024 大纲', 2024, NULL, NULL, 'ACTIVE', NOW(3), NOW(3));

UPDATE tax_exam_scheme SET current_version_id = 301 WHERE id = 201;
UPDATE tax_exam_scheme SET current_version_id = 302 WHERE id = 202;
UPDATE tax_exam_scheme SET current_version_id = 303 WHERE id = 203;
UPDATE tax_exam_scheme SET current_version_id = 304 WHERE id = 204;

-- ---------- 知识树（全局超集，两考试族 SUBJECT 并列） ----------
INSERT INTO tax_knowledge_node (id, parent_id, node_type, name, sort_order, status, created_at, updated_at) VALUES
 -- 计算机族
 (1001, NULL, 'SUBJECT', '计算机学科专业基础综合', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1101, 1001, 'DISCIPLINE', '数据结构', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1102, 1001, 'DISCIPLINE', '计算机组成原理', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1103, 1001, 'DISCIPLINE', '操作系统', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1104, 1001, 'DISCIPLINE', '计算机网络', 4, 'ACTIVE', NOW(3), NOW(3)),
 -- 数据结构
 (11101, 1101, 'CHAPTER', '线性表', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1110101, 11101, 'KNOWLEDGE_POINT', '顺序表与链表', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1110102, 11101, 'KNOWLEDGE_POINT', '循环链表与双链表', 2, 'ACTIVE', NOW(3), NOW(3)),
 (11102, 1101, 'CHAPTER', '栈、队列和数组', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1110201, 11102, 'KNOWLEDGE_POINT', '栈的应用（表达式求值）', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1110202, 11102, 'KNOWLEDGE_POINT', '循环队列', 2, 'ACTIVE', NOW(3), NOW(3)),
 (11103, 1101, 'CHAPTER', '树与二叉树', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1110301, 11103, 'KNOWLEDGE_POINT', '二叉树遍历', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1110302, 11103, 'KNOWLEDGE_POINT', '线索二叉树', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1110303, 11103, 'KNOWLEDGE_POINT', '哈夫曼树与编码', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1110304, 11103, 'KNOWLEDGE_POINT', '树与森林的转换', 4, 'ACTIVE', NOW(3), NOW(3)),
 (11104, 1101, 'CHAPTER', '图', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1110401, 11104, 'KNOWLEDGE_POINT', '图的存储结构', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1110402, 11104, 'KNOWLEDGE_POINT', 'DFS 与 BFS', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1110403, 11104, 'KNOWLEDGE_POINT', '最短路径', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1110404, 11104, 'KNOWLEDGE_POINT', '拓扑排序', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1110405, 11104, 'KNOWLEDGE_POINT', '最小生成树', 5, 'ACTIVE', NOW(3), NOW(3)),
 (11105, 1101, 'CHAPTER', '查找', 5, 'ACTIVE', NOW(3), NOW(3)),
 (1110501, 11105, 'KNOWLEDGE_POINT', '二分查找', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1110502, 11105, 'KNOWLEDGE_POINT', 'B 树与 B+ 树', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1110503, 11105, 'KNOWLEDGE_POINT', '散列表', 3, 'ACTIVE', NOW(3), NOW(3)),
 (11106, 1101, 'CHAPTER', '排序', 6, 'ACTIVE', NOW(3), NOW(3)),
 (1110601, 11106, 'KNOWLEDGE_POINT', '插入排序', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1110602, 11106, 'KNOWLEDGE_POINT', '快速排序', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1110603, 11106, 'KNOWLEDGE_POINT', '堆排序', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1110604, 11106, 'KNOWLEDGE_POINT', '归并排序', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1110605, 11106, 'KNOWLEDGE_POINT', '基数排序与外部排序', 5, 'ACTIVE', NOW(3), NOW(3)),
 -- 计算机组成原理
 (11201, 1102, 'CHAPTER', '数据的表示和运算', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1120101, 11201, 'KNOWLEDGE_POINT', '进位计数制', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1120102, 11201, 'KNOWLEDGE_POINT', '浮点数表示（IEEE 754）', 2, 'ACTIVE', NOW(3), NOW(3)),
 (11202, 1102, 'CHAPTER', '存储系统', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1120201, 11202, 'KNOWLEDGE_POINT', '主存与 Cache 编址', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1120202, 11202, 'KNOWLEDGE_POINT', 'Cache 映射方式', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1120203, 11202, 'KNOWLEDGE_POINT', '虚拟存储器与页表', 3, 'ACTIVE', NOW(3), NOW(3)),
 (11203, 1102, 'CHAPTER', '指令系统', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1120301, 11203, 'KNOWLEDGE_POINT', '寻址方式', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1120302, 11203, 'KNOWLEDGE_POINT', 'CISC 与 RISC', 2, 'ACTIVE', NOW(3), NOW(3)),
 (11204, 1102, 'CHAPTER', '中央处理器', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1120401, 11204, 'KNOWLEDGE_POINT', '指令执行过程', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1120402, 11204, 'KNOWLEDGE_POINT', '指令流水线', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1120403, 11204, 'KNOWLEDGE_POINT', '数据通路', 3, 'ACTIVE', NOW(3), NOW(3)),
 (11205, 1102, 'CHAPTER', '总线和输入输出系统', 5, 'ACTIVE', NOW(3), NOW(3)),
 (1120501, 11205, 'KNOWLEDGE_POINT', '总线仲裁', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1120502, 11205, 'KNOWLEDGE_POINT', '中断与 DMA', 2, 'ACTIVE', NOW(3), NOW(3)),
 -- 操作系统
 (11301, 1103, 'CHAPTER', '进程与线程', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1130101, 11301, 'KNOWLEDGE_POINT', '进程状态与转换', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1130102, 11301, 'KNOWLEDGE_POINT', '信号量与 PV 操作', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1130103, 11301, 'KNOWLEDGE_POINT', '经典同步问题（生产者消费者等）', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1130104, 11301, 'KNOWLEDGE_POINT', '死锁', 4, 'ACTIVE', NOW(3), NOW(3)),
 (11302, 1103, 'CHAPTER', '内存管理', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1130201, 11302, 'KNOWLEDGE_POINT', '连续分配方式', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1130202, 11302, 'KNOWLEDGE_POINT', '分页与分段', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1130203, 11302, 'KNOWLEDGE_POINT', '虚拟内存', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1130204, 11302, 'KNOWLEDGE_POINT', '页面置换算法', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1130205, 11302, 'KNOWLEDGE_POINT', 'LRU', 5, 'ACTIVE', NOW(3), NOW(3)),
 (11303, 1103, 'CHAPTER', '文件管理', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1130301, 11303, 'KNOWLEDGE_POINT', '文件物理结构', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1130302, 11303, 'KNOWLEDGE_POINT', '目录与索引结点', 2, 'ACTIVE', NOW(3), NOW(3)),
 (11304, 1103, 'CHAPTER', '输入输出管理', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1130401, 11304, 'KNOWLEDGE_POINT', 'I/O 控制方式', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1130402, 11304, 'KNOWLEDGE_POINT', '磁盘调度算法', 2, 'ACTIVE', NOW(3), NOW(3)),
 -- 计算机网络
 (11401, 1104, 'CHAPTER', '计算机网络体系结构', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1140101, 11401, 'KNOWLEDGE_POINT', '协议分层与接口', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1140102, 11401, 'KNOWLEDGE_POINT', '性能指标（带宽/时延/RTT）', 2, 'ACTIVE', NOW(3), NOW(3)),
 (11402, 1104, 'CHAPTER', '物理层', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1140201, 11402, 'KNOWLEDGE_POINT', '奈奎斯特定理与香农定理', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1140202, 11402, 'KNOWLEDGE_POINT', '信道复用技术', 2, 'ACTIVE', NOW(3), NOW(3)),
 (11403, 1104, 'CHAPTER', '数据链路层', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1140301, 11403, 'KNOWLEDGE_POINT', '滑动窗口协议', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1140302, 11403, 'KNOWLEDGE_POINT', 'CSMA/CD 协议', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1140303, 11403, 'KNOWLEDGE_POINT', '以太网与交换机', 3, 'ACTIVE', NOW(3), NOW(3)),
 (11404, 1104, 'CHAPTER', '网络层', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1140401, 11404, 'KNOWLEDGE_POINT', 'IP 地址与子网划分', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1140402, 11404, 'KNOWLEDGE_POINT', '路由算法与路由协议', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1140403, 11404, 'KNOWLEDGE_POINT', 'ARP 与 ICMP', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1140404, 11404, 'KNOWLEDGE_POINT', 'IPv6', 4, 'ACTIVE', NOW(3), NOW(3)),
 (11405, 1104, 'CHAPTER', '传输层', 5, 'ACTIVE', NOW(3), NOW(3)),
 (1140501, 11405, 'KNOWLEDGE_POINT', 'TCP 连接管理（三次握手）', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1140502, 11405, 'KNOWLEDGE_POINT', 'TCP 流量控制与拥塞控制', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1140503, 11405, 'KNOWLEDGE_POINT', 'UDP', 3, 'ACTIVE', NOW(3), NOW(3)),
 (11406, 1104, 'CHAPTER', '应用层', 6, 'ACTIVE', NOW(3), NOW(3)),
 (1140601, 11406, 'KNOWLEDGE_POINT', 'DNS', 1, 'ACTIVE', NOW(3), NOW(3)),
 (1140602, 11406, 'KNOWLEDGE_POINT', 'HTTP', 2, 'ACTIVE', NOW(3), NOW(3)),
 (1140603, 11406, 'KNOWLEDGE_POINT', 'FTP 与电子邮件', 3, 'ACTIVE', NOW(3), NOW(3)),
 -- 数学族（超集树）
 (2001, NULL, 'SUBJECT', '数学', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2101, 2001, 'DISCIPLINE', '高等数学', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2201, 2001, 'DISCIPLINE', '线性代数', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2301, 2001, 'DISCIPLINE', '概率论与数理统计', 3, 'ACTIVE', NOW(3), NOW(3)),
 -- 高等数学
 (21101, 2101, 'CHAPTER', '函数、极限、连续', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2110101, 21101, 'KNOWLEDGE_POINT', '极限的性质与存在准则', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2110102, 21101, 'KNOWLEDGE_POINT', '等价无穷小替换', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2110103, 21101, 'KNOWLEDGE_POINT', '洛必达法则', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2110104, 21101, 'KNOWLEDGE_POINT', '函数连续性与间断点', 4, 'ACTIVE', NOW(3), NOW(3)),
 (21102, 2101, 'CHAPTER', '一元函数微分学', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2110201, 21102, 'KNOWLEDGE_POINT', '导数与微分的定义', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2110202, 21102, 'KNOWLEDGE_POINT', '微分中值定理', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2110203, 21102, 'KNOWLEDGE_POINT', '导数应用（单调性/极值/凹凸性）', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2110204, 21102, 'KNOWLEDGE_POINT', '渐近线与曲率', 4, 'ACTIVE', NOW(3), NOW(3)),
 (21103, 2101, 'CHAPTER', '一元函数积分学', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2110301, 21103, 'KNOWLEDGE_POINT', '不定积分的计算', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2110302, 21103, 'KNOWLEDGE_POINT', '定积分与变限积分', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2110303, 21103, 'KNOWLEDGE_POINT', '反常积分', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2110304, 21103, 'KNOWLEDGE_POINT', '定积分的应用（面积/旋转体）', 4, 'ACTIVE', NOW(3), NOW(3)),
 (21104, 2101, 'CHAPTER', '多元函数微积分学', 4, 'ACTIVE', NOW(3), NOW(3)),
 (2110401, 21104, 'KNOWLEDGE_POINT', '偏导数与全微分', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2110402, 21104, 'KNOWLEDGE_POINT', '多元极值与条件极值', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2110403, 21104, 'KNOWLEDGE_POINT', '二重积分', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2110404, 21104, 'KNOWLEDGE_POINT', '三重积分与曲线曲面积分', 4, 'ACTIVE', NOW(3), NOW(3)),
 (21105, 2101, 'CHAPTER', '无穷级数', 5, 'ACTIVE', NOW(3), NOW(3)),
 (2110501, 21105, 'KNOWLEDGE_POINT', '常数项级数的敛散性', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2110502, 21105, 'KNOWLEDGE_POINT', '幂级数的收敛域与和函数', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2110503, 21105, 'KNOWLEDGE_POINT', '傅里叶级数', 3, 'ACTIVE', NOW(3), NOW(3)),
 (21106, 2101, 'CHAPTER', '常微分方程', 6, 'ACTIVE', NOW(3), NOW(3)),
 (2110601, 21106, 'KNOWLEDGE_POINT', '一阶线性微分方程', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2110602, 21106, 'KNOWLEDGE_POINT', '二阶常系数线性微分方程', 2, 'ACTIVE', NOW(3), NOW(3)),
 -- 线性代数
 (22101, 2201, 'CHAPTER', '行列式', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2210101, 22101, 'KNOWLEDGE_POINT', '行列式的性质与计算', 1, 'ACTIVE', NOW(3), NOW(3)),
 (22102, 2201, 'CHAPTER', '矩阵', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2210201, 22102, 'KNOWLEDGE_POINT', '逆矩阵', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2210202, 22102, 'KNOWLEDGE_POINT', '矩阵的秩', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2210203, 22102, 'KNOWLEDGE_POINT', '初等变换与初等矩阵', 3, 'ACTIVE', NOW(3), NOW(3)),
 (22103, 2201, 'CHAPTER', '向量组', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2210301, 22103, 'KNOWLEDGE_POINT', '线性相关与线性无关', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2210302, 22103, 'KNOWLEDGE_POINT', '极大线性无关组', 2, 'ACTIVE', NOW(3), NOW(3)),
 (22104, 2201, 'CHAPTER', '线性方程组', 4, 'ACTIVE', NOW(3), NOW(3)),
 (2210401, 22104, 'KNOWLEDGE_POINT', '齐次线性方程组解的结构', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2210402, 22104, 'KNOWLEDGE_POINT', '非齐次线性方程组通解', 2, 'ACTIVE', NOW(3), NOW(3)),
 (22105, 2201, 'CHAPTER', '特征值与特征向量', 5, 'ACTIVE', NOW(3), NOW(3)),
 (2210501, 22105, 'KNOWLEDGE_POINT', '特征值的计算', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2210502, 22105, 'KNOWLEDGE_POINT', '相似对角化', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2210503, 22105, 'KNOWLEDGE_POINT', '实对称矩阵', 3, 'ACTIVE', NOW(3), NOW(3)),
 (22106, 2201, 'CHAPTER', '二次型', 6, 'ACTIVE', NOW(3), NOW(3)),
 (2210601, 22106, 'KNOWLEDGE_POINT', '二次型的标准形', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2210602, 22106, 'KNOWLEDGE_POINT', '正定二次型与正定矩阵', 2, 'ACTIVE', NOW(3), NOW(3)),
 -- 概率论与数理统计（数二不登记其根 → 天然不可见）
 (23101, 2301, 'CHAPTER', '随机事件与概率', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2310101, 23101, 'KNOWLEDGE_POINT', '古典概型与几何概型', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2310102, 23101, 'KNOWLEDGE_POINT', '全概率公式与贝叶斯公式', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2310103, 23101, 'KNOWLEDGE_POINT', '事件独立性与独立重复试验', 3, 'ACTIVE', NOW(3), NOW(3)),
 (23102, 2301, 'CHAPTER', '随机变量及其分布', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2310201, 23102, 'KNOWLEDGE_POINT', '分布函数与分布律', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2310202, 23102, 'KNOWLEDGE_POINT', '常见离散型分布', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2310203, 23102, 'KNOWLEDGE_POINT', '均匀分布与指数分布', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2310204, 23102, 'KNOWLEDGE_POINT', '正态分布', 4, 'ACTIVE', NOW(3), NOW(3)),
 (23103, 2301, 'CHAPTER', '多维随机变量', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2310301, 23103, 'KNOWLEDGE_POINT', '联合分布与边缘分布', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2310302, 23103, 'KNOWLEDGE_POINT', '相关系数', 2, 'ACTIVE', NOW(3), NOW(3)),
 (23104, 2301, 'CHAPTER', '数字特征', 4, 'ACTIVE', NOW(3), NOW(3)),
 (2310401, 23104, 'KNOWLEDGE_POINT', '期望与方差', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2310402, 23104, 'KNOWLEDGE_POINT', '协方差', 2, 'ACTIVE', NOW(3), NOW(3)),
 (23105, 2301, 'CHAPTER', '大数定律与中心极限定理', 5, 'ACTIVE', NOW(3), NOW(3)),
 (2310501, 23105, 'KNOWLEDGE_POINT', '切比雪夫不等式', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2310502, 23105, 'KNOWLEDGE_POINT', '中心极限定理', 2, 'ACTIVE', NOW(3), NOW(3)),
 (23106, 2301, 'CHAPTER', '数理统计的基本概念', 6, 'ACTIVE', NOW(3), NOW(3)),
 (2310601, 23106, 'KNOWLEDGE_POINT', '三大抽样分布', 1, 'ACTIVE', NOW(3), NOW(3)),
 (2310602, 23106, 'KNOWLEDGE_POINT', '点估计', 2, 'ACTIVE', NOW(3), NOW(3));

-- 闭包表：由 parent_id 递归构建全部 (ancestor, descendant, depth)
INSERT INTO tax_knowledge_path (ancestor_id, descendant_id, depth)
WITH RECURSIVE walk (node, anc, d) AS (
    SELECT id, id, 0 FROM tax_knowledge_node
    UNION ALL
    SELECT w.node, p.parent_id, w.d + 1
    FROM walk w JOIN tax_knowledge_node p ON p.id = w.anc
    WHERE p.parent_id IS NOT NULL
)
SELECT anc, node, d FROM walk;

-- ---------- Scope：差异全在数据 ----------
INSERT INTO tax_scheme_scope (id, scheme_version_id, node_id, created_at) VALUES
 -- 408：整树
 (70001, 301, 1001, NOW(3)),
 -- 数一：整树
 (70002, 302, 2001, NOW(3)),
 -- 数二：高数（章节级，不含"无穷级数" 21105）+ 线代整科；概率论整科未登记
 (70003, 303, 21101, NOW(3)), (70004, 303, 21102, NOW(3)), (70005, 303, 21103, NOW(3)),
 (70006, 303, 21104, NOW(3)), (70007, 303, 21106, NOW(3)), (70008, 303, 2201, NOW(3)),
 -- 数三：高数整科 + 线代 + 概率
 (70009, 304, 2101, NOW(3)), (70010, 304, 2201, NOW(3)), (70011, 304, 2301, NOW(3));

-- ---------- 题型字典 ----------
INSERT INTO tax_question_type (id, code, name, answer_schema, grading_route, sort_order, status, created_at, updated_at) VALUES
 (401, 'SINGLE_CHOICE', '单项选择题', '{"correctKeys":{"type":"array"}}', 'RULE_CHOICE', 1, 'ACTIVE', NOW(3), NOW(3)),
 (402, 'MULTI_CHOICE', '多项选择题', '{"correctKeys":{"type":"array"}}', 'RULE_CHOICE', 2, 'ACTIVE', NOW(3), NOW(3)),
 (403, 'TRUE_FALSE', '判断题', '{"correctKeys":{"type":"array"}}', 'RULE_CHOICE', 3, 'ACTIVE', NOW(3), NOW(3)),
 (404, 'FILL_BLANK', '填空题', '{"blanks":{"type":"array"}}', 'ALIAS_L3', 4, 'ACTIVE', NOW(3), NOW(3)),
 (405, 'SOLUTION', '解答题', '{"reference":{}}', 'RUBRIC', 5, 'ACTIVE', NOW(3), NOW(3)),
 (406, 'COMPREHENSIVE', '综合应用题', '{"reference":{}}', 'RUBRIC', 6, 'ACTIVE', NOW(3), NOW(3));

-- ---------- 考法（示例 2 条；P4 全量治理） ----------
INSERT INTO tax_question_pattern (id, discipline_node_id, slug, name, description, solution_model, common_traps, typical_difficulty, status, created_at, updated_at) VALUES
 (501, 1103, 'os-virtual-memory-page-replacement', '页面置换类计算', '给出访问串计算缺页率/比较置换算法', '{"steps":["确定分配页框数","按访问序列模拟置换","统计缺页次数"]}', '["Belady 异常", "FIFO 与 LRU 混淆"]', '2-4', 'ACTIVE', NOW(3), NOW(3)),
 (502, 2101, 'math-limit-equivalent-infinitesimal', '等价无穷小替换求极限', '识别无穷小结构并替换化简', '{"steps":["判断极限类型","选等价无穷小","化简求值"]}', '["加减中滥用替换"]', '1-3', 'ACTIVE', NOW(3), NOW(3));
