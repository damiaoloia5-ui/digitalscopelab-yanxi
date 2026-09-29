import { useState } from 'react';
import {
  Alert,
  App as AntdApp,
  Button,
  Card,
  Input,
  InputNumber,
  Select,
  Space,
  Table,
  Tag,
  Typography,
  Upload,
} from 'antd';
import { useMutation, useQuery } from '@tanstack/react-query';
import { api } from '../api';

const { Text, Paragraph } = Typography;

const EXAMS = [
  { value: 'MATH_1', label: '数学一' },
  { value: 'MATH_2', label: '数学二' },
  { value: 'MATH_3', label: '数学三' },
  { value: 'CS_408', label: '计算机 408' },
];

interface Candidate {
  title: string;
  url: string;
  host: string;
  pdf: boolean;
  relevant: boolean;
}

interface AcqQuestion {
  no: number;
  questionTypeCode: string | null;
  stemBlocks: { type: string; storageKey?: string; alt?: string }[];
  stemText: string;
  options: { key: string; blocks: { type: string }[] }[];
  answer: { correctKeys?: string[] } | Record<string, never>;
  answerFound: boolean;
  confidence: number;
}

interface ExtractPackage {
  mode: 'text' | 'scanned';
  pages: number;
  questions: AcqQuestion[];
  stats: { questions: number; formulaImages: number; needsManual: boolean; note: string };
  warnings: string[];
  sourceUrl?: string;
}

/**
 * 自动采集（内容导入指南 通道零）：搜索真题 → 选候选提取（公式保真）→ 预览 → 批量入库（全 DRAFT）。
 * 红线：本页不发布；发布走审核工作台。
 */
