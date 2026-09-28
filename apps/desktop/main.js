/**
 * YanXi 桌面端主进程（48.P11：Electron 壳——在线功能为主，离线 P13）。
 * - 渲染层复用 Web 资产（YANXI_WEB_URL 环境变量；默认生产 URL，dev 脚本指向 Next dev server）
 * - 单实例锁；托盘（关闭最小化到托盘）；全局快捷键 Ctrl+Alt+Y 显示/隐藏
 * - 自动更新（electron-updater generic 本地/自托管源——不绑定任何厂商更新服务）
 * - 安全基线：contextIsolation + nodeIntegration:false；外部链接转系统浏览器
 */
const { app, BrowserWindow, Tray, Menu, globalShortcut, shell, ipcMain, dialog } = require("electron");
const path = require("node:path");

const WEB_URL = process.env.YANXI_WEB_URL || "http://localhost:3000";
const bootMark = Date.now(); // 启动性能测量基线（48.P11：<3s）
let mainWindow = null;
let tray = null;

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1200,
    height: 800,
    minWidth: 960,
    minHeight: 640,
    show: false,
    autoHideMenuBar: true,
    title: "研析 · 考研真题智能训练",
    webPreferences: {
      preload: path.join(__dirname, "preload.js"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });
  mainWindow.loadURL(WEB_URL);
  mainWindow.once("ready-to-show", () => {
    mainWindow.show();
    // 启动性能（48.P11 验收：<3s）
    console.log(`[yanxi] window ready in ${Date.now() - bootMark}ms`);
  });
  // 外部链接（a target=_blank / http 跳转域外）走系统浏览器
  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (!url.startsWith(WEB_URL)) {
      shell.openExternal(url);
      return { action: "deny" };
    }
    return { action: "allow" };
  });
  // 关闭 → 托盘（不退出；托盘菜单可真退出）
  mainWindow.on("close", (e) => {
    if (!app.isQuitting) {
      e.preventDefault();
      mainWindow.hide();
    }
  });
}

function createTray() {
  // 无图标资源时的兜底：用默认 icon（assets/icon.png 缺失不致命）
  try {
    tray = new Tray(path.join(__dirname, "assets", "icon.png"));
  } catch {
    return; // 图标缺失时跳过托盘（开发环境可接受）
  }
  tray.setToolTip("研析 · 考研真题智能训练");
  tray.setContextMenu(
    Menu.buildFromTemplate([
      { label: "显示主窗口", click: () => mainWindow && mainWindow.show() },
      { label: "检查更新", click: () => checkForUpdates(true) },
      { type: "separator" },
      {
        label: "退出",
        click: () => {
          app.isQuitting = true;
          app.quit();
        },
      },
    ])
  );
  tray.on("double-click", () => mainWindow && mainWindow.show());
}

function checkForUpdates(manual) {
  try {
    const { autoUpdater } = require("electron-updater");
    autoUpdater.checkForUpdates();
    if (manual) {
      dialog.showMessageBox({ message: "正在检查更新…", buttons: ["好"] });
    }
  } catch (e) {
    // 更新源不可达（离线/本地源未启动）不弹错误（AI/更新均为增强层原则）
    console.log("[yanxi] updater unavailable:", e.message);
  }
}

const gotLock = app.requestSingleInstanceLock();
if (!gotLock) {
  app.quit();
} else {
  app.on("second-instance", () => {
    if (mainWindow) {
      mainWindow.show();
      mainWindow.focus();
    }
  });

  app.whenReady().then(() => {
    createWindow();
    createTray();
    // 全局快捷键：Ctrl+Alt+Y 显示/隐藏
    globalShortcut.register("CommandOrControl+Alt+Y", () => {
      if (!mainWindow) return;
      if (mainWindow.isVisible()) {
        mainWindow.hide();
      } else {
        mainWindow.show();
        mainWindow.focus();
      }
    });
    // 启动后延迟检查更新（不打断首屏）
    setTimeout(() => checkForUpdates(false), 5000);
  });
}

app.on("will-quit", () => globalShortcut.unregisterAll());
app.on("window-all-closed", () => {
  // 关闭即藏托盘：不退出（Windows 桌面习惯）
});

// 渲染层 IPC（preload 白名单转发）
ipcMain.handle("app:version", () => ({
  version: app.getVersion(),
  commit: process.env.YANXI_BUILD_COMMIT || "unknown",
  buildTime: process.env.YANXI_BUILD_TIME || "unknown",
  environment: process.env.YANXI_BUILD_ENV || "dev",
}));
ipcMain.handle("app:check-update", () => checkForUpdates(true));
