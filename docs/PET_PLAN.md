# Pet tracker plan (G7)

Tige's request of 2026-11-29: idea G7 "Pet tracker" (FEATURE_IDEAS_2/3/4: active pet, pet XP per hour, time to next level, from the tab list Pet widget). Status: plan only, waiting for Tige's answers. Nothing built.

## What the mod already reads
- `gear/GearText` + `gear/Gear` (3.17.0) read the pet name from the tab Pet widget (`[Lvl 100] Sloth`) and the summon / Autopet / despawn chat lines. Feature Health counts `tab.pet` and `chat.pet`.
- Captures show the line under the pet is either `MAX LEVEL` or a progress line like `136,818.1/516.7k XP (26.5%)` (unconfirmed that this one is the pet: tab columns interleave in captures).
- The pets Tige had out in captures (Scatha, Sloth) are all Lvl 100 = max. Taming 57 is still levelling.

## Parts
- PT1 Live pet card: name, level, XP progress bar, XP/hr from the change in the tab progress line, time to next level and to max (wiki XP table per rarity; Golden Dragon to 200). Shows MAX for max pets.
- PT2 Pet time log: which pet was out for how long, per session and per activity (useful even when every pet is max: e.g. how much of your mining time had Scatha out). Session field `pets` (add-only).
- PT3 Level-up log: chat "Your <pet> leveled up to level N!" with date.
- PT4 Pets menu roster: read the /pets menu lore when you open it (level, XP, held item, rarity) to list every pet and the ones closest to the next level / max. Needs a capture.
- Not planned: Taming XP/hr (S8 territory), pet swap reminders (wrong gear warning already does it), anything that clicks.

## Rules
Read-only (tab list, chat, menu lore you open). No packets, no clicks. New file `config/coaltracker/pets.json`; lifetime file untouched or add-only.

## Overlap
SkyHanni has a current pet display and pet XP tooltips; as far as checked, no per-pet XP/hr or time-per-pet log. Not verified on SkyHanni 9.3.0.

## Questions sent (2026-11-29)
1 Scope (rec. PT1+PT2+PT3, PT4 after a capture), 2 levelling any pets?, 3 where (rec. dashboard Pets page + HUD card off by default, no website), 4 HUD card only when pet not max?, 5 capture.
