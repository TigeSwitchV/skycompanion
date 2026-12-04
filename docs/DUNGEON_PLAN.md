# Dungeon run log plan (S6)

Tige's pick of 2026-11-29. Built as mod 3.37.0 + app 1.31.0 (decisions DG1 to DG8 in TECHNICAL_DECISIONS.md). Tige's answers: runs F7, M5 and maybe M7 soon; loot = every chest bought minus its cost; Croesus matched back to the run; all costs count (chest, Kismet, consumables); end 5 min after the last run; HUD card only in the Dungeon Hub, never inside a dungeon; Master Mode floors separate. Follows the slayer pattern (SLAYER_PLAN.md, SL1-SL8).

## What other mods already do

Skyblocker and SkyHanni both show the value of a dungeon reward chest (and Croesus chests) when you look at it, and Skyblocker shows a live score. As far as I can tell neither keeps a per-run history (floor, time, score, profit) over weeks, nor runs/hr, nor ties it to a website, Compare Skills or a Discord recap. So the value of S6 is the history, like slayer.

## Design (recommended)

Dungeons becomes a new activity on the activity framework (AF1-AF10), like fishing, foraging and slayer.

| Part | What |
| --- | --- |
| Activity | `Activity.DUNGEONS`, key `dungeons`. Lifetime adds `byActivity.dungeons` only (additive, old jars ignore it). |
| Run start | Sidebar shows `The Catacombs (F7)` / `(M5)` and the run starts (Mort's start line / sidebar timer). |
| Run end | End-of-run summary in chat: `Team Score: 300 (S+)`, boss "Defeated ... in mm:ss", secrets, deaths. Leaving before the summary = run marked "not finished". |
| Session | Group of runs. Ends 5 min after the last run ends with no new run, or when another activity starts. |
| Per run | Floor (F1-F7, M1-M7 separate), class, score + grade, run time, deaths, secrets found, Catacombs and class XP from the `+X Catacombs Experience` lines. |
| Loot | Reward chests you open in the end room (Wood to Bedrock): items read from the chest menu, chest price from its "Open Reward Chest" cost. Croesus claims later matched to the run by floor and time. Priced like everything else (Bazaar, AH BIN, essence at Bazaar). |
| Costs | Chest price paid + Kismet Feathers used on rerolls. |
| Profit | Loot minus costs: profit per run, profit/hr. |
| Mod pages | Dungeons sidebar section: History (one row per run), Analytics (per floor: avg time, S+ rate, profit/run, runs/hr, best run), Account History line. Compare Skills main rate = runs/hr. |
| HUD | Dungeons card (runs, runs/hr, avg time, profit/hr, last run score + profit). Dungeons HUD layout added. |
| Recaps | Chat recap, Weekly page and Discord summary include dungeon sessions. |
| Website | Activity switch gets "Dungeons"; session page lists runs and chest loot. |

## Rule check

Inputs are chat lines, sidebar, tab and chest menus Hypixel already shows, read after they appear. Read-only, nothing sent, no automation, no clicks. The HUD only shows results of finished runs, never anything that helps during a run.

Not planned on purpose: map, puzzle/terminal solvers, secret waypoints, mob or key highlighting, live score calculation, party member checks, auto chest buying or "best chest" hints that click for you.

## Needs from Tige

A capture of 2 runs with `/skycompanion debug` on: the whole run, opening the end-room chests (buy at least one), and opening Croesus once. Line texts are from the wiki until then.
