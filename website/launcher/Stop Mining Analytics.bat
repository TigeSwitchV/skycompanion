@echo off
rem Asks Mining Analytics to shut down cleanly (closes the database, then exits).
powershell -NoProfile -Command "try { Invoke-WebRequest -UseBasicParsing -Method POST -Headers @{ 'X-Mining-Analytics' = '1' } -TimeoutSec 5 http://127.0.0.1:3000/api/shutdown | Out-Null; 'Mining Analytics stopped.' } catch { 'Mining Analytics was not running.' }"
timeout /t 3 >nul
