# Storage memory and search (G3) - plan

Tige's request (2026-11-27): remember ender chest and backpack contents so they can be viewed without opening them, plus item search. Status: built in mod 3.20.0 (2026-11-27) with Tige's answers; see TECHNICAL_DECISIONS.md ST1-ST7.

## How it reads (read-only)
- Hypixel only sends a container's items when the player opens it. The mod copies what is on screen when a storage menu is open: titles "Ender Chest (N/9)" and "<Size> Backpack (Slot #N)" (seen in captures 2026-11-15 and 2026-11-23). The "Storage" overview menu only shows which slots exist, not contents.
- Every slot is saved as the full item (icon, skull texture, glint, name, lore) so it looks and hovers exactly like in game. Updates again on every reopen and while the menu is open (moving items in and out).
- Nothing is clicked, sent or opened for the player. No packet changes. Pages never opened stay "not seen yet".
- Saved per SkyBlock profile in `storage.json` (new file, add-only).

## Proposed views
1. Dashboard page "Storage" (You group): grid of every remembered page (Ender Chest 1-9, Backpacks 1-18) drawn like the real chest, hover for the full tooltip, "last seen" age on each page, optional coin value per page.
2. Search box on that page: typing an item name filters and highlights matching slots across all pages, and lists "Backpack #6: 64x Coal".
3. Optional `/coaltracker find <item>` chat command with the same result list.
4. Optional: while a storage page is open, the search term highlights matching slots in the real menu (drawing only, no clicks).

## Not doing
- A NEU-style overlay that replaces the Storage menu and opens backpacks when you click them: that turns our clicks into menu clicks, which is the auto menu interaction the project rules forbid.

## Other mods
- NEU has a storage overlay with search; Skyblocker has storage previews / search. If Tige already runs one, the value here is having it inside the Mining Suite with profiles, prices and the shared look.
