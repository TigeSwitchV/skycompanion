import type { Analytics, Filter, Session } from './analytics.js';
import { weekStartOf } from './report.js';

/**
 * Compare skills (idea A10, app 1.24.0, Tige's answers of 2026-11-26): every activity side by side for
 * this week (from Monday), month, year or all time, same rules as the mod's Compare Skills page.
 * Each skill's numbers only use its own sessions; there is never a blended rate.
 */

export type Window = 'week' | 'month' | 'year' | 'all';
export const WINDOWS: Window[] = ['week', 'month', 'year', 'all'];
/** Under this a skill is shown grey and never called best. */
export const MIN_FOR_BEST_MS = 30 * 60_000;
/** A best session needs at least this much active time. */
export const MIN_BEST_SESSION_MS = 15 * 60_000;
const RECENT = 10;

export const MAIN_LABEL: Record<string, string> = { mining: 'Coal/hr', fishing: 'Sea creatures/hr', foraging: 'Logs/hr', slayer: 'Bosses/hr', dungeons: 'Runs/hr', diana: 'Burrows/hr' };

/** Start of the period holding `at` and of the one before, local time. */
export function windowStart(w: Window, at: number): { start: number; prevStart: number | null } {
	if (w === 'all') return { start: -Infinity, prevStart: null };
	if (w === 'week') {
		const s = weekStartOf(at);
		const p = new Date(s);
		p.setDate(p.getDate() - 7);
		return { start: s, prevStart: p.getTime() };
	}
	const d = new Date(at);
	const s = w === 'month' ? new Date(d.getFullYear(), d.getMonth(), 1) : new Date(d.getFullYear(), 0, 1);
	const p = w === 'month' ? new Date(d.getFullYear(), d.getMonth() - 1, 1) : new Date(d.getFullYear() - 1, 0, 1);
	return { start: s.getTime(), prevStart: p.getTime() };
}

/** The skill's own count in a session: coal for mining, sea creatures for fishing, logs for foraging. */
export function mainOf(s: Session): number {
	const d = (s.activityData ?? {}) as Record<string, unknown>;
	if (s.activity === 'fishing') return Number(d.seaCreatures) || 0;
	if (s.activity === 'foraging') return Number(d.blocks) || 0;
	if (s.activity === 'slayer') return Number(d.bosses) || 0;
	if (s.activity === 'dungeons') return Number(d.finished) || 0;
	if (s.activity === 'diana') return Number(d.burrows) || 0;
	return s.materials?.COAL?.units ?? 0;
}

const rate = (v: number, ms: number) => (ms < 10_000 ? 0 : v / (ms / 3_600_000));

function totals(list: Session[]) {
	let activeMs = 0, coins = 0, main = 0;
	for (const s of list) {
		activeMs += s.activeMs;
		coins += s.coins;
		main += mainOf(s);
	}
	return { sessions: list.length, activeMs, coins, coinsPerHour: rate(coins, activeMs), main, mainPerHour: rate(main, activeMs) };
}

export function compareSkills(analytics: Analytics, f: Filter, w: Window, at = Date.now()) {
	const { start, prevStart } = windowStart(w, at);
	// Every activity, whatever the menu's activity switch says: this page is the one place they sit side by side.
	// Idea DS3: odd sessions are left out of the side-by-side rates.
	const all = analytics.sessions({ source: f.source, profile: f.profile }).filter((s) => !s.oddLeft);
	const activities = [...new Set(['mining', 'fishing', 'foraging', 'slayer', 'dungeons', 'diana', ...all.map((s) => s.activity)])];
	let best: string | null = null, bestRate = -1;
	const lines = [];
	for (const a of activities) {
		const own = all.filter((s) => s.activity === a).sort((x, y) => y.startedAt - x.startedAt);
		const now = own.filter((s) => s.startedAt >= start);
		const before = prevStart === null ? [] : own.filter((s) => s.startedAt >= prevStart && s.startedAt < start);
		if (now.length === 0 && before.length === 0) continue;
		const t = totals(now);
		const p = before.length ? totals(before) : null;
		const enough = t.activeMs >= MIN_FOR_BEST_MS;
		const top = now.filter((s) => s.activeMs >= MIN_BEST_SESSION_MS).reduce<Session | null>((b, s) => (!b || rate(s.coins, s.activeMs) > rate(b.coins, b.activeMs) ? s : b), null);
		const change = p && p.coinsPerHour > 0 && t.activeMs >= 10_000 ? t.coinsPerHour / p.coinsPerHour - 1 : null;
		if (enough && t.coinsPerHour > bestRate) {
			best = a;
			bestRate = t.coinsPerHour;
		}
		lines.push({
			activity: a,
			mainLabel: MAIN_LABEL[a] ?? 'Items/hr',
			now: t,
			previous: p,
			change,
			enough,
			recent: totals(now.slice(0, RECENT)),
			best: top ? { uuid: top.uuid, startedAt: top.startedAt, activeMs: top.activeMs, coinsPerHour: rate(top.coins, top.activeMs) } : null,
		});
	}
	return { window: w, start: Number.isFinite(start) ? start : null, prevStart, lines, best };
}
