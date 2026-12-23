# Feature Ideas, round 9

Ninth list of ideas (2026-12-17, SkyCompanion mod 4.0.0-beta.22 on main). Pick by code. No code changed.

## Status on 2026-12-23 (mod 4.0.0-beta.42)

Shipped items are struck through in the tables below.

| State | Ideas |
| --- | --- |
| **Done** | U9 renamed items, minions and recipes (4.0.0-beta.24), PF6 low-FPS mode (beta.27), V33 contrast test (beta.29), MV1 next Minecraft version canary (CI only, PR 55), M30 client-side breaking check (beta.31), QA2 check list (beta.32), QA1 proof from play (sweep in FEATURE_STATUS.md + 3 reader fixes, beta.34), AC5 Bazaar-to-sack guard (beta.35), G40 pet upgrade timer (beta.36, reads Kat, not George), S25 Hub Fishing Challenge progress (beta.37), S27 Bait Box value (beta.38), G41 Scatha pet luck (beta.39, counts worm spawns), U7 fishing, slayer and pets after 0.28 (beta.40), S26 Slayer Fragments log (beta.41), U1 and U2 Golemforge, Copper and 0.28 prices (beta.42; U4 needed nothing) |
| **Left from the top 5** | U3 fractional break ticks |
| **Not started** | U8, AC6, M31, V34 |

Same brief as round 8: new features, ways to improve the features we already have, and ways to improve the mod in general (performance, accuracy, visual, usability). The headline is the same as last time, only louder: **SkyBlock 0.28 has been live for 9 days and the mod still isn't ready for it**, and the full patch notes show 0.28 changed more than round 8 knew (Sven Tier V, Slayer Fragments, the Fishing Outpost revamp, pets now drop as COMMON, Bazaar orders straight into sacks).

## How this list was made

- Read the source on `main` (337 Java files, about 60,800 lines, 115 test classes), `docs/FEATURES.md`, `FEATURE_STATUS.md` and rounds 1 to 8, so nothing built or already listed comes back as new. Repeats keep their old code and are only named in "Still open from earlier rounds".
- Read the wiki (hypixelskyblock.minecraft.wiki) through the built-in browser on 2026-12-17: the Changelog page, the full 0.28 patch notes (Changelog/2026/December 8), the patch of December 15, the Alpha notes of December 16, and the pages for Outpost Protector, Hub Guardian and Diana. Facts used below are from those pages; anything they don't confirm is marked "needs a capture".
- Round 8's status table is brought up to date in its own file (RL1, RL2, NV3 struck; its finding 9 corrected, because Sven T5 and the Fishing Outpost did go live on 2026-12-08).
- New codes: **U7+** continue the 0.28 pack, **QA** confirming features in game, **MV** next Minecraft version. Older letters continue their numbering (AC5+, PF6+, V33+, M30+, S25+, G40+).

### Rule check used for every idea

