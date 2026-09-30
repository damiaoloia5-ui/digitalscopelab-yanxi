'use client';

/**
 * 骨架屏（W4）：内容加载态的脉冲占位——替代"转圈+文字"，观感对齐 App 端 Skeleton。
 */

export function Skeleton({ w, h = 14, style }: { w?: number | string; h?: number; style?: React.CSSProperties }) {
  return <span className="yx-skeleton" style={{ width: w ?? '100%', height: h, ...style }} aria-hidden />;
}

/** 卡片骨架：标题行 + N 行内容占位。 */
export function CardSkeleton({ lines = 3, style }: { lines?: number; style?: React.CSSProperties }) {
  return (
    <div className="yx-card yx-card-pad" style={style} aria-busy="true" aria-label="加载中">
      <div style={{ display: 'grid', gap: 10 }}>
        {Array.from({ length: lines }).map((_, i) => (
          <Skeleton key={i} w={i === lines - 1 ? '62%' : '100%'} h={i === 0 ? 18 : 13} />
        ))}
      </div>
    </div>
  );
}

/** 列表行骨架：M 行（头像块+两段文字）。 */
export function RowSkeleton({ rows = 4, style }: { rows?: number; style?: React.CSSProperties }) {
  return (
    <div className="yx-card yx-card-pad" style={style} aria-busy="true" aria-label="加载中">
      <div style={{ display: 'grid', gap: 14 }}>
        {Array.from({ length: rows }).map((_, i) => (
          <div key={i} style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
            <Skeleton w={38} h={38} style={{ borderRadius: 10, flexShrink: 0 }} />
            <div style={{ flex: 1, display: 'grid', gap: 6 }}>
              <Skeleton w={`${88 - i * 9}%`} h={13} />
              <Skeleton w="44%" h={11} />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
