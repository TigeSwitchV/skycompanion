# Feature Ideas, round 2

Second list of possible features (research of 2026-11-22, mod 2.20.0, app 1.15.0). Nothing here is approved or started. Pick by code.

## How this list was made

- Checked against `FEATURE_STATUS.md` so nothing already built is proposed. Unbuilt ideas from `FEATURE_IDEAS.md` are repeated and **keep their old code** (M1, E1, ...). New ideas continue the numbering (M8, E4, ...) or use new letters: **S** = other skills and activities, **G** = general SkyBlock quality of life.
- Unlike round 1, features other mods already have are allowed, because the goal is one day a fully comprehensive mod. The "Others" column says who already has it, so you know where you would be running two copies of the same thing.
- Sources: SkyHanni full feature list, Skyblocker README (both re-read today), Hypixel's Allowed Modifications page, and the 2021 Hypixel "QoL modifications" update quoted in the community petition against it.
- Not proposed again: A1 recap (built), M3 ability usage (built), E2 price alerts (built), M4 speed breakpoints (covered by the Upgrades page breakpoint table, 2.19.0), A2 profile awareness (being built now in its own thread).

### Rule check used for every idea

Hypixel's page: anything giving a "significant advantage" is disallowed; automation is "strictly disallowed" (macros, auto-clicking, auto-sprint, aim assist); no changes to how the client "interacts with and communicates with our server"; HUDs may not add information "normally unavailable to the player" (minimaps, other players' health, player distance are named as not allowed); anything not clearly allowed should be assumed disallowed. The 2021 SkyBlock QoL update added: no showing invisible entities, no changing player movement, no cancelling vanilla actions, no automatic interaction with menus.

Project rules on top: never send or change packets or run commands for the player; no Hypixel API polling for player data; read-only.

**Rule risk:** None = reads text Hypixel already shows you, or maths on your own data. Low = same, but a new kind of display. Borderline = ask before building. Avoid = against Hypixel's rules or the project rules.
**Effort:** S = about a day, M = a few days, L = a week or more. Chat or menu based ideas also need one capture from you first.

## Top picks

1. **E1. Real sales ledger.** Still the biggest hole: profit is an estimate from Bazaar prices and real sales are never seen. You hold stock and sell later, so this matters more for you than for most players.
2. **M2. Sky Mall and mining event log.** Explains good and bad sessions and stops them skewing averages, goal ETAs and the Upgrades baseline. Cheap, reuses the Fiesta stretch code.
3. **E4. Bazaar order watcher.** You hold sell offers. Remember your own orders from the Bazaar menu when you open it and warn in chat when one gets undercut, using the prices the mod already fetches.
4. **S1. Activity framework for other skills.** The foundation for going beyond mining. Every other-skill tracker (S2 to S8) is much cheaper once sessions, ledger and website work for any activity, not only mining.
5. **G13. Settings sync between your two PCs.** HUD layout, goals, waypoints, routes and alerts are per PC today. Syncthing is already set up for sessions, so this is mostly about which files to share and how to merge.

Quick wins (S effort, no new captures needed or nearly none): **M5** powder per hour, **G6** buff expiry notices, **G15** coin values on chat drop lines, **E7** sack value.

**Challenge before you pick:** most features since 2.2.0 are still "not yet run in a game" in `FEATURE_STATUS.md` (recap, ability usage, upgrades, price alerts, goals, routes). Every new feature stacks on code nobody has seen working on Hypixel. A short round of in-game checks first would be cheaper than fixing several features at once later. Also, you run SkyHanni and Skyblocker: where the "Others" column names them, building our own copy means two overlays doing the same thing unless you turn theirs off.

