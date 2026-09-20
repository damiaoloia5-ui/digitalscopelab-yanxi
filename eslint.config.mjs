// @ts-check
// 研析 YanXi · 根级 ESLint（flat config）
// 原则：ESLint 只管代码质量，格式交给 Prettier（计划书 46 章）。
// 规则集 Phase 0 为最小集，随代码增长逐步收紧（TECH-DEBT TD-003）。
import tseslint from 'typescript-eslint';

export default tseslint.config(
  {
    ignores: [
      '**/node_modules/**',
      '**/dist/**',
      '**/build/**',
      '**/.next/**',
      '**/coverage/**',
      // Java/Python 由各自工具链负责（Spotless/Checkstyle、ruff）
      'services/**',
      'scripts/**',
    ],
  },
  ...tseslint.configs.recommended,
  {
    files: ['**/*.{ts,tsx,mjs}'],
    rules: {
      '@typescript-eslint/no-unused-vars': [
        'error',
        { argsIgnorePattern: '^_', varsIgnorePattern: '^_' },
      ],
    },
  },
);
