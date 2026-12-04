# Item list browser (NEU/JEI style): plan

Tige's request of 2026-11-27: a JEI/NEU-style item list beside open menus, with every SkyBlock item, not just vanilla ones. Status: plan only, waiting on Tige's answers. Nothing built.

## Should we build it at all?

Two mods already do this on 26.2 with the same data:
- **Firmament** is the modern NEU successor for Fabric. The NEU item files themselves are now exported by "Firmament ... mc26.2", so it is current on this version. It has the item list, search, recipes and usages.
- **Skyblocker** (Fabric) also has an item list and recipe viewer built from the NEU repo.

Building our own costs one large feature (roughly the size of the accessories finder plus the dashboard). It is only worth it if Tige wants it tied into this mod's own data: prices the mod already reads, "you own N" from Storage/Sacks memory, "set as collection goal" from an item, and one mod instead of two. If Tige just wants an item list, turning on Firmament's or Skyblocker's is easier and more complete.

## How custom items show up (the problem Tige raised)

Hypixel's custom items are vanilla items plus extra data, so we make the same display stacks from a public item database:
- **Source: NotEnoughUpdates-REPO** on GitHub (MIT, already used by the accessories finder, AC1). One JSON per item (several thousand) with the base vanilla item, display name, lore, the skull texture for heads, the `ItemModel` Hypixel's resource pack uses, recipes and a wiki link.
- The mod downloads the repo zip on Tige's PC in the background, at most once a day, and keeps it in its data folder. First run needs that download; after that it works offline. Nothing about the player is sent.
- Each entry becomes a display-only `ItemStack`: base item, custom name, lore, player-head texture, enchant glint, and the `item_model` component. If Hypixel's server resource pack is accepted, items get their real SkyBlock textures; if not, they show the vanilla base item or head (like the reference picture).

## What it would look like

- Panel on the right of the inventory and every chest menu (same `ScreenEvents` hooks Sacks and Storage already use, no new mixin): page buttons, page count, item grid that fills the free space, search box, filter buttons (rarity, category such as weapons/armor/accessories/pets/minions, "All").
- Hover: full lore plus Bazaar or lowest BIN price from the existing price code.
- Click (only inside our own panel): opens our own recipe/usage screen: crafting grid, Forge recipes with time, NPC shop costs, mob drops, and "used in". Read-only.
- A key toggles the panel; a key on a hovered item opens its wiki page in the browser.

## Rules check

Display only. It does not click slots, send `/viewrecipe` or any other command, craft, or move items. No packets. NEU, Skyblocker and Firmament ship this exact feature and are widely used on Hypixel.

## Stages if built

1. Repo download + cache, item stacks, panel with paging, search, filters, tooltips with prices.
2. Recipe and usage screen (crafting, forge, NPC shop, drops).
3. Tie-ins: owned count from Storage/Sacks, "set goal", wiki key.

## Questions for Tige

1. Build our own, or use Firmament's / Skyblocker's list? Do you already run either?
2. Scope: list + search only, or recipes and usages too?
3. Prices on hover and a sort by price?
4. Where: every menu plus inventory, or inventory only? Hidden by default with a toggle key?
5. Search: names only, or also lore text and filters like `rarity:legendary`?
6. Do you accept Hypixel's resource pack (decides whether items show real SkyBlock textures)?