## Mining

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| M1 | Gear and stat change log (repeat) | Each change in Fortune / Speed / Pristine / held tool starts a "setup period"; website compares coins/hr before and after. Now cheaper: session files have the `gear` object since 2.19.0 | S to M | None | Nobody over time |
| M2 | Sky Mall and mining event log (repeat, top pick) | Log the daily Sky Mall perk and mining events (2x Powder, Gone with the Wind, Goblin Raid, Raffle, Better Together...) as stretches per session; filter and compare on the website | S to M | None | SkyHanni shows them live, no history |
| M5 | Powder per hour (repeat, quick win) | Mithril / Gemstone / Glacite powder per hour on a HUD line and per session. Powder gains are already counted for Coleweight | S | None | SkyHanni, Skyblocker, CHUD (live) |
| M6 | Scatha and worm counter (repeat) | Spawns, kills, "since last Scatha"; makes those Coleweight categories count live instead of on sync | S | None | SkyHanni partly |
| M7 | Sack-full / inventory-full warning (repeat) | Warn once and log time mined while drops were lost | S | None | Partly in SkyHanni |
| M8 | Commission tracker with history | Commissions done per hour, rewards (powder, tokens), which ones you skip. Blocked until the Commissions tab widget is turned on in /tablist | M | None | SkyHanni, Skyblocker, CHUD (live HUD) |
| M9 | Crystal Nucleus run tracker | Runs, time per run, parts found, loot value per run; feeds live Coleweight "Nucleus runs" | M | None | SkyHanni profit per run |
| M10 | Glacite Mineshaft and corpse tracker | Shafts entered, type, corpses looted, loot value, pity count, coins per hour in shafts | M | None | SkyHanni, Skyblocker |
| M11 | Treasure chest loot value | The chest counter exists (2.3.0); add what each Crystal Hollows chest gave and its value per hour | S to M | None. Do not highlight chests | SkyHanni partly |
| M12 | Pristine proc log for gems | Count Pristine procs and flawed gems; compare your real proc rate with the tab-list Pristine stat | S | None | Nobody over time |
| M13 | HOTM reader and perk planner | When you open /hotm, read perk levels and powder; show powder still needed, cost of next levels, and feed perks into the Upgrades calculator (the option B piece left out of 2.19.0) | M | None (only reads a menu you opened) | SkyHanni perk/powder display |
| M14 | Drill fuel cost in profit | Fuel use per hour from the fuel reading (2.3.0) priced and added as an automatic expense | S | None | Nobody |
| M16 | Flowstate tracker | Average Flowstate stacks, how often they reset and why (pause, warp), personal best | S | None | SkyHanni has live + PB |
| M17 | Mining heatmap of your routes | From the read-only block hook, store where your own broken blocks were; website heatmap of where blocks and coins come from on each route | M | None (only blocks you broke) | Nobody |

## Economy

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| E1 | Real sales ledger (repeat, top pick) | Read Bazaar instasell / filled offer / claim messages, NPC sells and your own Auction House sales ("[Auction] ... bought ... for ... coins"); actual vs estimated profit per day and week, average realized price, stock unsold | M | None | Nobody ties sales to profit |
| E3 | Forge profit ledger (repeat) ✅ **Built, mod 3.25.0 + app 1.26.0** | Read Forge slots when you open it; profit per forge and per slot-hour, history | M to L | None | NEU/Skyblocker recipes only |
| E4 | Bazaar order watcher (top pick) | When you open "Manage Orders", remember your orders (item, price, amount). Compare with the Bazaar prices the mod already fetches and say in chat when an offer is undercut or would fill. Never touches orders | M | None (public prices, menu you opened) | SkyHanni colours orders only while the menu is open |
| E5 | Item value tooltips | On any item: Bazaar buy/sell, lowest BIN, NPC price, craft cost | M | None | SkyHanni, Skyblocker, NEU |
| E6 | Net worth from what you have opened | Value of inventory, sacks, stash, storage, accessory bag seen in menus you opened. No API | L | None | Skyblocker, SkyHanni (API-based) |
| E7 | Sack value (quick win) | When you open a sack, total coin value per sack and overall | S | None | SkyHanni |
| E8 | Best form to sell, every material | Generalize the Hard Stone choice (Concentrated Stone vs Silex) to all materials: raw vs enchanted vs block, after crafting cost | S to M | None | SkyHanni "best sell method" per item |
| E9 | Purse ledger | Track purse changes from the sidebar; split income and spending per day (mining, sales, purchases, unknown) | M | None | Nobody keeps history |

## Analytics and website

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| A3 | Discord summary (repeat) ✅ **Built, mod 3.35.0** | Post the session recap to your own webhook; off by default | S | None (nothing to Hypixel) | Some mods |
| A5 | Session notes and tags | Write a note or tag on a session ("new route", "laggy lobby") in game or on the website; filter by tag | S | None | Nobody |
| A6 | Live session page | Website page that refreshes with the session in progress (the autosaved file), readable from your phone through server mode | S to M | None | Nobody |
| A8 | Monthly and yearly report | Same as the Weekly page, for months and a "year in review" | S | None | Nobody |
| A9 | Where your SkyBlock time goes | Hours per activity and coins per hour across everything (needs S1) | M | None | Nobody |

