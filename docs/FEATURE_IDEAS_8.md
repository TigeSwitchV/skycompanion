# Feature Ideas, round 8

Eighth list of ideas (2026-12-09, SkyCompanion mod 4.0.0-beta.8 on main). Pick by code. No code changed.

## Status on 2026-12-17 (mod 4.0.0-beta.22 on main)

Shipped items are struck through in the tables below.

| State | Ideas |
| --- | --- |
| **Done** | RL1 + RL2 rule guard (4.0.0-beta.9), NV3 new-data dots (beta.10), NV1 keyboard and Back (beta.11), AC2 number source (beta.12), NV2 pins (beta.18), RL3 rules page (beta.19), NV4 page memory (beta.20) |
| **Left from the top 5** | U3 fractional break ticks (U1 and U2 done in 4.0.0-beta.42, U4 needed nothing), AC1 accuracy score |
| **Not started** | U3, U5, U6, AC1, AC3, AC4, PF4, PF5, V30 to V32, G38, M28, M29, E22, G39. The next round is `FEATURE_IDEAS_9.md` |
| **Correction** | Finding 9 was wrong: Sven Packmaster Tier V, Slayer Fragments and the Fishing Outpost revamp went live with 0.28 on 2026-12-08 (full patch notes on the wiki). Round 9 covers them |

Also merged since this list, not from it: Diana book drops priced (beta.15), setting descriptions behind Shift (beta.16), player model on the Account page (beta.17), Will-o'-wisp range sphere (beta.21, rounder in beta.22).

Tige asked for three things: new features, ways to improve the features we already have, and ways to improve the mod in general (performance, accuracy, visual, usability). The biggest news since round 7 is outside our code: **Hypixel released SkyBlock 0.28 "Mining Remastered" on 2026-12-08**, and some of it already breaks what the mod assumes. That gets its own section (U) and the top spot.

## How this list was made

- Read the source on `main` (326 Java files, about 58,800 lines, 106 test classes), `docs/FEATURES.md`, `FEATURE_STATUS.md` and rounds 1 to 7, so nothing built or already listed comes back as new. Repeats keep their old code and are only named in "Still open from earlier rounds".
- Read the wiki (hypixelskyblock.minecraft.wiki) through the built-in browser on 2026-12-09: the Changelog page, patch notes of December 1, 2 and 7, and the pages for Golemforge, Deep Caverns, Chapters, Copper Ingot, Smelting Talisman, Pet Growth, Golemheart Chamber, Block Strength, Sven Packmaster, Fishing Outpost, Dead Man's Hunt and Great Glacite Lake. Facts used below are from those pages; anything they don't confirm is marked "needs a capture".
- Round 7 and round 6 status tables are brought up to date in their own files (DS1, G36 and M26 struck; H3 and H5 marked live).
- New codes: **U** 0.28 update pack, **AC** accuracy, **RL** rule safety, **NV** navigation and usability. Older letters continue their numbering (PF4+, V30+, M28+, E22+, G38+).

### Rule check used for every idea

