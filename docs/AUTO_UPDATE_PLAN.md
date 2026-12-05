# Auto-update on launch: SkyCompanion Loader

Tige's request of 2026-12-05: one jar in the mods folder that keeps SkyCompanion up to date on every launch, without a download-then-restart (like Polar Client). Tige is the only user and overrode the earlier "looks like a RAT" rejection.

## Options offered
1. **In-mod loader with restart fallback (chosen).** A small loader jar loads the newest build into the same launch through Fabric Loader internals (the way Essential's loader does it); if a Fabric Loader update breaks that, it falls back to the mods folder and one restart.
2. Update on game close: only normal Fabric loading, but a build arrives one launch late.
3. Prism pre-launch script: the most robust and updates the same launch, but it is not part of the mod.

## How it works
See decisions UL1 to UL8 in `TECHNICAL_DECISIONS.md`.

## Tige's answers (2026-12-05)
- Every merge to main goes out automatically.
- Private repo + token or public: Tige made the main repo public (2026-12-05) so friends need no token.
- 5 s longest wait at start.

## Install (you or a friend)
1. Install Fabric Loader 0.20.1+ for Minecraft 26.2 and Fabric API.
2. Download `skycompanion-loader-X+26.2.jar` from the newest release on https://github.com/TigeSwitchV/skycompanion/releases and put it in the mods folder. Remove any older `coaltracker-*.jar` / `skycompanion-*.jar` (not the loader).
3. Start the game. The loader downloads the newest SkyCompanion and loads it in the same launch; every later start checks for a new build (at most 5 s).
