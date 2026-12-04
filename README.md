# SkyCompanion

Client-side Fabric mod for Hypixel SkyBlock (Minecraft 26.2): mining, fishing, foraging, slayer, Diana and dungeon tracking, profit per hour, collections, goals, a dashboard and a HUD. Read-only: it never sends packets or automates anything.

- `src/`: the mod (mod id `coaltracker`, jar `skycompanion-<version>+26.2.jar`)
- `website/`: the local Mining Analytics website (Node + Fastify + SQLite, React)
- `docs/`: plans, idea lists and audits
- `CLAUDE.md`, `PROJECT_ARCHITECTURE.md`, `TECHNICAL_DECISIONS.md`, `FEATURE_STATUS.md`, `IMPLEMENTATION_ROADMAP.md`: how the project works and why

Build: Java 25, then `./gradlew build`. The jar is in `build/libs/`.
