import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import '@yanxi/tokens/tokens.css';
import { App } from './App';

const el = document.getElementById('root');
if (!el) {
  throw new Error('未找到 #root 挂载点');
}

createRoot(el).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
