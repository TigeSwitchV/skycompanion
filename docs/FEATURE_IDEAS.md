# Feature Ideas

Prioritized list of possible new features for the Mining Suite (research of 2026-11-21). Nothing here is approved or started.

## How this list was made

- Checked against `FEATURE_STATUS.md` (mod 2.16.0, app 1.11.0) so nothing already built is proposed again.
- Compared with what the big SkyBlock mods already do: SkyHanni (full feature list, `docs/FEATURES.md` on its GitHub), Skyblocker (README), Pristine, CHUD, Skylper (archived Nov 2024). Tige already runs SkyHanni and Skyblocker, so anything they do well is marked **Skip**.
- Checked against Hypixel's Allowed Modifications page (support.hypixel.net article 6472550754962). Key lines: any mod giving a "significant advantage" is disallowed; all automation is "strictly disallowed"; mods that change how the client "interacts with and communicates with our server" are disallowed; no making blocks see-through or seeing around objects; HUDs may not show information "normally unavailable to the player"; anything not clearly in an allowed category "should be assumed to be disallowed". Project rule on top: never send or change packets, no Hypixel API polling for player data.

**Where this mod wins:** the other mods show live numbers on screen. None of them keep a long, honest history of your sessions with a ledger and a website to compare them. The best new features use that strength: they answer "was this worth it?" over weeks of data. Features that only add another live overlay mostly duplicate SkyHanni.

**Rule risk scale:** None = only reads text Hypixel already shows you, or does maths on your own data. Low = reads the same, but the display is new. Borderline = could be read as an advantage or as changing how the game looks; ask before building. Avoid = against the rules or the project rules.

**Effort scale:** S = a day or less of work, M = a few days, L = a week or more. Most chat-based ideas also need one capture from Tige, because the exact Hypixel wording must be seen before parsing it.

## Top 5 recommendation

1. **Real sales ledger** (Economy E1). Closes the biggest gap in the numbers: today profit is an estimate from Bazaar prices, and actual sales are never seen.
2. **Gear and stat change log with before/after comparison** (Mining M1). Answers "did that upgrade actually raise my coins per hour?"; the tab-list stats are already read.
3. **Sky Mall and mining event log** (Mining M2). Explains good and bad sessions instead of leaving them as noise in the averages; same idea as the Fiesta analyzer, cheaper.
4. **Pickaxe ability usage analysis** (Mining M3). Ability state is already tracked; turning it into "ability was ready but unused for X minutes" is cheap and directly actionable.
5. **Session recap and weekly report** (Analytics A1). Small, and it makes the data you already collect visible without opening the website.

Quick win that is nearly free: **powder per hour** (M5), because the Powders widget is already read for Coleweight.

## Mining

### M1. Gear and stat change log, before/after comparison (recommended)
- **What:** log every change in the tab-list Mining Speed, Mining Fortune and Pristine (already read in 2.3.0) and the held tool name. Each change starts a "setup period". The website shows coins/hr, blocks/min and efficiency per setup, and a before/after card when a stat jumps ("+150 Fortune on Nov 25: coins/hr +11%, 6 sessions each side"). Optional cost entry turns it into payback time.
- **Why:** this is the "gear comparison" item still listed as Planned in FEATURE_STATUS. No other mod connects a gear change to real results over time.
- **Effort:** M. Mod: sample stats into the session file (add-only field). App: setup table and comparison page.
- **Rule risk:** None.
- **Challenge:** results will be noisy (events, lobbies, Fiesta). Needs M2 to label those, and a minimum session count before it shows a verdict.

### M2. Sky Mall and mining event log (recommended)
- **What:** record the daily Sky Mall perk (chat message each SkyBlock day, about every 20 minutes) and active mining events (2x Powder, Gone with the Wind, Better Together, Goblin Raid, Raffle, Mithril Gourmand, from the tab list or sidebar) as stretches inside each session. Website filter and comparison: "coins/hr with +100 Mining Speed Sky Mall vs without".
- **Why:** these buffs swing results by several percent and currently pollute averages and goal ETAs. Same idea as the Fiesta analyzer, which already has the stretch-recording code.
- **Effort:** S to M. Needs a capture of the Sky Mall message and an event on the tab list.
- **Rule risk:** None.
- **Challenge:** SkyHanni already shows the current Sky Mall perk and upcoming events on screen. Do **not** rebuild that display; only log it for analytics.