Same as every round: client-side only. Read what Hypixel already shows you (chat, tab list, sidebar, menus you open, public keyless resources) or your own saved data, and draw only on your own screen. No automation, no clicks or commands sent for you, no solvers or minigame help, no highlights through walls, no movement changes, never send or change packets (the Server card's approved ping stays the only exception), no Hypixel player API. Every idea below passes this. Where an idea sits close to a line, its row says which side it stays on.

**Size:** S = about a day, M = a few days, L = a week or more.

## What I found while looking

1. **0.28 is live (2026-12-08).** The wiki's Golemforge, Copper Ingot, Smelting Talisman and Pet Growth pages all list "Dec 8, 2026, 0.28". It rebuilt the Gold Mine as the **Golemforge** (Copper, Iron and Gold mines), rebuilt the **Deep Caverns** (Lapis Quarry, Redstone Caverns, Slimehill, Diamond Reserve), added a **Copper Ingot** collection, made Iron and Gold ore drop **Raw Iron / Raw Gold**, cut pure ores (Pure Coal 5 to 4, Pure Redstone 9 to 16-20, Pure Lapis 9 to 16-36), cut most mining collections to 9 tiers (Coal included), replaced Smelting Touch with a **Smelting Talisman**, changed NPC prices (Iron Ingot 2 to 3, Emerald 4 to 6, Lapis 1 to 0.5), replaced **Pet Luck with Pet Growth**, renamed Garden **Copper to Brass**, and made **mining speed count fractions of a tick** (a 10.5-tick block no longer always takes 11).
2. **The HUD won't show on the Golemforge.** `Mod.MINING_ISLANDS` lists "Gold Mine" but not "Golemforge". The same old island list is copied in `SpotifyIslands` and in a note in `Pages` (and island names in `ItemRepo`). Four places to fix by hand.
3. **Break Ticks still rounds up.** `BreakTicks` uses `Math.ceil(20/3 x strength / speed)`. With fractional ticks the average is the unrounded number, so every non-whole result now overstates break time (and M26's gem value per hour understates).
4. **Materials miss 0.28 items.** `materials.json` has no Copper, and Iron/Gold only list ingot forms, so Raw Iron and Raw Gold picked up on the new islands are not counted. Its NPC column still has Iron 2, Emerald 4, Lapis 1 (M26 made the items list win when it has a price, which may already cover this; needs a check).
5. **Pet Luck text is still assumed** in `DropText` ("(+20 ♣ Pet Luck)"). Drop lines may now say Pet Growth or nothing.
6. **The collection counter never tells you how wrong it was.** `CollectionCounter` counts pickups between two reads of the collection menu, and the second read silently replaces the count. That difference is the best accuracy measure the mod could have, and it is thrown away.
7. **Nothing stops a rule break in code.** The rules in `CLAUDE.md` (two Mixins only, one approved ping, allowed hosts, never `setAlwaysOnTop`) are checked by people reading. All web reads already go through `core/Net`, so a host allowlist would be one place.
8. **The dashboard has almost no keyboard use.** `DashboardScreen.keyPressed` handles Esc and Ctrl+F only: no arrows, no Back, no Tab between controls.
9. **Not live yet (wiki, 2026-12-09):** Sven Packmaster Tier V and the Fishing Outpost revamp are still shown as 0.27.4 release candidate, not released. Great Glacite Lake (new mineshafts, Glacite sea creatures), Guardian Slayer and the Dwarven Mines / Crystal Hollows remaster have no date.

## Top 5

| # | Idea | Kind | Size | Why |
| --- | --- | --- | --- | --- |
| 1 | **U1 to U4 "Ready for 0.28" pack** | Maintenance | M | Hypixel changed the islands, ores, prices and tick maths yesterday. Until this ships the HUD is off on the Golemforge, Raw Iron/Gold and Copper are not counted, and Break Ticks is wrong. Same idea as round 6's H pack, which went well |
| 2 | **AC1 Tracking accuracy score** | Accuracy | S | Every time you open a collection menu, log "counted 41,200, menu says 41,350: 99.6%". Per item, over time, on Feature Health. Turns "is the tracker right?" from a feeling into a number, and catches the next double count on day one |
| 3 | ~~**RL1 + RL2 Rule guard**~~ **Done 4.0.0-beta.9** | Rule safety | S | A test that fails the build if code adds a packet send, a third Mixin, `setAlwaysOnTop`, or a web host that is not on the allowed list; and `Net` refuses unknown hosts at run time. Friends now install from a public repo, so this protects them and you |
| 4 | ~~**NV1 Keyboard and Back in the dashboard**~~ **Done 4.0.0-beta.11** | Usability | S | Alt+Left / mouse back button returns to the last page, arrows move through lists, Tab between controls. The dashboard has over 50 pages and only Esc and Ctrl+F today |
| 5 | ~~**AC2 "Where does this number come from?"**~~ **Done 4.0.0-beta.12** | Accuracy / usability | S to M | Hover any coin or rate number: price source (Bazaar sell, NPC, BIN), price age, confirmed vs estimated units, hours behind it. Rule 3 made visible on every page, and the quickest way to spot a wrong price |

**Quick wins** (S, no capture needed): U1, U3, AC1, RL1, NV1, PF4.

## Challenges before you pick

- **0.28 first, then anything else.** Round 6's H pack showed patch fixes are worth more than new pages: a reader that quietly stops matching makes every page built on it wrong.
- **Raw Iron and Copper need one capture.** The wiki says what drops, not how the sack and pickup lines read on the new islands, or whether Raw Iron counts toward the Iron Ingot collection. Ten minutes on the Golemforge with the capture tool on settles it. Until then the materials stay marked unconfirmed (rule 3).
- **AC1 can look bad.** Co-op pickups, minions and Bazaar buys can move a collection without us seeing them, so the score will never be 100%. It shows the gap and its likely reasons; it never "fixes" anything.
- **Golemhearts have a tracing minigame.** A Golemheart Chamber is harvested by tracing a pattern on the block. G38 below only counts what you get; it never shows, predicts or traces the pattern. That would be minigame help, same line as the lockpick and Experiments.
- **AC3 changes what an average means.** Showing "since 0.28" next to your all-time average is fine; replacing the all-time average is your call, so it is an open question, not part of the idea.

## U: SkyBlock 0.28 "Mining Remastered" (live 2026-12-08)

Replaces round 6's H3 and H5 (now live). Readers and tables only; nothing new is sent or clicked.

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~U1~~ | ~~New mining islands, one island table~~ Done in 4.0.0-beta.42 (decisions GF1 to GF9) | Add Golemforge (and its mines) to the mining islands so the HUD and tracker run there; keep "Gold Mine" for old saves and History. Move island names from `Mod`, `SpotifyIslands`, the `Pages` note and `ItemRepo` into one `data/Island` table (name, skill, old names), with a test, the same way `Activity` became one table. Next island patch is a one-line change | S |
| ~~U2~~ | ~~0.28 materials and prices~~ Done in 4.0.0-beta.42 (decisions GF1 to GF9) | Copper as a new material at the end of `materials.json` (Copper Ingot, Enchanted Copper Ingot, Enchanted Copper Block), Raw Iron / Raw Gold as Iron and Gold forms once a capture confirms the names and collection rule, NPC column to Iron 3, Emerald 6, Lapis 0.5, Enchanted Charcoal 160. Collection catalog: Copper Ingot collection, 9-tier Coal/Iron/Gold/Lapis/Cobblestone for goal tiers. Old sessions keep their old prices (never revalue) | S to M |
| U3 | Fractional ticks in Break Ticks | Show the exact average ticks per block (10.5, not 11), keep the old whole-tick number as "worst case" in the tooltip. The patch note says leftover time carries over (capped by ping, per the Block Strength page), so the average is the right number for coins/hr. Also re-runs M26 gem value per hour with it | S |
| ~~U4~~ | ~~Pet Growth and renamed things~~ Nothing left to do (checked 2026-12-23): drop lines are read with any bonus text, no Garden Copper reader exists, smelted ingots are counted | Accept "Pet Growth" (U+E013 per the wiki) and no-bonus drop lines in `DropText` and the pet tracker; keep reading old "Pet Luck" lines in saves. Garden "Copper" is now "Brass" wherever we read Garden text. Smelting Talisman: ores may now arrive as ingots, so check the coal/iron/gold pickup path with a capture | S |
| U5 | Chapters progress page | Golemforge (3 chapters, 19 tasks) and Deep Caverns (4 chapters) joined the fishing islands' Chapters. Read `/chapters` or the NPC's chapter menu when you open it: tasks done / left per island, and the rewards still waiting. Read-only, like Commissions; never opens it for you | S to M |
| U6 | "What changed for me" note after 0.28 | One-off Home card for a week: the readers that hit on 0.28 islands so far (from Feature Health), what moved (pure ore drops, NPC prices) and which of your saved rates are from before the patch. Pairs with round 6's A16 patch impact report | S |

## AC: Accuracy

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| AC1 | Tracking accuracy score (top pick) | On each collection menu read, save (item, our count since the last read, the menu's change, time). Feature Health shows per item: last gap, average accuracy over 30 days, and a warning when one item is off by more than 2% twice in a row. The Coal tracker gets the same check against the Coal collection. Never changes saved totals | S |
| ~~AC2~~ | ~~Where does this number come from?~~ Done in 4.0.0-beta.12 | Shift-hover (or hover with a "?" mode on) any coin, rate or ETA: price rule used and its source, price age (`BazaarPrices.fetchedAt` already exists), units confirmed vs estimated, how many sessions and hours are behind an average, and odd sessions left out (DS3). One shared tooltip builder so every page gets it | S to M |
| AC3 | "Since this patch" averages | Next to each skill's average coins/hr, a second number using only sessions after the last patch that touched that skill (from a bundled patch list, like round 6's A16). The main average is unchanged unless you choose otherwise (open question 3) | S |
| AC4 | Stale price warning | When Bazaar data is more than 30 minutes old (the mod was offline, or the API failed), coin numbers get a small grey clock and the header says "prices from 14:05". Today an old price looks the same as a fresh one | S |

## RL: Rule safety

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~RL1~~ | ~~Rule guard test (top pick)~~ Done in 4.0.0-beta.9 | A JUnit test that scans the source: exactly the two approved Mixins in `coaltracker.mixins.json`; packet sends only in the Server card's ping class; no `setAlwaysOnTop`; no `api.hypixel.net` path outside `/resources/` and `/skyblock/bazaar` / `auctions`; no slot clicks or chat/commands sent. Runs in PR checks, so a red X shows before merge | S |
| ~~RL2~~ | ~~Allowed hosts in one place~~ Done in 4.0.0-beta.9 | `Net` gets a list of allowed hosts (Hypixel public endpoints, GitHub, NEU and SkyHanni repos, ninjune.dev, Spotify, Discord) and refuses anything else with a Feature Health line. Feature Health also lists every host contacted this session and how often, so a friend can see exactly what the mod talks to | S |
| ~~RL3~~ | ~~Rules page for friends~~ Done in 4.0.0-beta.19 (decisions RP1 to RP4) | A short "What SkyCompanion never does" page in General (no automation, no packets, nothing through walls, no player API, what goes online and why), linked from first-run setup. Same text as `CLAUDE.md`'s "Never build", in plain words | S |

## PF: Performance

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| PF4 | Dashboard open and page build time | PF2 timed tick steps and HUD cards. Add the dashboard: time to open, and build time per page (History, Analytics and Storage read the most data). Flag pages over 50 ms on Feature Health. Fix only what the numbers show | S |
| PF5 | Session index for long histories | If PF4 shows History/Analytics slow with hundreds of sessions: keep a small per-session summary file (rebuildable, safe to delete, like the website's index) so pages don't parse every session file. Only after PF4 numbers | M |

(Round 7's PF3 "measure start-up" is still open and pairs with PF4.)

## NV: Navigation and usability

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~NV1~~ | ~~Keyboard and Back (top pick)~~ Done in 4.0.0-beta.11 | Back history (Alt+Left, mouse button 4, a Back arrow in the header), arrows / Page Up / Page Down to scroll and move in lists, Tab and Shift+Tab between controls, Enter to open, number keys 1-6 for Settings tabs | S |
| ~~NV2~~ | ~~Pin pages to the top of the sidebar~~ Done in 4.0.0-beta.18 with the dashboard reorganization (decisions DR1 to DR5) | Right-click a page to pin it; pinned pages sit above the skill sections. With over 50 pages most people use five | S |
| ~~NV3~~ | ~~New-data dots~~ Done in 4.0.0-beta.10 (log pages only) | A small dot on a sidebar page when its data changed since you last opened it (new rare drop, new session, menu re-read). Clears when opened | S |
| ~~NV4~~ | ~~Remember scroll and filters per page~~ Done in 4.0.0-beta.20 (scroll, item search and page filters, saved across restarts) | Coming back to a page keeps its scroll, sort and filter instead of starting at the top | S |

## V: Visual

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| V30 | HUD fades while a menu is open | Cards drop to 30% opacity while a container menu or chat is open, so they don't cover the menu; back to normal when it closes. Switch in Settings > HUD | S |
| V31 | Island-aware card header | Tracker card header shows the island and zone you're in (Golemforge > Copper Mine, Deep Caverns > Slimehill), read from the tab list we already read, so a session on the new islands is obvious at a glance | S |
| V32 | Patch markers on graphs | Round 6's V27, now with 0.28 as the first real marker: a thin line on History/Analytics graphs at 2026-12-08 | S |

## New SkyBlock and game ideas

| ID | Idea | What it does | Size | Rule note |
| --- | --- | --- | --- | --- |
| G38 | Golemheart log | Golemheart Chambers per hour, Reassembled Golemhearts made (9 chambers each) and what you spent them on in the Golemforge shop. Counts results only | S | Never shows, predicts or traces the pattern |
| M28 | Copper and early-island rates | Coins/hr and collection/hr for Copper, Raw Iron, Raw Gold and the Deep Caverns layers, so What to Mine and Compare cover the new islands. Mostly free once U1 and U2 land | S | None |
| M29 | Pure ore share | Per session, how much of the coal (and other ores) came from Pure veins vs normal ore, from the block updates we already read (approved 2026-11-15). Shows what the 5 to 4 cut cost you | S to M | Reads block updates only, as today |
| E22 | Death cost log | Read the "you died" coin loss chat line: coins lost per day and per island, total since tracking. 0.28 changed coin loss on death (alpha notes say 10%; the wiki Death page is not updated yet), so the line needs a capture | S | None |
| G39 | Collection tier ETAs after the cut | 0.28 cut many collections to 9 tiers with new unlocks. Goals page shows the next tier, what it unlocks and ETA at your rate, for every collection you read | S | None |

## Still open from earlier rounds (not repeated)

- Round 7: RT2 what's new + check list, RT5 captures as tests, RT6 PR screenshots, DS2 lifetime vs sessions check, PF3, UX2 to UX6, CS1 to CS3, G37, E21, A18, S23, S24 (now waits for the Fishing Outpost release), V29.
- Round 6: M25, M27, E19 (folded into U2's NPC fix and AC4), A16, A17, S19 to S22 (S22 waits for Sven T5 release), G34, V27 (now V32).
- Round 5 and earlier: see each file's status table.

## Challenged or skipped

| Idea | Verdict | Why |
| --- | --- | --- |
| Golemheart pattern helper | Never | It's a minigame; showing or tracing the pattern is the same as a solver |
| Dead Man's Hunt riddle helper | Never | Community puzzle hunt; spoiling or solving it in the mod is help Hypixel didn't intend, and the wiki already tracks it |
| Auto-detect patches by reading the wiki | Skip | A new outside host. A bundled patch list updated by a thread (U6, AC3) does the same with no network |
| Sync the "what changed" checks to the website | Wait | RT2 is not built yet; do that first |
| Bigger dashboard redesign | Done as a reorganization (4.0.0-beta.18) | Tige reopened it on 2026-12-13; built as five sidebar sections plus pins, recent pages and an Enter jump in search, with the look unchanged (decisions DR1 to DR5) |

## Open questions for Tige

1. Which ideas do you want (codes)? I recommend the U pack first, then AC1 and RL1 + RL2, then NV1.
2. Can you do ten minutes on the Golemforge and Deep Caverns with the capture tool on (`/skycompanion debug`)? U2 and U4 need it to count Raw Iron, Raw Gold and Copper correctly.
3. AC3: keep the all-time average as the main number and show "since 0.28" beside it (recommended), or switch the main number to "since the last patch"?
4. Do you still mine coal on the Golemforge / Deep Caverns, or only Dwarven Mines, Hollows and Glacite? If not, U1 and M28 matter mostly for friends who are newer.
5. RL3: do you want a plain "what this mod never does" page for friends, or is the repo README enough?

## Sources

- Code on `main` at 4.0.0-beta.8: `core/Mod.java` (MINING_ISLANDS), `spotify/SpotifyIslands.java`, `gui/Pages.java`, `ticks/BreakTicks.java`, `materials.json`, `drops/DropText.java`, `collections/CollectionCounter.java`, `core/Net.java`, `gui/DashboardScreen.java`.
- Wiki (hypixelskyblock.minecraft.wiki, read 2026-12-09): Changelog; Changelog/2026/December 1 (0.27.4 RC, Mining Remastered Alpha), December 2 (Alpha #2: fractional ticks, "bumped to 0.28"), December 7 (Alpha #3, Scorpius patch: "0.28, which releases tomorrow"); Golemforge, Copper Ingot, Smelting Talisman, Pet Growth, Golemheart Chamber histories ("Dec 8, 2026, 0.28"); Deep Caverns, Chapters, Block Strength, Sven Packmaster, Fishing Outpost, Dead Man's Hunt, Great Glacite Lake.
- `FEATURE_IDEAS_6.md`, `FEATURE_IDEAS_7.md`, `docs/FEATURES.md`, project memory (`skyblock-knowledge/`).

## Log
- 2026-12-09: first version written (no code changed), against mod 4.0.0-beta.8.
- 2026-12-17: status table added, RL1, RL2, NV3 struck, finding 9 corrected (round 9).
