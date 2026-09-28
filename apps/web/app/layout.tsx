import type { Metadata } from 'next';
import type { ReactNode } from 'react';
import '@yanxi/tokens/tokens.css';
import './globals.css';
import { VersionFooter } from '../components/VersionFooter';

export const metadata: Metadata = {
  title: {
    default: '研析 YanXi',
    template: '%s · 研析 YanXi',
  },
  description: '以历年真题为核心的考研智能训练平台',
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="zh-CN" suppressHydrationWarning>
      <body>
        {children}
        <VersionFooter />
      </body>
    </html>
  );
}
