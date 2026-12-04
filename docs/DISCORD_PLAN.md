# Discord session summary (A3) plan

Post each finished session's recap to a Discord webhook Tige creates. Off by default. Nothing goes to Hypixel; the only outbound call is an HTTPS POST to discord.com.

## How it works (proposed)
- D1. Reuse `analytics/Recap` lines (same content as the chat recap), turned into one Discord embed: title "Mining session · <method>", fields for coins + coins/hr vs average, time/efficiency/uptime/Coleweight, top 2 drops, best 2 min, goals. Fishing/foraging use their own recap lines. Colour codes stripped.
- D2. Hook: `SessionManager.onFinished` (stop, idle end, warp out, fishing/foraging timeout, disconnect). Sent on a background thread with a 10 s timeout, never on the render thread.
- D3. Game closed before it sends (CLIENT_STOPPING): the post is saved to `config/coaltracker/discord-pending.json` and sent on next start, marked "(sent late)".
- D4. Setup: `/skycompanion discord set <url>`, `discord test`, `discord on|off`, `discord min <minutes>`; Settings page gets an on/off switch and a "Send test" button. URL checked to be a `https://discord.com/api/webhooks/...` link.
- D5. Webhook URL is a secret: stored only in config, never logged, never written to debug captures or feature-health exports, shown masked.
- D6. Skip sessions shorter than the minimum (default 5 min active time).
- D7. Lifetime save untouched. New config keys only.

## Easier alternative
Post from the website app instead (it already sees both PCs and builds the Weekly report). Downside: only works while the app is running, and each session reaches Discord only after Syncthing/import. Mod-side is recommended.

## Open questions (sent 2026-11-29)
1. Post from the mod (recommended) or from the website app?
2. Which activities: all (recommended) or mining only?
3. Minimum length: 5 min (recommended)?
4. Include IGN, profile name and PC name in the post? Recommended: profile + PC name, no IGN.
5. Also a weekly summary post? Recommended: not now.
6. Ping (@you) on a record session (best coins/hr for the method)? Recommended: no ping, just a "New best" line.

## Tige's answers (2026-11-29)
1 mod, 2 all activities, 3 yes (5 min), 4 IGN + profile + PC name for now, 5 weekly summary every weekly reset (built as Monday 00:00 local), 6 "new best" line, no ping. Built in mod 3.35.0 (DS1 to DS8).

## v2: graphs and better visuals (Tige, 2026-12-03) - Tige said go 2026-12-04, built in 3.61.0 (DS9 to DS14)
- V1. Charts drawn by the mod itself as PNG (Java2D, dark theme like the dashboard) and uploaded with the webhook post (multipart, `attachment://`). No third-party chart service, data only goes to Discord.
- V2. Session post: coins/hr over the session (line, with your average as a dashed line) + drops by coins (pie, top 2 + Misc like the HUD).
- V3. Weekly post: coins per day stacked by activity (bars) + coins/hr per day vs last week.
- V4. Layout: embed fields in a grid (Coins, Coins/hr, vs average, Time, Efficiency, Uptime, Coleweight) instead of text lines; colour bar green above average, red below, gold on a new best; goals as progress bars (▰▰▰▱▱ 62%); activity icon as thumbnail.
- V5. Optional player head next to the title from mc-heads.net (Discord fetches it, not the PC; it sees only the IGN).
- Alternative: QuickChart.io URLs (less code, but sends session numbers to a third party). Not recommended.
