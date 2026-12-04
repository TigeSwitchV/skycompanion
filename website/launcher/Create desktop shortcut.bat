@echo off
rem Puts a "Mining Analytics" shortcut on your desktop that runs the launcher.
cd /d "%~dp0"
powershell -NoProfile -Command "$s = (New-Object -ComObject WScript.Shell).CreateShortcut([Environment]::GetFolderPath('Desktop') + '\Mining Analytics.lnk'); $s.TargetPath = '%CD%\Start Mining Analytics.bat'; $s.WorkingDirectory = '%CD%'; $s.WindowStyle = 7; $s.Save(); 'Shortcut created on your desktop.'"
timeout /t 3 >nul
