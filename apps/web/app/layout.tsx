import type { Metadata } from 'next';
import type { ReactNode } from 'react';
import '@yanxi/tokens/tokens.css';
import 'katex/dist/katex.min.css';
import '@yanxi/ui/content-blocks.css';
import './globals.css';
import { AppNav } from '../components/AppNav';
import { VersionFooter } from '../components/VersionFooter';

export const metadata: Metadata = {
  title: {
    default: '研析 YanXi',
    template: '%s · 研析 YanXi',
  },
  description: '以历年真题为核心的考研智能训练平台——原卷训练 · 专项突破 · 随机组卷 · 错题复习',
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="zh-CN" suppressHydrationWarning>
      <body>
        <AppNav />
        <div className="yx-page">{children}</div>
        <VersionFooter />
      </body>
    </html>
  );
}
