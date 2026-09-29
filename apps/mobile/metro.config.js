const { getDefaultConfig } = require("expo/metro-config");

const config = getDefaultConfig(__dirname);

// Mimosa hook 的会话状态目录（.mimosa/hook-state/*.lock）会在项目内被轮换删除，
// Metro file-map watch 到删除事件会 ENOENT 整进程崩溃——列入 blockList（file-map
// ignorePattern 取自 resolver.blockList）， watcher 与解析双双忽略。
config.resolver.blockList = [/[/\\]\.mimosa[/\\].*/];

module.exports = config;
