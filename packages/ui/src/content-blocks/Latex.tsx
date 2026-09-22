'use client';

import katex from 'katex';
import { FormulaZoom } from './FormulaZoom';

/** KaTeX 渲染结果缓存（P7 渲染性能：同 latex 复用 HTML，避免重复 parse；上限防膨胀）。 */
const htmlCache = new Map<string, string>();
const CACHE_LIMIT = 2000;

function renderCached(latex: string): string {
  const hit = htmlCache.get(latex);
  if (hit !== undefined) return hit;
  let html: string;
  try {
    html = katex.renderToString(latex, { displayMode: true, throwOnError: true, strict: 'ignore' });
  } catch {
    html = `<code>${latex.replace(/</g, '&lt;')}</code>`;
  }
  if (htmlCache.size >= CACHE_LIMIT) {
    // 简单 FIFO 淘汰：会话内公式量有限，足够
    const first = htmlCache.keys().next().value;
    if (first !== undefined) htmlCache.delete(first);
  }
  htmlCache.set(latex, html);
  return html;
}

/**
 * KaTeX 客户端渲染（计划书 15.1：前端 KaTeX 主渲染）。渲染失败保留原文，不抛错。
 * P7：点击放大（FormulaZoom）；fallbackUrl 存在时以原图为主展示（15.4 红线——SUSPECT/FAILED 不硬转文本）。
 */
export function Latex({ latex, fallbackUrl }: { latex: string; fallbackUrl?: string }) {
  if (fallbackUrl) {
    return (
      <FormulaZoom>
        <img
          className="yx-latex-fallback"
          src={fallbackUrl}
          alt="公式原图（识别未通过校验，按原样展示）"
          style={{ maxWidth: '100%', background: '#fff', borderRadius: 4, padding: '2px 6px' }}
        />
      </FormulaZoom>
    );
  }
  const html = renderCached(latex);
  return (
    <FormulaZoom>
      {/* katex 输出为其自家白名单 HTML，可安全注入 */}
      <span className="yx-latex" dangerouslySetInnerHTML={{ __html: html }} />
    </FormulaZoom>
  );
}