export function AcquisitionPage() {
  const { message } = AntdApp.useApp();
  const [exam, setExam] = useState('MATH_1');
  const [year, setYear] = useState(new Date().getFullYear() - 1);
  const [extra, setExtra] = useState('');
  const [directUrl, setDirectUrl] = useState('');
  const [pkg, setPkg] = useState<ExtractPackage | null>(null);
  const [paperId, setPaperId] = useState<number | null>(null);
  const [startOrder, setStartOrder] = useState(1);
  const [score, setScore] = useState(10);
  const [candidates, setCandidates] = useState<Candidate[]>([]);
  /** 上传通道溯源资产（导入时批次级注入，发布门禁 G2413 依据） */
  const [uploadAssetId, setUploadAssetId] = useState<number | null>(null);
  const [uploadPaperId, setUploadPaperId] = useState<number | null>(null);

  const typesQuery = useQuery({ queryKey: ['question-types'], queryFn: api.listQuestionTypes });
  const papersQuery = useQuery({
    queryKey: ['papers-all'],
    queryFn: () => api.listPapers({ page: 1, size: 100 }),
  });
  const schemesQuery = useQuery({ queryKey: ['schemes-all'], queryFn: () => api.listSchemes() });

  const doSearch = useMutation({
    mutationFn: () => api.acquisitionSearch({ exam, year, extra: extra || undefined }),
    onSuccess: (r) => setCandidates((r.candidates ?? []) as Candidate[]),
    onError: (e) => message.error(`搜索失败：${e.message}`),
  });

  /** 人工上传通道：上传完成即自动解析（服务端落存储+建溯源+自动建卷），结果进同一套 ②③ 流程。 */
  const doUpload = useMutation({
    mutationFn: (file: File) => {
      const scheme = (schemesQuery.data ?? []).find(
        (s) => s.code === exam || (exam === 'CS_408' && s.code === 'CS_408_STD'),
      );
      if (!scheme) throw new Error('科目方案映射失败：先在①区选择正确科目');
      return api.acquisitionUploadExtract(file, { examId: scheme.examId, schemeId: scheme.id, year });
    },
    onSuccess: (r) => {
      setPkg(r.package as unknown as ExtractPackage);
      setUploadAssetId(r.sourceAssetId);
      setUploadPaperId(r.paperId);
      message.success(`文件已入库（溯源 #${r.sourceAssetId}·自动建卷 #${r.paperId}）并解析完成——结果见下方②`);
    },
    onError: (e) => message.error(`上传/解析失败：${e.message}`),
  });

  const doExtract = useMutation({
    mutationFn: (url: string) => api.acquisitionExtract({ url }),
    onSuccess: (r) => {
      setPkg(r as unknown as ExtractPackage);
      message.info((r as unknown as ExtractPackage).stats?.note ?? '提取完成');
    },
    onError: (e) => message.error(`提取失败：${e.message}`),
  });

  const doImport = useMutation({
    mutationFn: () => {
      if (!pkg) throw new Error('尚未提取');
      const codeMap = new Map((typesQuery.data ?? []).map((t) => [t.code, t.id]));
      // 科目打标（V763 按卷隔离）：默认取搜索时所选科目对应的方案
      const scheme = (schemesQuery.data ?? []).find(
        (s) => s.code === exam || (exam === 'CS_408' && s.code === 'CS_408_STD'),
      );
      const items = pkg.questions.map((q, i) => ({
        origin: 'REAL_EXAM',
        questionTypeId: (q.questionTypeCode && codeMap.get(q.questionTypeCode)) || codeMap.get('SOLUTION'),
        schemeId: scheme?.id ?? null,
        difficulty: 3,
        stemBlocks: q.stemBlocks,
        stemText: q.stemText,
        options: q.options,
        answer: q.answer,
        optionShuffleAllowed: q.questionTypeCode === 'SINGLE_CHOICE',
        // 上传通道：自动建卷已就绪（年份过滤依赖卷）；手选卷优先
        ...(uploadPaperId || paperId
          ? { paperId: paperId ?? uploadPaperId, paperSortOrder: startOrder + i, paperScore: score }
          : {}),
      }));
      if (items.some((it) => !it.questionTypeId)) {
        throw new Error('题型映射失败：请先在「题型与考法」页确认题型已建齐');
      }
      if (!scheme) {
        throw new Error('科目方案映射失败：未找到对应方案（考试与方案页检查）');
      }
      return api.batchImportQuestions(items, uploadAssetId ?? undefined);
    },
    onSuccess: (r) => {
      message.success(
        uploadAssetId
          ? `已导入 ${r.ok}/${r.total}（DRAFT·已挂上传溯源 #${uploadAssetId}）→ 勾选题可直接「核验并发布」`
          : `已导入 ${r.ok}/${r.total}（全部 DRAFT、已标记科目）→ 请到「审核工作台」发布`,
      );
      setPkg(null);
      setUploadAssetId(null);
      setUploadPaperId(null);
    },
    onError: (e) => message.error(`导入失败：${e.message}`),
  });

  return (
    <Space direction="vertical" style={{ width: '100%' }} size="middle">
      <Card title="①′ 本地上传真题/答案 PDF（拖入或点击选择）" size="small">
        <Upload.Dragger
          accept=".pdf"
          maxCount={1}
          showUploadList={false}
          disabled={doUpload.isPending}
          customRequest={({ file }) => doUpload.mutate(file as File)}
        >
          <p className="ant-upload-text" style={{ fontSize: 16 }}>
            {doUpload.isPending ? '已上传，正在自动解析（大文件可能需要 1-2 分钟）…' : '📎 拖入 PDF，或点击选择文件'}
          </p>
          <p className="ant-upload-hint">
            文字版真题/答案 PDF 效果最佳（自动切题、公式切图保真、答案逐题配对）；扫描版将整页切图转人工。
            上传后自动保存并建溯源，解析结果进入下方②入库流程。
          </p>
        </Upload.Dragger>
        {doUpload.isError && (
          <Alert type="error" showIcon style={{ marginTop: 10 }} message={`上传失败：${doUpload.error.message}`} />
        )}
      </Card>

      <Card title="① 搜索真题" size="small">
        <Space wrap>
          <Select value={exam} onChange={setExam} options={EXAMS} style={{ width: 120 }} />
          <InputNumber value={year} onChange={(v) => setYear(v ?? year)} min={1990} max={2030} />
          <Input
            value={extra}
            onChange={(e) => setExtra(e.target.value)}
            placeholder="附加关键词（可选，纯中文）"
            style={{ width: 200 }}
          />
          <Button type="primary" loading={doSearch.isPending} onClick={() => doSearch.mutate()}>
            搜索
          </Button>
        </Space>
        {candidates.length > 0 && (
          <Table<Candidate>
            rowKey="url"
            size="small"
            style={{ marginTop: 12 }}
            pagination={{ pageSize: 6 }}
            dataSource={candidates}
            columns={[
              {
                title: '标题',
                dataIndex: 'title',
                ellipsis: true,
                render: (t: string, c) => (
                  <Space size={4}>
                    {c.pdf && <Tag color="green">直链PDF</Tag>}
                    <Text style={{ maxWidth: 420 }} ellipsis={{ tooltip: `${t}\n${c.url}` }}>
                      {t}
                    </Text>
                  </Space>
                ),
              },
              { title: '站点', dataIndex: 'host', width: 180, ellipsis: true },
              {
                title: '操作',
                width: 90,
                render: (_, c) => (
                  <a onClick={() => doExtract.mutate(c.url)}>提取</a>
                ),
              },
            ]}
          />
        )}
        <Paragraph type="secondary" style={{ marginTop: 10, marginBottom: 0 }}>
          也可以直接粘贴 PDF 链接提取（已知直链时最快）：
        </Paragraph>
        <Space.Compact style={{ width: '100%', marginTop: 8 }}>
          <Input
            value={directUrl}
            onChange={(e) => setDirectUrl(e.target.value)}
            placeholder="https://…/xxx.pdf"
          />
          <Button
            type="primary"
            loading={doExtract.isPending}
            disabled={!directUrl.startsWith('http')}
            onClick={() => doExtract.mutate(directUrl)}
          >
            提取此链接
          </Button>
        </Space.Compact>
      </Card>

      {pkg && (
        <Card
          title="② 提取结果"
          size="small"
          extra={
            <Button danger size="small" onClick={() => setPkg(null)}>
              关闭
            </Button>
          }
        >
          <Space direction="vertical" style={{ width: '100%' }} size="small">
            <Space wrap size="middle">
              <Tag color={pkg.mode === 'text' ? 'blue' : 'orange'}>
                {pkg.mode === 'text' ? '文字版' : '扫描版（整页切图）'}
              </Tag>
              <Text>共 {pkg.pages} 页</Text>
              <Text>题目 {pkg.stats.questions} 道</Text>
              <Text>公式保真图 {pkg.stats.formulaImages} 张</Text>
              {pkg.stats.needsManual && <Tag color="red">需人工核对</Tag>}
            </Space>
            <Alert type={pkg.stats.needsManual ? 'warning' : 'success'} showIcon message={pkg.stats.note} />
            {pkg.warnings?.length > 0 && (
              <Alert
                type="warning"
                showIcon
                message={`对象存储告警 ${pkg.warnings.length} 条（图片可能未上传成功，入库后需在审核台补）`}
              />
            )}

            {pkg.questions.length > 0 && (
              <Table<AcqQuestion>
                rowKey="no"
                size="small"
                pagination={{ pageSize: 8 }}
                dataSource={pkg.questions}
                columns={[
                  { title: '题号', dataIndex: 'no', width: 60 },
                  { title: '题型', dataIndex: 'questionTypeCode', width: 130, render: (c) => <Tag>{c ?? '未定'}</Tag> },
                  {
                    title: '题干预览',
                    dataIndex: 'stemText',
                    ellipsis: { showTitle: true },
                    render: (t: string, q) => (
                      <Space size={4}>
                        <Text ellipsis style={{ maxWidth: 300 }}>{t}</Text>
                        {q.stemBlocks.some((b) => b.type === 'image') && <Tag color="purple">含公式图</Tag>}
                      </Space>
                    ),
                  },
                  { title: '选项', width: 60, render: (_, q) => q.options.length },
                  {
                    title: '答案',
                    width: 90,
                    render: (_, q) =>
                      q.answerFound ? <Tag color="green">{(q as { answer: { correctKeys?: string[] } }).answer?.correctKeys?.join('')}</Tag> : <Tag>待补</Tag>,
                  },
                  {
                    title: '置信',
                    width: 70,
                    render: (_, q) => <Text type={q.confidence < 0.6 ? 'danger' : undefined}>{q.confidence}</Text>,
                  },
                ]}
              />
            )}

            {pkg.questions.length > 0 && (
              <Card type="inner" title="③ 入库（全部 DRAFT，去审核工作台发布）" size="small">
                <Alert
                  type="info"
                  showIcon
                  style={{ marginBottom: 12 }}
                  message={`科目标记：导入的题将归属「${
                    (schemesQuery.data ?? []).find(
                      (s) => s.code === exam || (exam === 'CS_408' && s.code === 'CS_408_STD'),
                    )?.name ?? exam
                  }」——训练生成按卷隔离（数一/数二/数三/408 不互串）`}
                />
                <Space wrap style={{ marginBottom: 12 }}>
                  <span>归属科目：</span>
                  <Select value={exam} onChange={setExam} options={EXAMS} style={{ width: 130 }} />
                  <span>编入试卷（可选）：</span>
                  <Select
                    allowClear
                    placeholder="选择试卷"
                    style={{ width: 220 }}
                    value={paperId ?? undefined}
                    onChange={(v) => setPaperId(v ?? null)}
                    options={(papersQuery.data?.records ?? []).map((p) => ({
                      value: p.id,
                      title: `${p.id} · ${p.name}`,
                      label: `${String(p.name).slice(0, 26)}（${p.year}）`,
                    }))}
                  />
                  <span>起始题序：</span>
                  <InputNumber min={1} value={startOrder} onChange={(v) => setStartOrder(v ?? 1)} />
                  <span>默认分值：</span>
                  <InputNumber min={0.5} step={0.5} value={score} onChange={(v) => setScore(v ?? 10)} />
                </Space>
                <div>
                  <Button type="primary" loading={doImport.isPending} onClick={() => doImport.mutate()}>
                    导入 {pkg.questions.length} 题
                  </Button>
                  <Text type="secondary" style={{ marginLeft: 12 }}>
                    答案缺失的题导入后为空答案，请在审核台补齐后再发布
                  </Text>
                </div>
              </Card>
            )}
          </Space>
        </Card>
      )}
    </Space>
  );
}
