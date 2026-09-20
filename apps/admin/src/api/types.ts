/** 后台 v0 本地类型（packages/types 生成链路随 Phase 3 web 端接入统一建设） */
export interface TokenPair {
  accessToken: string;
  refreshToken: string;
  expiresIn: number;
}

export interface UserSummary {
  id: number;
  uuid: string;
  email: string;
  nickname: string;
  role: string;
  status: string;
}

export interface Exam {
  id: number;
  code: string;
  name: string;
  description?: string | null;
  status: string;
}

export interface SchemeVersion {
  id: number;
  schemeId: number;
  name: string;
  yearFrom: number;
  yearTo?: number | null;
  note?: string | null;
  status: string;
}

export interface Scheme {
  id: number;
  examId: number;
  code: string;
  name: string;
  description?: string | null;
  currentVersionId?: number | null;
  status: string;
  versions: SchemeVersion[];
}

export type NodeType = 'SUBJECT' | 'DISCIPLINE' | 'CHAPTER' | 'KNOWLEDGE_POINT';

export interface TreeNode {
  id: number;
  parentId?: number | null;
  nodeType: NodeType;
  name: string;
  alias?: string[] | null;
  description?: string | null;
  sortOrder: number;
  status: string;
  metadata?: Record<string, unknown> | null;
  children: TreeNode[];
}

export interface QuestionType {
  id: number;
  code: string;
  name: string;
  answerSchema?: Record<string, unknown> | null;
  gradingRoute?: string | null;
  sortOrder: number;
  status: string;
}

export interface Pattern {
  id: number;
  disciplineNodeId: number;
  slug: string;
  name: string;
  description?: string | null;
  typicalDifficulty?: string | null;
  status: string;
}

export type Origin = 'REAL_EXAM' | 'DERIVED' | 'AI_VARIANT' | 'AI_GENERATED';

export interface ContentBlock {
  type: 'text' | 'latex' | 'image' | 'table' | 'code' | 'group';
  text?: string;
  latex?: string;
  storageKey?: string;
  width?: number;
  height?: number;
  alt?: string;
  lang?: string;
  code?: string;
  header?: string[];
  rows?: string[][];
  blocks?: ContentBlock[];
}

export interface OptionBlock {
  key: string;
  blocks: ContentBlock[];
  shuffleGroup?: number | null;
  positionLocked?: boolean;
}

export interface SubQuestionDto {
  sortOrder?: number;
  questionNoText?: string;
  stemBlocks: ContentBlock[];
  answer?: Record<string, unknown>;
  score: number;
}

export interface QuestionUpsert {
  origin: Origin;
  variantOfQuestionId?: number | null;
  questionTypeId: number;
  difficulty?: number | null;
  expectedSeconds?: number | null;
  stemBlocks: ContentBlock[];
  stemText?: string;
  originalContent?: string;
  options?: OptionBlock[];
  answer?: Record<string, unknown>;
  explanationBlocks?: ContentBlock[];
  optionShuffleAllowed?: boolean;
  kpPrimaryNodeId?: number | null;
  kpNodeIds?: number[];
  subQuestions?: SubQuestionDto[];
  paperId?: number | null;
  paperSectionId?: number | null;
  paperSortOrder?: number;
  paperScore?: number;
}

export interface QuestionSummary {
  id: number;
  uuid: string;
  origin: Origin;
  questionTypeId: number;
  difficulty?: number | null;
  verificationStatus: string;
  publishStatus: string;
  stemPreview?: string | null;
  kpPrimaryId?: number | null;
}

export interface QuestionDetail extends QuestionSummary {
  variantOfQuestionId?: number | null;
  questionTypeId: number;
  difficulty?: number | null;
  difficultySource?: string | null;
  expectedSeconds?: number | null;
  optionShuffleAllowed?: boolean | null;
  originalContent?: string | null;
  stemText?: string | null;
  stemBlocks: ContentBlock[];
  options?: OptionBlock[] | null;
  answer?: Record<string, unknown> | null;
  explanationBlocks?: ContentBlock[] | null;
  kpPrimaryNodeId?: number | null;
  kpNodeIds: number[];
  subQuestions: {
    id: number;
    sortOrder: number;
    questionNoText?: string | null;
    stemBlocks: ContentBlock[];
    answer?: Record<string, unknown> | null;
    score?: number | null;
  }[];
}

export interface Paper {
  id: number;
  uuid: string;
  examId: number;
  schemeId: number;
  schemeVersionId?: number | null;
  year: number;
  name: string;
  structureConfirmed: boolean;
  status: string;
}

export interface PaperSection {
  id: number;
  sortOrder: number;
  title: string;
  questionTypeId?: number | null;
  note?: string | null;
}

export interface PaperQuestionLink {
  linkId: number;
  questionId: number;
  sectionId?: number | null;
  sortOrder: number;
  score: number;
  subScoreSum?: number | null;
}

export interface PaperDetail {
  paper: Paper;
  sections: PaperSection[];
  questions: PaperQuestionLink[];
  totalScore: number;
}
