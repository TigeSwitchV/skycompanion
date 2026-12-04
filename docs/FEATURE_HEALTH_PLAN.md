# Feature health page (G16) plan

Tige's pick of 2026-11-27. Mod only (target 3.18.0). Read-only: nothing sent, no packets, no commands.

## What it does
- Every reader of Hypixel text (about 35: chat lines, tab list, tab footer, sidebar, menus, block updates) reports to one `health` registry when it **matches real text** and when it **throws or half-parses** (text that looks like its kind, e.g. starts with "[Sacks]", but gives nothing).
- Per reader: seen in game yes/no, first seen, last matched, match count, parse errors (count + last error and the line that caused it, trimmed), and the mod version that first saw it.
- Dashboard page "Feature Health" (General): one row per reader grouped by feature, green = seen, grey = never seen, red = errors since last clear. Filter: all / never seen / errors.
- `/coaltracker health` prints a short summary in chat; `/coaltracker health export` writes `feature-health-report.txt` into `coaltracker-debug/` (Claude can read that folder on both PCs, so no need to send anything).
- Saved in its own file `config/coaltracker/feature-health.json` per PC. Lifetime file untouched.

## Not in scope
- "Seen" proves the reader matched, not that the numbers are right. Features still need Tige's eye for that.
- No website page, no HUD element.

## Status
Built as mod 3.18.0 (2026-11-27) with the recommended answers below; 54 readers. Decisions FH1 to FH6.

## Questions sent to Tige (recommended answer used until Tige answers)
1. Mod page + export file only, no website page?
2. Keep history forever with a Clear button, or reset on each new mod version?
3. Show which features each reader feeds (e.g. "Tab footer -> Booster Cookie warning")?
4. Error notice in chat (once per reader per session), or page only?
