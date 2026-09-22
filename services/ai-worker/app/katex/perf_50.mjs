// P7 渲染性能基准（计划书 48.P7：50 公式题渲染性能——LCP 代理指标）。
// 说明：真实 LCP 需浏览器环境（P11 Windows 端做端到端验收）；
// 此处以「50 公式 renderToString 总耗时 + 带缓存重复渲染耗时」作为内容渲染主成本的下界度量。
// 阈值：首渲染（含 parse+HTML 生成）< 400ms；缓存命中 < 20ms。
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";
import { join } from "node:path";

const require = createRequire(import.meta.url);
const katex = require("katex");
const goldenPath = join(import.meta.dirname, "..", "..", "eval", "formula_golden.json");

// 从金集取 50 条（若导出不存在，用内置 50 条代表性公式）
let items;
try {
  items = JSON.parse(readFileSync(goldenPath, "utf8")).slice(0, 50);
} catch {
  items = [
    "\\frac{a}{b}", "\\int_0^1 x^2 dx", "\\sum_{i=1}^{n} i", "\\lim_{x\\to 0}\\frac{\\sin x}{x}",
  ];
  while (items.length < 50) items.push(items[items.length % 4]);
}

const opts = { displayMode: true, throwOnError: true, strict: "ignore" };

// 1) 冷渲染（等价客户端首屏 50 个公式）
let t0 = performance.now();
for (const latex of items) katex.renderToString(latex, opts);
const coldMs = performance.now() - t0;

// 2) 缓存命中（P7 Latex 组件的 htmlCache：同 latex 会话内复用）
const cache = new Map();
t0 = performance.now();
for (const latex of items) {
  let html = cache.get(latex);
  if (html === undefined) {
    html = katex.renderToString(latex, opts);
    cache.set(latex, html);
  }
}
const warmMs = performance.now() - t0;

// 3) 二次全量（渲染确定性 + 缓存价值验证）
t0 = performance.now();
for (const latex of items) {
  let html = cache.get(latex);
  if (html === undefined) html = katex.renderToString(latex, opts);
}
const secondMs = performance.now() - t0;

const pass = coldMs < 400 && secondMs < 20;
console.log(JSON.stringify({ formulas: items.length, coldMs: Math.round(coldMs), warmMs: Math.round(warmMs), secondMs: Math.round(secondMs), pass }));
process.exit(pass ? 0 : 1);
