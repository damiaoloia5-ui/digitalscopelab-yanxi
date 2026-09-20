import { Layout, Menu } from 'antd';
import { Navigate, Route, Routes, useLocation, useNavigate } from 'react-router';
import { tokenStore } from './lib/auth-store';
import { ADMIN_NAME } from './lib/app-info';
import { LoginPage } from './pages/Login';
import { ExamsPage } from './pages/Exams';
import { TreePage } from './pages/Tree';
import { DictionariesPage } from './pages/Dictionaries';
import { PapersPage } from './pages/Papers';
import { QuestionsPage } from './pages/Questions';

const ITEMS = [
  { key: '/exams', label: '考试与方案' },
  { key: '/tree', label: '知识树' },
  { key: '/dictionaries', label: '题型与考法' },
  { key: '/papers', label: '试卷' },
  { key: '/questions', label: '题目' },
];

/** 后台布局 + 登录守卫（v0：本地令牌存在即放行） */
export function App() {
  const navigate = useNavigate();
  const location = useLocation();
  const loggedIn = tokenStore.isLoggedIn();

  if (!loggedIn) {
    return (
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="*" element={<Navigate to="/login" replace />} />
      </Routes>
    );
  }

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Layout.Sider theme="light" width={200}>
        <div style={{ padding: '16px 16px 8px', fontWeight: 600 }}>{ADMIN_NAME}</div>
        <Menu
          mode="inline"
          selectedKeys={[location.pathname]}
          items={ITEMS}
          onClick={(e) => navigate(e.key)}
        />
      </Layout.Sider>
      <Layout.Content style={{ padding: 24, overflow: 'auto' }}>
        <Routes>
          <Route path="/login" element={<Navigate to="/exams" replace />} />
          <Route path="/exams" element={<ExamsPage />} />
          <Route path="/tree" element={<TreePage />} />
          <Route path="/dictionaries" element={<DictionariesPage />} />
          <Route path="/papers" element={<PapersPage />} />
          <Route path="/questions" element={<QuestionsPage />} />
          <Route path="*" element={<Navigate to="/exams" replace />} />
        </Routes>
      </Layout.Content>
    </Layout>
  );
}
