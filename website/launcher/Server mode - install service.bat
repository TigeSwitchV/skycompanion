@echo off
rem Turns this PC into the Mining Analytics server:
rem   1. switches on server mode (other devices on your network / Tailscale can view the site),
rem   2. installs Mining Analytics as a Windows service that starts with Windows, no login needed,
rem   3. opens port 3000 in the firewall for your home network and Tailscale only.
rem Run it on the server PC only, with right-click > "Run as administrator".
setlocal
cd /d "%~dp0"
title Mining Analytics server setup

net session >nul 2>nul
if errorlevel 1 (
  echo This needs administrator rights. Right-click this file and pick "Run as administrator".
  pause
  exit /b 1
)

where node >nul 2>nul
if errorlevel 1 (
  echo Node.js is not installed. Install the LTS version from https://nodejs.org ^(default options^), then run this again.
  pause
  exit /b 1
)
node -e "require('node:sqlite')" >nul 2>nul
if errorlevel 1 (
  echo Your Node.js is too old for Mining Analytics. Install the current LTS version from https://nodejs.org, then run this again.
  pause
  exit /b 1
)

rem Stop the normal (non-service) app if it is running, so the port is free.
powershell -NoProfile -Command "try { Invoke-WebRequest -UseBasicParsing -Method POST -Headers @{ 'X-Mining-Analytics' = '1' } -TimeoutSec 3 http://127.0.0.1:3000/api/shutdown | Out-Null } catch {}"

if not exist "MiningAnalyticsService.exe" (
  echo Downloading the service wrapper ^(WinSW 2.12.0 from github.com/winsw/winsw^)...
  powershell -NoProfile -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest -UseBasicParsing -OutFile 'MiningAnalyticsService.exe' https://github.com/winsw/winsw/releases/download/v2.12.0/WinSW-x64.exe"
  if not exist "MiningAnalyticsService.exe" (
    echo Download failed. Download WinSW-x64.exe from https://github.com/winsw/winsw/releases/tag/v2.12.0 ,
    echo put it in this folder, rename it to MiningAnalyticsService.exe and run this again.
    pause
    exit /b 1
  )
)

echo Switching on server mode in data\config.json...
if not exist data mkdir data
powershell -NoProfile -Command "$f='data\config.json'; $c=@{}; if (Test-Path $f) { try { $j=Get-Content $f -Raw | ConvertFrom-Json; $j.PSObject.Properties | ForEach-Object { $c[$_.Name]=$_.Value } } catch {} }; $c['network']=$true; $c | ConvertTo-Json | Set-Content -Encoding UTF8 $f"

MiningAnalyticsService.exe status | find /i "NonExistent" >nul
if not errorlevel 1 (
  MiningAnalyticsService.exe install
) else (
  MiningAnalyticsService.exe stop >nul 2>nul
)
MiningAnalyticsService.exe start

echo Opening port 3000 for your home network and Tailscale...
netsh advfirewall firewall delete rule name="Mining Analytics" >nul 2>nul
netsh advfirewall firewall add rule name="Mining Analytics" dir=in action=allow protocol=TCP localport=3000 remoteip=LocalSubnet,100.64.0.0/10 profile=any >nul

echo.
echo Done. Mining Analytics now runs as a Windows service and starts with Windows.
echo   On this PC:        http://127.0.0.1:3000
echo   On other devices:  http://%COMPUTERNAME%:3000   (or this PC's IP address / Tailscale name)
echo Logs: %CD%\data\logs
echo.
start "" http://127.0.0.1:3000
pause
