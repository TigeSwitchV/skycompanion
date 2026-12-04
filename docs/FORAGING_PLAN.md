# Foraging tracker (S5): plan

Tige's request of 2026-11-26: idea S5 from `FEATURE_IDEAS_3.md`. Status: Tige answered on 2026-11-26: Galatea and Torrhus Canyon; start on the first log, end after 3 minutes without breaking (warping does not end it); HUD card yes; website yes; Hunting/shards later as its own tracker; capture taken (capture-20261126-140024). Built as mod 3.14.0 + app 1.23.0 (decisions FO1 to FO7).

## What already exists that foraging can reuse (mod 3.13.0)

| Part | Reuse |
| --- | --- |
| `data/Activity` enum | Add `FORAGING("foraging", "Foraging")`. Session files, `byActivity` lifetime block and the website column already take any key. |
| `materials.json` `activity` / `alsoIn` | Logs and Galatea items are data only: append entries with `"activity": "foraging"`. Keys and order of the 55 existing entries untouched. |
| Pickup counting (inventory, sacks, stash) | Already counts any item in the registry for the current session's activity, including the sack auto-compact fix. |
| `Mod.OTHER_ACTIVITY` detector hook | Fishing plugs in here. Foraging gets a second detector next to it. |
| Skill separation (3.12.0 / 3.13.0) | Sidebar section, All/skill switch, per-skill History + Analytics and the Account History totals are generic over `Activity`, so a Foraging section mostly appears by adding the enum value plus its own pages. |
| Your captures | Collection menu shows Fig Log 5.7M and Mangrove Log 1.2M, Foraging 57 MAX. No foraging chat or tree lines captured yet. |

## Proposed design (lean)

1. **Detection by what you do** (same idea as fishing): foraging starts when a log or foraging item comes in from breaking (not from a sack withdraw or trade), on any island. It ends after 3 minutes with no logs, or at once on a warp / island change. One session per activity, as today.
2. **What is counted:** logs per type, Galatea drops (for example Stretching Sticks, Tender Wood, Vinesap, Mandraa, Lushlilac; exact list confirmed from a capture), tree gifts per tree and what they gave.
3. **Coins/hr:** same pricing as other materials (instasell or sell offer, Bazaar, best of raw vs enchanted form). Top 2 by coins named, rest "Misc", same as mining.
4. **Mod pages (Foraging section):** Foraging History and Foraging Analytics (logs/hr, coins/hr, trees per hour, best sessions), and its line in Account History. Foraging coins/hr never mixes into mining or fishing.
5. **HUD:** one Foraging card (logs/hr, coins/hr, trees felled, top 2 + Misc), shown only while foraging. The shared Tracker/Profit/Timer cards already follow the current skill.
6. **Recap:** the session recap in chat works for foraging like it does for fishing.
7. **Website:** add Foraging to the Activity switch (app 1.23.0). Small, because the switch is generic.
8. **Lifetime file:** foraging totals go into `byActivity.foraging`. Top-level `units` / `coins` / `activeMs` stay mining. Nothing renamed.

Rules: read-only. No packets, no automatic chopping, no tree ESP or "next tree" pointing.

## Challenge

- Skyblocker already has live foraging HUDs. What this adds is history, coins/hr against your other skills and the website. If you mostly want a live number, Skyblocker's may already be enough.
- I have no foraging capture. Tree gift and Galatea drop lines are guesses until you run about 10 minutes of Galatea foraging with `/coaltracker debug` on. I'd build the log counting first (works from the pickups the mod already reads) and the tree gift part after the capture.
- Hunting and shards (S12) are a separate activity with different detection. Keep it out of this build.

## Questions for Tige

1. Where: Galatea only (Fig, Mangrove + Galatea drops), or also the Hub and Park logs?
2. Session: start on first log, end after 3 min without logs or on warp (same as fishing)? Different timeout?
3. HUD Foraging card: yes or no?
4. Website Foraging support now (app 1.23.0), or mod only?
5. Hunting/shards (S12) later as its own tracker, or fold shards into foraging sessions?
6. Can you do a ~10 min Galatea run with `/coaltracker debug` on so I can read the real tree gift lines?

## Effort

Mod 3.14.0 (+ app 1.23.0 if wanted). Size M. Lifetime file add-only.
