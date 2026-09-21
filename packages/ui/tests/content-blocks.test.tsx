import { describe, expect, it } from 'vitest';
import { renderToString } from 'react-dom/server';
import { BlockRenderer } from '../src/content-blocks/BlockRenderer';
import { Latex } from '../src/content-blocks/Latex';
import type { ContentBlock } from '../src/content-blocks';

describe('ContentBlock 统一渲染器', () => {
  it('六类块全渲染不丢内容', () => {
    const blocks: ContentBlock[] = [
      { type: 'text', text: '已知函数满足' },
      { type: 'latex', latex: '\\frac{1}{2}' },
      { type: 'image', storageKey: 'q/1.png', alt: '图' },
      { type: 'table', header: ['x', 'y'], rows: [['1', '2']] },
      { type: 'code', lang: 'c', code: 'int main(){}' },
      { type: 'group', blocks: [{ type: 'text', text: '组内' }] },
    ];
    const html = renderToString(<BlockRenderer blocks={blocks} />);
    expect(html).toContain('已知函数满足');
    expect(html).toContain('katex');
    expect(html).toContain('q/1.png');
    expect(html).toContain('<table');
    expect(html).toContain('int main()');
    expect(html).toContain('组内');
  });

  it('KaTeX 失败降级为原文不抛错', () => {
    const html = renderToString(<Latex latex="\\frac{" />);
    expect(html).toContain('\\frac{');
  });

  it('图片经 resolveImageUrl 注入签名 URL', () => {
    const html = renderToString(
      <BlockRenderer
        blocks={[{ type: 'image', storageKey: 'k1' }]}
        config={{ resolveImageUrl: (k) => `http://sig/${k}?token=1` }}
      />,
    );
    expect(html).toContain('http://sig/k1?token=1');
  });
});
