# Feature Ideas, round 6

Sixth list of possible features, functional and visual (research of 2026-12-05, SkyCompanion mod 3.68.0, app 1.34.0). Pick by code. No code changed.

This round started from a deep read of how SkyBlock works today (wiki + patch notes), not from other mods. The biggest finding: **Hypixel changed or is about to change several things our readers depend on.** That gets its own section (H) and the top spot.

## How this list was made

- Read the Hypixel SkyBlock wiki (hypixelskyblock.minecraft.wiki; the official wiki closed on 2026-07-21): every 2026 patch note, plus the pages for mining, HotM, commissions, mineshafts, block strength, fortune, pristine, Bazaar, Accessory Power, Magic Find, Loadouts, pity, fishing, Galatea, hunting, slayer and time systems. A summary of the game is now kept in project memory (`skyblock-knowledge/`).
- Checked against `CLAUDE.md`, `FEATURE_STATUS.md`, `FEATURE_IDEAS.md` to `_5.md`, `VISUAL_IDEAS.md` and the source, so nothing built is proposed again.
- **Built since round 5, removed:** G23 rare drop log (3.54.0), E16 price alerts any item (3.52.0), G32 settings file (3.53.0), V22 snap guides (3.51.0), V24 job bar (3.55.0), M19 what to mine (3.57.0). Off-list: progression guide (3.58.0), server card (3.60.0), Discord charts (3.61.0), auto-update loader (3.67.0). V17 sparklines: the tracker card already has one since 3.0.0; only the other cards lack it.
- **Dropped after checking the code:** "open the wiki for an item" (item list already has the W key), "minister perk on the Mayor card" (Fiesta already reads mayor and minister), "daily commission bonus" (Dailies already reads it).
- New codes continue the old numbering: M25+, E19+, A16+, S19+, G33+, V25+. New letter **H** = Hypixel update readiness. Unbuilt ideas from round 5 keep their codes and are listed at the end in one line each.

### Rule check used for every idea

Hypixel allowed modifications + the 2021 SkyBlock rules: no automation, no menu clicks or commands sent for you, no changing what the client sends, nothing hidden shown (no ESP, X-ray, mob/ore highlights through walls), no movement changes, no cancelling vanilla actions. Project rules: read-only, never send or change packets, no Hypixel player API. Every idea below reads chat, tab, sidebar, menus you open, public keyless resources or your own saved data, and only draws on your own screen.

**Rule risk:** None = reads what Hypixel already shows you, or maths on your own data. Low = same, new kind of display. **Size:** S = about a day, M = a few days, L = a week or more. "Others" = whether SkyHanni, Skyblocker or Firmament already do it.

## Status on 2026-12-07 (mod 3.92.0 on main)

Shipped items are struck through in the tables below.

| State | Ideas |
| --- | --- |
| **Done** (merged and released) | H pack part 1: H1 mostly, H2 (0.27.3 strengths), H4, H6 (3.69.0). E20 Accessory Power per coin (3.72.0, then "AP to max" 3.75.0). G35 Loadout awareness (3.84.0), which also covers V26 (loadout on the tracker card) and the old M1 gear log. V25 Hypixel skill colours (3.87.0). G33 reader broke alert (3.106.0), V28 sparklines on every card (3.107.0). M26 gem value per block (4.0.0-beta.8). G36 reset clock card (4.0.0-beta.7) |
| **Waiting for Hypixel** | H1 rest (Accessory Bag tab widget, Jacobus cost: need a capture). **H3 Mining Remastered and H5 Pet Growth went live in 0.28 on 2026-12-08** and were round 8's top pick (`FEATURE_IDEAS_8.md`, U1 to U4): done in 4.0.0-beta.42 except fractional break ticks (U3) |
| **Not started** | M25, M27, E19, A16, A17, S19, S20, S21, S22, G34, V27 (round 8 folds E19 into U3) |

Also shipped since this list, not from it: Diana shards (3.70.0), Profit Tracker per skill + settings in six tabs + merged duplicate settings (3.77.0 to 3.81.0), SkyCompanion title/pause/options/loading screens (3.92.0). Open PRs not from this list: mining session names + method filter (PR 15), hitbox outlines (PR 16), real ping on the Server card (PR 18).

The next round is `FEATURE_IDEAS_7.md`.

## Top 5

