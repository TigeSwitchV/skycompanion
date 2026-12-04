# Feature Ideas, round 3

Third list of possible features (research of 2026-11-24, mod 3.6.0, app 1.21.0). Pick by code.

## Built since this list (updated 2026-11-25, mod 3.9.0)

Checked against `FEATURE_STATUS.md` and the 3.9.0 source. Rows below carry the same marks inline.

- ✅ **G20 Dailies checklist**: built in mod 3.7.0. Scope is Tige's pick: first daily commissions per island, forge slots, faction quests, Experimentation Table (hand tick). Matriarch, Kuudra keys and cake from the original idea were not included.
- ✅ **S13 Trophy fish collection**: built in mod 3.8.0 (Odger's menu read, Trophy Fish page, new-tier chat notice). No website part.
- ✅ **S14 Fishing luck report**: built in mod 3.8.0 (since-last per creature, your own 1-in-N average, Fishing Luck page, recap line, HUD line off by default).
- ➕ Not on this list but built: **real drop-down menus** for every dashboard choice control (mod 3.9.0).
- 🟡 Partly covered by earlier builds (the rest of the idea is still open):
  - **M5 Powder per hour**: Treasure Chests page shows chest powder/hr (3.5.0) and the Coleweight tracker counts powder gains from the Powders tab widget (2.15.0). No all-sources HUD line or per-session powder/hr yet.
  - **M18 Personal bests**: History page already has bests for coins/hr, coins, items and longest session (2.1.0). Per material/method, best day, uptime streak and the "new record" chat line are not built.
  - **M13 HotM perk planner**: Break Ticks reads perks from /hotm (3.2.0). Powder cost and hours-to-afford are not built.
  - **M20 Lobby log**: the heatmap already saves the lobby name per session (2.24.0). The new vs old lobby comparison is not built.

All of the above are still waiting on an in-game check.

## How this list was made

- Checked against `FEATURE_STATUS.md` and `CLAUDE.md`, so nothing already built is proposed. Built since round 2: M2 event log, M11 treasure chests, M17 heatmap, E2 price alerts, E7 sack value, A2 profiles, G8 (drill only), S1 + S3 (activity framework with fishing), accessories finder, Break Ticks, route waypoints revamp (Coleweight clipboard covers most of G5).
- Unbuilt ideas from rounds 1 and 2 are repeated with **their old code**. New ideas continue the numbering: M18+, E10+, A10+, S10+, G16+.
- Features other mods already have are allowed (goal: one day a fully comprehensive mod). The "Others" column says who has it, so you know where you would run two copies.
- Weighted toward what you actually play: mining, fishing, **slayer** and **foraging** (your answer of 2026-11-22). You run SkyHanni and Skyblocker.
- Sources: SkyHanni feature list (re-read today), Skyblocker 6.3 and 6.5 changelogs (Apr and May 2026), Hypixel patch notes, the rules page.

### Rule check used for every idea

Same as round 2. Hypixel: no automation, no "significant advantage", no changing how the client talks to the server, no HUD information "normally unavailable to the player", plus the 2021 SkyBlock rules (no invisible entities, no movement changes, no cancelling vanilla actions, no automatic menu clicks). Project rules: read-only, never send or change packets or run commands for you, no Hypixel API polling for player data.

**Rule risk:** None = reads text Hypixel already shows you, or maths on your own data. Low = same, new kind of display. Borderline = ask first. Avoid = against the rules.
**Effort:** S = about a day, M = a few days, L = a week or more. Chat or menu based ideas need one capture from you first.

## Top picks

1. **G16. Feature health page.** About 15 versions (2.17.0 to 3.6.0) are still "not yet run in a game". This page lists every reader (chat, tab list, menus) and shows whether it has seen real Hypixel text yet, last time it matched, and parse errors. One play session tells us what works without you testing feature by feature. Cheapest way to clear the backlog.
2. **S4. Slayer tracker.** You play slayer and the activity framework now exists, so this is the next tracker on top of fishing: bosses per hour, spawn cost, drops, profit per boss, RNG meter progress (S10), XP to next level.
3. **E1. Real sales ledger (third time).** Profit is still an estimate from Bazaar prices. Reading your own sell, claim and NPC-sell messages gives actual coins earned against estimated, across every activity now, not only mining.
4. **S5 + S12. Foraging and Hunting tracker.** Logs and coins per hour on Galatea, plus shards per hour and attribute progress from the Attribute menu you open. Second activity you play that has no tracker.
5. **G23. Rare drop log.** One list of every RARE DROP / PET DROP / RNG drop across all activities, with date, Magic Find shown in the message, value at the time, and "kills/catches since last". Feeds the recap and website. Optional F2-style screenshot on big drops (saved locally only).

Quick wins (S effort, little or no capture needed): **M5** powder per hour (partly built), **M18** personal bests (partly built), **A5** session notes and tags, **G6** buff expiry notices, **G15** coin values on chat drop lines.

**Challenge before you pick:** the stack of unconfirmed features keeps growing, and old jars (3.2.0 to 3.5.0) may still be sitting in your LOLZ mods folder next to 3.6.0, which can cause duplicate-mod crashes or odd behaviour. I'd suggest G16 first, or simply one session with `/coaltracker debug` running so I can check every reader against a fresh capture. Also: SkyHanni already has a slayer profit tracker and RNG meter display. If you use theirs, S4 is mostly about the long history on the website, which theirs lacks.

## Mining

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| M1 | Gear and stat change log (repeat) | Each change in Fortune / Speed / Pristine / tool starts a "setup period"; coins/hr before and after. Session files already carry `gear` | S to M | None | Nobody over time |
| M5 | Powder per hour (repeat, quick win) 🟡 partly: chest powder/hr 3.5.0, Powders widget 2.15.0 | Powder per hour from all sources on a HUD line and per session (the counts already exist for Coleweight and chests) | S | None | SkyHanni, Skyblocker live |
| M6 | Scatha and worm counter (repeat) | Spawns, kills, "since last Scatha", live Coleweight category | S | None | SkyHanni partly |
| M7 | Sack-full / inventory-full warning (repeat) | Warn once and log time mined while drops were lost | S | None | SkyHanni partly |
| M8 | Commission history (repeat) | Commissions per hour, rewards, skipped ones. Needs the Commissions tab widget turned on | M | None | SkyHanni, Skyblocker live |
| M9 | Crystal Nucleus run tracker (repeat) | Runs, time per run, parts, loot value | M | None | SkyHanni |
| M10 | Glacite Mineshaft and corpse tracker (repeat) | Shafts, type, corpses, loot value, coins per hour in shafts | M | None | SkyHanni, Skyblocker |
| M12 | Pristine proc log (repeat) | Real proc rate against the Pristine stat | S | None | Nobody over time |
| M13 | HotM perk planner (repeat, smaller now) 🟡 partly: perks read in Break Ticks 3.2.0 | Break Ticks already reads perks from /hotm. Add powder still needed, cost of next levels, and "hours of mining to afford" from your powder/hr | S to M | None | SkyHanni partly |
| M14 | Drill fuel cost in profit (repeat) | Fuel use per hour priced as an automatic expense | S | None | Nobody |
| M16 | Flowstate tracker (repeat) | Average stacks, resets and why, best | S | None | SkyHanni |
| M18 | Personal bests (new, quick win) 🟡 partly: History page bests since 2.1.0 | Best hour, best session, best day, longest uptime streak, per material and method; chat line when you beat one | S | None | Nobody across sessions |
| M19 | "What should I mine now?" (new) | Ranks the materials and methods you have actually mined by today's coins/hr, using your own past rates times today's prices | S to M | None | Nobody (others use generic rates) |
| M20 | Lobby log (new) 🟡 partly: lobby name saved per session by the heatmap 2.24.0 | Server id and lobby day from the tab list/scoreboard per session; compare coins/hr in new vs old lobbies (Crystal Hollows lobbies decay) | S | None | Nobody |
| M21 | Fossil excavation profit log (new) | Scrap used, fossils and dust found, value per excavation. No solver | S to M | None. Never solve the grid | SkyHanni has the solver |

## Economy

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| E1 | Real sales ledger (repeat, top pick) | Read Bazaar sell/claim, NPC sell and your own AH sale messages; actual vs estimated profit per day and week, stock unsold | M | None | Nobody ties sales to profit |
| E3 | Forge profit ledger (repeat) ✅ **Built, mod 3.25.0 + app 1.26.0** | Read Forge slots when you open it; profit per forge and per slot-hour | M to L | None | Recipes only elsewhere |
| E4 | Bazaar order watcher (repeat) | Remember your orders from "Manage Orders"; chat note when undercut. Never touches orders | M | None | SkyHanni colours only while open |
| E5 | Item value tooltips (repeat) | Bazaar, lowest BIN, NPC price, craft cost on any item | M | None | SkyHanni, Skyblocker, NEU |
| E6 | Net worth from menus you opened (repeat) | Inventory, sacks, storage, accessory bag values. No API | L | None | Skyblocker, SkyHanni |
| E8 | Best form to sell, every material (repeat) | Raw vs enchanted vs block after crafting cost, for all materials | S to M | None | SkyHanni per item |
| E9 | Purse ledger (repeat) | Purse changes from the sidebar, split by source per day | M | None | Nobody keeps history |
| E10 | Hours to afford (new) | For any goal item (from the Upgrades page or typed in), how many hours of your best activity pay for it at your real coins/hr | S | None | Nobody |
| E11 | Bits shop value (new) | Coins per bit for each bits shop item from Bazaar/AH prices; best buy with your bits balance from the tab list | S | None | SkyHanni |

## Analytics and website

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| A3 | Discord summary (repeat) ✅ **Built, mod 3.35.0** | Session recap to your own webhook, off by default | S | None | Some mods |
| A5 | Session notes and tags (repeat, quick win) | Note or tag on a session, filter by tag | S | None | Nobody |
| A6 | Live session page (repeat) | Website page that follows the session in progress, readable on your phone through server mode | S to M | None | Nobody |
| A8 | Monthly and yearly report (repeat) | Weekly page for months and "year in review" | S | None | Nobody |
| A9 | Where your SkyBlock time goes (repeat, now possible) | Hours and coins/hr per activity across everything; S1 is built, so this is ready | S to M | None | Nobody |
| A10 | Activity comparison (new) ✅ **Built, mod 3.15.0 + app 1.24.0** | One table: mining vs fishing vs slayer vs foraging, coins/hr, XP/hr, best and recent, so you can see which pays best for you this week | S | None | Nobody |

## Other skills and activities (S1 is built)

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| S4 | Slayer tracker (repeat, top pick) | Bosses per hour, spawn cost, drops, profit per boss, kill time, XP to next level | M | None | SkyHanni (live, no history) |
| S10 | RNG meter progress (new, with S4) | Read the meter from chat and the RNG menu you open; ETA to the selected drop at your bosses/hr | S | None | SkyHanni display |
| S5 | Foraging tracker (repeat, top pick) | Logs and coins per hour, Galatea items, tree gifts | M | None | Skyblocker HUDs |
| S12 | Hunting and shards tracker (new) | Shards caught per hour, by type and method; attribute levels from the Attribute menu you open, shards still needed and their Bazaar cost | M | None | SkyHanni partly |
| S13 | Trophy fish collection (new, adds to fishing) ✅ **Built, mod 3.8.0** | Which trophy fish and tiers you have (from Odger's menu), what's missing, catches since last | S to M | None | SkyHanni counter |
| S14 | Fishing luck report (new, adds to fishing) ✅ **Built, mod 3.8.0** | Rare sea creatures per catch against the expected rate; "catches since last" per creature | S | None | SkyHanni partly |
| S2 | Farming tracker (repeat) | Crops/hr, coins/hr, pests, visitors, contests | M | None | SkyHanni (very deep) |
| S6 | Dungeon run log (repeat) | Floor, score, time, chest loot value, profit per run. No solvers or map | M | None | Skyblocker |
| S7 | Kuudra profit log (repeat) | Runs, tier, chest value, key cost, profit | M | None | Skyblocker, SkyHanni |
| S8 | Skill XP per hour (repeat) | From action bar "+X Skill" lines; XP/hr and time to next level | S to M | None | SkyHanni, Skyblocker |
| S9 | Collection goals for any collection (repeat) ✅ **Built, mod 3.16.0 + app 1.25.0** | Existing collection reader for every collection | S | None | SkyHanni partly |

## General quality of life

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| G16 | Feature health page (new, top pick) ✅ **Built, mod 3.18.0** | Every reader shows "seen in game: yes/no", last match, parse errors; export a short report for me | S | None | Nobody |
| G23 | Rare drop log (new, top pick) | All rare drops across activities with value, Magic Find and "since last"; optional local screenshot on big drops | S to M | None | SkyHanni per activity |
| G20 | Dailies checklist (new) ✅ **Built, mod 3.7.0** (commissions, forge, faction quests, experiments) | Things reset daily/weekly that you do (forge, Matriarch, Kuudra keys, cake, dailies) ticked off from chat messages | S to M | None | SkyHanni /shtodos partly |
| G21 | Wrong gear warning (new) | When an activity starts (e.g. mining) and your armor or pet belongs to another one, a single chat warning | S | None (warning only, no swapping) | Nobody |
| G18 | Notification history (new) | Every alert the mod sent (ability, fuel, prices, goals, events) in one list with time | S | None | Nobody |
| G1 | Chat filter and compactor (repeat) | Hide or stack spammy lines by type | S to M | None | SkyHanni, Skyblocker |
| G2 | Event calendar and timers (repeat) | Dark Auction, Jacob, Cult of the Fallen Star, mayors, Spooky, computed from the SkyBlock clock | S to M | None | SkyHanni, Skyblocker |
| G3 | Storage memory and search (repeat) | Remember what was in chests and backpacks you opened; search | M to L | None | Skyblocker, NEU |
| G6 | Buff expiry notices (repeat, quick win) | Warning before Cookie / God Potion / other timers run out | S | None | SkyHanni partly |
| G7 | Pet tracker (repeat) | Pet XP per hour, time to next level, from the tab list | S to M | None | SkyHanni partly |
| G13 | Settings sync between PCs (repeat) | HUD layout, goals, routes, alerts shared through the Syncthing folder | S to M | None | Nobody |
| G15 | Coin values on chat lines (repeat, quick win) | Value on sack messages and RARE DROP lines | S | None | Skyblocker |

## Borderline or avoid (new this round)

| Idea | Verdict | Why |
| --- | --- | --- |
| Slayer miniboss / boss highlight, lines to mobs | Avoid | Highlighting entities and drawing to them is the "see through walls" category |
| Blaze dagger helper, Yang glyph warnings | Borderline | Combat assistance; common in SkyHanni but an advantage |
| Fishing hotspot radar, wormhole locator | Borderline | Locates things you can't see yet |
| Greenhouse layout paste preview | Low, but farming only | Fine if you farm; you said you don't |
| Fossil, Chronomatron, Ultrasequencer, Superpairs helpers | Avoid | Solvers |
| Mouse lock / sensitivity reducer | Borderline | Changes input; Skyblocker and SkyHanni ship it, Hypixel has not ruled |
| Anything automatic, command buttons, API profile lookups, minimaps | Never | Same as round 2 |

## Open questions for Tige

1. Feature health page (or one capture session) first, or straight to a new feature?
2. Slayer: which bosses and tiers do you run, and do you use SkyHanni's slayer tracker today?
3. Foraging: Galatea trees, Hunting/shards, or both?
4. Are the old coaltracker jars (3.2.0 to 3.5.0) gone from the LOLZ mods folder?

## Sources
- SkyHanni feature list: https://raw.githubusercontent.com/hannibal002/SkyHanni/beta/docs/FEATURES.md
- Skyblocker 6.5.0 (May 2026): https://modrinth.com/mod/skyblocker-liap/version/v6.5.0+26.1.2
- Skyblocker 6.3.0 (Apr 2026): https://modrinth.com/mod/skyblocker-liap/version/v6.3.0+26.1.1
- Hypixel SkyBlock 0.21.3 patch notes: https://hypixel.net/threads/hypixel-skyblock-0-21-3-year-of-the-seal.5853900
- Hypixel Allowed Modifications: https://support.hypixel.net/hc/en-us/articles/6472550754962/
- Earlier rounds: `FEATURE_IDEAS.md`, `FEATURE_IDEAS_2.md`

## Log
- 2026-11-24: first version written from research (no code changed).
- 2026-11-25: marked what was built since (G20 in 3.7.0, S13 + S14 in 3.8.0, drop-downs in 3.9.0) and ideas partly covered by earlier builds (M5, M13, M18, M20).
