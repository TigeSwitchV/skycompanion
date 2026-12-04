# Best Next Upgrade: research and plan

Research for Tige's request of 2026-11-21: read the gear you have now, recommend the next best upgrade, and estimate the profit gain for a mining method.

**Status (2026-11-21):** Tige chose option A, coal and gemstones, a public price source, menus OK, Mining Cult as reference only, results in the dashboard and the website. Built as mod 2.19.0 + app 1.14.0 (see FEATURE_STATUS.md, decisions U1 to U8).

## Short answer

Reading your gear is easy and safe. Predicting profit is doable if it is anchored to your own session history. The hard part is the **upgrade catalogue**: a list of every possible upgrade with its stat gain and cost. Nobody publishes one in a form we can legally reuse and keep current, and Hypixel changes these numbers several times a year. So I recommend starting with a **what-if calculator** that needs no catalogue (Option A), paired with the gear change log (FEATURE_IDEAS M1) to check the predictions against real results. Build a curated catalogue (Option B) later, and only for the methods you actually use.

## 1. What can be read client-side, read-only

| Data | Where it comes from | Already read? | Notes |
| --- | --- | --- | --- |
| Mining Speed, Mining Fortune, Pristine | Tab list Stats widget | Yes (2.3.0) | Live totals, buffs included. Captures show fortune swinging 1,197 to 2,948, so "your fortune" has to be a baseline without temporary buffs |
| Pet name and level | Tab list Pet widget | Yes | |
| Held tool, armor, hotbar | Item data the client already has (name, lore: reforge, enchants, gemstones, drill parts) | Held tool name only | No menu needed |
| Equipment (necklace, cloak, belt, gloves) | `/equipment` menu, read when **you** open it | No | Same reading method as the Collections and View Stash menus the mod already reads |
| Heart of the Mountain perks and levels | `/hotm` menu lore, read when you open it | No | Big effect on speed and fortune |
| Full stat breakdown by source | SkyBlock Menu, Your SkyBlock Profile | No | Useful to separate permanent stats from buffs |
| Accessories | Accessory bag (many pages) | No | Skip: small mining effect, lots of parsing |

**Rule check:** all of this is information Hypixel already shows you. The mod only reads it. It must never open a menu, click, or switch items for you; anything read from a menu stays as it was until you open that menu again, and the mod would say how old it is. Risk: **None**. No Hypixel API (project rule), no packet changes.

## 2. How profit gain can be estimated

