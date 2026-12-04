# Command and key cheat sheet (G25): plan

Status 2026-11-29: built in mod 3.32.0 as chat help only (Tige: skip the dashboard page for now, include screen keys, mod only). See FEATURE_STATUS.md and decisions CH1-CH5.

## Audit
- Commands: `/coaltracker` (about 40 subcommands, over 100 words in total), plus `/skycompanion` and `/miningsuite` (open the dashboard). All in `command/Commands.java`.
- `/coaltracker` with no word prints a hand-written help list (`Commands.help`). It is out of date: buffs, calendar, dailies, health, items, spotify, upgrade, method, flask, heatmap and more are missing.
- Keybinds (Controls, SkyCompanion category): M dashboard, ] next waypoint, [ previous waypoint, add waypoint (unbound), O item list.
- Screen keys: Ctrl+F search and Esc clear on the dashboard, R resets an element in the HUD editor, drag to move.

## Overlap
- SkyHanni `/shcommands` and NEU `/neuhelp` list only their own commands. Vanilla Controls lists keys but not what they do in SkyCompanion. No overlap.

## Plan
- CH1 One list in code (`command/CommandDocs`): each entry has the command, its arguments, a one-line description and a section (Mining, Fishing, Economy, HUD, Routes, Tools...).
- CH2 Dashboard page "Commands & keys" under the general section: search box (Ctrl+F), section headers, keybinds shown with the key they are bound to right now (reads the live binding, so a rebind shows).
- CH3 Click a command row: opens chat with the command typed in, not sent (player presses Enter). Purely local.
- CH4 `/coaltracker help [word]` and the bare `/coaltracker` print from the same list, so the chat help can never go stale again.
- CH5 A test that fails the build if a `/coaltracker` subcommand has no entry in the list.
- No website page, no HUD, no rebinding inside the page (button opens vanilla Controls instead).

## Questions for Tige
1. Click a row to type it into chat (not send): yes?
2. Fix the chat help to use the same list (and add `/coaltracker help <word>`): yes?
3. Include the screen keys (Ctrl+F, R in HUD editor), or only real keybinds?
4. Website page too, or mod only?