### M3. Pickaxe ability usage analysis (recommended; built in mod 2.18.0 + app 1.13.0, 2026-11-21)
- **What:** from the ability tracking already in 2.3.0, measure per session how long the ability sat ready while you were mining, how many casts you got vs the maximum possible, and the estimated blocks lost. Shown on the Efficiency page; optional "ability ready" reminder already exists.
- **Why:** for coal mining with Mining Speed Boost, a late cast is real lost profit, and nobody else measures it over time.
- **Effort:** S to M.
- **Rule risk:** None for the analysis. A reminder sound or text is fine; never anything that uses the ability for you.

### M4. Speed breakpoint advisor
- **What:** using your tab-list Mining Speed and the known block strengths (coal ore, Hard Stone), show how many ticks each block takes and how much more speed you need for the next tick breakpoint. Check it against measured blocks/min.
- **Why:** past a breakpoint, extra speed does nothing until the next one, so it tells you which upgrades are pointless.
- **Effort:** M (block strength table, Hypixel's breaking formula must be confirmed).
- **Rule risk:** None.
- **Challenge:** SkyHanni has `/shblockstrength`, which covers most of this. Only worth it if tied into M1 ("this upgrade crosses no breakpoint"). Medium priority.

### M5. Powder per hour (quick win)
- **What:** Mithril, Gemstone and Glacite powder per hour on a HUD line and per session on the website, from the Powders widget already read for Coleweight.
- **Effort:** S.
- **Rule risk:** None.
- **Challenge:** SkyHanni's Powder Grinding Tracker and CHUD already show this live. Only worth it because it is nearly free and adds history. If you only mine coal, skip.

### M6. Scatha and worm counter
- **What:** count Worm and Scatha spawns and kills from chat, per session, with rate and "since last Scatha". Feeds live Coleweight (Scatha/worm kills are CW categories that today only change on a sync).
- **Effort:** S. Needs a capture of the spawn and kill messages.
- **Rule risk:** None.
- **Challenge:** only useful if you do Scatha mining or kill worms during sessions.

### M7. Sack-full and inventory-full warnings with lost time
- **What:** read the "sacks are full" style chat message and a full inventory; warn once, and log how long you mined while drops were being lost.
- **Why:** a full sack silently kills profit during long sessions.
- **Effort:** S. Needs the message wording from a capture.
- **Rule risk:** None.

### Mining ideas to skip (other mods do them well, or rule risk)
| Idea | Why skip |
| --- | --- |
| Commission HUD and waypoints | Skyblocker, SkyHanni and CHUD all do it |
| Glacite Mineshaft / corpse profit, pity counter, corpse locator | SkyHanni and Skyblocker both have trackers and locators |
| Fossil excavator, Fetchur, Puzzler, metal detector solvers | Skyblocker and SkyHanni have them; puzzle solvers are also a grey area with Hypixel |
| Crystal Hollows waypoints, map, wishing compass | Skyblocker and SkyHanni. A minimap is explicitly not permitted by Hypixel |
| Gemstone money per hour | SkyHanni has it, and this mod already tracks all 12 gemstones with profit |
| Highlight commission blocks / grey out other blocks | **Borderline**: changes how blocks look. Avoid |
| Treasure chest highlight, precision-mining highlight | Already in SkyHanni; through-wall boxes are borderline |
| "Get from sacks" buttons, auto pass renew (Skylper) | **Avoid**: sends commands to the server; auto renew is automation |

**Note on existing features:** the route waypoints from 2.2.0 draw markers through walls. All big mods do this and Hypixel has not acted on it, but it is the closest thing in this mod to the "see around objects" rule. Keep it, but don't extend it to anything that reveals hidden things (chests, mobs, players).

## Economy

### E1. Real sales ledger (top pick)
- **What:** read Bazaar chat messages you receive when you instasell, when a sell offer fills, and when you claim coins (and NPC sell messages). Record actual coins received per item. The website shows estimated vs actual profit, average realized price per coal, and coins still unsold.
- **Why:** FEATURE_STATUS lists "Actual sale value: Not planned, sales are not observed". Hypixel does print these in chat, so they can be observed, read-only. It makes the profit numbers honest and shows whether instasell or sell offers really pay more for you.
- **Effort:** M. Needs a capture of an instasell, a filled offer and a claim. Matching sales to sessions is approximate (you sell later), so actual profit is per day/week, not per session.
- **Rule risk:** None. Only reads your own chat. Never place or change orders.
- **Challenge:** Skyblocker's "Bazaar order tracker" shows open orders, but nothing ties sales back to mining profit.

### E2. Price alerts and best-time-to-sell chart
- **What:** keep the local price history longer than a week (it is half-hourly already), chart Enchanted Coal / Concentrated Stone / Silex by hour of day and weekday on the website, and an optional chat alert when instasell crosses a price you set.
- **Effort:** S to M.
- **Rule risk:** None. Uses the Bazaar price fetch the mod already does (no new requests, no player data).
- **Challenge:** only matters if you hold stock and choose when to sell. If you sell right away, skip.

### E3. Forge profit ledger (built 2026-11-28: mod 3.25.0, app 1.26.0)
- **What:** when you open the Forge, read the slots (item and time left, as shown). With recipe inputs and Bazaar prices, show profit per forge, per slot-hour, and a history of what you forged.
- **Effort:** M to L (recipe table needed, and menu text from a capture).
- **Rule risk:** None.
- **Challenge:** forge "ready" notice already exists. NEU/Skyblocker have forge recipes but not a profit history. Only worth it if you forge regularly; ask first.

## Analytics and website

### A1. Session recap and weekly report (built 2026-11-21: mod 2.17.0, app 1.12.0)
- **What:** when a session ends, a short in-game recap card (coins, coins/hr vs your average, best stretch, efficiency, goal progress). On the website, a Weekly page: totals, best day, trend vs last week, goals moved.
- **Effort:** S to M.
- **Rule risk:** None.

### A2. Profile awareness
- **What:** tag each session with the SkyBlock profile (from the tab list or sidebar profile name) so co-op or a second profile never mixes into the same history; filter on the website.
- **Why:** you already have two PCs feeding one server. A profile switch would silently corrupt goals and lifetime totals.
- **Effort:** S.
- **Rule risk:** None.

### A3. Optional Discord summary ✅ **Built, mod 3.35.0**
- **What:** post the session recap to a Discord webhook you set up.
- **Effort:** S.
- **Rule risk:** None for Hypixel (nothing goes to their server). Privacy: off by default.
- **Challenge:** nice to have; low value if you check the website anyway.

## Broader SkyBlock (other skills)

### B1. Generic activity tracker (farming, foraging, fishing)
- **What:** reuse the ledger, sessions and website for other skills.
- **Effort:** L.
- **Rule risk:** None.
- **Challenge:** SkyHanni already has deep farming (crop money per hour, milestones), fishing and slayer trackers. This only makes sense if you want the long-term website history for those skills too. Not recommended now; finish confirming the mining features in game first (many in FEATURE_STATUS are still "not yet run in a game").

### B2. Mayor and election planner
- **What:** show when Cole could next be mayor, to plan Fiesta grinding.
- **Effort:** S.
- **Rule risk:** None.
- **Challenge:** weak. Skyblocker has calendar notifications and Hypixel's calendar shows it. Skip.

### Skip outright
Networth, magical power, dungeon features, minion helpers, reforge helpers, auction flipping tools: SkyHanni, Skyblocker and NEU cover them well, and they have nothing to do with a mining suite.

## Never build (rules)
- Anything that clicks, mines, casts abilities, walks routes, renews passes or reopens menus for you (automation).
- Anything that sends commands or packets for you, including "click to get from sacks" buttons.
- Seeing through blocks, X-ray, highlighting hidden chests, mobs or players through walls, minimaps.
- Polling the Hypixel API for your profile data (project rule).

## Open questions for Tige
1. Do you only mine coal, or also gemstones, Glacite shafts or Scatha? That decides M5, M6 and most of the skip list.
2. Do you sell right away or hold stock? That decides E2.
3. Do you use the Forge regularly? That decides E3.
4. Many existing features are still not confirmed in game. Do you want new features now, or a round of in-game checks first?

## Sources
- Hypixel Allowed Modifications: https://support.hypixel.net/hc/en-us/articles/6472550754962/
- SkyHanni feature list: https://raw.githubusercontent.com/hannibal002/SkyHanni/beta/docs/FEATURES.md
- Skyblocker README: https://raw.githubusercontent.com/SkyblockerMod/Skyblocker/master/README.md
- Pristine: https://modrinth.com/mod/pristine
- CHUD: https://modrinth.com/mod/chud
- Skylper: https://modrinth.com/mod/skylper

## Log
- 2026-11-21: first version written from research (no code changed).
