# All goals in one place (A11): audit and plan

2026-11-28. Built as mod 3.29.0 + app 1.28.0 with Tige's answers: all skills, one merged website list, one pinned HUD goal, other targets left out.

## What already exists

- **Mod Goals page (General)** already lists every goal set in game: coins and items (session or lifetime), any of the 90 collections (3.16.0, tier targets) and Coleweight (2.15.0). Each row has amount, %, hours left and a rough date (last 10 sessions, or last days collected for counter collections). One goal can be pinned to the HUD. Goals are per SkyBlock profile.
- **Website "Records & Goals"** has two separate lists: goals you add on the website (stored in its own database, the game never sees them) and "Goals set in game (read only)".
- **Missing:** skill level goals, sorting by soonest, and one list on the website. Goals are shown in the order they were added.

So A11 as written is mostly built. The real gaps are smaller than the idea suggests.

## Proposed work

1. **Sort by soonest** on the mod Goals page: reached goals at the bottom, goals with no time yet after the ones with a date. A dropdown switches back to "Order added".
2. **Skill goals (new type `SKILL:<skill>`)**: "Farming 55", "Hunting 40", or an XP total for maxed skills ("Mining 600M XP"). Read from the Skills menu (`/skills` or SkyBlock Menu → Your Skills) when you open it: level, XP in level, and total XP for maxed skills (format confirmed in capture-20261123-164226). Levels need the wiki XP tables (normal, Runecrafting/Social, and Hunting's own, to verify). Time left uses XP gained between menu reads over recent days (per day), like the minion "real rate". A live XP/hr is not possible until the action bar capture for S8 shows the "+X Mining" text.
3. **Website**: one goal list, sorted the same way, with in-game goals (including skill goals) and website goals together and a small tag on each.
4. Docs, tests, install on both PCs.

Effort: about a day. Rule risk: none (menus you open, maths on own data, nothing sent).

## Questions for Tige

1. Skill goals: build them (menu reads, per-day ETA)? All skills, or only the ones you still level?
2. Website goals: keep both kinds in one merged list (recommended), or stop adding goals on the website so the game is the only place?
3. HUD: keep one pinned goal, or a card with the 3 soonest goals?
4. Other targets (HotM level, pet level, trophy fish, Magic Power): leave out for now (recommended)?
