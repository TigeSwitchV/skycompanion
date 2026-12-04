@echo off
rem Starts the Mining Analytics backend (which also serves the website) and opens it in your browser.
rem Everything runs on this computer only, at http://127.0.0.1:3000.
setlocal
cd /d "%~dp0"
title Mining Analytics launcher

where node >nul 2>nul
if errorlevel 1 (
  echo.
  echo Node.js is not installed.
  echo Install the LTS version from https://nodejs.org ^(default options^), then run this again.
  echo.
  pause
  exit /b 1
)

node -e "require('node:sqlite')" >nul 2>nul
if errorlevel 1 (
  echo.
  echo Your Node.js is too old for Mining Analytics ^(it needs the built-in SQLite module^).
  echo Install the current LTS version from https://nodejs.org, then run this again.
  echo.
  pause
  exit /b 1
)

call :health
if not errorlevel 1 (
  echo Mining Analytics is already running. Opening it...
  start "" http://127.0.0.1:3000
  exit /b 0
)

echo Starting Mining Analytics...
start "Mining Analytics server (close this window to stop)" /min node --disable-warning=ExperimentalWarning server.mjs

for /l %%i in (1,1,30) do (
  call :health
  if not errorlevel 1 goto ready
  timeout /t 1 /nobreak >nul
)

echo.
echo Mining Analytics did not start. The last lines of the log:
echo ------------------------------------------------------------
powershell -NoProfile -Command "if (Test-Path 'data\logs\server.log') { Get-Content 'data\logs\server.log' -Tail 15 } else { 'No log file was written.' }"
echo ------------------------------------------------------------
echo Full log: %CD%\data\logs\server.log
pause
exit /b 1

:ready
start "" http://127.0.0.1:3000
exit /b 0

:health
powershell -NoProfile -Command "try { Invoke-WebRequest -UseBasicParsing -TimeoutSec 2 http://127.0.0.1:3000/api/health | Out-Null; exit 0 } catch { exit 1 }"
exit /b %errorlevel%
