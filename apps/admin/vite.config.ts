import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// Phase 0 骨架配置；Ant Design 于 Phase 1 引入（计划书 30 章）
export default defineConfig({
  plugins: [react()],
});
