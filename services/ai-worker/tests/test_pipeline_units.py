"""Phase 2 管线单元测试（切分保守性 / 答案匹配冲突 / KaTeX / PP 输出规整 / 幂等辅助）。"""

from __future__ import annotations

from app.pipeline import answer, engines, katex, runner, splitter

# ---------- 切分（保守红线） ----------


def _blk(text, page=1, label="text"):
    return {"page": page, "label": label, "content": text, "raw": text, "bbox": [0, 0, 10, 10]}


def test_split_408_style_questions():
    blocks = [
        _blk("一、单项选择题：1～40小题"),
        _blk("1．已知程序如下："),
        _blk("int S(int n)"),
        _blk("2．某计算机的指令系统"),
        _blk("A．124  B．126"),
        _blk("3．某计算机的主存"),
    ]
    r = splitter.split_questions(blocks)
    assert [q["no"] for q in r["questions"]] == [1, 2, 3]
    assert r["questions"][0]["section"] == splitter.SINGLE_CHOICE
    assert r["questions"][1]["options"] and r["questions"][1]["options"][0]["key"] == "A"
    assert r["ambiguous"] == []


def test_split_math_paren_style_and_cross_page():
    blocks = [
        _blk("一、选择题（1～10 小题）"),
        _blk("（1）已知 满足 ，则"),
        _blk("（2）第二题题干", page=1),
        _blk("（2 续）跨页内容", page=2),
        _blk("（3）第三题"),
    ]
    # 注意：跨页续行不是新题号开头，应归属上一题
    blocks[3] = _blk("第二题跨页继续的部分", page=2)
    r = splitter.split_questions(blocks)
    assert [q["no"] for q in r["questions"]] == [1, 2, 3]
    assert 2 in r["questions"][1]["pages"] and 1 in r["questions"][1]["pages"]


def test_split_non_monotonic_numbers_flagged_ambiguous():
    blocks = [
        _blk("一、单项选择题"),
        _blk("1．题一"),
        _blk("3．跳号题"),  # 1 -> 3 非递增 → ambiguous
    ]
    r = splitter.split_questions(blocks)
    assert r["ambiguous"] and "3" in r["ambiguous"][0]


def test_split_no_questions_returns_empty():
    r = splitter.split_questions([_blk("随便一段说明文字")])
    assert r["questions"] == []


# ---------- 答案提取与匹配 ----------


def test_extract_answer_key_pairs():
    key = answer.extract_answer_key("一、单项选择题：1～40小题 1.B 2.D 3．A 4、C")
    assert key == {1: "B", 2: "D", 3: "A", 4: "C"}


def test_match_single_source_and_missing():
    r = answer.match_answers([1, 2, 3], [{"source": "a", "answers": {1: "B", 2: "D"}}])
    assert r["matches"] == {1: "B", 2: "D", 3: None}
    assert r["pending_manual"] == [3] and r["conflicts"] == []


def test_match_conflict_detected_not_majority_voted():
    r = answer.match_questions = None  # noqa: F841 —— 防误用占位
    r = answer.match_answers([1], [
        {"source": "a", "answers": {1: "B"}},
        {"source": "b", "answers": {1: "B"}},
        {"source": "c", "answers": {1: "D"}},  # 2:1 多数也不静默采纳
    ])
    assert 1 in r["conflicts"] and r["matches"][1] is None


# ---------- KaTeX（node 子进程；渲染通过≠正确） ----------


def test_katex_batch_validation():
    out = katex.check_batch([
        {"id": 1, "latex": r"\int_0^1 \frac{x}{\sqrt{1+x^2}}\,dx"},
        {"id": 2, "latex": r"\frac{"},
        {"id": 3, "latex": ""},
    ])
    results = {r["id"]: r for r in out["results"]}
    assert results[1]["ok"] is True
    assert results[2]["ok"] is False and results[2]["error"]
    assert results[3]["ok"] is False
    assert out["ok"] == 1 and out["total"] == 3


# ---------- PP 输出规整 ----------


def test_pp_text_plain_and_inline_math():
    raw = "已知$\\mathrm{r e t u r n}(n)$则$\\lim_{x\\to1}$"
    plain = engines.pp_text_plain(raw)
    assert "$" not in plain and "return" in plain.replace(" ", "")
    assert engines.pp_inline_math(raw) == [r"\mathrm{r e t u r n}(n)", r"\lim_{x\to1}"]


# ---------- 幂等 / 键生成 ----------


def test_artifact_keys_deterministic():
    assert runner.art_key(7, "layout.json") == "pipeline/7/layout.json"
    assert runner.art_key(7, "pages/page_001.png") == "pipeline/7/pages/page_001.png"


def test_next_id_monotonic_unique():
    ids = [runner.next_id() for _ in range(100)]
    assert len(set(ids)) == 100 and ids == sorted(ids)
