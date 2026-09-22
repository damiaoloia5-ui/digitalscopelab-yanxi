/**
 * Content Block 统一渲染器（指令 §9 / 计划书 11.2）。
 * 所有端（Web/PC）经同一组件树渲染题目内容块——页面不得自行解析 JSON。
 * 块类型白名单与后端 ContentBlock sealed interface 一一对应。
 */

export type ContentBlock =
  | { type: 'text'; text: string }
  | { type: 'latex'; latex: string; fallbackFormulaId?: number }
  | { type: 'image'; storageKey: string; width?: number; height?: number; alt?: string }
  | { type: 'table'; header: string[]; rows: string[][] }
  | { type: 'code'; lang?: string; code: string }
  | { type: 'group'; blocks: ContentBlock[] };

export type RenderConfig = {
  /** 图片签名 URL 解析器（各端注入：Web=API 签名端点；PC=本地缓存键）。 */
  resolveImageUrl?: (storageKey: string) => string;
  /** P7 公式降级原图（15.4）：formulaId → 短时签名 URL（页面层批量预取后注入）。 */
  formulaImageUrls?: Record<number, string>;
  /** P7 字号/行距（用户偏好）：默认 16px/1.7。 */
  fontSize?: number;
  lineHeight?: number;
};

export { BlockRenderer } from './BlockRenderer';
export { Latex } from './Latex';
export { FormulaZoom } from './FormulaZoom';
