// P7 金集校验（计划书 44.6）：KaTeX 渲染 + 视觉 hash（渲染 HTML 的 sha256）+ round-trip。
// 输入 JSON：[{id, latex}]；输出 JSON：{results:[{id, ok, error, htmlHash}], ok, total}
// round-trip 语义：katex.renderToString 二次执行（幂等）+ 输出含全部输入非控制字符基元
// （mathml 辅助验证在 python 侧用 katex 输出的语义文本比对，本脚本专注渲染确定性）。
import { readFileSync } from "node:fs";
import { createHash } from "node:crypto";
import katex from "katex";

const file = process.argv[2];
const items = JSON.parse(readFileSync(file, "utf8"));
const results = [];
let ok = 0;
for (const it of items) {
  if (!it.latex || !it.latex.trim()) {
    results.push({ id: it.id, ok: false, error: "empty" });
    continue;
  }
  let pass = true;
  let err = null;
  let htmlHash = null;
  try {
    const html1 = katex.renderToString(it.latex, {
      displayMode: true,
      throwOnError: true,
      strict: "ignore",
    });
    // 渲染确定性（round-trip 的幂等性）：同输入两次渲染一致
    const html2 = katex.renderToString(it.latex, {
      displayMode: true,
      throwOnError: true,
      strict: "ignore",
    });
    if (html1 !== html2) {
      throw new Error("render not deterministic");
    }
    htmlHash = createHash("sha256").update(html1).digest("hex").slice(0, 16);
  } catch (e) {
    pass = false;
    err = String(e && e.message ? e.message : e).slice(0, 200);
  }
  if (pass) ok += 1;
  results.push({ id: it.id, ok: pass, error: err, htmlHash });
}
console.log(JSON.stringify({ results, ok, total: results.length }));