| # | Idea | Kind | Size | Why now | Others |
| --- | --- | --- | --- | --- | --- |
| 1 | ~~**H1 to H6 "Ready for 0.27.3 and 0.28" pack**~~ **Part 1 done 3.69.0** | Maintenance | M | 0.27.3 (Nov 17) rebuilt the Accessory Bag, renamed Magical Power, changed gem block strengths, moved compacting into sacks and reworked Magic Find. 0.28 "Mining Remastered" (on Alpha Dec 1-2, "bumped to 0.28") changes coal and pure ores, adds Copper, and makes mining speed use fractional ticks. Several of our readers and tables are now wrong or soon will be | Each mod patches its own |
| 2 | ~~**G35 Loadout awareness**~~ **Done 3.84.0** | Functional | S to M | Loadouts (0.26) bundle armor, equipment, pet, HotM tree, power and tuning in one named slot. Tagging sessions with the loadout gives "coins/hr per loadout" (the long-wanted M1 gear log, almost free) and lets Wrong Gear check one name instead of every piece | None |
| 3 | ~~**G33 "A reader broke" alert**~~ **Done 3.106.0** | Functional | S | Feature Health already counts matches per reader. After a Hypixel patch, a reader that matched every day and then stops is a strong sign. One toast ("Accessory Bag reader has not matched since Nov 17") turns silent breakage into a to-do | None |
| 4 | ~~**G36 Reset clock card**~~ **Done 4.0.0-beta.7 (daily, cookie, election; Rift + Experiments wait for a capture)** | Functional + visual | S | Real-time resets are scattered: midnight ET (dailies, commission bonus), Experimentation bonus 00:00 GMT, free Rift infusion every 4 h, next Bits payout (30 min), Agatha/Miria contest every SkyBlock day, election end. One card with the next few | SkyHanni has some timers, not one list |
| 5 | **A16 Patch impact report** | Analytics | S | We now know the dates of every 2026 patch. Coins/hr before and after each patch from your own sessions, per activity. 0.28 nerfs pure ores and Hypixel says Dwarven/Hollows are next, so this will matter for coal mining | None |

**Quick wins** (S, no capture needed): H2, H3a, G36, A16, V25, E19.

## Challenges before you pick

- **Do H before new features.** Two of the readers most likely broken (Accessory Bag, sack compacting) feed pages you use (Accessories, Sacks, the tracker itself). Building new pages on top of broken readers makes testing harder.
- **The Accessories finder may now be half redundant.** Since 0.27.3, Hypixel's own bag has a slot per accessory, a "Missing First" sort, search, and shows how to get each one. What Hypixel does not do is price them or plan the cheapest path to a target. I'd keep only that part (coins per Accessory Power, the target planner) and drop our own missing list. Your call.
- **0.28 is not live yet.** H3 should be built behind the real patch notes, so I'd prepare the pure maths now (H2) and wait for the release text for the rest.
- **The untested pile is still there.** Round 5 said ~30 versions were unconfirmed in game; it is more now. G33 helps, but one play session with Feature Health open is still the cheapest check.

## H: Hypixel update readiness (new)

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| H1 | Accessory Bag revamp **Mostly done 3.69.0 (AP rename, Divine 28, reader still matches). Open: tab widget reader, Jacobus cost from the menu (need a capture)** | Re-capture the new bag (fixed slot per accessory, 0.27.3) and fix the reader. Read the new Accessory Bag tab widget (total Accessory Power, selected power, Tuning Points, slots) so a value is known without opening the bag. Rename "Magical Power" to "Accessory Power" everywhere (mod + website). Planner: add Jacobus slot cost when the plan needs more slots (cost cut to ~870M total) and drop Rift Prism +11 | M | None | SkyHanni/Skyblocker show AP |
| ~~H2~~ | ~~Break Ticks maths~~ **Done 3.69.0 (0.27.3 strengths; fractional ticks wait for 0.28)** | New block strengths (Ruby 2,500, Topaz 3,500, Jasper/Onyx/Aquamarine/Citrine/Peridot 4,000). When 0.28 lands, the fractional-tick carry-over means average ticks = strength x 30 / speed without rounding (softcap 4), so "breakpoints" mostly vanish. Show both until then | S | None | SkyHanni partly |
| H3 | Mining Remastered (0.28) **Waiting for 0.28 release** | a) data: Coal collection 9 tiers, new Copper Ingot material + collection, Raw Iron / Raw Gold drops, pure ores 5 to 4 (Redstone 16-20, Lapis 16-36), NPC Iron 3 / Emerald 6 / Lapis 0.5, Ench Charcoal 160. b) readers: Golemforge and Deep Caverns chapters, Smelting Talisman, renamed Brass in the Garden. Build when the release notes are out | M | None | Each mod |
| ~~H4~~ | ~~Compactors inside sacks~~ **Done 3.69.0 (no change needed, netted since 2.14.0)** | 0.27.3 made Personal Compactors (one per skill) compact straight into sacks. Re-check the 2.1x sack auto-compact double-count fix against a capture | S | None | n/a |
| H5 | Pet Growth **Waiting for Pet Growth release** | Pet Luck becomes Pet Growth (+1% pet XP per point) and many pet drops become COMMON. Pet tracker XP/hr and the rare-drop names need checking when it releases | S | None | n/a |
| ~~H6~~ | ~~Magic Find rework~~ **Done 3.69.0** | RARE DROP now means base chance 5% or less, overflow MF gives multiple copies in one drop, cap 500, slayer bosses roll every drop. Rare drop log and slayer tracker must accept "2x" drops and several drops per kill | S | None | n/a |

