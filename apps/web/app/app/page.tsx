'use client';

import { useEffect, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { IconArrowRight, IconPhone } from '../../components/icons';

/**
 * 手机端下载页（APK 侧载分发）：
 * - APK 放 public/download/（不入库，部署时放置；缺文件时提示暂未提供）；
 * - 同网扫码即下（QR 指向当前站点的 APK 直链——局域网/公网都能用）；
 * - 官方应用商店上架前，此页是 Android 用户的主入口。
 */
interface ApkMeta {
  versionName: string;
  versionCode: number;
  sizeBytes: number;
  sha256: string;
  updatedAt: string;
  minAndroid: string;
  notes: string[];
}

export default function AppDownloadPage() {
  const [origin, setOrigin] = useState('');
  const [apkReady, setApkReady] = useState<boolean | null>(null);
  const [meta, setMeta] = useState<ApkMeta | null>(null);
  const apkPath = '/download/yanxi-latest.apk';

  useEffect(() => {
    setOrigin(window.location.origin);
    // HEAD 探测（404=部署包未放置）
    fetch(apkPath, { method: 'HEAD' })
      .then((r) => setApkReady(r.ok))
      .catch(() => setApkReady(false));
    // 版本元数据（大小/日期/更新日志；与 APK 同目录静态 JSON）
    fetch('/download/version.json')
      .then((r) => (r.ok ? r.json() : null))
      .then(setMeta)
      .catch(() => setMeta(null));
  }, []);

  const sizeMb = meta ? (meta.sizeBytes / 1024 / 1024).toFixed(1) : null;

  return (
    <main className="yx-page">
        <div className="yx-container yx-narrow">
          <div className="yx-pagehead">
            <div>
              <h1>手机端 App</h1>
              <p className="desc">真题训练装进口袋——通勤、排队、睡前都能刷。</p>
            </div>
          </div>

          <div className="yx-card yx-card-pad" style={{ display: 'grid', gap: 20 }}>
            <div style={{ display: 'flex', gap: 20, alignItems: 'center', flexWrap: 'wrap' }}>
              <div
                style={{
                  width: 132,
                  height: 132,
                  borderRadius: 16,
                  background: 'var(--yx-color-bg-elevated)',
                  border: '1px solid var(--yx-color-border)',
                  display: 'grid',
                  placeItems: 'center',
                  flexShrink: 0,
                }}
              >
                {origin ? (
                  <QRCodeSVG value={origin + apkPath} size={108} level="M" />
                ) : (
                  <span style={{ fontSize: 12, color: 'var(--yx-color-text-muted)' }}>生成中…</span>
                )}
              </div>
              <div style={{ flex: 1, minWidth: 220, display: 'grid', gap: 10 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                  <span className="tile-icon" style={{ width: 30, height: 30, display: 'grid', placeItems: 'center', borderRadius: 8, background: 'var(--yx-color-primary-subtle)', color: 'var(--yx-color-primary)' }}>
                    <IconPhone size={15} />
                  </span>
                  <b style={{ fontSize: 15 }}>研析 YanXi · Android 版</b>
                  {meta && (
                    <span className="yx-badge is-primary" style={{ fontVariantNumeric: 'tabular-nums' }}>
                      v{meta.versionName}
                    </span>
                  )}
                </div>
                {meta && (
                  <div style={{ display: 'flex', gap: 14, flexWrap: 'wrap', fontSize: 12.5, color: 'var(--yx-color-text-muted)' }}>
                    <span>大小 {sizeMb} MB</span>
                    <span>更新于 {meta.updatedAt}</span>
                    <span>Android {meta.minAndroid}+</span>
                    <span style={{ fontFamily: 'var(--yx-font-mono)' }}>#{meta.sha256}</span>
                  </div>
                )}
                <div style={{ fontSize: 13, color: 'var(--yx-color-text-muted)', lineHeight: 1.7 }}>
                  与网页端同一账号、同一份学习数据——手机上选的科目，电脑打开就是同步的。
                  <br />
                  错题本、SM-2 间隔复习、公式渲染全部内建；离线答题数据不丢失。
                </div>
                {apkReady === null ? (
                  <button className="yx-btn yx-btn-primary" disabled>
                    检查安装包…
                  </button>
                ) : apkReady ? (
                  <a className="yx-btn yx-btn-primary" href={apkPath} download>
                    下载安装包（APK{sizeMb ? ` · ${sizeMb} MB` : ''}）
                    <IconArrowRight size={15} />
                  </a>
                ) : (
                  <div className="yx-alert is-info" style={{ marginBottom: 0 }}>
                    安装包暂未提供——请稍后再来，或联系管理员获取。
                  </div>
                )}
              </div>
            </div>

            {meta && meta.notes?.length > 0 && (
              <div style={{ borderTop: '1px solid var(--yx-color-border)', paddingTop: 14, display: 'grid', gap: 8 }}>
                <b style={{ fontSize: 13.5 }}>本版更新（v{meta.versionName}）</b>
                <ul style={{ fontSize: 13, color: 'var(--yx-color-text-muted)', lineHeight: 1.9, paddingLeft: 18, margin: 0 }}>
                  {meta.notes.map((n, i) => (
                    <li key={i}>{n}</li>
                  ))}
                </ul>
              </div>
            )}

            <div style={{ borderTop: '1px solid var(--yx-color-border)', paddingTop: 16, display: 'grid', gap: 8 }}>
              <b style={{ fontSize: 13.5 }}>安装步骤</b>
              <ol style={{ fontSize: 13, color: 'var(--yx-color-text-muted)', lineHeight: 1.9, paddingLeft: 18, margin: 0 }}>
                <li>用手机浏览器打开本页（或扫描左侧二维码）；</li>
                <li>点击「下载安装包」，等待下载完成；</li>
                <li>打开下载的 APK，系统提示「未知来源」时选择<b>允许安装</b>（仅首次）；</li>
                <li>安装完成后登录——与网页端账号通用。</li>
              </ol>
              <div style={{ fontSize: 12, color: 'var(--yx-color-text-muted)' }}>
                提示：请只从本站下载安装包。iOS 版暂未提供，iPhone 可直接使用网页版。
                {meta && <span> 校验指纹 #{meta.sha256}，可用于核对文件完整性。</span>}
              </div>
            </div>
          </div>
        </div>
      </main>
  );
}
