# Scatha and worm counter (M6) plan
Plan for counting Worm and Scatha spawns and kills in the Crystal Hollows. Not built yet, waiting on Tige's answers. Skipped by Tige for now (2026-11-29).

## What already exists
- **Scatha-Pro** (Modrinth) is a dedicated Scatha farming mod and lists Fabric 26.2. It already has worm/Scatha kill counters (lobby, session, daily), spawn streaks, the 30 s spawn cooldown bar, pet drop counters, kills since last pet drop, spawn alerts and a drop chance calculator. It was updated about a week ago.
- SkyHanni covers part of it.
- Only SkyCompanion can do the parts below: live Coleweight (Scatha Kills = 1 CW per 8, Worm Kills = 1 CW per 12 in the ninjune table), worms/Scathas saved with each mining session in History and on the website, and lifetime totals.

## How it would work (read-only)
- **Spawns:** chat line "You hear the sound of something approaching..." (from the wiki, needs a capture). Worm vs Scatha is told apart by the mob name tag that appears near you.
- **Kills:** the game sends no kill chat line. A kill would count when a Worm/Scatha you hit disappears with its health at 0, read from entity data the client already gets. Nothing is sent or changed. Other possible check: the bestiary count when /be is opened.
- **Pet drops:** read the pet drop chat line (wording needed from a capture).
- **Saved:** per session `worms`, `scathas`, `scathaPets`; lifetime in a new additive `scatha` block so old files still load.

## Options
- A. Small: just feed the numbers into Coleweight, sessions, History, lifetime. Use Scatha-Pro for the live overlay and alerts.
- B. Full: A plus a HUD card (worms, Scathas, Scatha %, since last Scatha, spawns per hour, cooldown timer) and a Scatha page with pet drop log.

## Log
- 2026-11-29: plan written, questions sent.
- 2026-11-29: Tige skipped it for now. Not built.
- 2026-12-22: idea G41 (4.0.0-beta.39) counts worm spawns per Scatha pet from the spawn chat line. The kill counter in this plan is still not built.
