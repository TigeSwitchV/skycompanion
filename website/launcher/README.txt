Mining Analytics
================

A local website for the history saved by the SkyBlock Mining Suite mod. It runs only on this
computer (http://127.0.0.1:3000) unless you switch on server mode, works offline and with Minecraft
closed, and sends nothing to the internet.

First time
----------
1. Install Node.js LTS from https://nodejs.org (default options). Nothing else is needed.
2. Double-click "Start Mining Analytics.bat". Your browser opens the dashboard.
3. Optional: double-click "Create desktop shortcut.bat".

Every day
---------
- Start: "Start Mining Analytics.bat" (or the desktop shortcut). If it is already running it just opens the page.
- Stop: the "Stop Mining Analytics" button on the Settings & Data page, "Stop Mining Analytics.bat",
  or close the minimised "Mining Analytics server" window.

Where things are
----------------
- Session files (the original records): the mod's folder,
  %APPDATA%\PrismLauncher\instances\26.2\minecraft\config\coaltracker\sessions
  (change it on the Settings & Data page).
- data\analytics.db   the database. It can always be rebuilt from the session files.
- data\backups\       database backups made from the Settings & Data page.
- data\exports\       exports saved from the Settings & Data page.
- data\logs\server.log  what the app did, and any errors.

Server mode (one server, several gaming PCs)
--------------------------------------------
See SERVER-SETUP.txt: Syncthing copies each PC's session files to the server, which runs this app
as a Windows service that other devices at home or on Tailscale can open.

Updating: replace server.mjs, the web folder and the .bat files with the new ones. Keep the data folder.
