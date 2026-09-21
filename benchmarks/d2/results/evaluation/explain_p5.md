# P5 Selection SQL EXPLAIN 记录（指令 §28/§37）

环境：yanxi-mysql（Docker MySQL 8.4），开发库 147 题（小数据——计划书 35 章索引已建，执行计划走索引）。

## 主查询（selectByFilter：origin+publish+KP+年份+难度）

```
EXPLAIN SELECT DISTINCT q.id FROM qb_question q
JOIN qb_paper_question pq ON pq.question_id=q.id
JOIN qb_paper p ON p.id=pq.paper_id
WHERE q.origin='REAL_EXAM' AND q.publish_status='PUBLISHED'
AND p.year>=2015 AND p.year<=2025 AND q.difficulty BETWEEN 2 AND 4
ORDER BY q.id LIMIT 100;
```

- qb_question: **key=ix_qb_question_origin_publish**（origin+publish_status 复合索引命中）
- qb_paper_question: key=ix_qb_paper_question_question，Extra=Distinct
- Extra 含 Using temporary（DISTINCT+ORDER BY id 小结果集可接受；100k 基准见 selection_benchmark.json —— 抽样在应用层，SQL 只取 ID 池）

## KP 子查询变体

- qb_question_kp: **key=ix_qb_question_kp_node**（kp_node_id 索引命中）

## 已有索引（35 章规划，P1 建表时已建，P5 未新增）

- qb_question: ix_qb_question_origin_publish(origin,publish_status)、ix_qb_question_type_difficulty、ix_qb_question_kp_primary、fk_qb_question_variant_of、uk uuid
- qb_question_kp: PK(question_id,kp_node_id) + ix_qb_question_kp_node
- qb_paper_question: ix(question_id)
- gr_attempt: ix(user_id,question_id,created_at) + ix(user_id,created_at)（冷却查询走）

结论：当前数据规模全部命中索引，无需新增；十万级数据上线后按 18.2 压测复核。
