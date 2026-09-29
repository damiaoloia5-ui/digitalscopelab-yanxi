import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp, ConfigProvider } from 'antd';
import zhCN from 'antd/locale/zh_CN';
import '@yanxi/tokens/tokens.css';
import { App } from './App';
import './admin.css';

const el = document.getElementById('root');
if (!el) {
  throw new Error('未找到 #root 挂载点');
}

const queryClient = new QueryClient({
  defaultOptions: {
    queries: { retry: 1, refetchOnWindowFocus: false },
  },
});

/** 纸墨主题（与 Web 端 tokens 一致）：暖纸底 + 沉静靛蓝 + 朱砂点缀 */
createRoot(el).render(
  <StrictMode>
    <ConfigProvider
      locale={zhCN}
      theme={{
        token: {
          colorPrimary: '#3a58c5',
          colorInfo: '#3a58c5',
          colorSuccess: '#2e8b57',
          colorWarning: '#b96a1d',
          colorError: '#c2453a',
          colorBgLayout: '#f6f5f1',
          colorBgContainer: '#fffefb',
          colorBgElevated: '#fffefb',
          colorText: '#272b33',
          colorTextSecondary: '#646c7c',
          colorBorder: '#e3e0d5',
          colorBorderSecondary: '#e3e0d5',
          borderRadius: 8,
          fontFamily:
            "system-ui, -apple-system, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', 'Noto Sans CJK SC', sans-serif",
        },
        components: {
          Layout: { siderBg: '#fffefb', headerBg: '#fffefb', bodyBg: '#f6f5f1' },
          Menu: { itemSelectedBg: '#ecf0fa', itemSelectedColor: '#3a58c5' },
          Table: { headerBg: '#f1efe9', headerColor: '#646c7c' },
          Card: { colorBorderSecondary: '#e3e0d5' },
        },
      }}
    >
      <AntdApp>
        <QueryClientProvider client={queryClient}>
          <BrowserRouter>{<App />}</BrowserRouter>
        </QueryClientProvider>
      </AntdApp>
    </ConfigProvider>
  </StrictMode>,
);
