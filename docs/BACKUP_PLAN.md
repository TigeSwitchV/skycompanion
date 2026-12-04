# G26 Save backup and restore: plan (2026-11-28, approved: option A, restore on next start, no price caches; built in mod 3.27.0)

## Measured on kolee-laptop (TEST), 2026-11-28
- `config/coaltracker/` = 25 MB, but 23 MB is `item-repo/` (NEU repo download, re-downloadable). Real saves = 2.6 MB raw.
- Of that, `sessions/` = 1.4 MB (32 sessions in 14 days, ~44 KB each raw, ~4 KB zipped).
- Re-downloadable caches: `prices.json`, `ah-prices.json`, `item-index.json`, `accessory-catalog.json` (~690 KB raw).
- One zip of saves without item-repo and caches = ~220 KB today (with caches ~390 KB). Grows ~10 KB/day at current play.
- Plus `config/coaltracker.json` and `coaltracker-lifetime.json` (a few KB).

## Retention options (estimated disk use)
| Option | Today | After 1 year |
| --- | --- | --- |
| A. Daily zip, keep last 7 (recommended) | ~1.5 MB | ~25 MB |
| B. A + 4 weekly + 12 monthly | ~5 MB | ~60 MB |
| C. Keep last 30 daily | ~7 MB | ~110 MB |
| Unzipped copies, last 7 | ~18 MB | ~200 MB |
| Including item-repo, last 7 zipped | ~170 MB | ~190 MB |

## Proposed design
- B1 Folder `config/coaltracker-backups/` (outside the save folder so backups never contain backups). Name `skycompanion-<yyyyMMdd-HHmmss>-<version>-<reason>.zip`.
- B2 Contents: `config/coaltracker/` minus item-repo and caches, `config/coaltracker.json`, `coaltracker-lifetime.json`. Written on the IO thread from file snapshots; never blocks the game.
- B3 Triggers: first game start of each day; when the mod version changes (pre-update backup, kept extra); before every restore; manual "Back up now".
- B4 Retention per chosen option; pre-update and pre-restore zips kept separately (last 3 each).
- B5 Dashboard "Backups" page: list with date, size, version, lifetime units/coins inside; Back up now, Open folder, Restore.
- B6 Restore never silently overwrites the lifetime file: shows current vs backup lifetime totals side by side, lifetime is a separate checkbox (off by default), confirm twice, takes a pre-restore backup first. Restore is staged and applied on next game start before anything loads (files in memory would otherwise overwrite it).
- B7 Lifetime file format untouched; restore only replaces it with an older copy of itself when the box is ticked.