Same as every round: client-side only. Read what Hypixel already shows you (chat, tab list, sidebar, menus you open, public keyless resources) or your own saved data, and draw only on your own screen. No automation, no clicks or commands sent for you, no solvers or minigame help, no highlights through walls, no movement changes, never send or change packets (the Server card's approved ping stays the only exception), no Hypixel player API. `RuleGuardTest` now checks most of this at build time. Every idea below passes it. Where an idea sits close to a line, its row says which side it stays on.

**Size:** S = about a day, M = a few days, L = a week or more.

## What I found while looking

1. **The 0.28 pack (round 8's U1 to U4) is still not built.** `Mod.MINING_ISLANDS` still has no "Golemforge", `materials.json` has no Copper or Raw Iron/Gold, `BreakTicks` still uses `Math.ceil`, and `DropText` still expects "Pet Luck". Every mining session on the new islands since 2026-12-08 has been missed or under-counted.
2. **0.28 was bigger than round 8 knew.** The full patch notes (wiki, Changelog/2026/December 8) also shipped: **Sven Packmaster Tier V** and reworked Wolf bosses, **Slayer Fragments** (dropped by Tier 4 and 5 minibosses while the new Packmaster Shard attribute is on), the **Fishing Outpost revamp** with a Hub Fishing Challenge and new Hub Sea Creatures, **Bait Boxes**, and the **Pet Luck to Pet Growth** change. Round 8 said these were still release candidates; that was wrong.
3. **Two new sea creatures are not recognised.** The fishing tracker (`FishingText`) knows Sea Walker, Sea Leech and Water Hydra, but not the **Outpost Protector** ("You have awoken the Outpost Protector, prepare for a battle!") or the **Hub Guardian** ("You've discovered a Hub Guardian of the sea."). Both catch lines are on the wiki. Today they are not counted as sea creatures.
4. **Bazaar orders can now go straight into your sacks.** 0.28: "You can now Shift-Click a Bazaar order to transfer its contents directly into your Sacks!" `Tracker.onSackGain` counts every "[Sacks] +N" gain as something you collected. If that claim shows up as a normal "[Sacks]" message, buying 100k coal on the Bazaar would count as 100k coal mined. Needs a capture to see what the message looks like, but the risk is real for every skill.
5. **Pets now drop as COMMON** (Bal, Enderman, Flying Fish, Ghoul, Hound, Magma Cube, Megalodon, Scatha, Slug, Squid, Tarantula), and George upgrades them one rarity at a time for items and a wait (1 hour, 6 hours, 1 day, 7 days). The Scatha pet is now a flat 0.75%. Rare drop values and the pet tracker assumed a pet could drop at any rarity.
6. **Coin loss on death is now 10%** (was 50%; a Cracked Piggy Bank saves 95%). That settles the open question in round 8's E22.
7. **Other 0.28 text changes that touch readers:** Slayer quests now take priority on the sidebar; the Wolf Slayer RNG meter is switched off "for the first little while"; the "collection unlocked" chat message and its hover text were updated; the Fishing Minion became the Raw Cod Minion plus five new minions; Enchanted Clay Block was renamed Enchanted Clay, and Enchanted Sponge now takes 160 Sponge instead of 40 (our `collection-catalog.json`, built from 0.27.3, still says 40). None of our readers match the collection unlocked message, so that one is safe.
8. **Coming next (Alpha, 2026-12-16, not live):** Hard Stone in Glacite Mineshafts and vanilla ores in the Crystal Hollows and mineshafts will break **client-side, with no ping**. Logs on Galatea will carry break progress over. Our block counting reads server block updates through `ClientLevelMixin`; a block the client already broke may arrive differently. This needs a check before it goes live.
9. **Hypixel standardised skill colours** on 2026-12-08 (Mining gold, Fishing aqua, Foraging dark green, Combat red, Dungeoneering dark red, Hunting yellow). Our `Activity` colours already match, so V25 needs no change. Diana uses yellow too, which would clash if Hunting is ever added.
10. **Confirmations are falling behind.** `FEATURE_STATUS.md` has 51 lines that say a feature is waiting for an in-game check and one that says it was confirmed. Every new feature adds to that pile.
11. **Still coming, no date:** Great Glacite Lake (new mineshafts, Glacite sea creatures), The Pale Citadel, the Dreaded Occultist slayer ("very confident" for 2027), Lunarise. Guardian Slayer is paused.

## Top 5

| # | Idea | Kind | Size | Why |
| --- | --- | --- | --- | --- |
| 1 | **U1 to U4 + U7 "Ready for 0.28", finished** | Maintenance | M | Round 8's top pick is still not built, and 0.28 has been live for 9 days. U7 adds what round 8 missed: the two new sea creatures, Sven Tier V, Slayer Fragments and COMMON pet drops. Until this ships, new-island mining, Hub fishing and T5 slayer are wrong or missing |
| 2 | ~~**AC5 Bazaar-to-sack guard**~~ **Done 4.0.0-beta.35** | Accuracy | S | Stops a Bazaar claim into your sacks from counting as mined, fished or foraged. One wrong claim could put millions of fake coins into a session and your lifetime totals. Unclear gains go to the unresolved bucket (rule 3), never into a rate |
| 3 | ~~**QA1 Proof report**~~ **Done as a sweep, 4.0.0-beta.34** | Reliability | S | `/skycompanion proof` writes a short, scrubbed file listing which readers matched in real play, how often and when. A thread can then mark features "confirmed in game" from evidence, instead of you testing 51 features by hand |
| 4 | ~~**M30 Client-side breaking check**~~ **Done 4.0.0-beta.31** | Accuracy | S | Hypixel is testing client-side instant breaks for Hard Stone and ores in the Hollows and mineshafts. Check now that our block counting still sees those blocks, with a test, so it doesn't silently drop to zero the day it goes live |
| 5 | ~~**G40 Pet upgrade timers**~~ **Done 4.0.0-beta.36** (correction: Kat upgrades pets, not George) | New feature | S | Pets now drop COMMON and George upgrades them over 1 hour to 7 days. Read George's menu when you open it and show "Scatha to UNCOMMON ready 18:05" on the Calendar and as a notice, the same way the Forge timers work |

**Quick wins** (S, no capture needed): U1, U3, U7a (sea creature lines), ~~AC5~~, ~~QA1~~, ~~V33~~.

## Challenges before you pick

- **0.28 first, again.** Round 8 recommended the U pack and the picks went to the dashboard and rule safety instead. Those were good, but a tracker that is off on the newest mining island is the one thing a mining mod must not be. I'd build U1 to U4 + U7 before anything else on this list.
- **AC5 needs one capture to be exact.** Until I see a Bazaar-to-sack message, the guard can only use timing: sack gains that arrive while, or a few seconds after, a Bazaar menu was open go to "unresolved" instead of the rate. That may hide a real pickup now and then. Better to be slightly under than to count a purchase.
- **QA1 is not a replacement for you playing.** A reader matching proves the text still matches; it doesn't prove the number on screen is right. It would move features from "never checked" to "reader seen in game", and leave "confirmed by Tige" for you.
- **M30 can't be fully tested until it's live.** What we can do now is write the test for the block update path the client uses for predicted breaks, and add a Feature Health line that warns when you swing at blocks in a mineshaft but no blocks are counted.
- **G40 only reads Kat** (corrected 2026-12-20: Kat the Pet Sitter upgrades pets; George only buys them). It never opens Kat's menu or claims a pet for you, and it doesn't advise which pet to upgrade.

## U: SkyBlock 0.28, part 2

Round 8's U1 to U6 stay open as written in `FEATURE_IDEAS_8.md`. These are what it missed.

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~U7~~ | ~~Fishing, slayer and pets after 0.28~~ Done in 4.0.0-beta.40 (decisions FX1 to FX8; also 60 older sea creatures and pet drops in slayer profit; Slayer Fragments are S26) | (a) Add the Outpost Protector and Hub Guardian catch lines to `FishingText` (wiki text) and mark them unconfirmed until a capture. (b) Sven Tier V: the quest pattern in `SlayerText` already accepts "V"; check every per-tier table in the slayer tracker has a T5 row (needs a capture of a T5 quest), and the new Wolf drops (Packmaster Shard, Slayer Fragments) to the slayer drop list and rare drop log. (c) Pets drop as COMMON: rare drop value uses the COMMON price for the listed pets, and the pet tracker stops guessing rarity from the drop | S to M |
| U8 | Wolf RNG meter is off | Show "Hypixel has paused the Wolf RNG meter" on the RNG meter row instead of a meter that never moves, until the meter line shows up again in chat. Reads the same chat as today | S |
| ~~U9~~ | ~~Renamed items, minions and recipes~~ Done in 4.0.0-beta.24 (decisions RI1 to RI6; also Golden Hopper names, the 70% Enchanted Hopper rate and 7 new minions) | Enchanted Sponge now takes 160 Sponge (was 40) and Enchanted Wet Sponge 160 Enchanted Sponge (was 40): `collection-catalog.json` still has the old 40 and 1,600 units, so sponge collection and goals count 4x too little. Enchanted Clay Block to Enchanted Clay, Fishing Minion to Raw Cod Minion, Hunter Talisman/Ring to Ethologist Talisman/Ring, wherever we match names (minion snapshot, accessories finder, craft profit). Old names stay readable in saves | S |

## AC: Accuracy

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~AC5~~ | ~~Bazaar-to-sack guard (top pick)~~ Done in 4.0.0-beta.35 (decisions BZ1 to BZ6; exact, from the "[Bazaar] Claimed" line in Tige's capture of 2026-12-17, so nothing goes to unresolved) | Remember when a Bazaar menu was last open. Sack gains in that window (or with a hover line that names the Bazaar, once a capture shows it) go to the unresolved bucket with the reason "Bazaar claim?", not into the tracker. Feature Health counts how often it happened. Same idea could later cover Trades and `/sacks` deposits from other sources | S |
| AC6 | Death coins on the profit page | With the 10% rule now confirmed, round 8's E22 death cost log can subtract coins lost from a session's net coins/hr as a separate line ("-412k deaths"), never mixed into the drop value. Needs a capture of the death line | S |

## QA: Confirming features in game

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~QA1~~ | ~~Proof report (top pick)~~ Done 2026-12-20 as a sweep of `feature-health.json` into FEATURE_STATUS.md ("Reader seen in game") plus 3 reader fixes in 4.0.0-beta.34, no command (decisions QA1-1 to QA1-5) | `/skycompanion proof` writes `coaltracker-debug/proof-<date>.txt`: mod version, and for every reader in `Readers` its hit count, first and last hit time, and the island it hit on. No chat text, no names, no coins, so it is safe to drop in the shared folder. A thread reads it and updates `FEATURE_STATUS.md` from it | S |
| ~~QA2~~ | ~~Check list on Feature Health~~ Done in 4.0.0-beta.32 (decisions CK1 to CK6; own Check list page, reads feature-health.json directly, so it does not need QA1) | Round 7's RT2 "Works / Broken" list, fed by QA1: every unconfirmed feature with a one-line "how to check it" (from `Readers`' existing "how to trigger" text), so a play session can tick several off. Builds on RT2 instead of repeating it | S |

## M: Mining

| ID | Idea | What it does | Size | Rule note |
| --- | --- | --- | --- | --- |
| ~~M30~~ | ~~Client-side breaking check (top pick)~~ Built in 4.0.0-beta.31 (decisions CB1 to CB6) | A unit test that feeds a predicted break plus the server's acknowledgement through the same path `ClientLevelMixin` reads, and checks the block is counted once. A Feature Health warning "mining in a mineshaft but no blocks counted for 60 s". Turn the test's expectations into the fix once the Alpha change goes live | S | Reads the same block updates as today; no new Mixin |
| M31 | Hard Stone rate in mineshafts after instant breaks | Once client-side breaking is live, Break Ticks shows Hard Stone in mineshafts as instant (0 ticks plus ping removed), and What to Mine re-ranks with it | S | None |

## S: Fishing and slayer

| ID | Idea | What it does | Size | Rule note |
| --- | --- | --- | --- | --- |
| ~~S25~~ | ~~Hub Fishing Challenge progress~~ Done in 4.0.0-beta.37 (decisions HF1 to HF6; on the Fishing Luck page) | Read Angler Marvin's challenge menu when you open it: which Hub Sea Creature tiers you've caught and which reward is next. A small block on the Fishing page | S | Read-only, like Commissions |
| ~~S26~~ | ~~Slayer Fragments log~~ Done in 4.0.0-beta.41 (decisions SF1 to SF9; on Slayer Analytics) | Count Slayer Fragments per boss type and per hour from the drop line, and how many you still need for each upgrade (16 for armour, 18 for weapons, 20 for the chase items, from the patch notes) | S | None |
| ~~S27~~ | ~~Bait Box value~~ Done in 4.0.0-beta.38 (decisions BX1 to BX6) | Bait Boxes give 160 bait for an enchanted item plus a creature drop. In craft profit, show whether crafting a box beats buying 160 bait at Bazaar prices | S | None |

## G: Other game ideas

| ID | Idea | What it does | Size | Rule note |
| --- | --- | --- | --- | --- |
| ~~G40~~ | ~~Pet upgrade timers (top pick)~~ Done in 4.0.0-beta.36 (decisions PU1 to PU7; reads Kat, who upgrades pets, not George; Pets page only, cost part skipped by Tige) | Read George's upgrade menu when you open it: pet, target rarity, ready time. Calendar entry and a notice when it's ready. Also show the upgrade cost in items next to the pet's value on the pet page | S | Never opens George or claims for you |
| ~~G41~~ | ~~Scatha pet odds since 0.28~~ Done in 4.0.0-beta.39 (decisions SO1 to SO6; counts worm spawns, because the game has no line for a kill) | The Scatha pet is now a flat 0.75% COMMON drop. On the rare drop log, show Scathas killed since your last pet against your own average, like the trophy luck report. No wiki odds as the main number (luck rule) | S | Compares with your own average only |

## PF, V, MV: Whole mod

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~PF6~~ | ~~Low-FPS mode~~ Done in 4.0.0-beta.27 (as "slow what actually costs") | When frame rate stays under 30 for 10 seconds, HUD sparklines and animations update once a second instead of every frame, and come back when it recovers. Uses PF2's per-card timings to pick what to slow down first. A Settings > HUD switch | S |
| ~~V33~~ | ~~Contrast test for every theme~~ Done in 4.0.0-beta.29 | A unit test that checks every `Theme` text colour against its background in Dark, Midnight and OLED, and fails under a 4.5:1 contrast ratio. Catches unreadable grey-on-grey before a release | S |
| V34 | Patch badge on rates | A small "pre-0.28" tag next to averages and records that come only from sessions before the last patch that touched that skill. Lighter than round 8's AC3 (no second number) | S |
| ~~MV1~~ | ~~Next Minecraft version canary~~ Done (CI only, PR 55) | Hypixel is dropping 26.2 support in the coming months. A PR check (allowed to fail, never blocking) that tries to compile the mod against the next Minecraft version once Fabric publishes it, and lists what broke. Gives an early to-do list for the move. The one-jar-per-version loader plan stays on hold | S to M |

## Still open from earlier rounds (not repeated)

- Round 8: U1 to U6 (U1 to U4 are part of this round's top pick), AC1 accuracy score, AC3, AC4, PF4, PF5, V30 to V32, G38, M28, M29, E22 (now has its 10% fact), G39.
- Round 7: RT2 (QA2 builds on it), RT5, RT6, DS2, PF3, UX2 to UX6, CS1 to CS3, G37, E21, A18, S23, S24 (the Fishing Outpost is now live, so S24 can start), V29.
- Round 6: M25, M27, E19, A16, A17, S19 to S21, S22 (Sven T5 is now live, folded into U7), G34, V27.
- Round 5 and earlier: see each file's status table.

## Challenged or skipped

| Idea | Verdict | Why |
| --- | --- | --- |
| Show the boss glow for other people's slayer bosses | Never | Hypixel made your own boss glow for you only; showing others' through walls breaks the no-highlight rule |
| Hub Fishing Challenge "which creature to fish next" hints | Skip | The menu already says what's left; S25 only mirrors it |
| Help with the Golemheart pattern or Dead Man's Hunt | Never | Same as round 8: minigame and puzzle help |
| Search that finds settings | Already built | The dashboard search already finds settings and feature-page switches |
| Re-colour skills to Hypixel's new colours | Not needed | Checked: `Activity` already uses the same colours |

## Open questions for Tige

1. Which ideas do you want (codes)? I recommend the 0.28 pack (U1 to U4 + U7) first, then AC5 and QA1.
2. Can you do one Bazaar Shift-Click claim into sacks with the capture tool on (`/skycompanion debug`)? That tells AC5 exactly what to ignore. The same session on the Golemforge would also settle round 8's Copper / Raw Iron question.
3. AC5: when it isn't sure, should a sack gain near a Bazaar menu go to "unresolved" (recommended, can under-count a little) or still count (can over-count a lot)?
4. QA1: is it OK to drop the proof file in the shared folder for a thread to read? It holds only reader names, counts and times.
5. MV1: do you know yet whether you'll move to 26.3 or straight to 26.4? It decides which version the canary builds against.

## Sources

- Code on `main` at 4.0.0-beta.22: `core/Mod.java` (MINING_ISLANDS), `materials.json`, `ticks/BreakTicks.java`, `drops/DropText.java`, `tracking/Tracker.java` (`onSackGain`), `CoalTrackerClient.java` ("[Sacks]" handling), `fishing/FishingText.java`, `slayer/SlayerText.java`, `data/Activity.java`, `gui/SkillColors.java`, `mayor/PerkBook.java`, `gui/DashboardScreen.java` (search), `FEATURE_STATUS.md`.
- Wiki (hypixelskyblock.minecraft.wiki, read 2026-12-17): Changelog; Changelog/2026/December 8 (0.28 full notes: Mining Remastered, T5 Wolf Slayer, Fishing Outpost Revamp, Pet Luck Revamp, Clover Helmet Rework, Other Stuff), December 15 (patch), December 16 (Alpha: latest blocks, block breaking changes); Outpost Protector, Hub Guardian, Diana.
- `FEATURE_IDEAS_6.md` to `FEATURE_IDEAS_8.md`, `docs/FEATURES.md`, project memory (`skyblock-knowledge/`).

## Log
- 2026-12-17: first version written (no code changed), against mod 4.0.0-beta.22.
- 2026-12-17: PF6 built as "slow what actually costs" (4.0.0-beta.27): as written it would have saved almost nothing, see `TECHNICAL_DECISIONS.md` PF6-1 to PF6-7.
- 2026-12-20: status table added; M30, PF6, V33, MV1 struck (U9 and QA2 were struck by their PRs).
- 2026-12-20: QA1 done as a sweep (no proof command; the evidence was already in feature-health.json) plus 3 reader fixes in 4.0.0-beta.34.
- 2026-12-21: status header moved to 4.0.0-beta.36; quick wins AC5 and QA1 struck (AC5, QA1, G40 rows were struck by their PRs).
- 2026-12-22: S27 struck (4.0.0-beta.38).
