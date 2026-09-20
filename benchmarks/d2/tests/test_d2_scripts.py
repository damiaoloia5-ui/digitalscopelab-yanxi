"""D2 benchmark script self-tests: normalization, metrics, taxonomy, geometry."""

from __future__ import annotations

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))

import evaluate as ev  # noqa: E402


def test_norm_latex_style_equalivalence():
    a = ev.norm_latex(r"\dfrac{x}{y}")
    b = ev.norm_latex(r"\frac{x}{y}")
    c = ev.norm_latex(r"\tfrac{x}{y}")
    d = ev.norm_latex(r"\frac {x} {y}")
    assert a == b == c == d


def test_norm_latex_operatorname_mathrm():
    a = ev.norm_latex(r"\operatorname*{l i m}_{n\to\infty} x_n")
    b = ev.norm_latex(r"\lim_{n\to\infty}x_n")
    assert a == b, (a, b)
    assert ev.norm_latex(r"\mathrm{d}x") == ev.norm_latex("dx")


def test_norm_latex_strips_junk():
    assert "丶" not in ev.norm_latex(r"x_{n+1}丶")
    assert ev.norm_latex(r"\boldsymbol{\alpha}_1") == ev.norm_latex(r"\alpha_1")


def test_cer_and_digit_cer():
    assert ev.cer("abcd", "abxd") == 0.25
    assert ev.digit_cer("a1b2", "a1b3") == 0.5
    assert ev.digit_cer("abc", "abd") is None


def test_norm_text_fullwidth():
    assert ev.norm_text("（1），Ａ Ｂ") == "(1),AB"


def test_lenient_text_unwraps_math():
    out = ev.norm_text(ev.lenient_text("已知$\\mathrm{r e t u r n}(n)$则"))
    assert "return" in out and "$" not in out


def test_gt_chunk_coverage():
    cov, hit, tot = ev.gt_chunk_coverage("已知函数满足条件，则下列结论正确的是", "已知函数满足条件则下列")
    assert tot == 2 and cov >= 0.5


def test_error_taxonomy_dimensions():
    errs = ev.error_taxonomy(r"\int_0^1 x^2 dx", r"\int_1^0 x^3 dx")
    assert "integral_bounds" in errs or "superscript" in errs
    assert ev.error_taxonomy(r"\frac{1}{2}", r"\frac{1}{2}") == []


def test_constructs_tags():
    c = ev.constructs(r"\sum_{i=1}^n \frac{1}{i}")
    assert "sum" in c and "frac" in c


def test_iou():
    assert ev.iou([0, 0, 10, 10], [0, 0, 10, 10]) == 1.0
    assert 0.3 < ev.iou([0, 0, 10, 10], [5, 0, 15, 10]) < 0.4


def test_gt_formulas_file_valid():
    import json

    gt = json.loads(
        (Path(__file__).resolve().parents[1] / "data/gt/gt_formulas.json").read_text(encoding="utf-8")
    )
    ids = [g["id"] for g in gt["accepted"]]
    assert len(ids) == len(set(ids)), "duplicate GT ids"
    assert len(gt["accepted"]) >= 40
    assert all(g.get("latex") and g.get("evidence") for g in gt["accepted"])
    assert len(gt["removed"]) >= 5


def test_pages_and_crops_manifest_consistency():
    import json

    root = Path(__file__).resolve().parents[1]
    pages = json.loads((root / "data/gt/pages_manifest.json").read_text(encoding="utf-8"))
    crops = json.loads((root / "data/gt/formula_manifest.json").read_text(encoding="utf-8"))
    page_ids = {p["page_id"] for p in pages}
    assert all(c["page_id"] in page_ids for c in crops)
    assert len(pages) == 32 and len(crops) >= 400
