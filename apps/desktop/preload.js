/**
 * 安全 preload（contextIsolation）：只暴露白名单 IPC——渲染层（复用的 Web 资产）
 * 不获得 Node 能力；桌面能力（版本/检查更新）经 window.yanxiDesktop 显式提供。
 */
const { contextBridge, ipcRenderer } = require("electron");

contextBridge.exposeInMainWorld("yanxiDesktop", {
  platform: "win",
  version: () => ipcRenderer.invoke("app:version"), // → {version,commit,buildTime,environment}
  checkUpdate: () => ipcRenderer.invoke("app:check-update"),
});
