"""向量能力层（用户指令 §十一/§十二/§十三：接口 + Mock 默认，Qdrant 非硬依赖）。

D3（向量库选型）DEFERRED：当前 MockVectorStore（内存余弦）承载接口语义；
未来 Qdrant/Milvus/MySQL-ANN 按 VectorStore 协议接入，业务代码零改动。
Embedding 真实 API 属 D1-LIVE 后（现阶段 MockEmbeddingProvider）。
"""

from app.vector.base import (
    MetadataFilter,
    SearchRequest,
    SearchResult,
    VectorDocument,
    VectorStore,
)
from app.vector.mock_store import MockVectorStore

__all__ = [
    "MetadataFilter",
    "SearchRequest",
    "SearchResult",
    "VectorDocument",
    "VectorStore",
    "MockVectorStore",
]
