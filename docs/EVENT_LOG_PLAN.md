# Sky Mall and mining event log (M2): plan

Tige's pick of idea M2 on 2026-11-23. Tige answered: averages A (log and compare only), recap + dashboard + website, no HUD. Built in mod 3.6.0 + app 1.21.0 (decisions EV1 to EV8 in TECHNICAL_DECISIONS.md).

## What we already know

- Mining event banners are confirmed in captures (14 Nov, 15 Nov, 17 Nov): a bar line, then `<NAME> STARTED!` or `<NAME> ENDED!`, then `Passive Active Event`, then a description, then a bar line. Better Together also prints `The Better Together festival is active for 20 minutes!` and its description says +250 Mining Speed and +20 Mining Fortune per player in the same zone (max 5).
- The sidebar shows `Nearby Players: N` in the Crystal Hollows.
- The tab list `Event:` line is the SkyBlock calendar event (Carnival, Year of the Pig), not mining events.
- The Sky Mall message has never appeared in a capture. The captures were all 1 to 3 minutes long, so that proves nothing. From memory (unconfirmed): `New day! Your Sky Mall buff changed!` then `New buff: ...`, once per SkyBlock day (20 real minutes), only in mining areas, and it can be switched off in /hotm.
- Sky Mall perks (from memory, to confirm): +100 Mining Speed, +50 Mining Fortune, +15% powder, -20% pickaxe ability cooldown, 10x Golden/Diamond Goblin chance, 5x Titanium.
- Chat is read with Fabric `ClientReceiveMessageEvents.GAME`. If another mod cancels a message first, we may not see it.

## Capture of 2026-11-23 16:42 (capture-20261123-164226.log, 19 min in the Crystal Hollows)

- Sky Mall chat arrived as ONE line only: `New day! Your Sky Mall buff changed!` (16:55:01). No hover, no line naming the buff. Either Hypixel no longer names it in chat or another mod (likely SkyHanni) hides the follow-up line before our listener sees it. Asked Tige to check.
- The /hotm menu's Sky Mall item lore has `Your Current Effect` then ` ■ Gain +50 Mining Fortune.` (before the day change) and ` ■ Gain +100 Mining Speed.` (after). Reliable source, but only when the menu is opened.
- A SkyBlock day is 20 real minutes, so a buff read from /hotm at any time in a day labels that whole day.
- Event banners confirmed again (2X POWDER ENDED 16:43:15 while Tige was already there, 2X POWDER STARTED 16:47:42). Warning line 20 s before: ` ⚑ The 2x Powder event starts in 20 seconds!` No event widget on the tab list, so events running when you join have an unknown start.

## Proposed build (mod 3.6.0, website 1.21.0)

Mod, read-only, chat and menus the player opens only:
- New package `events`: parser for the banner (any name, so Dwarven Mines events such as Goblin Raid, Raffle and Mithril Gourmand come for free), parser for the Sky Mall message, and a fallback that reads the current Sky Mall buff from the /hotm menu when the player opens it.
- Session file, add-only field `events`: stretches `{kind: SKY_MALL|EVENT, name, start, end, source, startSeen}`. `startSeen=false` when the player joined during an event (start unknown, never guessed). Better Together also stores the average `Nearby Players` while it ran.
- Session recap gets one line, for example `Sky Mall: +100 Speed 40m, +50 Fortune 20m. Events: Better Together 20m.`
- Dashboard session detail lists the stretches. No HUD element: SkyHanni already shows the current perk and events live.

Website:
- Session page: coloured bands on the timeline for each stretch.
- New page "Buffs and events": coins/hr and blocks/min per Sky Mall perk and per event against the same sessions without it, using only active mining time (efficiency timeline). Shows "not enough data" below a minimum (proposed 2 hours with the buff).

## Challenges

- Only some buffs touch coal coins: Sky Mall Speed, Fortune and ability cooldown, Better Together and maybe Gone with the Wind. 2x Powder and +15% powder change nothing the mod values.
- Sky Mall changes every 20 minutes, so nearly every session has some buff. Dropping all buffed time from averages would throw away about half the data and make goal ETAs noisier, not cleaner.

## Open questions

1. Sky Mall chat: is it on in /hotm, and does SkyHanni hide or shorten it? Needs a capture across one SkyBlock day change in the Crystal Hollows (`/coaltracker debug`, mine about 20 minutes, `/coaltracker debug` again), ideally with `/coaltracker debug snapshot` while an event runs.
2. Averages, goal ETA, Upgrades baseline: A) log and compare only, averages unchanged (recommended for now), or B) also leave out coin-relevant buff time.
3. Recap line + dashboard + website page, no HUD: OK?
