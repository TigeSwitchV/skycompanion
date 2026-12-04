# Separate features by skill: audit and options

Tige's request of 2026-11-26: mining, fishing and other skill features should not be mixed; organise by skill or add a skill toggle. Status: Tige answered 2026-11-26: the mod menu only, pages in separate skill categories with a way to see all skills or one skill (A + B). Built as mod 3.12.0 (decisions SK1 to SK5 in TECHNICAL_DECISIONS.md). Commands and website unchanged. Tige then asked (same day) for history/analytics per skill plus an account-wide overview: built as mod 3.13.0 (SK6).

## Audit (mod 3.11.0, app 1.22.0)

### In-game dashboard (19 pages, grouped Tracking / Insights / Tools / You)

| Page | Today's group | Skill | Notes |
| --- | --- | --- | --- |
| Overview | Tracking | Shared | Session view shows whatever the current session is (mining or fishing). Lifetime view is mining only. |
| Profit Tracker | Tracking | Shared | Same as Overview. Chest loot line is mining. |
| Collection | Tracking | Shared | Same as Overview. |
| Treasure Chests | Tracking | Mining | |
| Trophy Fish | Tracking | Fishing | |
| Fishing Luck | Tracking | Fishing | Also holds the fishing settings. |
| Analytics | Insights | Mining only today | Uses mining sessions only, fishing sessions never show. Efficiency / method rows are mining. |
| Session History | Insights | Mining only today | Fishing sessions are website-only. |
| Goals | Insights | Shared | Goals are per item, so any skill's item works. |
| Upgrades | Insights | Mining | Coal + gem what-if calculator. |
| Dailies | Tools | General | Commissions + forge are mining, faction quests + experiments are not. |
| Calendar | Tools | General | |
| Break Ticks | Tools | Mining | |
| Routes | Tools | Mining | Waypoints. |
| Utilities | Tools | Mixed | Pickaxe ability, drill fuel, cooldown, chests/compact, tab stats = mining. Buffs + price alerts = general. |
| Account | You | General | |
| Accessories | You | General | |
| Sacks | You | General | |
| Settings | You | Mixed | Look, Session, Prices, HUD = general. Tracking (Hollows areas, 30 s pause) + Efficiency analyzer = mining. Fishing settings are on the Fishing Luck page instead. |

### HUD (15 elements)

| Element | Skill | Shown when |
| --- | --- | --- |
| Tracker (summary), Collection, Profit, Session Timer, Pinned Goal | Shared | Content follows the current session's skill |
| Mining Stats, Utilities, Efficiency, Coleweight, Ability Usage, Treasure Chests, Ability Cooldown | Mining | Already hidden outside a mining session (cooldown has its own "everywhere" switch) |
| Fishing, Fishing Luck | Fishing | Already hidden outside a fishing session |
| Dailies, Buffs | General | Anywhere on SkyBlock |

So the HUD already switches by detected skill. What is mixed is the HUD editor's list (all 15 in one list).

### Commands

One flat `/coaltracker` tree (about 70 words). Mining-only: `cw`, `efficiency`, `fiesta`, `flask`, `method`, `heatmap`, `route`, `waypoint`, `upgrade`, `hollowsonly`. General: `dailies`, `calendar`, `buffs`, `price`, `alert`, `profile`, `gui`, `hud`. Shared: `session`, `goal`, `recap`, `lifetime`, `history`. No fishing commands.

### Website (app 1.22.0)

Already has an Activity switch (Mining / Fishing / All) at the top of the menu that filters every page and hides the 6 mining-only pages (Efficiency, Zones, Fiesta, Buffs & events, Upgrades, Break ticks). Not grouped by skill in the menu; Sell timing, Accessories, Upcoming events are general.

## Finding

The website and HUD already separate skills. The real mixing is the in-game dashboard: one sidebar with mining and fishing pages side by side, Utilities and Settings mixing both, and History/Analytics ignoring fishing entirely.

## Options

**A. Skill sections in the sidebar.** Groups become General / Mining / Fishing (Slayer, Foraging added when trackers exist). Shared pages (Overview, Profit, Collection, History, Analytics, Goals) get a small skill drop-down at the top. Utilities and Settings split their mining parts into a Mining page. Smallest change, but the sidebar stays long (19+ pages, it already shrinks rows to fit) and grows with every skill.

**B. Skill switcher (recommended).** A drop-down at the top of the sidebar: Mining / Fishing (/ All). The sidebar shows General pages plus the picked skill's pages only; shared pages show that skill's numbers, history and lifetime. It opens on the skill you are doing now (detected activity) and you can switch by hand. HUD stays automatic; the HUD editor lists the picked skill's elements plus general ones. The website's "Activity" switch is renamed "Skill" and its menu gets the same General / skill split. Scales to slayer and foraging without a longer sidebar.

**C. Fully automatic.** Same as B but no manual switch: the dashboard always shows the skill you are doing. Simplest to use while playing, but you could not look at fishing stats while standing in the Hollows. Not recommended.

## Questions for Tige

1. A, B or C? (B recommended.)
2. Should History, Analytics and Lifetime in the mod show fishing sessions when Fishing is picked? (Today they are mining only in the mod.)
3. Want an "All skills" choice that adds coins and time across skills, or keep skills strictly separate?
4. Commands: leave them flat (recommended, nothing breaks) or move them under `/coaltracker mining ...` and `/coaltracker fishing ...`?
5. Is the General list right: Dailies, Calendar, Buffs, Price alerts, Account, Accessories, Sacks?

## Effort and safety

B is roughly mod 3.12.0 + app 1.23.0, size M. UI and filtering only: no change to session files, `coaltracker-lifetime.json` (top level stays mining, other skills stay in `byActivity`), or packets.
