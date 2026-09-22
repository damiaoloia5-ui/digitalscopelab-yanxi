"""向量层测试（§十一/§十四：接口语义 + 过滤 + 确定性；Mock 默认实现）。"""

from __future__ import annotations

from app.vector import MetadataFilter, MockVectorStore, SearchRequest, VectorDocument


def _doc(doc_id: str, vec: list[float], **meta: str) -> VectorDocument:
    md = {"publish_status": "PUBLISHED", **meta}
    return VectorDocument(doc_id=doc_id, vector=vec, metadata=md)


def test_upsert_search_and_ranking() -> None:
    store = MockVectorStore()
    assert store.upsert([
        _doc("q1", [1.0, 0.0]),
        _doc("q2", [0.9, 0.1]),
        _doc("q3", [0.0, 1.0]),
    ]) == 3
    hits = store.search(SearchRequest(vector=[1.0, 0.0], top_k=2))
    assert [h.doc_id for h in hits] == ["q1", "q2"]
    assert hits[0].score > hits[1].score


def test_metadata_filter_and_threshold() -> None:
    store = MockVectorStore()
    store.upsert([
        _doc("pub", [1.0, 0.0]),
        _doc("draft", [1.0, 0.0], publish_status="DRAFT"),
    ])
    # 召回红线：只召回 PUBLISHED
    hits = store.search(SearchRequest(
        vector=[1.0, 0.0],
        top_k=10,
        filter=MetadataFilter(equals={"publish_status": "PUBLISHED"}),
    ))
    assert [h.doc_id for h in hits] == ["pub"]
    # 分数阈值
    assert store.search(SearchRequest(vector=[0.0, 1.0], top_k=10, score_threshold=0.99)) == []


def test_delete_and_deterministic() -> None:
    store = MockVectorStore()
    store.upsert([_doc("a", [0.5, 0.5]), _doc("b", [1.0, 0.0])])
    assert store.delete("a") is True and store.delete("a") is False
    r1 = store.search(SearchRequest(vector=[1.0, 0.0], top_k=10))
    r2 = store.search(SearchRequest(vector=[1.0, 0.0], top_k=10))
    assert [h.doc_id for h in r1] == [h.doc_id for h in r2] == ["b"]


def test_in_set_filter() -> None:
    store = MockVectorStore()
    store.upsert([
        _doc("math", [1.0, 0.0], scheme="MATH2"),
        _doc("cs", [1.0, 0.0], scheme="CS408"),
    ])
    hits = store.search(SearchRequest(
        vector=[1.0, 0.0],
        top_k=10,
        filter=MetadataFilter(in_set={"scheme": ["CS408"]}),
    ))
    assert [h.doc_id for h in hits] == ["cs"]
