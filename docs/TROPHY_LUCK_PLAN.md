# Trophy fish collection (S13) and fishing luck report (S14): plan

Tige's pick of 2026-11-25. Both extend the fishing tracker (`fishing/FishingText`, `FishingTracker`, mod 2.23.0+). Tige's answers of 2026-11-25: capture done, own average OK, count in sea creatures OK, lava only, HUD line too (off by default). Built as mod 3.8.0.

## What exists today
- Chat line `TROPHY FISH! You caught Blobfish SILVER!` is parsed (confirmed in capture-20261122-110651) but only counted per session.
- Sea creature spawn lines: 6 lava creatures confirmed, the rest (incl. Jawbus, Thunder confirmed; Plhlegblast, Ragnarok, Fiery Scuttler, all water ones) are usual wording, unconfirmed.
- No fishing data survives between sessions except in session files.

## S13 Trophy fish collection
- New file `config/coaltracker/trophy-fish.json` (per profile, add-only), not the lifetime file.
- Full list of the 18 trophy fish x 4 tiers built into the mod.
- Owned tiers + counts read from Odger's Trophy Fishing menu when the player opens it (needs a capture: lore format unknown). Chat catches add on top, menu corrects them (same model as collections).
- "Catches since last" per fish and tier from chat. Hypixel's own pity (if confirmed) shown as "guaranteed in N".
- Dashboard page "Trophy Fish": grid fish x tiers, missing ones highlighted, since-last counts. Optional HUD line.

## S14 Fishing luck report
- New file `config/coaltracker/fishing-luck.json` (per profile, add-only): lifetime count per creature, sea creatures since last per creature, time since last.
- Report: per rare creature, your rate (1 in N sea creatures) vs your own lifetime average, plus "since last" and a dry-streak note. Wiki odds not used by default (depend on SCC, bait, area, Magma Core, events).
- Rare drop "since last" for chosen drops (e.g. Radioactive Vial, Magma Core) from RARE DROP lines while fishing.
- Dashboard page "Fishing Luck"; recap line on big catches.

## Open questions (sent 2026-11-25)
See thread "Add trophy fish and fishing luck".
