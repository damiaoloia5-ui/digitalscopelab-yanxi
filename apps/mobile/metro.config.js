const path = require("path");
const { getDefaultConfig } = require("expo/metro-config");

const config = getDefaultConfig(__dirname);

// S4/Windows+pnpm monorepo：gradle 打包（export:embed，相对入口）时 expo 默认
// serverRoot=工作区根导致入口解析失败——钉死为应用目录。但 expo export/dev（绝对
// 入口）依赖默认 serverRoot 做相对化，钉死反而坏——因此仅当经 expo-cli-wrapper
// （gradle 链路）调起时生效（环境变量标记），日常 dev/export 保持 expo 默认。
if (process.env.YANXI_GRADLE_BUNDLE === "1") {
  config.projectRoot = __dirname;
  config.server.unstable_serverRoot = __dirname;
}

// Mimosa hook 的会话状态目录（.mimosa/hook-state/*.lock）会在项目内被轮换删除，
// Metro file-map watch 到删除事件会 ENOENT 整进程崩溃——列入 blockList（file-map
// ignorePattern 取自 resolver.blockList）， watcher 与解析双双忽略。
config.resolver.blockList = [/[/\\]\.mimosa[/\\].*/];

// hoisted 构建副本（C:\yx2，见 docs/ops/本地APK构建指南.md）：monorepo 里 web 与
// mobile 的 react 版本并存（root 19.x 高版 vs apps/mobile 19.1），hoisted 平铺后
// 库从 root 解析到第二个 react → 双 React 实例 → "useContext of null" 启动崩溃。
// react 19 的 package.json 带 exports 字段，extraNodeModules 会被 exports 解析
// 绕过——必须 resolveRequest 级拦截强制单例；其余请求透传 expo 原解析器。
const REACT_DIR = path.dirname(require.resolve("react/package.json"));
const baseResolveRequest = config.resolver.resolveRequest;
config.resolver.resolveRequest = (context, moduleName, platform) => {
  if (moduleName === "react" || moduleName.startsWith("react/")) {
    const target = moduleName === "react"
      ? path.join(REACT_DIR, "index.js")
      : path.join(REACT_DIR, moduleName.slice("react/".length));
    return require("metro-resolver").resolve(
      { ...context, resolveRequest: null },
      target,
      platform,
    );
  }
  return baseResolveRequest
    ? baseResolveRequest(context, moduleName, platform)
    : context.resolveRequest(context, moduleName, platform);
};

module.exports = config;
