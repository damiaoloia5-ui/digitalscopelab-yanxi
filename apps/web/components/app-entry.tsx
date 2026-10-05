'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { QRCodeSVG } from 'qrcode.react';
import { IconArrowRight, IconPhone } from './icons';

/**
 * 手机端 App 下载入口（可发现性提升）：
 * - 导航常驻按钮 → /app 下载页；
 * - 桌面端悬停弹出二维码引导（扫码即在手机打开下载页；触屏/窄屏不弹，点击直达）；
 * - 二维码指 /app 而非 APK 直链——手机上先看到版本信息与安装步骤。
 */
export function AppDownloadNavButton() {
  const [origin, setOrigin] = useState('');
  useEffect(() => setOrigin(window.location.origin), []);
  return (
    <span className="yx-app-nav">
      <Link href="/app" className="yx-btn yx-btn-ghost yx-btn-sm" aria-label="手机端 App 下载">
        <IconPhone size={15} />
        <span className="lbl">App 下载</span>
      </Link>
      <span className="yx-app-pop" aria-hidden>
        <span className="qr">
          {origin ? <QRCodeSVG value={`${origin}/app`} size={92} level="M" /> : null}
        </span>
        <b>研析 · 手机版</b>
        <span className="tip">扫码用手机打开下载页</span>
      </span>
    </span>
  );
}

/** 落地页「手机端 App」推广卡：二维码 + 卖点 + 下载 CTA。 */
export function AppPromoCard() {
  const [origin, setOrigin] = useState('');
  useEffect(() => setOrigin(window.location.origin), []);
  return (
    <div className="yx-card yx-app-promo">
      <div className="qr-side">
        <span className="qr">
          {origin ? <QRCodeSVG value={`${origin}/app`} size={118} level="M" /> : null}
        </span>
        <span className="qr-tip">扫码用手机打开下载页</span>
      </div>
      <div className="body">
        <h3>装进口袋的研析</h3>
        <p className="desc">
          手机 App 与网页端同一账号、同一份学习数据——通勤、排队、睡前的碎片时间都能刷真题。
          错题本、SM-2 间隔复习、公式渲染全部内建；离线答题数据不丢失，回到电脑自动同步。
        </p>
        <div className="cta">
          <Link href="/app" className="yx-btn yx-btn-primary">
            下载手机 App
            <IconArrowRight size={15} />
          </Link>
          <span className="note">Android 版 · iPhone 可直接用网页版</span>
        </div>
      </div>
    </div>
  );
}
