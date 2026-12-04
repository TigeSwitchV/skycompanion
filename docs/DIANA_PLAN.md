# Diana profit tracker plan

Tige's request of 2026-12-01 ("Can you make a diana profit tracker"). Diana is mayor right now with Mythological Ritual (checked on Hypixel's public election endpoint 2026-12-01), so the event is live.

## What other mods already do

SkyHanni (which Tige runs) has a **Diana Profit Tracker** (burrows dug, mobs, treasure, drops, coins, profit for the current session and in total) and a **mythological creature tracker** (mobs by type, "since last Inquisitor"). It shows live numbers only: no per-session history, no profit/hr over time, no website, no Compare Skills, no Discord recap. So, as with slayer, the value of our own is the history and fitting Diana into the rest of SkyCompanion, not the live numbers.

## Design (recommended defaults)

Diana becomes a new activity on the activity framework (AF1-AF10), like fishing, foraging and slayer.

| Part | What |
| --- | --- |
| Activity | `Activity.DIANA`, key `diana`. Lifetime adds `byActivity.diana` only (additive, old jars ignore it). |
| Detection | Session starts on the first burrow line ("You dug out a Griffin Burrow!", "You finished the Griffin burrow chain!", a "You dug out ..." treasure/mob line) on the Hub. Ends 5 min after the last burrow dug, on warp off the Hub, or when another activity starts. |
| Burrows | Burrows dug, chains finished, burrows/hr, chain length. |
| Treasure | Coins dug ("Wow! You dug out N coins!"), items dug ("RARE DROP! You dug out a Griffin Feather!" and the rest of the treasure table, Mythos Fragment etc.). |
| Mobs | Mythological creatures dug out ("Uh oh! / Woah! / Yikes! / Oi! / Danger! / Good Grief! You dug out a ...!"), counted per type: Minos Hunter, Siamese Lynxes, Stranded Nymph, Cretan Bull, Harpy, Gaia Construct, Minotaur, Minos Champion, Sphinx, Minos Inquisitor, Manticore, King Minos. Mobs/hr, mobs since the last rare one (Inquisitor, Sphinx, Manticore, King Minos). |
| Drops | RARE DROP lines plus pickups and [Sacks] lines during the session (Griffin Feather, Ancient Claw, Enchanted Ancient Claw, Daedalus Stick, Minos Relic, Chimera, Crown of Greed, Washed-up Souvenir, Dwarf Turtle Shelmet, Antique Remedies, Crochet Tiger Plushie, Brain Food, Shimmering Wool, Mythos Fragment, Braided Griffin Feather, ...). Priced like other activities (Bazaar, AH BIN for AH-only drops). |
| Profit | Coins dug + drop value. Profit/hr, profit per burrow. No cost side (no spade/pet costs). |
| Mod pages | Diana sidebar section: History, Analytics (mobs by type, drops, rare mob rates). Account History line. Compare Skills main rate = burrows/hr. |
| HUD | Diana card (profit/hr, burrows/hr, mobs, Inquisitors, mobs since Inquisitor, top drops + Misc as on the mining card). Diana HUD layout (copies Anywhere on first use). Shows on the Hub only while a Diana session runs. |
| Recaps | Chat recap, Weekly page and Discord summary include Diana sessions. |
| Website | Activity switch gets "Diana"; session page shows burrows, mobs and drops. |

## Rule check

All inputs are chat lines, pickups and sack lines Hypixel already shows the player. Read-only, nothing sent, no automation. **Not planned on purpose**: burrow guessing or waypoints from the spade's Echo particles, arrow solving, Inquisitor share/alert to party, mob highlighting. Those tell you where to go or what to do, which is a gameplay advantage, not tracking.

## Needs from Tige

Line texts are from the wiki (pre-rework page plus the Oct 2025 rework changelog) and must be confirmed: a capture of a few chains with `/skycompanion debug` on, ideally including a mob kill and a treasure drop.
