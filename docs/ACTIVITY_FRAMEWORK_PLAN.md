# Activity framework (S1): audit and plan

Tige's request of 2026-11-22: idea S1 from `FEATURE_IDEAS_2.md`. Status: Tige answered on 2026-11-22: besides mining they play fishing, slayer and foraging; build S1 together with the first tracker; sessions split automatically when the activity changes; track only in each activity's areas. First tracker: fishing (Tige's pick). Fishing is detected by what the player does (rod cast and catches, in any area), not by a list of areas. Built 2026-11-22 as mod 2.23.0 + app 1.17.0 (decisions AF1 to AF10 in TECHNICAL_DECISIONS.md); Tige's lava fishing capture (capture-20261122-110651) was used for the catch lines. Differences from the plan below: the website column is `activity` (not `skill`), and the `/coaltracker activity` override was not built because detection is by what you do.

## What the code assumes today (mod 2.22.0, app 1.16.0)

| Part | How it is tied to mining |
| --- | --- |
| When the mod runs | `Mod.shouldRun()`: Crystal Hollows plus `extraAreas`, or anywhere on SkyBlock if `hollowsOnly` is off. No idea of "what am I doing". |
| What is counted | `MaterialRegistry` (29 materials in `materials.json`, all mining). Pickups from inventory, sacks and stash are counted only if the item is one of these. Adding crops is mostly data, not code. |
| Session file | Format 2. Every field is mining shaped: `blocksMined`, `miningMethod`, `efficiency`, `fiesta`, `ability`, `coleweight`, `gear`. No `activity` field. |
| Lifetime file | Top-level `units`, `coins`, `activeMs` are mining totals. Rule 1 says their meaning can never change, so farming coins can not be added to them. |
| Goals, recap, HUD | Work per material, so they would mostly work for any item. Goal ETAs use "last 10 sessions that collected the item", which is already activity-neutral. |
| Website | One `sessions` table plus `session_materials`; every page treats a session as a mining session. A table called `session_activity` already exists, but it means walking / mining / waiting inside the efficiency analyzer, so the new concept needs a different column name (`skill`). |

## Proposed design (lean)

1. **Activity = skill of a session.** New session field `activity` (`"mining"`, `"farming"`, ...). Files without it are read as mining, so all old sessions keep working. Add-only, readable by older versions.
2. **Detection by area**, automatic: Crystal Hollows, Dwarven Mines, Glacite Tunnels and Mineshafts are mining; the Garden is farming; and so on for whatever Tige plays. `/coaltracker activity <name>` overrides it for the current session.
3. **One session per activity.** Walking from the Hollows to the Garden ends the mining session and starts a farming one. A mixed session would make every per-hour number meaningless.
4. **Items belong to an activity.** `materials.json` gets an `activity` tag (all current entries = mining, keys and order untouched). New items are appended only when a real tracker for that skill is built.
5. **Mining-only modules stay mining-only.** Efficiency, Fiesta, Coleweight, ability usage, mining method, blocks mined and the drill cooldown attach only to mining sessions and do nothing elsewhere.
6. **Lifetime file:** top-level totals stay mining forever. Other activities go into a new `byActivity` block (same shape as `byProfile`), which older versions ignore and keep.
7. **HUD:** one HUD that shows the current activity's numbers in the same place. Mining-only lines hide outside mining.
8. **Website:** an activity switch at the top that filters every page, defaulting to Mining. Mining-only pages (Efficiency, Fiesta, Upgrades, ability) hide for other activities. One migration adds `skill` to `sessions`; old rows become mining.

## Challenge

S1 on its own adds nothing Tige can see. All of it is plumbing whose shape depends on the first non-mining tracker. Recommended: build S1 together with the first real tracker (for example S2 farming or S8 skill XP), and generalise only what that tracker needs. Building the framework alone means guessing what farming or fishing needs, and the guesses are likely to be wrong.

Also, SkyHanni already does deep live farming and fishing tracking. The value we add is the long history and the website, not the live HUD.

## Questions for Tige

1. Which activities do you actually play besides mining (farming, fishing, slayer, dungeons, Kuudra, foraging)? Which one first?
2. Build S1 together with that first tracker (recommended), or the framework alone?
3. One session per activity, split automatically when the area changes (recommended), or one session with a per-activity breakdown?
4. Should the mod track only when you are in an activity's area (like the Hollows rule today), or everywhere on SkyBlock?

## Effort

Framework alone: mod about 2.23.0 + app 1.17.0, L. With a first tracker: plus M for the tracker.
