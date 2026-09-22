"""内存 Mock 向量库（默认开发实现；§十三：项目启动不依赖 Qdrant）。"""

from __future__ import annotations

import math

from app.vector.base import MetadataFilter, SearchRequest, SearchResult, VectorDocument


def _cosine(a: list[float], b: list[float]) -> float:
    if len(a) != len(b) or not a:
        return 0.0
    dot = sum(x * y for x, y in zip(a, b, strict=True))
    na = math.sqrt(sum(x * x for x in a))
    nb = math.sqrt(sum(y * y for y in b))
    if na == 0 or nb == 0:
        return 0.0
    return dot / (na * nb)


def _match(metadata: dict[str, str], f: MetadataFilter) -> bool:
    if any(metadata.get(key) != value for key, value in f.equals.items()):
        return False
    return all(metadata.get(key) in values for key, values in f.in_set.items())


class MockVectorStore:
    """进程内余弦检索（容量语义：开发数据集；非生产持久化）。"""

    def __init__(self) -> None:
        self._docs: dict[str, VectorDocument] = {}

    def upsert(self, docs: list[VectorDocument]) -> int:
        count = 0
        for d in docs:
            self._docs[d.doc_id] = d
            count += 1
        return count

    def search(self, request: SearchRequest) -> list[SearchResult]:
        scored: list[tuple[float, str, dict[str, str]]] = []
        for d in self._docs.values():
            if request.filter is not None and not _match(d.metadata, request.filter):
                continue
            score = _cosine(request.vector, d.vector)
            if score >= request.score_threshold:
                scored.append((score, d.doc_id, d.metadata))
        scored.sort(key=lambda t: t[0], reverse=True)
        top = scored[: request.top_k]
        return [SearchResult(doc_id=did, score=s, metadata=m) for s, did, m in top]

    def delete(self, doc_id: str) -> bool:
        return self._docs.pop(doc_id, None) is not None
