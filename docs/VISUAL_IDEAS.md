# Visual Ideas (round 5)

Visual-only ideas for SkyCompanion: the mod's own look (dashboard, HUD, theming, motion) and visual features it shows in game. Written 2026-11-30 against mod 3.42.0. Built ideas are marked ✅ and struck through.

## How this list was made

- Read CLAUDE.md, FEATURE_STATUS.md, FEATURE_IDEAS 1 to 4 and the GUI code (`gui/Theme.java`, `Pages.settings`, `hud/HudEditScreen`) so nothing already built or already listed is repeated.
- What already exists: dark theme with one fixed amber accent (`Theme.ACCENT`, "colour changer later" from the 3.0.0 revamp), Inter font switch, Cards / Classic HUD, HUD opacity slider, HUD layouts per activity, HUD editor with snapping and per-element scale, pie/bar/sparkline graphs (no hover readout), notices sent as chat lines + titles + an optional sound.
- Overlap checked against Skyblocker and SkyHanni from what they ship on 26.2. Where they already do it well, the idea is flagged or skipped, like the armor skin changer Tige passed on.

### Rule check used for every idea

Every idea only draws on Tige's own screen from data the client already has. No packets sent or changed, no clicks or commands for you, nothing that shows hidden mobs, ores or players through walls. Performance rule UI9 still applies: no shape is drawn as many 1-px fills, so any animation moves or fades already-baked textures instead of redrawing them.

## Top 5

