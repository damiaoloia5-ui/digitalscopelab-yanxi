/**
 * 本地更新源（48.P11 测试基础设施）：静态服务 release/ 下的 NSIS 产物与 latest.yml。
 * 用途：自动更新 E2E 演练（v1.0.0 → v1.0.1 推送）——不依赖任何外部更新服务；
 * 生产更新源由用户未来部署（D4 对象存储终点 DEFERRED）。
 *
 * 安全：文件名白名单（仅 [A-Za-z0-9._-] 单段，无子目录无穿越）+ resolve 后根边界二次校验。
 * 用法：node dev-update-server.js（端口 55000；/updates/* → release/）
 */
const http = require("node:http");
const fs = require("node:fs");
const path = require("node:path");

const PORT = 55000;
const ROOT = path.join(__dirname, "release");

const MIME = {
  ".yml": "text/yaml",
  ".exe": "application/octet-stream",
  ".json": "application/json",
  ".png": "image/png",
};

http
  .createServer((req, res) => {
    // 只服务 /updates/ 前缀；basename 白名单（无子目录/无穿越面）
    const rel = decodeURIComponent(req.url).replace(/^\/updates\/?/, "");
    if (!/^[A-Za-z0-9._-]+$/.test(rel)) {
      res.writeHead(400);
      res.end("bad path");
      return;
    }
    const target = path.resolve(ROOT, rel);
    if (!target.startsWith(ROOT + path.sep)) {
      res.writeHead(403);
      res.end("forbidden");
      return;
    }
    if (!fs.existsSync(target) || !fs.statSync(target).isFile()) {
      res.writeHead(404);
      res.end("not found");
      return;
    }
    res.writeHead(200, { "Content-Type": MIME[path.extname(target)] || "application/octet-stream" });
    fs.createReadStream(target).pipe(res);
  })
  .listen(PORT, () => {
    console.log(`[yanxi] dev update server on http://localhost:${PORT}/updates/ -> ${ROOT}`);
  });
