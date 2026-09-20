-- ============================================================
-- V920 · 种子：知识树粒度补齐（D2 专项 Gate 核对结论的修正项）
-- 依据：Phase 1 树核对发现真实遗漏（栈队列缺数组/特殊矩阵、组成缺校验码、
--       行列式仅 1 KP 等）；按「宁粗勿碎 + 可单独训练」原则补 61 个知识点。
-- 仅 dev profile 加载；闭包表路径随后补插。
-- ============================================================

INSERT INTO tax_knowledge_node (id, parent_id, node_type, name, sort_order, status, created_at, updated_at) VALUES
 -- ---- 数据结构 ----
 (1110103, 11101, 'KNOWLEDGE_POINT', '线性表的定义与基本操作', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1110203, 11102, 'KNOWLEDGE_POINT', '数组的存储结构（一维/多维）', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1110204, 11102, 'KNOWLEDGE_POINT', '特殊矩阵的压缩存储（对称/三角/三对角）', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1110205, 11102, 'KNOWLEDGE_POINT', '稀疏矩阵的存储与运算', 5, 'ACTIVE', NOW(3), NOW(3)),
 (1110305, 11103, 'KNOWLEDGE_POINT', '二叉树的性质与存储结构', 5, 'ACTIVE', NOW(3), NOW(3)),
 (1110406, 11104, 'KNOWLEDGE_POINT', '关键路径（AOE 网）', 6, 'ACTIVE', NOW(3), NOW(3)),
 (1110504, 11105, 'KNOWLEDGE_POINT', '分块查找', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1110606, 11106, 'KNOWLEDGE_POINT', '排序算法的比较与选择', 6, 'ACTIVE', NOW(3), NOW(3)),
 -- ---- 计算机组成原理 ----
 (1120103, 11201, 'KNOWLEDGE_POINT', '定点数的表示与运算', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1120104, 11201, 'KNOWLEDGE_POINT', '校验码（奇偶/海明/CRC）', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1120204, 11202, 'KNOWLEDGE_POINT', 'SRAM/DRAM 与只读存储器', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1120205, 11202, 'KNOWLEDGE_POINT', '双端口与多模块交叉存储器', 5, 'ACTIVE', NOW(3), NOW(3)),
 (1120206, 11202, 'KNOWLEDGE_POINT', '存储器层次结构与主存容量扩展', 6, 'ACTIVE', NOW(3), NOW(3)),
 (1120303, 11203, 'KNOWLEDGE_POINT', '指令的格式与操作类型', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1120304, 11203, 'KNOWLEDGE_POINT', '操作数类型与数据存放', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1120404, 11204, 'KNOWLEDGE_POINT', '控制器的工作原理（硬布线/微程序）', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1120503, 11205, 'KNOWLEDGE_POINT', '总线的分类与性能指标', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1120504, 11205, 'KNOWLEDGE_POINT', 'I/O 接口与 I/O 端口编址', 4, 'ACTIVE', NOW(3), NOW(3)),
 -- ---- 操作系统 ----
 (1130105, 11301, 'KNOWLEDGE_POINT', '进程的概念与进程控制块 PCB', 5, 'ACTIVE', NOW(3), NOW(3)),
 (1130106, 11301, 'KNOWLEDGE_POINT', '处理机调度层次与常见调度算法', 6, 'ACTIVE', NOW(3), NOW(3)),
 (1130206, 11302, 'KNOWLEDGE_POINT', '内存管理基本概念与覆盖/交换', 6, 'ACTIVE', NOW(3), NOW(3)),
 (1130303, 11303, 'KNOWLEDGE_POINT', '磁盘的结构与管理', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1130304, 11303, 'KNOWLEDGE_POINT', '文件共享与文件保护', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1130403, 11304, 'KNOWLEDGE_POINT', '缓冲区管理', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1130404, 11304, 'KNOWLEDGE_POINT', '设备分配与 SPOOLing 技术', 4, 'ACTIVE', NOW(3), NOW(3)),
 -- ---- 计算机网络 ----
 (1140103, 11401, 'KNOWLEDGE_POINT', '计算机网络的定义、组成与功能', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1140203, 11402, 'KNOWLEDGE_POINT', '传输介质（导向/非导向）', 3, 'ACTIVE', NOW(3), NOW(3)),
 (1140204, 11402, 'KNOWLEDGE_POINT', '编码与调制（基带/频带传输）', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1140304, 11403, 'KNOWLEDGE_POINT', '数据链路层的功能与组帧', 4, 'ACTIVE', NOW(3), NOW(3)),
 (1140305, 11403, 'KNOWLEDGE_POINT', '差错控制（检错码与纠错码）', 5, 'ACTIVE', NOW(3), NOW(3)),
 (1140405, 11404, 'KNOWLEDGE_POINT', 'IP 数据报格式与 IPv4 分片', 5, 'ACTIVE', NOW(3), NOW(3)),
 (1140406, 11404, 'KNOWLEDGE_POINT', '网络地址转换 NAT', 6, 'ACTIVE', NOW(3), NOW(3)),
 (1140504, 11405, 'KNOWLEDGE_POINT', '端口与套接字', 4, 'ACTIVE', NOW(3), NOW(3)),
 -- ---- 高等数学 ----
 (2110105, 21101, 'KNOWLEDGE_POINT', '闭区间上连续函数的性质', 5, 'ACTIVE', NOW(3), NOW(3)),
 (2110205, 21102, 'KNOWLEDGE_POINT', '基本求导公式与复合函数求导', 5, 'ACTIVE', NOW(3), NOW(3)),
 (2110206, 21102, 'KNOWLEDGE_POINT', '隐函数与参数方程确定的函数求导', 6, 'ACTIVE', NOW(3), NOW(3)),
 (2110305, 21103, 'KNOWLEDGE_POINT', '定积分的性质与微积分基本定理', 5, 'ACTIVE', NOW(3), NOW(3)),
 (2110306, 21103, 'KNOWLEDGE_POINT', '换元积分法与分部积分法', 6, 'ACTIVE', NOW(3), NOW(3)),
 (2110405, 21104, 'KNOWLEDGE_POINT', '方向导数与梯度', 5, 'ACTIVE', NOW(3), NOW(3)),
 (2110504, 21105, 'KNOWLEDGE_POINT', '函数展开为幂级数', 4, 'ACTIVE', NOW(3), NOW(3)),
 (2110603, 21106, 'KNOWLEDGE_POINT', '可分离变量与齐次微分方程', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2110604, 21106, 'KNOWLEDGE_POINT', '可降阶的高阶微分方程', 4, 'ACTIVE', NOW(3), NOW(3)),
 -- ---- 线性代数 ----
 (2210102, 22101, 'KNOWLEDGE_POINT', '行列式的定义（排列与逆序）', 2, 'ACTIVE', NOW(3), NOW(3)),
 (2210103, 22101, 'KNOWLEDGE_POINT', '行列式按行（列）展开定理', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2210204, 22102, 'KNOWLEDGE_POINT', '矩阵的概念与运算规则', 4, 'ACTIVE', NOW(3), NOW(3)),
 (2210205, 22102, 'KNOWLEDGE_POINT', '分块矩阵', 5, 'ACTIVE', NOW(3), NOW(3)),
 (2210206, 22102, 'KNOWLEDGE_POINT', '伴随矩阵', 6, 'ACTIVE', NOW(3), NOW(3)),
 (2210303, 22103, 'KNOWLEDGE_POINT', '向量的内积与正交向量组', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2210304, 22103, 'KNOWLEDGE_POINT', '向量空间与基', 4, 'ACTIVE', NOW(3), NOW(3)),
 (2210403, 22104, 'KNOWLEDGE_POINT', '克拉默法则', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2210404, 22104, 'KNOWLEDGE_POINT', '线性方程组解的判定（秩判据）', 4, 'ACTIVE', NOW(3), NOW(3)),
 (2210603, 22106, 'KNOWLEDGE_POINT', '合同变换与矩阵的合同', 3, 'ACTIVE', NOW(3), NOW(3)),
 -- ---- 概率论与数理统计 ----
 (2310104, 23101, 'KNOWLEDGE_POINT', '样本空间与随机事件的概念', 4, 'ACTIVE', NOW(3), NOW(3)),
 (2310105, 23101, 'KNOWLEDGE_POINT', '概率的性质与加法公式', 5, 'ACTIVE', NOW(3), NOW(3)),
 (2310205, 23102, 'KNOWLEDGE_POINT', '随机变量函数的分布', 5, 'ACTIVE', NOW(3), NOW(3)),
 (2310303, 23103, 'KNOWLEDGE_POINT', '条件分布', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2310304, 23103, 'KNOWLEDGE_POINT', '相互独立的随机变量', 4, 'ACTIVE', NOW(3), NOW(3)),
 (2310403, 23104, 'KNOWLEDGE_POINT', '矩与协方差矩阵', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2310503, 23105, 'KNOWLEDGE_POINT', '依概率收敛', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2310603, 23106, 'KNOWLEDGE_POINT', '估计量的评选标准（无偏/有效/一致）', 3, 'ACTIVE', NOW(3), NOW(3)),
 (2310604, 23106, 'KNOWLEDGE_POINT', '区间估计与置信区间', 4, 'ACTIVE', NOW(3), NOW(3));

-- 补闭包表：新节点的祖先链（父链已存在）+ 自环
INSERT INTO tax_knowledge_path (ancestor_id, descendant_id, depth)
SELECT p.ancestor_id, n.id, p.depth + 1
FROM tax_knowledge_node n
JOIN tax_knowledge_path p ON p.descendant_id = n.parent_id
WHERE n.id NOT IN (SELECT DISTINCT descendant_id FROM tax_knowledge_path);

INSERT INTO tax_knowledge_path (ancestor_id, descendant_id, depth)
SELECT n.id, n.id, 0
FROM tax_knowledge_node n
WHERE n.id NOT IN (SELECT DISTINCT descendant_id FROM tax_knowledge_path);
