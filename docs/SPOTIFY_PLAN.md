# Spotify now playing widget: plan

Tige's request (2026-11-27): a HUD widget showing the song playing on Spotify: cover art, title, artist, elapsed / length, time-left bar. Reference: dark rounded card, cover on the left, title + artist, green progress bar, small Spotify mark top right.

Nothing here talks to Hypixel. No packets, no game changes, so no rule risk.

## Data source options

### A. Windows media session (recommended)
Windows already knows what Spotify is playing (the same data as the volume pop-up / lock screen). The mod starts one small hidden PowerShell helper that reads Windows' media session API and prints title, artist, position, length, play state and the cover image whenever they change.
- No Spotify account, no developer app, no login, no tokens to store.
- Works with the Spotify desktop app (and optionally any other player: browser, YouTube, Apple Music).
- Play/pause/next/previous possible through the same API.
- Windows only (both PCs are Windows). Spotify desktop app must be open on the same PC.
- Spotify updates the position only every few seconds, so the bar is moved smoothly by the mod between updates.

### B. Spotify Web API
- Tige creates an app at developer.spotify.com, pastes its client id; one browser login (PKCE); refresh token kept locally in the game folder.
- Works even if Spotify plays on the phone. Controls need Spotify Premium.
- Spotify now limits development-mode apps (owner needs Premium, few users), and it is a network poll every couple of seconds.

## Widget
- New HUD card "Now playing", same card style as the rest, draggable in the existing HUD editor, follows the global HUD opacity slider.
- Cover 32x32 (texture rebuilt only when the song changes, per decision UI9), title + artist (scrolling when too long), bar, `1:23 / 3:45` or `-2:22`.
- Hidden when nothing is playing (or after N seconds paused).

## Open questions for Tige
1. Data source: A (Windows) or B (Spotify API)?
2. Controls: none, or keybinds for play/pause, next, previous?
3. Where: everywhere in game, only on SkyBlock, or hidden in mining areas?
4. Only Spotify, or any media player?
5. Paused: keep showing (greyed) or hide?
6. Time label: elapsed / total, time left, or both?
