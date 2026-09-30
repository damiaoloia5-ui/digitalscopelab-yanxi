@echo off
rem ============================================================
rem  研析 YanXi · 双击启动：前台 Web + 后台 Admin
rem  - 端口被占自动换端口；就绪后自动打开浏览器
rem  - 关闭本窗口或按 Ctrl+C = 自动关闭服务并释放端口
rem  （GBK 编码；调 bash 前切 UTF-8 控制台以正确显示其输出）
rem ============================================================
title 研析 YanXi · 前台+后台一键启动
cd /d "%~dp0"

rem ---------- 定位 Git Bash ----------
set "BASH="
if exist "C:\Program Files\Gitinash.exe" set "BASH=C:\Program Files\Gitinash.exe"
if not defined BASH if exist "C:\Program Files (x86)\Gitinash.exe" set "BASH=C:\Program Files (x86)\Gitinash.exe"
if not defined BASH if exist "%LOCALAPPDATA%\Programs\Gitinash.exe" set "BASH=%LOCALAPPDATA%\Programs\Gitinash.exe"
if not defined BASH (
  for /f "delims=" %%i in ('where bash.exe 2^>nul') do if not defined BASH set "BASH=%%i"
)

if not defined BASH (
  echo [错误] 未找到 Git Bash（bash.exe）。
  echo 请先安装 Git for Windows：https://git-scm.com/download/win
  pause
  exit /b 1
)

echo [环境] Git Bash：%BASH%
echo [启动] 正在拉起前台与后台，端口就绪后自动打开浏览器……
echo.
chcp 65001 >nul
"%BASH%" scripts/start-web-all.sh
chcp 936 >nul

echo.
echo 服务已全部停止，端口已释放。本窗口可以关闭。
pause