| # | Idea | Size | Why it is in the top 5 | Overlap |
| --- | --- | --- | --- | --- |
| 1 | ✅ ~~V1 Accent colour + theme presets~~ (built 3.43.0) | S | Promised in the 3.0.0 revamp, touches every screen, cheap because all colours already come from `Theme` | None (it's our own UI) |
| 2 | ✅ ~~V2 Toast notifications~~ (built 3.44.0) | M | Notices (ability, fuel, goals, buffs, wrong gear, price alerts, events) currently go to chat, where they get lost. A small card that slides in and out matches the HUD look | Skyblocker/SkyHanni don't have a general toast system for their own alerts |
| 3 | ✅ ~~V3 Interactive graphs~~ (built 3.45.0) | S to M | Graphs in the dashboard can't be read exactly right now. Hover a point to see the time and value, a vertical guide line, and the pie slice lifts on hover | None |
| 4 | V4 Session recap card + image export | M | The recap is chat text only. A full-screen card at session end with the graph, top drops, efficiency and coach tips, saved as a PNG and optionally attached to the Discord post | Nobody does this |
| 5 | ✅ ~~V5 Motion polish pass~~ (built 3.46.0) | S to M | Numbers count up instead of jumping, pages fade/slide, toggles and drop-downs ease, coins/hr flashes green or red on change. Makes the mod feel premium | None |

## The mod's own look

| ID | Idea | What it does | Size | Overlap / verdict |
| --- | --- | --- | --- | --- |
| ✅ V1 | ~~Accent colour + theme presets (top pick)~~ (built 3.43.0) | Settings > Look: accent picker (presets amber, blue, green, purple, red, pink + hex box) and 3 base themes: Dark (now), Midnight (bluer, deeper), OLED (pure black panels). HUD cards follow the accent. | S | None |
| ✅ V3 | ~~Interactive graphs (top pick)~~ (built 3.45.0) | Hover readout on every Graph row and pie: time, value, % share; guide line; legend click hides a series | S to M | None |
| ✅ V5 | ~~Motion polish (top pick)~~ (built 3.46.0) | Count-up numbers, page transition, eased toggles/drop-downs, HUD value pulse on change, all with an "Animations" switch (off = today's look) | S to M | None |
| V6 | Compact HUD style | A third style beside Cards and Classic: one slim bar per element (icon, value, tiny trend arrow), for people who find cards big | S to M | SkyHanni/Skyblocker HUDs are plain text, so it's still ours |
| ✅ V7 | ~~Sidebar and card icons~~ (built 3.47.0) | Item icons (coal ore, rod, axe, sword, chest) beside every sidebar page and card title, drawn with the game's own item renderer | S | None |
| V8 | Goal progress rings | Goals page and the pinned HUD goal as a ring with % in the middle instead of a flat bar; ring fills as you mine | S | None |
| ✅ V9 | ~~Dashboard home page~~ (built 3.49.0) | A first page with a grid of the cards you choose (today's coins, active goal ring, cookie time, next event), drag to rearrange | M | None |
| V10 | HUD peek key | Hold a key to expand the tracker card into a big view (full session graph, all drops, efficiency), let go to shrink it back | M | None |

## Visual features in game

| ID | Idea | What it does | Size | Overlap / verdict |
| --- | --- | --- | --- | --- |
| ✅ V2 | ~~Toast notifications (top pick)~~ (built 3.44.0) | Every mod notice as a card in a corner you choose: icon, one line, timer bar, stacks up to 3, click-through. Chat line becomes optional per notice type. Ties into "notification history" (G18) later | M | None |
| V4 | Session recap card (top pick) | Shows when a session ends (or `/skycompanion recap`): graph, coins, top 3 drops, efficiency, personal-best badges, coach tips. "Save image" writes a PNG to coaltracker-debug; Discord summary can attach it | M | None |
| V11 | Coin pop-ups | Small "+1,240" numbers that rise and fade beside the tracker card each time a pickup is counted, coloured by rarity. Off by default | S | SkyHanni has an item pickup log (names, not coin values). Challenge: could be distracting while mining, so off by default |
| V12 | Goal and milestone celebration | When a goal, collection tier or session milestone (1M, 10M) is hit: a short confetti burst on screen + a toast, no world particles | S | None |
| V13 | Crosshair ability ring | A thin ring around the crosshair that fills while the pickaxe ability (or any tracked cooldown) recharges, flashes when ready | S | Skyblocker shows cooldown on the hotbar item; the ring is new, but small value since the drill cooldown HUD exists (G8) |
| V14 | Route line polish | Animated flowing line toward the next waypoint, gradient prev to next, distance label on the box, colour per route | S to M | Skyblocker/Coleweight routes are static. Only Tige's own points, nothing hidden is revealed |
| V15 | SkyCompanion Wrapped | Weekly/monthly animated "story" screen in the mod and the website: hours, coins, best day, rarest drop, favourite activity | M | None. Builds on the Weekly page |
| V16 | Clean screenshot mode | One key hides HUD cards except the ones you pick, for screenshots/videos | S | Vanilla F1 hides everything; marginal |

## Challenged or skipped

| Idea | Verdict | Why |
| --- | --- | --- |
| Light theme | Skip | The game around it is dark, and dark text on a light panel over a cave is harder to read. Midnight/OLED presets (V1) give variety instead |
| Item rarity backgrounds in slots | Skip | Skyblocker and SkyHanni both do it well |
| Slot text (pet levels, enchant numbers, stars) | Skip | Both mods have it |
| Fancy health/mana bars | Skip | Skyblocker "Fancy Status Bars" |
| Custom scoreboard / fancy tab list | Skip | SkyHanni custom scoreboard, Skyblocker fancy tab HUD |
| Armor skin / dye changer | Skip | Skyblocker, and Tige already passed |
| Hide damage splashes, particle hiders | Skip | SkyHanni; also not a "look" for this mod |
| World particles (fireworks) for goals | Weak | Looks cheap next to the card style; V12 does it on screen instead |
| Fullbright | Built | Tige asked for it on 2026-12-24 (4.0.0-beta.43); Hypixel's rules name brightness and gamma mods as allowed (FB1) |
| Remove fog in caves | Avoid | Grey area for advantage in dark mining areas and already in other mods |
| Ore or mob highlighting, outlines through walls, X-ray textures | Never | Unfair advantage (ESP) |

## Open questions for Tige

1. Which of the top 5 (or others) do you want?
2. V1: which presets do you want beyond amber, and should the HUD follow the accent or stay amber?
3. V2: should toasts replace the chat lines by default, or show both?
4. V5: animations on by default, or off until you switch them on?

## Log
- 2026-11-30: Created (round 5, visual only), against mod 3.42.0.
- 2026-11-30: V1 built in mod 3.43.0 (Dark/Midnight/OLED black, 6 accent dots + custom hex, HUD and logo follow).
- 2026-11-30: V2 built in mod 3.44.0 (toasts for 11 notice kinds, per-kind "Also in chat", Settings > Toast notifications). Question 3 answered with the suggested default (toast only) pending Tige.
- 2026-12-01: V5 built in mod 3.46.0 (Animations switch on by default, tile count-up, page fade, eased toggles and drop-downs, coins/hr green/red flash on HUD and dashboard). Question 4 answered with the suggested default (on) pending Tige.
- 2026-12-01: V7 built in mod 3.47.0 (item icons beside sidebar pages, section titles and HUD card titles; accent chip; Icons switch on by default).
- 2026-12-01: V3 marked built (mod 3.45.0). Built ideas (V1, V2, V3, V5, V7) marked ✅ in the tables.
- 2026-12-01: V9 marked built (mod 3.49.0, Home page).
- 2026-12-24: Fullbright moved from "Avoid" to built (mod 4.0.0-beta.43); removing fog stays out.
