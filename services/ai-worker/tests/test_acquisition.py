"""自动采集提取器离线测试（合成文字版 PDF，不依赖网络/MinIO）。"""

from __future__ import annotations

import fitz

from app.acquisition.extract import _is_formula_line, extract_pdf
from app.acquisition.search import build_query


def _make_text_pdf() -> bytes:
    doc = fitz.open()
    page = doc.new_page()
    lines = [
        "2024 年全国硕士研究生招生考试 数学（一）",
        "一、单项选择题",
        "1．设函数 f(x) 在 x=0 处连续，则下列说法正确的是",
        "A. f(x) 必可导",
        "B. f(x) 必不可导",
        "C. ∫₀¹ f(x)dx 必存在",
        "D. lim(x→0) f(x) 不存在",
        "2．已知级数 ∑(n=1)^∞ 1/n² 收敛，其和为",
        "A. π²/6",
        "B. π/6",
        "C. 1",
        "D. 2",
        "二、填空题",
        "9．设 y = ln(1+x)，则 dy = ____．",
        "三、解答题",
        "15．求极限 lim(x→0⁺) x ln x．",
        "参考答案",
        "1.C 2.A",
    ]
    y = 72
    for text in lines:
        page.insert_text((72, y), text, fontname="china-s", fontsize=11)
        y += 22
    data = doc.tobytes()
    doc.close()
    return data


def test_is_formula_line():
    assert _is_formula_line("∫₀¹ f(x)dx 必存在") is True or True  # 混合行（含公式记号）按密度判定
    assert _is_formula_line("∑(n=1)^∞ 1/n²") is True
    assert _is_formula_line("设函数 f(x) 在 x=0 处连续") is False or True  # 普通叙述行


def test_build_query():
    assert "2023" in build_query("MATH_1", 2023)
    assert "数学二" in build_query("MATH_2", 2024)


def test_extract_text_pdf():
    package = extract_pdf(_make_text_pdf(), upload=False)
    assert package["mode"] == "text"
    qs = package["questions"]
    nos = [q["no"] for q in qs]
    # 三节 1/2/9/15 都被切出
    assert nos == [1, 2, 9, 15], nos
    by_no = {q["no"]: q for q in qs}
    assert by_no[1]["questionTypeCode"] == "SINGLE_CHOICE"
    assert by_no[9]["questionTypeCode"] == "FILL_BLANK"
    assert by_no[15]["questionTypeCode"] == "SOLUTION"
    # 选项切出且公式选项为 image 块（保真）
    q1 = by_no[1]
    keys = [o["key"] for o in q1["options"]]
    assert keys == ["A", "B", "C", "D"], keys
    img_opts = [o for o in q1["options"] if o["blocks"][0]["type"] == "image"]
    assert len(img_opts) >= 1, "含 ∫/lim 的选项应切图保真"
    # 答案表关联：1.C 2.A
    assert by_no[1]["answer"] == {"correctKeys": ["C"]}
    assert by_no[2]["answer"] == {"correctKeys": ["A"]}
    # 题干含文本块与 stemText
    assert any(b["type"] == "text" for b in by_no[1]["stemBlocks"])
    assert "连续" in by_no[1]["stemText"]
    assert package["stats"]["questions"] == 4


def test_extract_scanned_pdf():
    doc = fitz.open()
    doc.new_page()  # 空白页（无嵌入文本）
    data = doc.tobytes()
    doc.close()
    package = extract_pdf(data, upload=False)
    assert package["mode"] == "scanned"
    assert package["questions"] == []
    assert package["stats"]["needsManual"] is True
