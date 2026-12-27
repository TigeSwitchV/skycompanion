# Feature Ideas, round 10

Tenth list of ideas (2026-12-23, SkyCompanion mod 4.0.0-beta.42 on main). Pick by code. No code changed.

Tige's question: almost every skill is tracked now, so what else can we add or improve, in the features or in the menu itself? This round is short on purpose. Rounds 1 to 9 still hold dozens of unbuilt ideas, so more trackers are not what the mod is missing. This list looks for places where the mod already has the data but doesn't tell you anything with it.

## How this list was made

- Read `docs/FEATURES.md`, `FEATURE_STATUS.md`, rounds 1 to 9 and the code behind each idea below.
- Read Tige's own saved sessions, forge ledger, prices and `feature-health.json` on LOLZ (approved folder, read only). This file is public, so it only gives shares and percentages, never coins, totals or chat text.
- Read the wiki Changelog on 2026-12-23: nothing has gone live since the December 15 patch, so there is no new Hypixel update to catch up with. Golemforge support (U1 + U2) shipped today.

**Size:** S = about a day, M = a few days. **Rule check:** every idea reads only saved data, the tab list, public Bazaar prices or the public election data the mod already uses. Nothing is sent, clicked or placed for you.

## What I found

1. **The mayor moves the mining rate more than anything else, and the mod never shows that from your own numbers.** Coal per block broken sat at the same level in every term without Cole, and was 29% to 37% higher on average in the two terms with Cole (once as minister, once as mayor). Coins per hour fell 22% when the last Cole term ended. Blocks per hour (down 4%) and the coal price (up 7%) don't explain it.
2. **Goal ETAs mix those terms.** An ETA uses the last 10 sessions. Right after a Cole term ends it is too hopeful (about 15% today), and right after one starts it is too gloomy. What to Mine and Hours to Afford use the same kind of average, so a material last mined during a Mining Fiesta looks better than it is.
3. **Five features have been running on nothing.** The tab list shows no Mining Speed, Fortune or Pristine on the mining islands (checked in the capture of 2026-12-10), so `tab.stats` has never matched since records began on Nov 30. Upgrades, Break Ticks speed, Gem value per block, the gear record in session files and the fortune part of the Fiesta analyzer all depend on it. The "a reader broke" alert can't catch this, because it only watches readers that have matched at least once.
4. **The Fiesta analyzer says "unknown" for 99% of mining time.** It waits for a "Mayor:" line in the tab list, which isn't there while mining, although the mod already downloads who the mayor is.
5. **The Check list has no answers yet.** It asks for a separate testing session, and that hasn't happened.
6. **Forge slots were busy about a fifth of the last two weeks.** What to Forge ranks by profit per slot-hour, which favours short recipes that finish and then sit there until the next visit.
7. **ninjune.dev has not answered since December 12**, so the official Coleweight total is frozen at that date and the live part keeps growing on top.
8. **The worm spawn reader (G41) hasn't matched in its first hours of Crystal Hollows mining.** Either no worm spawned on that route or the wiki wording is wrong. Needs one look in game.

## Top 5

| # | Idea | Kind | Size | What it does |
| --- | --- | --- | --- | --- |
| 1 | **A19 Rates by mayor** | Improves Goals, What to Mine, History | S to M | Knows which mayor and minister were in office for every saved session (from the election history and the start time, so old sessions count too and no session file changes). History gets a "By mayor" table. Goals show a second ETA next to the normal one: "at your rate without Cole". What to Mine marks rows whose sessions come from a Fiesta term |
| 2 | **A20 Why did my rate change?** | Improves the Session coach | S | When a session is clearly above or below your usual, splits the difference into four measured parts: blocks per hour, share of blocks that were ore, items per block, and price. Then lists what was different: mayor, pet, loadout, Fiesta, mod version. Today the coach has 7 rules and none of them looks at items per block |
| 3 | **UX7 Tab list setup check** | Menu | S | One page and a Home card that lists which tab list widgets are off and which features each one feeds, and turns green when the mod sees it. Every page that is missing data says the same thing instead of showing dashes (covers UX2). Also makes the Fiesta analyzer use the election data when the tab list has no mayor line |
| 4 | **E24 Sell plan** | New, Profit Tracker | S | For what you mined: coins from instaselling now against a sell offer, and roughly how long the offer would take to fill, from the Bazaar's weekly volume. Never places or watches orders |
| 5 | **QA3 One question after a session** | Menu | S | After a session, Home shows one Check list line for a feature that actually ran in it: Works, Broken or Skip. At most one a day, no toast. Feeds the same `checks.json` |

## Also worth having

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| G37 | What should I do now? (repeat) | You say how long you have; it ranks your options from your own rates, forge timers, dailies, events and goals. Build it after A19, or it will recommend things based on a mayor who has left | M |
| E23 | Forge by visit | A third sort on What to Forge: "best until I'm back", using your usual time between forge visits, plus idle slot-hours per week on Forge Ledger | S |
| AC7 | Coleweight without the website | When the site doesn't answer for a day, say "official total from Dec 12" beside the number, and keep counting from your collections with the saved cost table | S |
| UX8 | Quiet pages | Pages you haven't opened in 30 days fold into one "More" row at the end of their sidebar section. Search, pins and links still find them | S |
| U3 | Fractional break ticks (repeat) | Last piece of the 0.28 pack. Only useful once the Stats widget is on | S |

## Challenges

- **No new skill trackers for now.** Several of the last builds were for slayer, fishing and bait, while every session since December 13 was coal. Those features can't prove themselves or help until you go back to those skills.
- **A19 has a rule to respect.** `CLAUDE.md` says event and buff logs only compare and never change averages or ETAs. That is why the mayor-free ETA stands next to the normal one instead of replacing it. Changing the main number would need Tige's OK.
- **A20 shows what changed, not proof of the cause.** The four parts are measured. The list under them is "also different that day", and the text has to say so.
- **E24 can't promise a fill time.** Weekly volume says how much people buy, not whether someone undercuts you. It shows a range and says it is an estimate.
- **E23 is smaller than it looks.** For someone who mines a lot, a full forge adds little next to a mining session. That's why it isn't in the top 5.

## Looked at and left out

| Idea | Verdict | Why |
| --- | --- | --- |
| M13 Heart of the Mountain planner | Later | The tree is already at the top tier with powder left over, so it would have little to plan |
| S12 / S23 Hunting and shards | When you hunt | Needs captures, and no hunting shows in the saved data |
| G34 Pity board | Later | Most of the counters belong to places you haven't played lately |
| Farming, Kuudra | Skip | You don't farm, and SkyHanni covers both |
| Live session page or alerts on your phone | Skip | Following a session while away from the PC invites unattended play, which Hypixel bans |

## Open questions for Tige

1. Which codes do you want? I recommend A19 and A20 together, then UX7.
2. A19: is a second ETA next to the main one right, or should the main ETA itself leave out Cole terms?
3. E24: do you instasell coal or put up sell offers? The mod values everything at instasell today.
4. Can you turn on the Stats widget (Mining Speed, Mining Fortune, Gemstone Fortune, Pristine) for the mining islands in `/tablist`? That switches on the five features from finding 3 with no new code.

## Log

- 2026-12-23: first version written (no code changed), against mod 4.0.0-beta.42.
- 2026-12-27: A19 built as mod 4.0.0-beta.45 (second time next to the main one, Tige's pick).
- 2026-12-27: A20 built as mod 4.0.0-beta.46.
- 2026-12-27: G37 built as mod 4.0.0-beta.47: waiting jobs first, then the best skill (Tige's pick).
