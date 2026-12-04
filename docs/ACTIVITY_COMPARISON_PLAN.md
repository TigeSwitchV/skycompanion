# Activity comparison (A10): audit and plan

Tige's pick of 2026-11-26 (idea A10 in FEATURE_IDEAS_3.md): one table comparing mining, fishing, foraging (slayer later) on coins/hr, XP/hr, best and recent, to see which pays best this week. Status: Tige answered 2026-11-26: separate Compare page, mod AND website, periods week (from Monday) / month / year / all time, skip XP/hr, no HUD. Built as mod 3.15.0 + app 1.24.0 (decisions SC1 to SC7).

## What already exists (mod 3.14.0)

Account History (General section, SK6) already shows, per skill: sessions, active time, coins, coins/hr, plus an All skills row and the 30 newest sessions of every skill. Each skill's rate only uses its own sessions. It covers the newest 200 sessions (History.LIMIT) with no date filter.

So most of A10 is built. Missing:
- A time window (this week / last 7 days / last 30 days / all). Today it is "everything saved".
- Recent vs usual: average of the last 10 sessions, change against the week before.
- Best session per skill (coins/hr, with a minimum length so a 2 minute fluke doesn't win).
- A skill's own main rate next to coins/hr (coal/hr, sea creatures/hr, logs/hr).
- A plain "pays best this week" line.
- XP/hr: not tracked anywhere. Mining XP shows nothing at Mining 60. Fishing and foraging XP would need a new read-only action bar reader ("+X Fishing (a/b)"), which needs a capture first.

## Plan (recommended)

Extend Account History instead of a new page: a window drop-down at the top (This week / 7 days / 30 days / All) and a comparison table: Skill, Hours, Coins/hr, Last 10 avg, Change vs previous window, Best session, Main rate. One line under it: "Mining paid best this week: 4.1m/hr over 6.2 h". Skills with under 30 min in the window are shown but greyed and never named "best". No All skills rate in the comparison (rule: skills never mixed), the existing All row stays as it is.

Mod only. No HUD. Website already has an Activity switch and Weekly page; a website copy can come later.

Caveat shown on the page: coins/hr counts active time only, and each skill pauses differently (mining 30 s, fishing and foraging 3 min), so the numbers are close but not perfectly like for like.

## Questions for Tige

1. Extend Account History (recommended) or a separate Compare page?
2. Mod only (recommended), or the website too?
3. Which windows: This week (starting Monday?) / 7 days / 30 days / All?
4. XP/hr: skip for now (recommended), or add an action bar XP reader for fishing and foraging (needs a capture)?
5. HUD: none (recommended)?

Effort S. Read-only, no packets, no file format change (works off saved session files).
