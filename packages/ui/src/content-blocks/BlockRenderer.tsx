import { type ContentBlock, type RenderConfig } from './index';
import { Latex } from './Latex';

/**
 * Content Block 渲染器（指令 §9）：text/latex/image/table/code/group 全覆盖。
 * 图片经 resolveImageUrl 注入签名 URL；未知类型保守渲染为原文 JSON（不丢内容）。
 */
export function BlockRenderer({ blocks, config }: { blocks: ContentBlock[]; config?: RenderConfig }) {
  return (
    <div
      className="yx-blocks"
      style={{
        fontSize: config?.fontSize ? `${config.fontSize}px` : undefined,
        lineHeight: config?.lineHeight,
      }}
    >
      {blocks.map((b, i) => (
        <BlockView key={i} block={b} config={config} />
      ))}
    </div>
  );
}

function BlockView({ block, config }: { block: ContentBlock; config?: RenderConfig }) {
  switch (block.type) {
    case 'text':
      return <p className="yx-block yx-text">{block.text}</p>;
    case 'latex':
      return (
        <div className="yx-block yx-latex-block">
          <Latex
            latex={block.latex}
            fallbackUrl={
              block.fallbackFormulaId != null && config?.formulaImageUrls
                ? config.formulaImageUrls[block.fallbackFormulaId]
                : undefined
            }
          />
        </div>
      );
    case 'image':
      return (
        <div className="yx-block yx-image">
          <img
            src={config?.resolveImageUrl ? config.resolveImageUrl(block.storageKey) : block.storageKey}
            alt={block.alt ?? ''}
            width={block.width}
            height={block.height}
          />
        </div>
      );
    case 'table':
      return (
        <table className="yx-block yx-table">
          <thead>
            <tr>
              {block.header.map((h, i) => (
                <th key={i}>{h}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {block.rows.map((row, i) => (
              <tr key={i}>
                {row.map((c, j) => (
                  <td key={j}>{c}</td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      );
    case 'code':
      return (
        <pre className="yx-block yx-code" data-lang={block.lang ?? ''}>
          <code>{block.code}</code>
        </pre>
      );
    case 'group':
      return (
        <div className="yx-block yx-group">
          <BlockRenderer blocks={block.blocks} config={config} />
        </div>
      );
    default:
      // 未知块：保守展示原文（不丢内容红线）
      return <pre className="yx-block yx-unknown">{JSON.stringify(block, null, 2)}</pre>;
  }
}