Formulas (from the SkyKings mining guide, updated 2026-11-13; Hypixel's official wiki redirects to an "end of the official Hypixel wiki, July 2026" notice, so it can no longer be checked there):

- **Speed:** ticks per block = round(Block Strength × 30 ÷ Mining Speed), with a floor of 4 ticks unless speed is high enough to break the block instantly. Between breakpoints, extra speed does nothing.
- **Fortune:** average drops = base drops × (1 + Fortune ÷ 100).
- **Pristine:** each point is +1% chance a gem drops Flawed instead of Rough; fortune multiplies it. Only matters for gemstones.
- **Coins:** drops × the Bazaar price the mod already fetches.

**Anchor to your own data, not to theory.** A pure formula would predict blocks per minute you never reach, because routes, travel and finding coal set the real pace. The better model is relative: predicted coins/hr = your measured coins/hr for that method (last 10 sessions, like Goal ETA) × (new drops per block ÷ old) × (new blocks per minute ÷ old, only if the speed change crosses a breakpoint). The mod already measures blocks per minute and items per block (2.4.0 fortune estimates) and labels sessions by method (2.16.0).

**Accuracy limits to be honest about:**
- If you are already at the 4-tick floor or at instant-break on coal, speed upgrades are worth zero, and the whole feature collapses to "which fortune source is cheapest per point". Worth checking before building anything big.
- Fortune buffs (Fiesta, Better Together, Sky Mall, abilities) move results more than many upgrades do. Predictions are for "normal" sessions.
- Coal in the Crystal Hollows is often limited by how much coal the route has, not by gear. The efficiency and coins-per-block numbers already show this.

## 3. Progression references and whether we can use them

| Source | Use as data? | Why |
| --- | --- | --- |
| Mining Cult Discord guides | **Reference only**, unless they give permission | No licence; scraping Discord breaks Discord's terms. Fine for you or me to read and hand-pick values from |
| Community wiki (Fandom / minecraft.wiki) | Probably yes, with credit | Wiki text is usually CC BY-SA; licence to be confirmed per site before copying tables. Pages lag behind updates |
| Official Hypixel wiki | No longer available | Redirects to a notice that it ended in July 2026 |
| SkyKings mining guide | Reference only | Progression order "tool first, then pet, then armor and equipment"; no licence stated; parts load dynamically |
| SkyHanni | Idea only | Its Farming Fortune Guide (`/ff`) is the closest thing to this feature, for farming. I found no mining version |

**Maintenance burden:** a catalogue for coal mining alone is roughly 40 to 80 entries (drill parts, reforges, enchant levels, gem slots, HOTM perks, armor, equipment, pets) with stat values. The August 2024 mining rework changed most of them at once. Someone has to update the file after every mining update, or the advice turns quietly wrong. The mod should show the catalogue's date and warn when it is old.

**Costs:** Bazaar items (gems, enchanted materials) are priced by the existing fetch. Drills, armor and equipment are Auction House items, which the mod does not price today. Choices: you type the price, or we add a public AH price source (a new outside request, so your call).

## 4. Options

| | What you get | Effort | Rule risk | Maintenance |
| --- | --- | --- | --- | --- |
| **A. What-if calculator** (recommended first) | Mod shows your current baseline stats. You enter a candidate ("+60 fortune, +300 speed, costs 12m") on the website or with a command; it shows predicted coins/hr change and payback time for the method you pick, from your own history | S to M | None | None: no catalogue |
| **A + M1 gear change log** (recommended) | Everything in A, and after you buy it the website compares the prediction with your real coins/hr before and after | M | None | None |
| **B. Gear snapshot + curated catalogue** for your methods only | Mod reads tool, armor, equipment (when opened), HOTM (when opened) and pet, then ranks next upgrades by coins/hr gained per coin spent | L | None | High: catalogue updates after each mining update |
| **C. Full progression advisor** (Mining Cult style, all methods, all gear) | Complete "what next" for any player | XL | None | Very high. Not recommended for a one-person mod |

## 5. Questions for Tige

1. Which methods should it cover: only coal, or gemstones / Glacite too?
2. Start with A (calculator, no catalogue) plus the gear change log, or go straight to B?
3. For Auction House items (drills, armor, equipment): type prices yourself, or allow a public price source?
4. OK for the mod to rely on you opening `/hotm` and `/equipment` now and then, with the data marked stale until you do?
5. Do you have a specific Mining Cult guide or sheet in mind? If you want its data in the mod, would you ask them for permission, or is it reference only?
6. Where should results show: website, in-game dashboard, or both?

## Sources
- SkyKings mining guide (updated 2026-11-13): https://skykings.net/guides/mining
- EliteSkyblock wiki, Farming Fortune (SkyHanni `/ff`): https://wiki.eliteskyblock.com/Ff
- Mining Fortune (Fandom): https://hypixel-skyblock.fandom.com/wiki/Mining_Fortune
- Official wiki redirect: https://wiki.hypixel.net/Mining
- Project captures in `captures/` (tab-list stat ranges, menu lore format)

## Log
- 2026-11-21: first version written from research (no code changed).
- 2026-11-21: Tige's answers recorded; option A built (mod 2.19.0, app 1.14.0). Block strengths confirmed on the Fandom wiki (CC BY-SA): coal ore and Hard Stone are already instant at Tige's speed.
