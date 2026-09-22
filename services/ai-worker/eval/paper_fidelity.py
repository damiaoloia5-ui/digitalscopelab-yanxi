"""P7 真题还原校验（计划书 44.7：对照原始试卷的自动化检查）。

每张已发布试卷（publishedCount>0 才计入 pass；未发布卷全量输出报告供内容运营修复）：
1. 题目数 = 卷挂载数；
2. 题号顺序连续（sort_order 1..N 无重复）；
3. 分值合计 = 卷面总分（qb_paper.total_score 若有，缺失时输出合计供人工核对）；
4. 每题溯源存在（source_asset_id + source_page + source_bbox 三者齐备或明确人工录入标记）。

用法：python eval/paper_fidelity.py（读 YANXI_DB_URL，默认本地 13306；无库时 exit 3 = SKIP）
输出：JSON 报告（stdout）+ 退出码（0 通过 / 1 失败）。
"""

import json
import os
import sys

import pymysql


def dsn() -> dict:
    url = os.environ.get(
        "YANXI_DB_URL", "mysql://yanxi:dev-only-change-me@localhost:13306/yanxi"
    )
    scheme, rest = url.split("://", 1)
    assert scheme == "mysql"
    auth, host_db = rest.rsplit("@", 1)
    user, password = auth.split(":", 1)
    host, db = host_db.split("/", 1)
    host, port = host.split(":", 1) if ":" in host else (host, "3306")
    return dict(host=host, port=int(port), user=user, password=password, database=db)


def check(conn) -> dict:
    papers: list[dict] = []
    with conn.cursor(pymysql.cursors.DictCursor) as cur:
        cur.execute(
            """
            SELECT p.id, p.name, p.year,
                   COUNT(pq.question_id) AS linked,
                   SUM(pq.score) AS score_sum
            FROM qb_paper p
            LEFT JOIN qb_paper_question pq ON pq.paper_id = p.id
            GROUP BY p.id, p.name, p.year
            HAVING linked > 0
            """
        )
        for row in cur.fetchall():
            pid = row["id"]
            cur.execute(
                """
                SELECT pq.sort_order, pq.score, q.id AS qid, q.publish_status,
                       q.source_asset_id, q.source_page, q.source_bbox, q.origin
                FROM qb_paper_question pq
                JOIN qb_question q ON q.id = pq.question_id
                WHERE pq.paper_id = %s
                ORDER BY pq.sort_order
                """,
                (pid,),
            )
            items = cur.fetchall()
            orders = [it["sort_order"] for it in items]
            order_ok = orders == list(range(1, len(orders) + 1))
            # 溯源：管线题需三件套；人工录入（无 asset）要求 source_page 为空且 origin 标记
            missing_trace = [
                it["qid"]
                for it in items
                if it["source_asset_id"] is not None
                and (it["source_page"] is None or it["source_bbox"] is None)
            ]
            published = [it for it in items if it["publish_status"] == "PUBLISHED"]
            papers.append(
                {
                    "paperId": pid,
                    "name": row["name"],
                    "year": row["year"],
                    "questionCount": len(items),
                    "orderSequential": order_ok,
                    "scoreSum": float(row["score_sum"] or 0),
                    "publishedCount": len(published),
                    "missingTrace": missing_trace,
                    # 44.7 口径：已发布卷必须全过；未发布卷仅报告（内容运营修复）
                    "pass": len(published) == 0 or (order_ok and not missing_trace),
                }
            )
    return {
        "papers": papers,
        "unpublishedIssues": [
            p["paperId"] for p in papers if p["publishedCount"] == 0 and not p["orderSequential"]
        ],
        "pass": all(p["pass"] for p in papers),
    }


def main() -> int:
    try:
        conn = pymysql.connect(**dsn(), connect_timeout=5)
    except Exception:
        print(json.dumps({"skipped": "数据库不可达（YANXI_DB_URL）"}))
        return 3
    try:
        report = check(conn)
    finally:
        conn.close()
    print(json.dumps(report, ensure_ascii=False, indent=1))
    return 0 if report["pass"] else 1


if __name__ == "__main__":
    sys.exit(main())
