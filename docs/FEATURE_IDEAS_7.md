# Feature Ideas, round 7

Seventh list of ideas (2026-12-07, SkyCompanion mod 3.92.0 on main). Pick by code. No code changed.

Tige asked for more than "which part of SkyBlock is not covered yet". So most of this round is about **the mod as a whole**: will it break, will a bad release hurt, does it feel like one product, is it easy for a friend to start with, and is the code still easy to change. Fewer new trackers, more foundations.

## How this list was made

- Read the source on `main` (296 Java files, about 55,000 lines, 93 test classes), the release workflow, the loader, `FEATURE_STATUS.md`, the audit of 2026-12-04 (`AUDIT_2026-12-04.md`, what was left open) and the open pull requests.
- Read the SkyBlock notes in project memory (game state 0.27.3 live, 0.27.4 and 0.28 on Alpha as of 2026-12-05; nothing newer found on the web).
- Round 6 status is now at the top of `FEATURE_IDEAS_6.md`. Unbuilt round 6 ideas (M25 to M27, E19, A16, A17, S19 to S22, G34, G36, V27) stay open there and are not repeated here.
- New codes for whole-mod work, so they don't clash with the audit's P/A/U codes: **RT** reliability and testing, **DS** data safety, **PF** performance, **UX** experience and onboarding, **CS** consistency, **CH** code health. Game ideas continue the old numbering (M28+, E21+, A18+, S23+, G37+, V29+).

### Rule check used for every idea

Same as every round: client-side only, read what Hypixel already shows you (chat, tab, sidebar, menus you open, public keyless resources) or your own saved data, draw only on your own screen. No automation, no clicks or commands sent for you, no ESP or highlights through walls, no movement changes, never send or change packets except purely informational ones you approved. Most ideas in this round don't touch the game at all: they are about the build, the saves and the dashboard.

**Size:** S = about a day, M = a few days, L = a week or more.

## Status on 2026-12-09 (mod 4.0.0-beta.8 on main)

Shipped items are struck through in the tables below.

| State | Ideas |
| --- | --- |
| **Done** | RT1 PR checks (PR 22), UX1 first-run setup (3.111.0), CH1 skill table + CH3 slim CLAUDE.md + CH2 part 1 commands split (3.100.0), CH2 rest: dashboard and client tick split (3.115.0) |
| **Left from the top 5** | RT2 what's new + check list (RT3 + RT4 done in 3.117.0 + loader 1.2.0) |
| **Done since** | RT3 + RT4 (3.117.0, loader 1.2.0), PF1 art pack (4.0.0-beta.2), PF2 cost per feature (4.0.0-beta.3), DS3 odd session flag (4.0.0-beta.4, website 1.39.0 in beta.5), DS1 save doctor (4.0.0-beta.6). From round 6: G36 reset clock (beta.7), M26 gem value per block (beta.8) |
| **Not started** | RT2, RT5, RT6, DS2, PF3, UX2 to UX6, CS1 to CS3, G37, E21, A18, S23, S24, V29. The next round is `FEATURE_IDEAS_8.md` |

Also merged since this list, not from it: storage pages in a fixed grid (3.113.0), hitbox outlines (3.114.0), real ping on the Server card (3.110.0), mining session names (3.108.0), Discord weekly chart fix (3.116.0). From round 6: G33 reader alert (3.106.0) and V28 sparklines (3.107.0).

## What I found while looking

These are the facts the ideas below are built on.

