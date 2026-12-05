# Auto-update on launch: SkyCompanion Loader

Tige's request of 2026-12-05: one jar in the mods folder that keeps SkyCompanion up to date on every launch, without a download-then-restart (like Polar Client). Tige is the only user and overrode the earlier "looks like a RAT" rejection.

## Options offered
1. **In-mod loader with restart fallback (chosen).** A small loader jar loads the newest build into the same launch through Fabric Loader internals (the way Essential's loader does it); if a Fabric Loader update breaks that, it falls back to the mods folder and one restart.
2. Update on game close: only normal Fabric loading, but a build arrives one launch late.
3. Prism pre-launch script: the most robust and updates the same launch, but it is not part of the mod.

## How it works
See decisions UL1 to UL8 in `TECHNICAL_DECISIONS.md`.

## Open questions for Tige (defaults in use)
- Every merge to main goes out (default) or only builds marked ready.
- Private repo + read-only token per PC (default) or a public repo with the jars only.
- 5 s longest wait at start (default).

## One-time setup per PC
1. Make a fine-grained token at https://github.com/settings/personal-access-tokens/new: only repository TigeSwitchV/skycompanion, permission Contents: Read-only.
2. Put `skycompanion-loader-1.0.0+26.2.jar` in the Prism mods folder (the old SkyCompanion jar may stay; it is cleaned up when the game closes).
3. Start the game, copy the token, run `/skycompanion update token`, restart once. From then on every start checks for a new build.
