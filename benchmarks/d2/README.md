# D2 Benchmark：OCR / 版面 / 公式识别评测

计划书第 45 章 + 第 54 章 D2 的执行工程。**评测工具，不是 Phase 2 业务实现。**
结论与全部指标见 `docs/evaluation/D2_OCR_FORMULA_EVALUATION.md` 与 ADR-0002。

## 结构

```
benchmarks/d2/
├── data/
│   ├── *.pdf            # 原始真题 PDF（仅内部评测用，git 忽略；来源见下）
│   ├── ref_*_solutions.pdf # 配套解析 PDF（题号-答案锚，同上不入库）
│   ├── pages/           # 渲染页面 PNG（200 DPI，32 页，入库=版面/文本依据）
│   ├── formulas/        # 自动切出的公式区域 PNG（465 张，300 DPI，入库=GT 载体）
│   └── gt/
│       ├── pages_manifest.json / formula_manifest.json   # 页面/区域清单（bbox）
│       ├── formula_context.json   # 每个区域的文本层上下文锚
│       ├── text/        # 文本 GT（数字页=PDF文本层；扫描 p1=人工核验转写）
│       ├── layout/layout_gt.json  # 版面 GT（题号起点/图表计数）
│       ├── gt_formulas.json       # 公式 GT（49 接受 + 9 冲突剔除，含证据链）
│       ├── gt_formulas_draft.json # GT 裁决过程留痕（含作废批次与原因）
│       └── sheets/ strips/        # 标注辅助拼贴（过程产物）
├── scripts/
│   ├── render_pages.py       # PDF→PNG + 矢量聚类公式区域检测
│   ├── gt_context.py / gt_stage.py / gt_strips.py / make_sheets.py  # GT 工具
│   ├── gt_text_layout.py     # 文本/版面 GT 生成
│   ├── evaluate.py           # 全指标（CER/覆盖/题号/公式/捕获/KaTeX 输入）
│   ├── synthesize_crop_preds.py  # 页级块→裁剪预测合成（管线口径）
│   └── katex_check.mjs (+ katex_env/)  # KaTeX 渲染检查（node，npm i katex）
├── engines/
│   ├── paddle/   # PaddleOCR 3.7 + paddlepaddle-gpu 3.3.1（cu126 显式索引）
│   ├── torch/    # surya-ocr 0.17.1 + torch cu126（亦作 Paddle 的 CUDA DLL 源）
│   └── rapidocr/ # rapidocr-onnxruntime（CPU）
│   各自 run_*.py 直接 uv run 执行
├── results/      # 机器可读评测结果（入库）
└── tests/        # 脚本自测（pytest 12 项）
```

## 样本来源（PDF 需自行获取后放入 data/，文件名如下）

- 数学：2022 数一/数二、2023 数一/数三（文字版，公式为矢量绘图）→ `math_2022_m1.pdf` 等
- 408：2015/2017 文字版、2021 扫描版 → `cs408_2015.pdf` 等
- 解析（可选，作 GT 答案锚）：`ref_2022_m1_solutions.pdf` 等
- 配置在 `scripts/render_pages.py` 的 `BENCH` 表中。

## 复现步骤

```bash
cd benchmarks/d2 && uv sync && uv run pytest -q       # 自测
uv run python scripts/render_pages.py                 # 切图（需 PDF）
uv run python scripts/gt_context.py && uv run python scripts/gt_text_layout.py
# 引擎（首次运行自动下载模型）：
cd engines/paddle && uv sync && uv run python run_paddle.py --device gpu
uv run python run_paddle_formula.py --device gpu
cd ../torch && uv sync && uv run python run_surya.py
cd ../rapidocr && uv sync && uv run python run_rapidocr.py
# 评分：
cd ../.. && uv run python scripts/synthesize_crop_preds.py paddle
uv run python scripts/synthesize_crop_preds.py surya
uv run python scripts/evaluate.py paddle paddle_page surya surya_page rapidocr
node scripts/katex_env/katex_check.mjs results/evaluation/katex_input.json
```

## GT 制作协议（摘要）

三级：无偏短 prompt VLM 逐张转写（GLM-4.5V；图片经 ASCII 路径 staging——本会话
CDN 对中文路径对象键有碰撞 bug，直接上传会返回错图）→ 多源交叉印证（引擎互证/
相邻裁剪互证/解析答案锚）→ 冲突即剔除。详见评测报告 §2。
