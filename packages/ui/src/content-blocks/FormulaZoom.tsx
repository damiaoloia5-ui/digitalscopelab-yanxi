'use client';

import { useEffect, useState } from 'react';

/**
 * P7 公式/原图点击放大（计划书 48.P7：点击放大 + 移动端缩放）。
 * 全屏遮罩 + 滚轮缩放 + ESC/点击背景关闭；内容不限宽（overflow auto）。
 */
export function FormulaZoom({ children }: { children: React.ReactNode }) {
  const [zoom, setZoom] = useState(false);
  const [scale, setScale] = useState(1);

  useEffect(() => {
    if (!zoom) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setZoom(false);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [zoom]);

  return (
    <>
      <span
        className="yx-zoomable"
        title="点击放大"
        role="button"
        tabIndex={0}
        onClick={() => {
          setZoom(true);
          setScale(1);
        }}
        onKeyDown={(e) => {
          if (e.key === 'Enter' || e.key === ' ') setZoom(true);
        }}
        style={{ cursor: 'zoom-in' }}
      >
        {children}
      </span>
      {zoom && (
        <div
          className="yx-zoom-overlay"
          role="dialog"
          aria-label="放大查看"
          onClick={() => setZoom(false)}
          onWheel={(e) => {
            e.preventDefault();
            setScale((s) => Math.min(4, Math.max(0.5, s + (e.deltaY < 0 ? 0.2 : -0.2))));
          }}
          style={{
            position: 'fixed',
            inset: 0,
            background: 'rgba(0,0,0,0.72)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 1000,
            overflow: 'auto',
          }}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            style={{ transform: `scale(${scale})`, transformOrigin: 'center', transition: 'transform 0.08s' }}
          >
            {children}
          </div>
          <span
            style={{ position: 'fixed', top: 12, right: 16, color: '#fff', fontSize: 13, userSelect: 'none' }}
            aria-hidden
          >
            滚轮缩放 {Math.round(scale * 100)}% · ESC 关闭
          </span>
        </div>
      )}
    </>
  );
}
