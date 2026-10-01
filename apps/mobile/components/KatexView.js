/**
 * KatexView：contentBlocks → KaTeX WebView 渲染（公式保真红线）。
 * - text/latex/image/table/group 全覆盖，未知类型保守渲染 JSON（不丢内容）；
 * - latex 优先 KaTeX 渲染，CDN 失败时降级显示 LaTeX 源码（内容仍在）；
 * - image 走 /api/v1/content-images/** 公开流式端点（预签名 host 是内网段不可达）；
 * - 高度自适应：WebView ResizeObserver → postMessage → RN setState。
 */
import { useEffect, useMemo, useRef, useState } from "react";
import { WebView } from "react-native-webview";
import { C } from "../theme";
import { getBase } from "../api";

const KATEX_VER = "0.16.11";
const CDN = `https://cdn.jsdelivr.net/npm/katex@${KATEX_VER}/dist`;

export function escapeHtml(t) {
  return String(t ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

/** contentBlocks → HTML 片段（与 web BlockRenderer 同构）。 */
export function blocksToHtml(blocks, { base = "", formulaUrls = {} } = {}) {
  const esc = escapeHtml;
  const one = (b) => {
    if (!b || typeof b !== "object") return "";
    switch (b.type) {
      case "text":
        return `<p class="bt">${esc(b.text)}</p>`;
      case "latex": {
        // 公式保真截图（采集管线存的原图）优先于 KaTeX 重排
        const fu = b.fallbackFormulaId != null ? formulaUrls[b.fallbackFormulaId] : null;
        if (fu) return `<p class="fx"><img src="${esc(fu)}" alt="公式"/></p>`;
        return `<p class="fx">\\(${esc(b.latex)}\\)</p>`;
      }
      case "image":
        if (!b.storageKey) return "";
        return `<p class="fx"><img src="${esc(base)}/api/v1/content-images/${esc(b.storageKey)}" alt="${esc(b.alt ?? "")}"/></p>`;
      case "table":
        return `<table class="tb"><thead><tr>${(b.header ?? []).map((h) => `<th>${esc(h)}</th>`).join("")}</tr></thead>`
          + `<tbody>${(b.rows ?? []).map((r) => `<tr>${(r ?? []).map((c) => `<td>${esc(c)}</td>`).join("")}</tr>`).join("")}</tbody></table>`;
      case "group":
        return (b.blocks ?? []).map(one).join("");
      default:
        return `<p class="bt raw">${esc(JSON.stringify(b))}</p>`;
    }
  };
  return (blocks ?? []).map(one).join("");
}

const HTML_SHELL = (bodyHtml, fontSize, lineHeight, dark) => `<!doctype html><html><head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=2, user-scalable=no">
<link rel="stylesheet" href="${CDN}/katex.min.css">
<script src="${CDN}/katex.min.js"></script>
<script src="${CDN}/contrib/auto-render.min.js"></script>
<style>
  html,body { margin:0; padding:0; background:transparent;
    -webkit-text-size-adjust:100%; }
  body { font-family: -apple-system, "PingFang SC", "Noto Sans SC", sans-serif;
    color: ${dark ? "#E9E6DC" : C.ink}; font-size: ${fontSize}px; line-height: ${lineHeight};
    word-break: break-word; padding: 2px 0; }
  p.bt { margin: 0 0 .55em; }
  p.raw { opacity:.55; font-size:.85em; }
  p.fx { margin: .3em 0; text-align: center; overflow-x: auto; }
  img { max-width: 100%; border-radius: 6px; }
  .tb { border-collapse: collapse; margin: .5em 0; width: 100%; }
  .tb th,.tb td { border: 1px solid rgba(120,120,120,.35); padding: 4px 8px; font-size: .92em; }
  .katex { font-size: 1.08em; }
  .katex-display { margin: .4em 0; }
</style></head><body>${bodyHtml}
<script>
(function(){
  function post(){
    var h = Math.max(document.body.scrollHeight, document.documentElement.scrollHeight);
    window.ReactNativeWebView.postMessage(JSON.stringify({ t: "h", h: h }));
  }
  function render(){
    if (window.renderMathInElement) {
      try {
        renderMathInElement(document.body, {
          delimiters: [
            { left: "\\\\[", right: "\\\\]", display: true },
            { left: "\\\\(", right: "\\\\)", display: false },
            { left: "$$", right: "$$", display: true },
          ],
          throwOnError: false,
        });
      } catch (e) {}
    }
    post(); setTimeout(post, 150); setTimeout(post, 500); setTimeout(post, 1200);
  }
  if (document.readyState === "complete") render();
  else window.addEventListener("load", render);
  window.addEventListener("error", function(){ post(); }, true);
  if (window.ResizeObserver) new ResizeObserver(post).observe(document.body);
})();
</script></body></html>`;

/** blocks 渲染容器（高度自适应；WebView JS 必须开着——postMessage 依赖它）。 */
export function KatexView({ blocks, formulaUrls = {}, fontSize = 15.5, lineHeight = 1.75, style, onReady }) {
  const [base, setBase] = useState(global.__base || "");
  const [height, setHeight] = useState(40);
  useEffect(() => {
    if (!global.__base) getBase().then((b) => setBase(b));
  }, []);
  const html = useMemo(
    () => HTML_SHELL(blocksToHtml(blocks, { base, formulaUrls }), fontSize, lineHeight, false),
    [blocks, base, formulaUrls, fontSize, lineHeight],
  );
  return (
    <WebView
      originWhitelist={["*"]}
      source={{ html, baseUrl: base || "about:blank" }}
      style={[{ height, backgroundColor: "transparent" }, style]}
      javaScriptEnabled
      domStorageEnabled={false}
      scalesPageToFit={false}
      setSupportMultipleWindows={false}
      pointerEvents="none"
      nestedScrollEnabled={false}
      onLoadEnd={() => onReady?.()}
      onMessage={(e) => {
        try {
          const m = JSON.parse(e.nativeEvent.data);
          if (m.t === "h" && m.h > 0 && Math.abs(m.h - height) > 1) setHeight(m.h);
        } catch {}
      }}
      renderLoading={null}
      startInLoadingState={false}
    />
  );
}

/* ---------- D4：客观题整题合并渲染 ---------- */

/** 题干 + 选项 HTML（复刻 RN 侧 option/optionKey/optionPicked 样式）。 */
function questionHtml(blocks, options, answer, base, formulaUrls, fontSize, lineHeight) {
  const esc = escapeHtml;
  const opts = (options ?? [])
    .map(
      (o) =>
        `<div class="opt${o.key === answer ? " picked" : ""}" data-key="${esc(o.key)}">`
        + `<span class="ok">${esc(o.key)}</span>`
        + `<div class="ob">${blocksToHtml(o.blocks ?? [], { base, formulaUrls })}</div>`
        + `</div>`,
    )
    .join("");
  return (
    blocksToHtml(blocks, { base, formulaUrls })
    + (opts ? `<div class="opts">${opts}</div>` : "")
  );
}

const QUESTION_SHELL = (bodyHtml, fontSize, lineHeight) => `<!doctype html><html><head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=2, user-scalable=no">
<link rel="stylesheet" href="${CDN}/katex.min.css">
<script src="${CDN}/katex.min.js"></script>
<script src="${CDN}/contrib/auto-render.min.js"></script>
<style>
  html,body { margin:0; padding:0; background:transparent;
    -webkit-text-size-adjust:100%; }
  body { font-family: -apple-system, "PingFang SC", "Noto Sans SC", sans-serif;
    color: ${C.ink}; font-size: ${fontSize}px; line-height: ${lineHeight};
    word-break: break-word; padding: 2px 0; }
  p.bt { margin: 0 0 .55em; }
  p.raw { opacity:.55; font-size:.85em; }
  p.fx { margin: .3em 0; text-align: center; overflow-x: auto; }
  img { max-width: 100%; border-radius: 6px; }
  .tb { border-collapse: collapse; margin: .5em 0; width: 100%; }
  .tb th,.tb td { border: 1px solid rgba(120,120,120,.35); padding: 4px 8px; font-size: .92em; }
  .katex { font-size: 1.08em; }
  .katex-display { margin: .4em 0; }
  .opts { margin-top: 10px; }
  .opt { display:flex; gap:10px; align-items:center; border:1.5px solid ${C.line};
    border-radius:12px; padding:12px; background:${C.bgCard}; margin:0 0 8px;
    -webkit-tap-highlight-color: transparent; }
  .opt:active { opacity:.82; }
  .opt.picked { border-color:${C.primary}; background:${C.primarySoft}; }
  .ok { flex:0 0 26px; width:26px; height:26px; border-radius:13px; border:1.5px solid ${C.line};
    display:flex; align-items:center; justify-content:center; font-weight:700;
    font-size:13px; color:${C.inkSoft}; background:${C.bgCard}; }
  .opt.picked .ok { background:${C.primary}; border-color:${C.primary}; color:#FFFDF8; }
  .ob { flex:1; font-size: .94em; }
</style></head><body>${bodyHtml}
<script>
(function(){
  function post(){
    var h = Math.max(document.body.scrollHeight, document.documentElement.scrollHeight);
    window.ReactNativeWebView.postMessage(JSON.stringify({ t: "h", h: h }));
  }
  window.__setPick = function(k){
    var os = document.querySelectorAll(".opt");
    for (var i = 0; i < os.length; i++) os[i].classList.toggle("picked", os[i].getAttribute("data-key") === k);
  };
  document.addEventListener("click", function(e){
    var el = e.target && e.target.closest ? e.target.closest(".opt") : null;
    if (el) window.ReactNativeWebView.postMessage(JSON.stringify({ t: "pick", key: el.getAttribute("data-key") }));
  });
  function render(){
    if (window.renderMathInElement) {
      try {
        renderMathInElement(document.body, {
          delimiters: [
            { left: "\\\\[", right: "\\\\]", display: true },
            { left: "\\\\(", right: "\\\\)", display: false },
            { left: "$$", right: "$$", display: true },
          ],
          throwOnError: false,
        });
      } catch (e) {}
    }
    post(); setTimeout(post, 150); setTimeout(post, 500); setTimeout(post, 1200);
  }
  if (document.readyState === "complete") render();
  else window.addEventListener("load", render);
  window.addEventListener("error", function(){ post(); }, true);
  if (window.ResizeObserver) new ResizeObserver(post).observe(document.body);
})();
</script></body></html>`;

/**
 * 客观题整题渲染（D4）：题干 + 全部选项合并进**单个** WebView。
 * 此前题干 1 个 + 每选项各 1 个 WebView，每个都完整加载一遍 KaTeX CSS/JS——
 * 4 选项题 = 5 次重复网络加载与初始化；合并后 1 次。
 * - 选项点击：WebView 内 click → postMessage {t:"pick"} → RN onPick(key)；
 * - 选中态：RN answer 变化 → injectJavaScript 调 __setPick（不重载页面）；
 * - 原卷模式（viewMode=original）不走此组件，保持 RN 原生选项交互。
 */
export function QuestionKatexView({
  blocks,
  options = [],
  formulaUrls = {},
  answer,
  onPick,
  fontSize = 15.5,
  lineHeight = 1.75,
  style,
  onReady,
}) {
  const [base, setBase] = useState(global.__base || "");
  const [height, setHeight] = useState(80);
  const wvRef = useRef(null);
  useEffect(() => {
    if (!global.__base) getBase().then((b) => setBase(b));
  }, []);
  // html 只随题目内容重建（options 传 snapshot 原数组，引用稳定——避免 RN 重渲染触发 WebView 重载）
  const html = useMemo(
    () => QUESTION_SHELL(questionHtml(blocks, options, answer ?? null, base, formulaUrls, fontSize, lineHeight), fontSize, lineHeight),
    [blocks, options, base, formulaUrls, fontSize, lineHeight],
  );
  // 初始 html 已含 answer；此处覆盖交卷后回看/切题恢复等 answer 变更但不换题的场景
  useEffect(() => {
    if (answer == null) return;
    wvRef.current?.injectJavaScript(
      `(function(){try{window.__setPick(${JSON.stringify(answer)})}catch(e){}})();true`,
    );
  }, [answer]);
  return (
    <WebView
      ref={wvRef}
      originWhitelist={["*"]}
      source={{ html, baseUrl: base || "about:blank" }}
      style={[{ height, backgroundColor: "transparent" }, style]}
      javaScriptEnabled
      domStorageEnabled={false}
      scalesPageToFit={false}
      setSupportMultipleWindows={false}
      nestedScrollEnabled={false}
      onLoadEnd={() => {
        if (answer != null) {
          wvRef.current?.injectJavaScript(
            `(function(){try{window.__setPick(${JSON.stringify(answer)})}catch(e){}})();true`,
          );
        }
        onReady?.();
      }}
      onMessage={(e) => {
        try {
          const m = JSON.parse(e.nativeEvent.data);
          if (m.t === "pick" && m.key) onPick?.(m.key);
          else if (m.t === "h" && m.h > 0 && Math.abs(m.h - height) > 1) setHeight(m.h);
        } catch {}
      }}
      renderLoading={null}
      startInLoadingState={false}
    />
  );
}
