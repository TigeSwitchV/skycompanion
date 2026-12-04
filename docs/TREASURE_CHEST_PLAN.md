# Treasure chest loot value (M11): plan

Tige's pick of 2026-11-23. Plan only; nothing built until Tige answers the questions below.

## What the captures show

- 11 captures hold 201 "You uncovered a treasure chest!" lines and exactly one lockpick attempt ("You must pick the lock on this chest to open it!" on 2026-11-17, no loot message after it). No capture has a chest reward message.
- So today Tige walks past almost every chest. A loot tracker would read nothing until chests are opened.
- The mod already counts chests uncovered per session (`MiningUtils.treasureChests`, 2.3.0) and powder per hour from the tab list Powders widget (`coleweight/PowderWatch`, 2.15.0). Powder from chests is already inside that powder/hr.
- Overlap: SkyHanni (which Tige runs) has a Powder Mining tracker that counts chests opened, powder and items from them.

## What could be built

1. **Chest loot log.** Read the reward lines Hypixel prints in chat when a chest is lockpicked. Per session: chests uncovered, opened, powder from chests (Mithril, Gemstone), items and their coin value (Bazaar sell after tax, AH lowest BIN for non-Bazaar items like Prehistoric Egg, Pickonimbus).
2. **"Is opening worth it?"** Time per chest (uncover to loot message), chest coins + powder per hour of opening time, compared with the session's coins per hour from mining. Answers whether stopping for chests pays.
3. **Where shown.** A "Chests" HUD card line (opened/uncovered, chest coins/hr), a section on the dashboard session page, and new add-only session fields so the website can show it later.

## Rules

- Read-only chat parsing. No chest highlighting, no help with the lockpick (particle aiming), no automation.
- Items from chests that the tracker already counts (rough gemstones going to sacks) must not be added a second time to money/hr; they are shown in the chest panel, flagged as already counted.
- Powder has no coin price. It is shown as powder, never converted to coins unless Tige asks.
- Session format: add fields only. Lifetime file untouched (or add-only `chests` block).

## Needed from Tige

- A capture of a few chests being opened (`/coaltracker debug`, open 5 to 10 chests, `/coaltracker debug` again) so the reward text is exact.
- Answers to the open questions in the thread.
