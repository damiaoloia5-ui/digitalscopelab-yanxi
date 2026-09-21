// KaTeX 渲染校验（计划书 15.1：结构校验 —— 服务端可渲染性）。
// 用法：node check.mjs <json文件路径>
// 输入 JSON：[{id, latex}, ...]；输出 JSON：{results:[{id, ok, error}], ok, total}
import { readFileSync } from "node:fs";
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
  try {
    katex.renderToString(it.latex, { displayMode: true, throwOnError: true, strict: "ignore" });
  } catch (e) {
    pass = false;
    err = String(e && e.message ? e.message : e).slice(0, 200);
  }
  if (pass) ok += 1;
  results.push({ id: it.id, ok: pass, error: err });
}
console.log(JSON.stringify({ results, ok, total: results.length }));