1. **Nothing checks a pull request before it is merged.** The only workflow is `release.yml`, which builds and tests on a push to `main`. A PR that doesn't compile or fails a test is only found after the merge, and then simply no release appears. The website's tests never run in GitHub at all.
2. **Three open PRs all claim version 3.93.0** (PR 8 reader alert, PR 15 mining session names, PR 16 hitboxes). CLAUDE.md says every merge must bump the version, but nothing enforces it. Whoever merges second has to notice and renumber by hand.
3. **A merge is a release to both your PCs, and now to friends.** The loader keeps the previous build and has a manual `/skycompanion update rollback`, but if a new build crashes on start you have to know that command exists and get to chat.
4. **The pile of unconfirmed features keeps growing.** Every feature since 3.69.0 in `FEATURE_STATUS.md` says "not yet checked in game", and round 5 already counted about 30 unconfirmed versions before that. Bugs found so far (Diana double count, AP to gain, ping, the sack double count) were found by you playing, not by tests.
5. **Most tick steps are guarded, a few are not.** 49 readers go through `Health.guard`, but steps like the HUD tick, debug capture, Coleweight, Spotify messages and the cooldown overlay run bare. An exception in a client tick crashes the game.
6. **The jar more than doubled** from 2.0 MB to 4.6 MB in 3.92.0, almost all of it `backdrop.png` (2.7 MB). The loader waits at most 5 s for an update, so on a slow connection the bigger file is more likely to miss that launch.
7. **Adding a skill touches about ten places** (Activity key, `HudLayouts.KEYS`, `Pages.Group`, the skill switch, `SkillCompare.mainOf`, `Recap.otherActivity`, `ProfitPages.activityOf` / `skillColor` / `categorySkill`, `SkillColors`, the website's `skills.ts`). CLAUDE.md has to list them so nobody forgets one.
8. **The big files are still big:** `DashboardScreen` 2,099 lines, `Commands` 1,290, `CoalTrackerClient` 837. The audit's A1 (one feature interface) and the Commands/Dashboard split were left open.
9. **CLAUDE.md is 32 KB**, mostly one paragraph per feature. Every session reads all of it before starting, and the actual rules are buried.

## Top 5

| # | Idea | Kind | Size | Why |
| --- | --- | --- | --- | --- |
| 1 | ~~**RT1 Check every pull request**~~ **Done** | Reliability | S | Build + mod tests + website tests on every PR, and a check that the version is higher than `main` and not taken by another open PR. Would have caught finding 2 today. Since a merge is a release, this is the cheapest safety there is |
| 2 | **RT2 What's new + "check it" list** | Testing / UX | S to M | Turns the unconfirmed pile into a short in-game checklist: after an update, the dashboard lists what changed and how to check each item, with Works / Broken buttons. Your answers are saved where the next thread can read them |
| 3 | ~~**RT3 + RT4 Safety net for bad releases**~~ **Done 3.117.0 + loader 1.2.0** | Reliability | S | Loader: if the new build didn't reach the title screen, start the previous one next time and say so. Mod: guard the remaining tick steps, and pause a feature that keeps throwing instead of crashing the game |
| 4 | ~~**UX1 First-run setup**~~ **Done 3.111.0** | Onboarding | M | Friends can install now. Three short steps (which skills you play, HUD style and place, how items are priced) instead of every card and notice on by default. Skills you don't play are hidden from the sidebar, HUD and notices |
| 5 | ~~**CH1 One table per skill**~~ **Done 3.100.0** | Code health | M | One `SkillDef` entry drives the activity key, colours, sidebar group, HUD layout key, compare/recap labels and the website list, with a test that fails if a part is missing. Makes the next tracker (Hunting, Kuudra) cheaper and harder to get wrong |

**Quick wins** (S, no capture needed): ~~RT1~~, ~~PF1~~, DS2, UX3, UX6, ~~CH3~~.

## Challenges before you pick

- **Foundations before more trackers.** The mod has 8 skill trackers and dozens of pages, many of them unconfirmed in game. Another tracker adds to that pile; RT1 to RT4 make every later feature safer. I'd do the top 3 before any new SkyBlock feature.
- **RT5 (real captures as tests) needs your OK.** The repo is public. Captures contain other players' names and chat. A scrubber can remove them, but you should look at the first scrubbed file before anything is pushed.
- **CH1 and CH2 are refactors.** They change no behaviour and you won't see anything in game. Only worth it if you plan more skills; if you don't, skip them.
- **UX1 matters only if friends really use it.** If it's still mostly you, a smaller "hide skills I don't play" switch gets most of the benefit.

## RT: Reliability and testing

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~RT1~~ | ~~Check every pull request (top pick)~~ **Done (PR checks workflow, PR 22). Making it required before merge is a GitHub branch setting, not switched on** | New workflow on every PR: `./gradlew build` (mod + loader, all JUnit tests), `npm test` + build for `website/`, and a version check: `version` must be higher than `main`'s and not used by another open PR (or must be unchanged for docs-only PRs). Shows a red X on the PR before merge | S |
| RT2 | What's new + "check it" (top pick, revives G28) | Each PR adds its lines to a `whatsnew.json` (CI checks it, like `CommandDocsTest`): what changed and one sentence on how to check it. After the loader installs a new build, the dashboard opens a "What's new" page with Works / Broken / Skip per line. Answers go to `config/coaltracker/checks.json` and the Feature Health report, so a thread can mark features confirmed in `FEATURE_STATUS.md` without asking you | S to M |
| ~~RT3~~ | ~~Crash guard in the loader~~ **Done (loader 1.2.0)** | The mod writes a "reached the title screen" mark per build. If the loader starts and the last launch of a new build never wrote it, it starts the previous cached build and shows "3.93.0 didn't start, using 3.92.0". Needs a new loader version (one manual install) | S |
| ~~RT4~~ | ~~Guard every tick step~~ **Done 3.117.0** | Wrap the steps still running bare (HUD tick, debug capture, Coleweight, Spotify, cooldown overlay and others) the same way as the readers. Count errors per feature on Feature Health; a feature that throws 3 times in a minute is paused until restart with one toast, instead of crashing the game or spamming the log | S |
| RT5 | Real captures as tests | Scrub the captures in the shared folder (player names, other people's chat, party/guild lines) into test fixtures, and run every reader over all of them in a test with the expected hits saved. A pattern change that breaks an old, real message fails the build. Needs your look at the scrubbed files before they go public | M |
| RT6 | Screenshots on the PR | Optional PR job (only when labelled `preview`) that runs the client under Xvfb with the existing `-Dcoaltracker.preview=` pages and attaches PNGs to the PR, so you can see a look change before merging. Slow (several minutes), so not on every PR | M |

## DS: Data safety

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~DS1~~ | ~~Save doctor~~ **Done 4.0.0-beta.6** | On start, check every save file under `config/coaltracker/`. A file that doesn't parse is moved to `coaltracker-backups/broken/` with the date and a toast says so, instead of quietly being replaced by an empty one. Finishes the part of audit A6 that was skipped, without the risky config/state split | S to M |
| DS2 | Lifetime vs sessions check | Lifetime totals should equal the sum of the saved sessions (per skill and profile, after sessions you deleted). A line on Feature Health shows any gap and which item it is in. Both double counts found so far (sack compacting, Diana burrows) would have shown here | S |
| ~~DS3~~ | ~~Odd session flag~~ **Done 4.0.0-beta.4** | Mark sessions with impossible numbers (coins/hr far above your best, active time longer than wall time, negative counts). They stay saved and visible but are left out of averages, ETAs, Coach and What to Mine until you say they're fine. Never deletes anything | S |

## PF: Performance

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~PF1~~ | ~~Shrink the jar~~ **Done 4.0.0-beta.2 + loader 1.3.0: pictures moved to a cached art pack, jar 4.9 MB to 2.2 MB** | Re-encode `backdrop.png` (2.7 MB, 2560x1440) with fewer colours or at 1920x1080, and check the fonts (470 KB). Target back near 2.5 MB, so updates download inside the loader's 5 s | S |
| ~~PF2~~ | ~~Cost per feature (revives G31)~~ **Built 4.0.0-beta.3** | Time each named tick step and each HUD card over the last minute; show them on Feature Health and flag anything over 1 ms. You can see which feature costs FPS without a profiler | S |
| PF3 | Measure start-up first | Log how long each package takes in `onInitializeClient`. Only if something is slow: load the item repo, storage memory and catalogs the first time they're needed. No change without numbers | S |

## UX: Experience and onboarding

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~UX1~~ | ~~First-run setup (top pick)~~ **Done 3.111.0 (also hides skills you don't play)** | Shown once on the first dashboard open (and from Settings later): 1) skills you play, 2) HUD style and where cards go, 3) how items are priced. Unchosen skills are hidden from the sidebar, HUD, notices and the skill switch (still tracked if you do them). Also answers audit U7 "too many HUD cards on by default" | M |
| UX2 | Empty pages that say what to do | Every page fed by a menu shows "Open your Accessory Bag once to fill this page" with the reader's state from Feature Health, instead of zeros or a blank list. One shared empty-state row | S to M |
| UX3 | "Read 3 days ago" stamps | Pages built from menus you opened (sacks, storage, accessories, minions, skills, collections, HotM, pets) show when that data was read, in the same place on every page, greyed out when old | S |
| UX4 | Ctrl+K quick jump (revives G30) | One search box for pages, every settings row in all six tabs, and commands. Enter opens it | S to M |
| UX5 | Changed settings view | A "Changed from default" filter in Settings, a reset button per row and per tab. Pairs with the settings file export | S |
| UX6 | Notice history (revives G18) | Toasts vanish after a few seconds. A bell on the dashboard lists the last 50 with their time; clicking one opens its page | S |

## CS: Consistency across cards and pages

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| CS1 | One number and time format | One formatter for coins (1.2M), counts, rates (always "/hr"), durations (2h 05m) and dates, and a test that every card and page uses it. Starts with an audit of what differs today | S |
| CS2 | Same card anatomy | Every HUD card: same header (icon, title, status pill), same paused look, same "no data yet" line, and estimated numbers always marked the same way (for example a "~" before them), so rule 3 (confirmed vs estimated) is visible everywhere, not only on the mining card | M |
| CS3 | Mod and website give the same numbers | Coach, AP plans, XP tables and efficiency already share golden files. Add goldens for the rest that both sides compute (goal ETAs, profit per skill, weekly report, What to Mine) | S to M |

## CH: Code health

| ID | Idea | What it does | Size |
| --- | --- | --- | --- |
| ~~CH1~~ | ~~One table per skill (top pick)~~ **Done 3.100.0** | `SkillDef` holds key, name, colours, icon, sidebar group, HUD layout key, compare/recap labels; everything else reads it. A test checks every skill is complete, and the website list is generated from it. Replaces the "add it in these ten places" lists in CLAUDE.md | M |
| ~~CH2~~ | ~~Finish splitting the big files~~ **Done 3.100.0 (commands) + 3.115.0 (dashboard, client tick)** | `DashboardScreen` (drawing vs input vs dropdowns), `Commands` (one file per command group), `CoalTrackerClient` (registration vs tick). No behaviour change; only worth it together with CH1 | M |
| ~~CH3~~ | ~~Slim CLAUDE.md~~ **Done 3.100.0 (39 KB to 14 KB, feature map in docs/FEATURES.md)** | Keep only rules, build steps and "how to add X" checklists (target under 8 KB). Move the one-paragraph-per-feature history to `docs/FEATURES.md`. Every future session starts faster and is less likely to miss a rule | S |

## New SkyBlock and game ideas

| ID | Idea | What it does | Size | Risk |
| --- | --- | --- | --- | --- |
| G37 | What should I do now? (all skills) | What to Mine, but across every skill you play: your own coins/hr per activity from recent sessions, adjusted for today's mayor perks, Fiesta, events and Diana season, with how many hours each number is based on. One Home card + `/skycompanion now` | S to M | None |
| E21 | Net coins/hr after costs | Subtract what you can see being used up: Booster Cookie and God Potion time, drill fuel, Fiesta flasks, Diana spade/griffin costs. Gross stays; net is shown next to it. Costs we can't see are listed as "not counted" (rule 3) | M | None |
| A18 | Personal bests and streaks (revives M18) | Best hour, best session, best day and longest daily streak per skill; recap and toast when you beat one. Uses data we already have | S | None |
| S23 | Hunting and shards tracker (S12) | The only big skill with no tracker: Galatea hunting, attribute shards caught per hour and their value, Critter Safari. Needs captures and only if you hunt | M to L | None |
| S24 | Fishing Outpost revamp check | Maintenance like the H pack: when 0.27.4 is live, re-check the fishing readers and island list against a capture | S | None |
| V29 | Compact HUD mode | A one-line pill version of each card (title + main number) for a smaller HUD, switch per card | S | None |

**Waiting for Hypixel, no date:** Great Glacite Lake (new mineshafts, Glacite sea creatures), Dwarven Mines / Crystal Hollows remaster, Guardian Slayer. Plan when the patch notes exist.

## Challenged or skipped

| Idea | Verdict | Why |
| --- | --- | --- |
| Merge PRs automatically when checks pass | No | A merge is a release to your PCs and your friends'. You stay the one who merges |
| Automatic crash reports sent to us | Never | "Nothing goes to the internet." RT4 keeps errors in the local Feature Health report instead |
| Translate the mod | Skip | Everyone using it reads English |
| Move the dashboard to a UI library (owo-lib and similar) | Skip | Big new dependency, and the current `Paint` / `Baked` drawing works on OpenGL and Vulkan |
| Sync saves between PCs inside the mod | Skip | Syncthing already does it for the website, and the settings file covers settings |
| More trackers before RT1 to RT4 | Wait | Each one adds to the unconfirmed pile; see Challenges |

## Open questions for Tige

1. Which ideas do you want (codes)? I recommend RT1, then RT2 and RT3 + RT4, then UX1 or CH1.
2. Do friends use the mod now? If yes, UX1 moves up; if not, a "hide skills I don't play" switch is enough.
3. RT5: OK to put scrubbed captures (no names, no other people's chat) in the public repo as tests, after you look at the first one?
4. Do you hunt (S23) or want net coins/hr (E21)? Both only help if you do the activity or care about costs.

## Sources

- Code on `main` at 3.92.0, `.github/workflows/release.yml`, `loader/`, open PRs 6, 8, 15, 16, 18.
- `docs/AUDIT_2026-12-04.md` (open items A1, A6, U7 to U9), `FEATURE_STATUS.md`, `FEATURE_IDEAS_6.md`.
- SkyBlock notes in project memory (`skyblock-knowledge/`, from the wiki changelog up to 2026-12-05).

## Log
- 2026-12-07: first version written (no code changed), against mod 3.92.0.
- 2026-12-07: shipped ideas struck through, status table added (mod 3.116.0).
- 2026-12-08: DS3 built (4.0.0-beta.4); status table brought up to date.
- 2026-12-09: DS1 marked done, status table brought up to 4.0.0-beta.8, pointer to round 8.
