# G27 HUD layout per activity: plan

One saved HUD layout per activity. The mod picks the layout for what you are doing right now and moves the cards to it. Based on mod 3.33.0. Client-side only, no packets, no change to the lifetime save.

## Today
- One layout for everything: `Config.hud` (card id -> x, y, scale, visible), edited in `/skycompanion edit`.
- Some hiding already happens by activity: mining-only cards (stats, utilities, efficiency, coleweight, ability, chests) stay empty outside a mining session, and the Fishing / Foraging cards are empty unless that activity runs. So the gap is mostly **positions and sizes**, plus cards you want hidden in one activity but shown in another.
- Activities the mod detects: mining, fishing, foraging. **Slayer has no tracker yet** (S4 not built).

## Plan
| # | Part | What it does |
| --- | --- | --- |
| HL1 | Layouts in config | New `Config.hudLayouts`: activity key -> card placements. `Config.hud` stays as the "Anywhere" layout, so older jars still read it. Missing layouts are made on first use. |
| HL2 | Which layout is live | The active session's activity (mining / fishing / foraging); otherwise Anywhere. Switches at once when the activity changes, and stays put during short pauses because the session does. |
| HL3 | Editor | `/skycompanion edit` opens the live layout. A switch at the top picks another layout to edit, and a "Copy from..." button copies one layout into another. Reset all resets only the layout being edited. |
| HL4 | Per-layout on/off | Right-click to show/hide already exists; it now applies to the layout being edited only. |
| HL5 | Settings | Settings > HUD: "Layout per activity" on/off (off = everything uses Anywhere, like today). |
| HL6 | Command | `/skycompanion hud layout` says which layout is live and why. Help line added (CommandDocs). |
| HL7 | Tests | Layout pick per activity, first-use copy, old config without `hudLayouts` loads unchanged. |

Effort: S to M. Rule risk: none (only moves our own HUD).
