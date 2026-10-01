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

module.exports = config;
