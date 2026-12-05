# SkyCompanion

Client-side Fabric mod for Hypixel SkyBlock (Minecraft 26.2): mining, fishing, foraging, slayer, Diana and dungeon tracking, profit per hour, collections, goals, a dashboard and a HUD. Read-only: it never sends packets or automates anything.

## Install

1. Minecraft 26.2 with Fabric Loader (0.20.1 or newer) and Fabric API.
2. Download `skycompanion-loader-…+26.2.jar` from the newest [release](https://github.com/TigeSwitchV/skycompanion/releases) and put it in your `mods` folder. Remove any older `coaltracker-*.jar` or `skycompanion-*.jar` there (not the loader).
3. Start the game. The loader downloads the newest SkyCompanion and loads it in the same launch. Every later start checks for a new build (waits at most 5 s; offline it uses the last one). `/skycompanion update` shows the status, and can pin or roll back a version.

The loader only talks to GitHub, before you join any server. Open the dashboard with `/skycompanion`.

## Source

- `loader/`: the SkyCompanion Loader (mod id `skycompanion_loader`)
- `src/`: the mod (mod id `coaltracker`, jar `skycompanion-<version>+26.2.jar`)
- `website/`: the local Mining Analytics website (Node + Fastify + SQLite, React)
- `docs/`: plans, idea lists and audits
- `CLAUDE.md`, `PROJECT_ARCHITECTURE.md`, `TECHNICAL_DECISIONS.md`, `FEATURE_STATUS.md`, `IMPLEMENTATION_ROADMAP.md`: how the project works and why

Build: Java 25, then `./gradlew build`. The jar is in `build/libs/`.
