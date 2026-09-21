import katex from 'katex';

/** KaTeX 客户端渲染（计划书 15.1：前端 KaTeX 主渲染）。渲染失败保留原文，不抛错。 */
export function Latex({ latex }: { latex: string }) {
  let html: string;
  try {
    html = katex.renderToString(latex, { displayMode: true, throwOnError: true, strict: 'ignore' });
  } catch {
    html = `<code>${latex.replace(/</g, '&lt;')}</code>`;
  }
  // katex 输出为其自家白名单 HTML，可安全注入
  return <span className="yx-latex" dangerouslySetInnerHTML={{ __html: html }} />;
}