## Mining

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| M25 | Mineshaft pity in our own log | Read the Glacite Tunnels pity counter (tab widget / Pity menu, 0 to 2,000), log portals per hour and pity used per portal, "about N minutes to a guaranteed portal" at your current rate. Display only, no portal finding | S | None | SkyHanni shows the live counter; nobody logs it over time |
| ~~M26~~ | ~~Gem value per block after the economy change~~ **Done 4.0.0-beta.8 (prices were 3 to 4/5/6 by gem, not 4 to 6)** | Rough gem NPC prices went up (4 to 6) and block strengths down in 0.27.3. Re-rank gems by coins per second of mining (value / break time) using your speed, for What to Mine | S | None | None |
| M27 | Glacite cold cost | Log time spent with Cold below your resistance (mining speed -0.5% per point) per Glacite session, and coins/hr lost to it | S | None | None, but low value |

## Economy

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| E19 | NPC price change watch | Hypixel now changes NPC prices in patches (crops, gems, iron, lapis). Read NPC sell prices from the public items resource we already download, keep the last value, and toast "NPC price of Rough Topaz changed 3 to 5". Feeds the price rule so we never use a stale NPC table | S | None | None |
| ~~E20~~ | ~~Accessory Power per coin, honest version~~ **Done 3.72.0 (+ AP to max 3.75.0)** | Part of H1: price per AP that includes slots, recombs and tier jumps, with the new rarity AP table (C3 U5 R8 E12 L16 M22) | S | None | SkyHanni has a basic one |

## Analytics and website

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| A16 | Patch impact report (top pick) | Bundled list of patch dates (from the wiki changelog); per activity, coins/hr and drops per hour in the 2 weeks before vs after each patch. Website page + one dashboard card | S | None | None |
| A17 | Magic Find effect on your drops | Since MF now affects every drop, show rare drops per 100 kills at each MF band you actually played with (your own data only, never wiki odds) | S | None | None |

## Other skills and activities

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| S19 | Tree Gift log | Each Tree Gift on Galatea: your share %, tree size, rewards, value, HotF XP. Coins per tree and per hour; feeds the foraging tracker and rare drop log | S to M | None | SkyHanni partly |
| S20 | Starlyn contest tracker | Agatha (and Miria) contests every SkyBlock day for 20 minutes: next contest time, your points and coupons per contest, coupons per hour, milestone progress | S to M | None | SkyHanni partly |
| S21 | Lotus Atoll Trophy Frogs | Add the 12 Trophy Frogs and chapter progress to the Trophy Fish page (needs a capture) | S | None | None |
| S22 | Sven Tier V and Slayer Fragments | Add Packmaster Soul (T5) and fragments to the slayer tracker when 0.27.4 releases | S | None | Each mod |

## General quality of life

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| ~~G33~~ | ~~"A reader broke" alert (top pick)~~ **Done 3.106.0** | Feature Health keeps a daily match count per reader. When a reader that matched on most play days has 0 matches on 2 play days while its activity ran, toast once and mark it red, with the date of the last match. Website mirror optional | S | None | None |
| G34 | Pity board | One page for every pity counter Hypixel shows (Crimson Isle, Garden, End, Glacite Tunnels, Hoppity) read from the Pity menu when you open it, with "to guaranteed" and history | S | None | None in one place |
| ~~G35~~ | ~~Loadout awareness (top pick)~~ **Done 3.84.0 (needs a /loadout capture)** | Read the active loadout name and contents when you open /loadout or swap (chat line), tag sessions with it, show coins/hr per loadout in History, and let Wrong Gear compare against a saved loadout name. Never switches anything | S to M | None | None |
| ~~G36~~ | ~~Reset clock card (top pick)~~ **Done 4.0.0-beta.7 (fixed resets only; Experiments and Rift are per-player timers, wait for a capture)** | Home card + Calendar block with the next real-time resets: daily (midnight ET), Experimentation (00:00 GMT), free Rift infusion (every 4 h, max 3 stored), next Bits payout (every 30 min with a cookie), next Agatha/Miria contest, election end, cookie expiry | S | None | Partly in SkyHanni |

