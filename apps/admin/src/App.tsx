import { Layout, Menu } from 'antd';
import { Navigate, Route, Routes, useLocation, useNavigate } from 'react-router';
import { tokenStore } from './lib/auth-store';
import { LoginPage } from './pages/Login';
import { ExamsPage } from './pages/Exams';
import { TreePage } from './pages/Tree';
import { DictionariesPage } from './pages/Dictionaries';
import { PapersPage } from './pages/Papers';
import { QuestionsPage } from './pages/Questions';
import { SourcesPage } from './pages/Sources';
import { PipelinePage } from './pages/Pipeline';
import { AcquisitionPage } from './pages/Acquisition';
import { ReviewPage } from './pages/Review';
import { FormulasPage } from './pages/Formulas';
import { AiAdminPage } from './pages/AiAdmin';
import { ReviewsPage } from './pages/Reviews';
import { OpsPage } from './pages/Ops';
import { ContentCoveragePage } from './pages/ContentCoverage';

const ITEMS = [
  { key: '/exams', label: '考试与方案' },
  { key: '/tree', label: '知识树' },
  { key: '/dictionaries', label: '题型与考法' },
  { key: '/papers', label: '试卷' },
  { key: '/questions', label: '题目' },
  { key: '/sources', label: '来源与上传' },
  { key: '/acquisition', label: '自动采集' },
  { key: '/pipeline', label: '采集管线' },
  { key: '/review', label: '审核工作台' },
  { key: '/formulas', label: '公式治理' },
  { key: '/ai', label: 'AI 管理' },
  { key: '/reviews', label: '批改复核' },
  { key: '/ops', label: '运营台' },
  { key: '/coverage', label: '内容覆盖' },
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
      <Layout.Sider theme="light" width={208} style={{ borderRight: '1px solid #e3e0d5' }}>
        <div className="yxa-brand">
          研析
          <span className="seal" aria-hidden />
          <span className="env">管理后台</span>
        </div>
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
          <Route path="/sources" element={<SourcesPage />} />
          <Route path="/acquisition" element={<AcquisitionPage />} />
          <Route path="/pipeline" element={<PipelinePage />} />
          <Route path="/review" element={<ReviewPage />} />
          <Route path="/formulas" element={<FormulasPage />} />
          <Route path="/ai" element={<AiAdminPage />} />
          <Route path="/reviews" element={<ReviewsPage />} />
          <Route path="/ops" element={<OpsPage />} />
          <Route path="/coverage" element={<ContentCoveragePage />} />
          <Route path="*" element={<Navigate to="/exams" replace />} />
        </Routes>
      </Layout.Content>
    </Layout>
  );
}
