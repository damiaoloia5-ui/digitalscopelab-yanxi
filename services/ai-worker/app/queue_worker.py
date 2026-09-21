"""Redis Stream 消费者（ai:tasks → 管线执行；29.2 架构：API 投递，worker 消费）。

启动：uv run python -m app.queue_worker
幂等：任务带 taskId 账本（ai_task），重复投递按状态跳过。
"""

from __future__ import annotations

import json
import time

import redis

from app import config, db
from app.pipeline import runner

_STREAM = config.TASK_STREAM
_GROUP = config.CONSUMER_GROUP
_NAME = config.CONSUMER_NAME


def _ensure_group(r: redis.Redis) -> None:
    try:
        r.xgroup_create(_STREAM, _GROUP, id="0", mkstream=True)
    except redis.ResponseError as e:
        if "BUSYGROUP" not in str(e):
            raise


def handle(msg_id: str, fields: dict[bytes, bytes]) -> None:
    task_type = fields.get(b"type", b"").decode()
    payload = json.loads(fields.get(b"payload", b"{}").decode())
    task_id = payload.get("taskId")
    if task_id:
        db.mark_task(int(task_id), "DISPATCHED")
    try:
        if task_type == "PIPELINE_RUN":
            runner.execute_run(int(payload["runId"]))
        elif task_type == "STAGE_RETRY":
            runner.execute_run(int(payload["runId"]), only_stage_id=int(payload["stageId"]))
        else:
            raise ValueError(f"unknown task type {task_type}")
        if task_id:
            db.mark_task(int(task_id), "DONE")
    except Exception as e:  # noqa: BLE001 —— 失败落账，消息 ACK 后不无限重投
        if task_id:
            db.mark_task(int(task_id), "FAILED")
        print(f"[worker] task failed: {msg_id} {task_type}: {e}")
    finally:
        _r.xack(_STREAM, _GROUP, msg_id)


_r: redis.Redis | None = None


def main() -> None:
    global _r
    _r = redis.Redis(host=config.REDIS_HOST, port=config.REDIS_PORT, decode_responses=False,
                     socket_timeout=30)
    _ensure_group(_r)
    print(f"[worker] consuming {_STREAM} group={_GROUP} name={_NAME}")
    # 重启恢复：先认领本消费者名下未 ACK 的挂起消息（断点续跑）
    pending = _r.xreadgroup(_GROUP, _NAME, {_STREAM: "0"}, count=10)
    for _stream, messages in pending or []:
        for msg_id, fields in messages:
            print(f"[worker] reclaim pending {msg_id.decode()}")
            handle(msg_id.decode(), fields)
    while True:
        try:
            resp = _r.xreadgroup(_GROUP, _NAME, {_STREAM: ">"}, count=1, block=5000)
        except redis.TimeoutError:
            continue
        if not resp:
            continue
        for _stream, messages in resp:
            for msg_id, fields in messages:
                t0 = time.perf_counter()
                handle(msg_id.decode(), fields)
                print(f"[worker] {msg_id.decode()} done in {time.perf_counter() - t0:.1f}s")


if __name__ == "__main__":
    main()
