@echo off
rem ============================================================
rem  研析 YanXi · 双击启动：前台 Web + 后台 Admin（UTF-8 模板）
rem  生成命令（仓库根执行）：
rem    python -c "s=open('scripts/启动网页版.bat.tpl',encoding='utf-8').read(); d=s.replace('\n','\r\n').encode('gbk'); open('启动网页版.bat','wb').write(d)"
rem  - 端口被占自动换端口；就绪后自动打开浏览器
rem  - 关闭本窗口或按 Ctrl+C = 自动关闭服务并释放端口
rem  （产物必须 GBK：中文 Windows cmd 解析标准；自写路径一律正斜杠）
rem ============================================================
title 研析 YanXi · 前台+后台一键启动
cd /d "%~dp0"

rem ---------- 补 PATH：nodejs / pnpm / npm（双击环境的 PATH 可能缺） ----------
if exist "C:/Program Files/nodejs" set "PATH=%PATH%;C:/Program Files/nodejs"
if exist "%APPDATA%/npm" set "PATH=%PATH%;%APPDATA%/npm"
if exist "%LOCALAPPDATA%/pnpm" set "PATH=%PATH%;%LOCALAPPDATA%/pnpm"

rem ---------- 定位 Git Bash（where 结果含 Git 才算，排除 WSL 的 System32 bash） ----------
set "BASH="
if exist "C:/Program Files/Git/bin/bash.exe" set "BASH=C:/Program Files/Git/bin/bash.exe"
if not defined BASH if exist "C:/Program Files (x86)/Git/bin/bash.exe" set "BASH=C:/Program Files (x86)/Git/bin/bash.exe"
if not defined BASH if exist "%LOCALAPPDATA%/Programs/Git/bin/bash.exe" set "BASH=%LOCALAPPDATA%/Programs/Git/bin/bash.exe"
if not defined BASH (
  for /f "delims=" %%i in ('where bash.exe 2^>nul') do (
    if not defined BASH echo %%i | find "Git" >nul && set "BASH=%%i"
  )
)

if not defined BASH (
  echo [错误] 未找到 Git for Windows（Git Bash）。
  echo 注意：C:/Windows/System32/bash.exe 是 WSL 的 bash，不能用于本脚本。
  echo 请安装 Git for Windows：https://git-scm.com/download/win
  pause
  exit /b 1
)

where pnpm >nul 2>&1 || (
  echo [错误] 未找到 pnpm。请先安装：npm install -g pnpm
  pause
  exit /b 1
)

echo [环境] Git Bash：%BASH%
echo [启动] 正在拉起前台与后台，端口就绪后自动打开浏览器……
echo.
chcp 65001 >nul
"%BASH%" scripts/start-web-all.sh
set "EXITCODE=%ERRORLEVEL%"
chcp 936 >nul

echo.
if not "%EXITCODE%"=="0" (
  echo [提示] 服务异常退出（代码 %EXITCODE%），上方日志可定位原因。
) else (
  echo 服务已全部停止，端口已释放。本窗口可以关闭。
)
pause
