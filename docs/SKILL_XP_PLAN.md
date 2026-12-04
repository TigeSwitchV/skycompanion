# Skill XP per hour (idea S8) - plan

Status 2026-11-27: audit done, waiting for Tige's scope choice. No code yet.

## Finding
- Tige's "Your Skills" menu (capture-20261123-164226.log): Mining 60, Fishing 50, Foraging 57, Combat 60, Enchanting 60, Alchemy 50, Carpentry 50, Runecrafting 25 are all max ("Max Skill level reached!").
- Not maxed: Farming 50 (92.6% to 51), Hunting 33 (9.2% to 34), Taming 57, Social 1.
- The capture already logs any "+X Skill (" action bar text once a second. Across all 14 captures (mining, lava fishing, foraging) no skill XP line ever appeared. Hypixel shows no XP gain for a maxed skill, so the three tracked skills (mining, fishing, foraging) would always show nothing.

## Update 2026-11-27: maxed skills CAN be tracked
Tige wants XP/hr for maxed skills too (grinds mining XP past 60). The Skills menu shows total XP for a maxed skill under "Max Skill level reached!" (Mining 60 showed 491,322,418.9). Proposed:
- Exact: read every skill's total XP whenever the Skills menu is open; XP gained between two reads / time spent in that skill = exact XP/hr (confirmed). Same idea as collection totals.
- Live estimate (mining first): blocks broken x XP per block x (1 + Mining Wisdom/100), corrected on the next menu read. Wisdom source still to find (tab stats widget or /stats menu).
- Fishing/foraging live estimates harder (XP per catch varies); exact menu numbers work for them anyway.

## Options (before the update)
- A. Generic XP reader for any skill that still levels (Farming, Hunting, Taming...): XP/hr while gaining, time to next level from the action bar "(current/needed)" numbers. Needs one short farming capture to confirm the exact text (and that Skyblocker's status bars do not strip it). Not tied to Compare/recaps because those only cover mining/fishing/foraging, which are maxed.
- B. Park S8 until a tracked skill is not maxed.

## Open questions (if A)
- Where: HUD card (shows the skill gained in the last few minutes), dashboard page, website?
- Which skills: all, or Farming + Hunting only?
- Other mods: SkyHanni has skill XP/hr + ETA; Skyblocker has skill info in its status bars. Is Tige running either on 26.2?

## Compliance
Read only: the action bar text the server already shows. Nothing sent, no packets changed.
