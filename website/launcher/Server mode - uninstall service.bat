@echo off
rem Removes the Mining Analytics Windows service and its firewall rule. Your data folder is kept.
rem Server mode stays on in data\config.json; set "network" to false there to make it local-only again.
setlocal
cd /d "%~dp0"
net session >nul 2>nul
if errorlevel 1 (
  echo This needs administrator rights. Right-click this file and pick "Run as administrator".
  pause
  exit /b 1
)
if exist "MiningAnalyticsService.exe" (
  MiningAnalyticsService.exe stop
  MiningAnalyticsService.exe uninstall
)
netsh advfirewall firewall delete rule name="Mining Analytics" >nul 2>nul
echo Mining Analytics service removed. You can still start it by hand with "Start Mining Analytics.bat".
pause
