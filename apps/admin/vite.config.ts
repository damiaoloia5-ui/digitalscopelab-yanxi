import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// 开发代理到本地后端（生产由 Nginx 反代）
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
});
