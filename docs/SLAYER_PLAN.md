# Slayer tracker plan (S4 + S10)

Tige's pick of 2026-11-29. Built as mod 3.36.0 + app 1.30.0 (decisions SL1 to SL8 in TECHNICAL_DECISIONS.md). Tige's answers: yes, all slayers, end 5 min after the last boss killed, quest cost only, slayer XP yes, RNG meter on the HUD too, HUD lines as listed.

## What other mods already do

SkyHanni (which Tige runs) has a **Slayer Profit Tracker** (per slayer type, session + total: drops, quest cost, profit) and a **Slayer RNG Meter display**. It has no per-session history, no bosses/hr over time, no website, no Compare Skills, no Discord recap. So the value of S4 is the history and how slayer fits into the rest of SkyCompanion, not the live numbers.

## Design (recommended)

Slayer becomes a new activity on the activity framework (AF1-AF10), like fishing and foraging.

| Part | What |
| --- | --- |
| Activity | `Activity.SLAYER`, key `slayer`. Lifetime adds `byActivity.slayer` only (additive, old jars ignore it). |
| Detection | Session starts on the `SLAYER QUEST STARTED!` chat line. Ends N min after the last quest ended with no new quest (default 5 min), or when you start another activity. |
| Boss runs | Per quest: slayer type + tier (from the start line and the tab `Slayer:` widget, e.g. "Revenant Horror V"), spawn time (sidebar "Slay the boss!"), slain time (`NICE! SLAYER BOSS SLAIN!`), complete / failed. Gives bosses/hr, average spawn time, average kill time. |
| Costs | Quest cost from the tier price table (Aatrox "Slashed Pricing" halves it, read from the tab Mayor/Minister). |
| Drops | `RARE DROP!` / `VERY RARE DROP!` / `CRAZY RARE DROP!` / RNG meter drop lines, plus pickups and `[Sacks]` lines during the session. Priced the same way as other activities (Bazaar, AH BIN for AH-only drops). |
| Profit | Drops minus quest cost: profit/hr, profit per boss. |
| Slayer XP | `Next LVL in X XP` from the quest complete message; MAX for maxed slayers (your Zombie is 9 = max). |
| RNG meter (S10) | Stored XP from the quest complete message; the selected drop and its goal from the RNG Meter menu when you open it. Shows %, bosses left, ETA in hours at your own bosses/hr. |
| Mod pages | Slayer sidebar section: History, Analytics (per type + tier), RNG Meter. Account History line. Compare Skills main rate = bosses/hr. |
| HUD | Slayer card (bosses/hr, profit/hr, profit/boss, avg kill time, RNG %). Slayer layout added to HUD layouts (copies Anywhere on first use, like the others). |
| Recaps | Chat recap, Weekly page and Discord summary include slayer sessions. |
| Website | Activity switch gets "Slay"; session page shows boss runs and drops. |

## Rule check

All inputs are chat lines, sidebar, tab and menus Hypixel already shows. Read-only, nothing sent, no automation. Not planned on purpose: boss spawn alerts, mini-boss highlighting, anything that changes how you fight.

## Needs from Tige

A capture of 2-3 boss runs with `/skycompanion debug` on, opening the RNG Meter menu once. Exact line texts (start, spawn, slain, complete, RNG line) must be confirmed against it before release.
