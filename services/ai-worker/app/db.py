"""MySQL 访问仓储（pymysql；SQL 字面量内联于 execute + %s 参数绑定 —— 红线）。"""

from __future__ import annotations

import pymysql
from pymysql.cursors import DictCursor

from app import config


def _connect() -> pymysql.connections.Connection:
    return pymysql.connect(
        host=config.MYSQL_HOST,
        port=config.MYSQL_PORT,
        user=config.MYSQL_USER,
        password=config.MYSQL_PASSWORD,
        database=config.MYSQL_DB,
        charset="utf8mb4",
        cursorclass=DictCursor,
        autocommit=False,
    )


# ---------- 管线运行 / 阶段 ----------


def get_run(run_id: int) -> dict | None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute("SELECT * FROM ai_pipeline_run WHERE id=%s", (run_id,))
        rows = list(cur.fetchall())
        conn.commit()
    return rows[0] if rows else None


def update_run(run_id: int, status: str, current_stage: str | None, error: str | None,
               engine_versions: str | None, finished: bool) -> None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "UPDATE ai_pipeline_run SET status=%s, current_stage=%s, error=%s, engine_versions=%s,"
            " started_at=COALESCE(started_at, NOW(3)),"
            " finished_at=IF(%s = 1, NOW(3), finished_at), updated_at=NOW(3) WHERE id=%s",
            (status, current_stage, error, engine_versions, 1 if finished else 0, run_id),
        )
        conn.commit()


def latest_stage(run_id: int, stage_code: str) -> dict | None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "SELECT * FROM ai_pipeline_stage WHERE run_id=%s AND stage_code=%s"
            " ORDER BY attempt DESC LIMIT 1",
            (run_id, stage_code),
        )
        rows = list(cur.fetchall())
        conn.commit()
    return rows[0] if rows else None


def get_stage(stage_id: int) -> dict | None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute("SELECT * FROM ai_pipeline_stage WHERE id=%s", (stage_id,))
        rows = list(cur.fetchall())
        conn.commit()
    return rows[0] if rows else None


def all_stages(run_id: int) -> list[dict]:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute("SELECT * FROM ai_pipeline_stage WHERE run_id=%s ORDER BY id", (run_id,))
        rows = list(cur.fetchall())
        conn.commit()
    return rows


def update_stage(stage_id: int, status: str, engine: str | None, engine_version: str | None,
                 error: str | None, seconds: float | None, artifact_keys: str | None) -> None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "UPDATE ai_pipeline_stage SET status=%s, engine=%s, engine_version=%s, error=%s,"
            " seconds=%s, artifact_keys=%s, started_at=COALESCE(started_at, NOW(3)),"
            " finished_at=NOW(3), updated_at=NOW(3) WHERE id=%s",
            (status, engine, engine_version, error, seconds, artifact_keys, stage_id),
        )
        conn.commit()


def get_asset(asset_id: int) -> dict | None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute("SELECT * FROM qb_source_asset WHERE id=%s", (asset_id,))
        rows = list(cur.fetchall())
        conn.commit()
    return rows[0] if rows else None


def set_asset_pages(asset_id: int, pages: int) -> None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "UPDATE qb_source_asset SET page_count=%s, updated_at=NOW(3) WHERE id=%s",
            (pages, asset_id),
        )
        conn.commit()


def mark_task(task_id: int, status: str) -> None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute("UPDATE ai_task SET status=%s, updated_at=NOW(3) WHERE id=%s", (status, task_id))  # noqa: E501
        conn.commit()


# ---------- 题目候选 / 内容 / 附件 / 公式 / 审核 ----------


def insert_question(qid: int, uuid: str, question_type_id: int, difficulty: int, confidence: float,
                    shuffle_allowed: bool, asset_id: int, page: int, bbox: str, original: str,
                    stem: str) -> None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "INSERT INTO qb_question (id, uuid, origin, question_type_id, difficulty,"
            " difficulty_source, verification_status, publish_status, confidence,"
            " option_shuffle_allowed, kp_primary_id, source_asset_id, source_page, source_bbox,"
            " original_content, stem_text, created_at, updated_at)"
            " VALUES (%s,%s,'REAL_EXAM',%s,%s,'ESTIMATED','PARSED','DRAFT',%s,%s,NULL,%s,%s,%s,%s,%s,NOW(3),NOW(3))",  # noqa: E501
            (qid, uuid, question_type_id, difficulty, confidence, shuffle_allowed,
             asset_id, page, bbox, original, stem),
        )
        conn.commit()


def insert_content(question_id: int, blocks: str, options: str, answer: str,
                   original_options: str) -> None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "INSERT INTO qb_question_content (question_id, content_blocks, options, answer,"
            " explanation_blocks, original_options, updated_at) VALUES (%s,%s,%s,%s,'[]',%s,NOW(3))",  # noqa: E501
            (question_id, blocks, options, answer, original_options),
        )
        conn.commit()


def insert_attachment(aid: int, question_id: int, key: str, width: int, height: int, bbox: str,
                      page: int) -> None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "INSERT INTO qb_attachment (id, question_id, kind, storage_key, width, height, bbox,"
            " source_page, created_at) VALUES (%s,%s,'ORIGINAL_CROP',%s,%s,%s,%s,%s,NOW(3))",
            (aid, question_id, key, width, height, bbox, page),
        )
        conn.commit()


def insert_formula(fid: int, run_id: int, page: int, bbox: str, crop_key: str, latex_raw: str,
                   latex_norm: str, katex_ok: bool | None, katex_error: str | None,
                   confidence: float | None, question_id: int | None) -> None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "INSERT INTO ai_formula_candidate (id, run_id, page, bbox, crop_key, latex_raw,"
            " latex_normalized, katex_ok, katex_error, confidence, status, question_id,"
            " created_at, updated_at) VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,'CANDIDATE',%s,NOW(3),NOW(3))",  # noqa: E501
            (fid, run_id, page, bbox, crop_key, latex_raw, latex_norm, katex_ok,
             katex_error, confidence, question_id),
        )
        conn.commit()


def insert_review(rid: int, run_id: int, question_id: int | None, task_type: str, priority: int,
                  payload: str) -> None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "INSERT INTO ai_review_task (id, run_id, question_id, type, priority, status, payload,"
            " created_at, updated_at) VALUES (%s,%s,%s,%s,%s,'OPEN',%s,NOW(3),NOW(3))",
            (rid, run_id, question_id, task_type, priority, payload),
        )
        conn.commit()


def update_answer(question_id: int, answer_json: str) -> None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "UPDATE qb_question_content SET answer=%s, updated_at=NOW(3) WHERE question_id=%s",
            (answer_json, question_id),
        )
        conn.commit()


def question_type_id_by_code(code: str) -> int | None:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute("SELECT id FROM tax_question_type WHERE code=%s", (code,))
        rows = list(cur.fetchall())
        conn.commit()
    return rows[0]["id"] if rows else None


def count_review_tasks(run_id: int) -> int:
    with _connect() as conn, conn.cursor() as cur:
        cur.execute(
            "SELECT COUNT(*) AS n FROM ai_review_task WHERE run_id=%s AND type='QUESTION_REVIEW'",
            (run_id,),
        )
        rows = list(cur.fetchall())
        conn.commit()
    return int(rows[0]["n"]) if rows else 0