## Visual

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| ~~V25~~ | ~~Hypixel's skill colours~~ **Done 3.87.0** | 0.28 standardises skill colours (Mining gold, Fishing aqua, Foraging dark green, Hunting yellow, Combat red, Farming green, Dungeoneering dark red). Use them for each activity's chip and graph line, so it matches the game. Answers round 5's V18 question with Hypixel's own palette | S | None | None |
| ~~V26~~ | ~~Loadout chip on the tracker card~~ **Done 3.84.0 (loadout in the tracker card subtitle + recap, part of G35)** | Small pill with the active loadout name (G35) on the HUD card and in the recap | S | None | None |
| V27 | Patch markers on graphs | Thin vertical line on History/Analytics graphs at each patch date (A16), hover says which patch | S | None | None |
| ~~V28~~ | ~~Sparklines on every card~~ **Done 3.107.0** | Finish V17: the tracker card has one, the fishing, foraging, slayer and Diana cards do not | S | None | None |

## Still open from earlier rounds (unbuilt, short)

~~M1 gear log~~ (covered by G35's "By loadout" table), M5 powder/hr, M7 sack-full warning, M8 commission history, M9/M10 nucleus + mineshaft log, M12 pristine log, M13 HotM planner, M14 drill fuel, M16 flowstate, M18 personal bests, M20 lobby log, M21 fossil log, M23 island comparison, M24 ore spread, E1 sales ledger (parked, still no keep/drop answer), E4 order watcher, E5/E6 tooltips + net worth, E8 best form to sell, E9 purse ledger, E14 price history, E15 spending ledger, E17 unclaimed money, E18 essence tracker, A5 notes, A6 live page, A8 monthly report, A12 CSV, A13/A14 timelines, A15 play-time plan, S2 farming, S7 Kuudra, S8 skill XP (parked), S12 hunting/shards, S15 fishing costs, S16 bestiary, S17 foraging planner, S18 more HUD layouts, G1 chat compactor, G13 settings sync, G15 coin values in chat, G18 notification history, G24 museum, G28 what's new + test list, G30 Ctrl+K search, G31 performance panel, V4 recap card + PNG, V6, V8, V10 to V16, V18 to V21, V23.

## Challenged or skipped (new this round)

| Idea | Verdict | Why |
| --- | --- | --- |
| Use the official Hypixel Mod API for island/server detection | Ask first | It is Hypixel's own sanctioned API and more reliable than scoreboard reading, but the mod has to register on a plugin channel and send a hello/subscribe message. That breaks our "never send packets" rule, so only with your OK. Current detection works, so I'd wait unless it starts failing |
| Golemheart pattern helper (trace the * for you or show where) | Never | Pattern assist is a solver |
| Autostep / Gravity Talisman helpers | Never | Movement changes |
| In-mod SkyBlock patch-notes reader | Skip | Needs a new outside request for little gain; G33 catches what matters (our own readers breaking) |
| "Coins at risk on death" warning | Weak | Death loss is now 5-10% and the cookie keeps coins; the Booster Cookie warning already covers it |
| Mineshaft portal finder or beam to the portal | Never | Locating things you can't see. M25 only counts |
| Garden visitor / pest helpers | Skip | You don't farm, and SkyHanni covers it |

## Open questions for Tige

1. Which ideas do you want (codes)? I recommend the H pack first, then G35 and G33.
2. Accessories finder: keep our own missing list, or keep only the price planner now that Hypixel's bag shows missing accessories itself?
3. Hypixel Mod API: stay with scoreboard reading (recommended), or allow the sanctioned API even though it sends a hello message?
4. Do you use Loadouts? G35 only helps if you switch setups with /loadout.

## Sources

- Hypixel SkyBlock wiki changelog and pages: https://hypixelskyblock.minecraft.wiki/w/Changelog (0.27.3 of 2026-11-17, Mining Remastered Alpha of 2026-12-01/02, Pet Luck revamp of 2026-12-01, 0.27.4 RC of 2026-12-01)
- Hypixel Allowed Modifications: https://support.hypixel.net/hc/en-us/articles/6472550754962/
- Wiki mod list and the 2021 rules summary: https://hypixelskyblock.minecraft.wiki/w/Community_Resources:Mods
- Hypixel Mod API: https://github.com/HypixelDev/ModAPI
- Earlier rounds: `FEATURE_IDEAS.md` to `_5.md`, `VISUAL_IDEAS.md`; status from `FEATURE_STATUS.md`

## Log
- 2026-12-05: first version written (no code changed), against mod 3.68.0 / app 1.34.0.
- 2026-12-07: shipped ideas struck through, status table added (mod 3.92.0).
- 2026-12-07: G33 and V28 merged (3.106.0, 3.107.0).
- 2026-12-09: G36 and M26 struck; H3 and H5 marked live (0.28, 2026-12-08), carried into round 8.
