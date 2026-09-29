import { http, postForm, type PageData } from './client';
import type {
  Exam,
  Paper,
  PaperDetail,
  PaperSection,
  Pattern,
  QuestionDetail,
  QuestionSummary,
  QuestionType,
  QuestionUpsert,
  Scheme,
  SchemeVersion,
  TreeNode,
  UserSummary,
  TokenPair,
} from './types';

export const api = {
  // ---- 认证 ----
  login: (email: string, password: string) =>
    http.post<TokenPair>('/api/v1/auth/login', { email, password }),
  logout: (refreshToken: string) => http.post<void>('/api/v1/auth/logout', { refreshToken }),
  me: () => http.get<UserSummary>('/api/v1/auth/me'),

  // ---- 公开/后台 taxonomy ----
  listExams: () => http.get<Exam[]>('/api/v1/admin/taxonomy/exams'),
  createExam: (data: { code: string; name: string; description?: string; status?: string }) =>
    http.post<Exam>('/api/v1/admin/taxonomy/exams', data),
  updateExam: (id: number, data: { code: string; name: string; description?: string; status?: string }) =>
    http.put<Exam>(`/api/v1/admin/taxonomy/exams/${id}`, data),
  listSchemes: (examId?: number) =>
    http.get<Scheme[]>(`/api/v1/admin/taxonomy/schemes${examId ? `?examId=${examId}` : ''}`),
  createScheme: (data: {
    examId: number;
    code: string;
    name: string;
    description?: string;
    status?: string;
  }) => http.post<Scheme>('/api/v1/admin/taxonomy/schemes', data),
  updateScheme: (id: number, data: { examId: number; code: string; name: string; currentVersionId?: number | null; status?: string }) =>
    http.put<Scheme>(`/api/v1/admin/taxonomy/schemes/${id}`, data),
  createVersion: (schemeId: number, data: { name: string; yearFrom: number; yearTo?: number; note?: string }) =>
    http.post<SchemeVersion>(`/api/v1/admin/taxonomy/schemes/${schemeId}/versions`, data),
  getScope: (versionId: number) =>
    http.get<{ schemeVersionId: number; nodeIds: number[] }>(`/api/v1/admin/taxonomy/versions/${versionId}/scope`),
  setScope: (versionId: number, nodeIds: number[]) =>
    http.put<{ schemeVersionId: number; nodeIds: number[] }>(`/api/v1/admin/taxonomy/versions/${versionId}/scope`, {
      nodeIds,
    }),
  schemeTree: (schemeId: number, versionId?: number) =>
    http.get<TreeNode[]>(
      `/api/v1/schemes/${schemeId}/tree${versionId ? `?versionId=${versionId}` : ''}`,
    ),

  // ---- 知识树 ----
  fullTree: () => http.get<TreeNode[]>('/api/v1/admin/taxonomy/nodes'),
  createNode: (data: {
    parentId?: number | null;
    nodeType: string;
    name: string;
    sortOrder?: number;
    status?: string;
    description?: string;
  }) => http.post<TreeNode>('/api/v1/admin/taxonomy/nodes', data),
  updateNode: (
    id: number,
    data: {
      parentId?: number | null;
      nodeType: string;
      name: string;
      sortOrder?: number;
      status?: string;
      description?: string;
    },
  ) => http.put<TreeNode>(`/api/v1/admin/taxonomy/nodes/${id}`, data),
  moveNode: (id: number, newParentId: number) =>
    http.post<void>(`/api/v1/admin/taxonomy/nodes/${id}/move`, { newParentId }),

  // ---- 字典 ----
  listQuestionTypes: () => http.get<QuestionType[]>('/api/v1/admin/taxonomy/question-types'),
  createQuestionType: (data: { code: string; name: string; gradingRoute?: string; sortOrder?: number }) =>
    http.post<QuestionType>('/api/v1/admin/taxonomy/question-types', data),
  updateQuestionType: (id: number, data: { code: string; name: string; gradingRoute?: string; sortOrder?: number; status?: string }) =>
    http.put<QuestionType>(`/api/v1/admin/taxonomy/question-types/${id}`, data),
  listPatterns: (disciplineNodeId?: number) =>
    http.get<Pattern[]>(`/api/v1/admin/taxonomy/patterns${disciplineNodeId ? `?disciplineNodeId=${disciplineNodeId}` : ''}`),
  createPattern: (data: { disciplineNodeId: number; slug: string; name: string; description?: string }) =>
    http.post<Pattern>('/api/v1/admin/taxonomy/patterns', data),
  updatePattern: (id: number, data: { disciplineNodeId: number; slug: string; name: string; description?: string; status?: string }) =>
    http.put<Pattern>(`/api/v1/admin/taxonomy/patterns/${id}`, data),

  // ---- 试卷 ----
  listPapers: (params: { schemeId?: number; year?: number; page?: number; size?: number }) => {
    const q = new URLSearchParams();
    if (params.schemeId) q.set('schemeId', String(params.schemeId));
    if (params.year) q.set('year', String(params.year));
    q.set('page', String(params.page ?? 1));
    q.set('size', String(params.size ?? 20));
    return http.get<PageData<Paper>>(`/api/v1/admin/papers?${q}`);
  },
  getPaper: (id: number) => http.get<PaperDetail>(`/api/v1/admin/papers/${id}`),
  createPaper: (data: {
    examId: number;
    schemeId: number;
    schemeVersionId?: number | null;
    year: number;
    name: string;
  }) => http.post<Paper>('/api/v1/admin/papers', data),
  updatePaper: (
    id: number,
    data: { examId: number; schemeId: number; schemeVersionId?: number | null; year: number; name: string; structureConfirmed?: boolean },
  ) => http.put<Paper>(`/api/v1/admin/papers/${id}`, data),
  addSection: (paperId: number, data: { sortOrder: number; title: string; questionTypeId?: number | null }) =>
    http.post<PaperSection>(`/api/v1/admin/papers/${paperId}/sections`, data),
  updateSection: (paperId: number, sectionId: number, data: { sortOrder: number; title: string; questionTypeId?: number | null }) =>
    http.put<PaperSection>(`/api/v1/admin/papers/${paperId}/sections/${sectionId}`, data),
  deleteSection: (paperId: number, sectionId: number) =>
    http.delete<void>(`/api/v1/admin/papers/${paperId}/sections/${sectionId}`),
  linkQuestion: (
    paperId: number,
    data: { questionId: number; sectionId?: number | null; sortOrder: number; score: number },
  ) => http.post<unknown>(`/api/v1/admin/papers/${paperId}/questions`, data),
  updateLinkedQuestion: (
    paperId: number,
    linkId: number,
    data: { questionId: number; sectionId?: number | null; sortOrder: number; score: number },
  ) => http.put<unknown>(`/api/v1/admin/papers/${paperId}/questions/${linkId}`, data),
  unlinkQuestion: (paperId: number, linkId: number) =>
    http.delete<void>(`/api/v1/admin/papers/${paperId}/questions/${linkId}`),

  // ---- 题目 ----
  listQuestions: (params: {
    paperId?: number;
    questionTypeId?: number;
    origin?: string;
    publishStatus?: string;
    kpNodeId?: number;
    page?: number;
    size?: number;
  }) => {
    const q = new URLSearchParams();
    if (params.paperId) q.set('paperId', String(params.paperId));
    if (params.questionTypeId) q.set('questionTypeId', String(params.questionTypeId));
    if (params.origin) q.set('origin', params.origin);
    if (params.publishStatus) q.set('publishStatus', params.publishStatus);
    if (params.kpNodeId) q.set('kpNodeId', String(params.kpNodeId));
    q.set('page', String(params.page ?? 1));
    q.set('size', String(params.size ?? 20));
    return http.get<PageData<QuestionSummary>>(`/api/v1/admin/questions?${q}`);
  },
  getQuestion: (id: number) => http.get<QuestionDetail>(`/api/v1/admin/questions/${id}`),
  createQuestion: (data: QuestionUpsert) => http.post<QuestionSummary>('/api/v1/admin/questions', data),
  updateQuestion: (id: number, data: QuestionUpsert) =>
    http.put<QuestionSummary>(`/api/v1/admin/questions/${id}`, data),
  /** 批量导入（逐题独立事务；全部 DRAFT 入库→审核工作台发布）。sourceAssetId 为批次级溯源（人工上传通道）。 */
  batchImportQuestions: (items: unknown[], sourceAssetId?: number) =>
    http.post<{
      total: number;
      ok: number;
      failed: number;
      results: { index: number; ok: boolean; questionId?: number; error?: string }[];
    }>('/api/v1/admin/questions/batch', { items, sourceAssetId: sourceAssetId ?? null }),
  /** 批量人工核验+发布（逐题走全量发布门禁：先 HUMAN_VERIFIED 再 publish；单题失败不回滚整批）。 */
  bulkVerifyPublish: (questionIds: number[]) =>
    http.post<{ questionId: number; ok: boolean; publishStatus?: string; error?: string }[]>(
      '/api/v1/admin/review/bulk-verify-publish',
      { questionIds },
    ),
  /** 自动采集：搜索真题候选（exam=MATH_1/2/3/CS_408）。 */
  acquisitionSearch: (params: { exam: string; year: number; extra?: string }) =>
    http.post<{ query: string; candidates: unknown[] }>('/api/v1/admin/acquisition/search', params),
  /** 自动采集：下载并提取 PDF（公式保真；返回题目包）。 */
  acquisitionExtract: (params: { url: string }) =>
    http.post<Record<string, unknown>>('/api/v1/admin/acquisition/extract', params),
  /** 人工上传通道：拖入/选择 PDF → 落存储+建溯源+自动建卷 → 自动解析（返回题目包+paperId）。 */
  acquisitionUploadExtract: (file: File, meta: { examId: number; schemeId: number; year: number }) => {
    const fd = new FormData();
    fd.append('file', file);
    fd.append('examId', String(meta.examId));
    fd.append('schemeId', String(meta.schemeId));
    fd.append('year', String(meta.year));
    return postForm<{
      sourceId: number;
      sourceAssetId: number;
      storageKey: string;
      paperId: number;
      package: Record<string, unknown>;
    }>('/api/v1/admin/acquisition/upload-extract', fd);
  },
};
