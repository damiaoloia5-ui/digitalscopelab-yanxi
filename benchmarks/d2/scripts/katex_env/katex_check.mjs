// D2: KaTeX server-side renderability check for engine LaTeX outputs.
// Usage: node katex_check.mjs <json-file-with-latex-array>...
// Each input JSON: [{id, latex}, ...]  → prints summary + writes results/evaluation/katex_<name>.json
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import katex from "katex";

const outDir = new URL("../results/evaluation/", import.meta.url);
mkdirSync(outDir, { recursive: true });

for (const file of process.argv.slice(2)) {
  const items = JSON.parse(readFileSync(file, "utf8"));
  const name = file.split(/[\\/]/).pop().replace(/\.json$/, "");
  const rows = [];
  let ok = 0;
  for (const it of items) {
    if (!it.latex || it.latex === "NOT_FORMULA" || it.latex.startsWith("__ERROR__")) continue;
    let pass = true;
    let err = null;
    try {
      katex.renderToString(it.latex, {
        displayMode: true,
        throwOnError: true,
        strict: "ignore",
        trust: false,
      });
    } catch (e) {
      pass = false;
      err = String(e && e.message ? e.message : e).slice(0, 160);
    }
    if (pass) ok += 1;
    rows.push({ id: it.id, latex: it.latex.slice(0, 200), katex_ok: pass, err });
  }
  const summary = { file: name, total: rows.length, katex_ok: ok, rate: +(ok / (rows.length || 1)).toFixed(4) };
  writeFileSync(
    new URL(`katex_${name}.json`, outDir),
    JSON.stringify({ summary, rows }, null, 1),
    "utf8",
  );
  console.log(JSON.stringify(summary));
}