## Other skills and activities (needs S1 first)

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| S1 | Activity framework (replaces B1, top pick) | Make sessions, the ledger, goals, recap and the website work for any activity, with mining as the first one. Session files add an `activity` field only | L | None | Nobody has the long history |
| S2 | Farming tracker | Crops per hour, coins per hour, pests, visitor profit, contest results | M (after S1) | None | SkyHanni (very deep), Skyblocker |
| S3 | Fishing tracker | Catches, sea creatures per hour, rare drops, trophy fish, profit | M | None | SkyHanni, Skyblocker |
| S4 | Slayer tracker | Bosses per hour, spawn cost, drops, RNG meter, profit per boss | M | None | SkyHanni |
| S5 | Foraging tracker | Logs and coins per hour, Galatea items | M | None | Skyblocker HUDs |
| S6 | Dungeon run log | Floor, score, time, chest loot value (from the reward chest you open) and profit per run. No solvers, no map | M | None | Skyblocker chest profit |
| S7 | Kuudra profit log | Runs, tier, chest value, key cost, profit | M | None | Skyblocker, SkyHanni |
| S8 | Skill XP per hour | From the action bar "+X Farming (...)" lines; XP/hr and time to next level for non-maxed skills | S to M | None | SkyHanni, Skyblocker |
| S9 | Collection goals for any collection | The collection menu reader (2.7.0) for every collection, not only mining ones | S | None | Partly in SkyHanni |

## General quality of life

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| G1 | Chat filter and compactor | Hide or stack spammy lines (sack messages, lobby joins, profile lines); your choice per type | S to M | None (only changes what you see) | SkyHanni, Skyblocker |
| G2 | Event calendar and timers | Dark Auction, Jacob's contests, Cult of the Fallen Star, mayor terms (covers B2), Spooky, Jerry; computed from the SkyBlock clock, no API | S to M | None | SkyHanni, Skyblocker |
| G3 | Storage memory and search | Remember contents of chests, backpacks and ender chest pages you opened; preview on hover, "where is my X?" search | M to L | None (only what you saw) | Skyblocker, NEU |
| G5 | Waypoint import / export | Import routes from Coleweight / SkyHanni / Skytils formats via clipboard, export yours | S | Low (markers show through walls, see note) | SkyHanni ordered waypoints |
| G6 | Buff expiry notices (quick win) | Booster Cookie, God Potion and other timers already read from the tab list get a warning before they run out | S | None | Partly in SkyHanni |
| G7 | Pet tracker | Active pet, pet XP per hour, time to next level, from the tab list pet widget | S to M | None | SkyHanni partly |
| G8 | Item cooldown display | Cooldowns for any ability item, not only the pickaxe | S to M | None | Skyblocker |
| G13 | Settings sync between PCs (top pick) | Share HUD layout, goals, waypoints, routes and alerts between your two PCs through the Syncthing folder; newest change wins, per file | S to M | None | Nobody |
| G15 | Coin values on chat lines (quick win) | Add coin value to sack messages and RARE DROP lines | S | None | Skyblocker |

## Borderline or avoid

| Idea | Verdict | Why |
| --- | --- | --- |
| Boss / mob health bars, damage indicator | Borderline | Hypixel names "other player health indicators" as not allowed; mob bars are common in SkyHanni but in the grey zone |
| Slot lock, "block wrong clicks" | Borderline | 2021 update: no cancelling vanilla actions |
| Puzzle solvers (dungeons, fossil, metal detector) | Borderline, skip | Common in big mods but Hypixel's stance is vague, and they are an advantage |
| Mob / entity glow, highlighting through walls, showing invisible entities | Avoid | "Invisible entities" and "see around objects" rules |
| Minimaps, dungeon maps | Avoid | Named by Hypixel as not allowed |
| Quick navigation, warp buttons, "get from sacks", reparty, party finder joins | Avoid (project rule) | They send commands for you |
| Profile viewer of other players, API net worth | Avoid (project rule) | Needs Hypixel API player data |
| Smooth AOTE, movement or camera changes | Avoid | No changing movement or perspective |
| Anything automatic (clicking, mining, menus, ability casts, pass renew) | Never | Automation |

Note: route waypoints (2.2.0) already draw through walls. All big mods do this; keep G5 to your own route points and never extend it to hidden things.

## Open questions for Tige

1. In-game checks first, or new features now? (See the challenge above.)
2. Do you still run SkyHanni and Skyblocker? If yes, which of their features would you turn off if ours did the same?
3. Which other activities do you actually do (farming, fishing, slayer, dungeons, Kuudra)? That decides whether S1 is worth starting now.
4. Do you place Bazaar sell offers or mostly instasell when you sell? That decides E4.

## Sources
- Hypixel Allowed Modifications: https://support.hypixel.net/hc/en-us/articles/6472550754962/
- Petition quoting Hypixel's 2021 SkyBlock QoL rule update: https://www.change.org/p/hypixel-network-revert-disallowed-modification-change-for-hypixel-skyblock
- SkyHanni feature list: https://raw.githubusercontent.com/hannibal002/SkyHanni/beta/docs/FEATURES.md
- Skyblocker README: https://raw.githubusercontent.com/SkyblockerMod/Skyblocker/master/README.md
- Round 1 list: `FEATURE_IDEAS.md`

## Log
- 2026-11-22: first version written from research (no code changed).
