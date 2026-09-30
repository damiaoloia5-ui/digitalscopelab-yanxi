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
      // D2 基准：Python 脚本由 ruff 管；engines 虚拟环境内含第三方 JS
      'benchmarks/**',
      // 移动端原生工程（expo prebuild 生成物，S4 release 构建产物——不入库不 lint）
      'apps/mobile/android/**',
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
  {
    // P11 桌面端：Electron 主进程为 CommonJS（require/module.exports）
    files: ['apps/desktop/**/*.js', 'apps/mobile/**/*.js'],
    languageOptions: { sourceType: 'commonjs', globals: {
        require: 'readonly',
        module: 'readonly',
        process: 'readonly',
        __dirname: 'readonly',
        setTimeout: 'readonly',
        setInterval: 'readonly',
        clearTimeout: 'readonly',
        clearInterval: 'readonly',
        fetch: 'readonly',
        console: 'readonly',
      }, },
    rules: {
      '@typescript-eslint/no-require-imports': 'off',
    },
  },
);
