"""对象存储（MinIO；键服务端拼接，桶自动创建）。"""

from __future__ import annotations

import io

from minio import Minio

from app import config

_client: Minio | None = None


def client() -> Minio:
    global _client
    if _client is None:
        _client = Minio(config.MINIO_ENDPOINT, access_key=config.MINIO_ACCESS_KEY,
                        secret_key=config.MINIO_SECRET_KEY, secure=False)
        if not _client.bucket_exists(config.MINIO_BUCKET):
            _client.make_bucket(config.MINIO_BUCKET)
    return _client


def put_bytes(key: str, data: bytes, content_type: str) -> None:
    client().put_object(
        config.MINIO_BUCKET,
        key,
        io.BytesIO(data),
        length=len(data),
        content_type=content_type,
    )


def get_bytes(key: str) -> bytes:
    resp = client().get_object(config.MINIO_BUCKET, key)
    try:
        return resp.read()
    finally:
        resp.close()
        resp.release_conn()


def exists(key: str) -> bool:
    try:
        client().stat_object(config.MINIO_BUCKET, key)
        return True
    except Exception:
        return False
