"""VectorStore 协议（用户指令 §十一：VectorGateway/Document/Search/Filter）。

Similar v2 融合设计（§十四）：Rule Recall（P4 v1 不动）+ Vector Recall（本层）+
Metadata Filter + Rerank——向量层不可用时确定性 v1 继续工作（增强层原则）。
"""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Protocol


@dataclass(frozen=True)
class MetadataFilter:
    """元数据过滤（发布状态/学科/考法等——召回红线：只召回 PUBLISHED+REAL_EXAM）。"""

    equals: dict[str, str] = field(default_factory=dict)
    in_set: dict[str, list[str]] = field(default_factory=dict)


@dataclass(frozen=True)
class VectorDocument:
    doc_id: str
    vector: list[float]
    metadata: dict[str, str] = field(default_factory=dict)
    """如 question_id / kp_node_id / pattern_id / publish_status / origin"""


@dataclass(frozen=True)
class SearchRequest:
    vector: list[float]
    top_k: int = 10
    filter: MetadataFilter | None = None
    score_threshold: float = 0.0


@dataclass(frozen=True)
class SearchResult:
    doc_id: str
    score: float
    metadata: dict[str, str]


class VectorStore(Protocol):
    """向量库协议（Qdrant/Milvus/MySQL-ANN 未来按此接入；Mock 为默认开发实现）。"""

    def upsert(self, docs: list[VectorDocument]) -> int: ...

    def search(self, request: SearchRequest) -> list[SearchResult]: ...

    def delete(self, doc_id: str) -> bool: ...
