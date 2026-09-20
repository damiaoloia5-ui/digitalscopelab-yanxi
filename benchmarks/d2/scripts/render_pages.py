"""页面渲染与公式区域探测切图（D2 基准数据准备）。

- PDF → 200 DPI PNG（评测页面）
- 数学页：真题 PDF 的公式以矢量绘图排版（文本层缺失数学）——按绘图 bbox 近邻
  聚类探测公式区域，高倍渲染切图，导出清单待人工标注 LaTeX GT。
"""

from __future__ import annotations

import json
from pathlib import Path

import pymupdf

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "data"
PAGES = DATA / "pages"
FORMULAS = DATA / "formulas"
GT = DATA / "gt"

DPI = 200
PAD = 4
MIN_CLUSTER_AREA = 60  # PDF 坐标系（pt²）

# 基准页面清单（文件, 起始页, 页数, 类型, 标签）
BENCH = [
    ("math_2022_m1.pdf", 1, 5, "text", "math2m1"),
    ("math_2022_m2.pdf", 1, 5, "text", "math2m2"),
    ("math_2023_m1.pdf", 1, 5, "text", "math3m1"),
    ("math_2023_m3.pdf", 1, 5, "text", "math3m3"),
    ("cs408_2015.pdf", 1, 6, "text", "cs408t15"),
    ("cs408_2017.pdf", 1, 3, "text", "cs408t17"),
    ("cs408_2021.pdf", 1, 3, "scan", "cs408s21"),
]


def cluster_drawings(drawings: list[dict]) -> list[tuple[float, float, float, float]]:
    """绘图 bbox 近邻聚类：水平/垂直距离小于阈值即并入同一公式区域。"""
    boxes = []
    for dr in drawings:
        r = dr["rect"]
        if r.width < 0.5 and r.height < 0.5:
            continue
        boxes.append([r.x0, r.y0, r.x1, r.y1])

    DX, DY = 14, 4  # pt
    changed = True
    while changed and len(boxes) > 1:
        changed = False
        out: list[list[float]] = []
        for b in sorted(boxes, key=lambda t: (t[1], t[0])):
            merged = False
            for m in out:
                if (
                    b[0] < m[2] + DX
                    and m[0] < b[2] + DX
                    and b[1] < m[3] + DY
                    and m[1] < b[3] + DY
                ):
                    m[0] = min(m[0], b[0])
                    m[1] = min(m[1], b[1])
                    m[2] = max(m[2], b[2])
                    m[3] = max(m[3], b[3])
                    merged = True
                    changed = True
                    break
            if not merged:
                out.append(b)
        boxes = out
    return [tuple(b) for b in boxes if (b[2] - b[0]) * (b[3] - b[1]) >= MIN_CLUSTER_AREA]


def main() -> None:
    PAGES.mkdir(parents=True, exist_ok=True)
    FORMULAS.mkdir(parents=True, exist_ok=True)
    GT.mkdir(parents=True, exist_ok=True)

    manifest: list[dict] = []
    formula_manifest: list[dict] = []
    zoom = DPI / 72

    for fname, start, count, kind, tag in BENCH:
        path = DATA / fname
        if not path.exists():
            print(f"!! 缺文件 {fname}，跳过")
            continue
        doc = pymupdf.open(path)
        for i in range(start - 1, min(start - 1 + count, len(doc))):
            page = doc[i]
            page_id = f"{tag}_p{i + 1}"
            pix = page.get_pixmap(matrix=pymupdf.Matrix(zoom, zoom))
            pix.save(PAGES / f"{page_id}.png")
            entry = {"page_id": page_id, "source": fname, "page_no": i + 1, "kind": kind, "dpi": DPI}
            if kind == "text":
                entry["pdf_text"] = page.get_text("text")
            manifest.append(entry)

            if kind == "text" and fname.startswith("math"):
                regions = cluster_drawings(page.get_drawings())
                for j, (x0, y0, x1, y1) in enumerate(regions, 1):
                    clip = pymupdf.Rect(x0 - PAD, y0 - PAD, x1 + PAD, y1 + PAD)
                    fpix = page.get_pixmap(matrix=pymupdf.Matrix(300 / 72, 300 / 72), clip=clip)
                    fid = f"{page_id}_f{j:02d}"
                    fpix.save(FORMULAS / f"{fid}.png")
                    formula_manifest.append(
                        {
                            "formula_id": fid,
                            "page_id": page_id,
                            "bbox_pdf": [round(v, 1) for v in (x0, y0, x1, y1)],
                            "w_px": fpix.width,
                            "h_px": fpix.height,
                        }
                    )
        doc.close()

    (GT / "pages_manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=1), encoding="utf-8"
    )
    (GT / "formula_manifest.json").write_text(
        json.dumps(formula_manifest, ensure_ascii=False, indent=1), encoding="utf-8"
    )
    print(f"页面 {len(manifest)} 张 → {PAGES}")
    print(f"公式候选区域 {len(formula_manifest)} 个 → {FORMULAS}")


if __name__ == "__main__":
    main()
