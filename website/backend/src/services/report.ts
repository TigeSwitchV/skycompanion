import type { DatabaseSync } from 'node:sqlite';
import { aggregate, MATERIAL_INFO, MIN_RATE_ACTIVE_MS, perHour, type Analytics, type Filter, type Session } from './analytics.js';

/**
 * Session recap and weekly report (Tige, 2026-11-21). Everything here is read from the imported
 * session records; nothing is estimated. Weeks run Monday 00:00 to Monday 00:00, local time.
 */

const DAY = 86_400_000;
const RATE_WINDOW_MS = 120_000;

/** Monday 00:00 local time of the week holding `t`. */
export function weekStartOf(t: number): number {
	const d = new Date(t);
	d.setHours(0, 0, 0, 0);
	d.setDate(d.getDate() - ((d.getDay() + 6) % 7));
	return d.getTime();
}

function addDays(t: number, days: number): number {
	const d = new Date(t);
	d.setDate(d.getDate() + days);
	return d.getTime();
}

/** Best coins/hr over any two minutes of mining in the saved timeline (same rule as the mod). */
export function bestStretch(samples: { t?: number; coins?: number }[]): number | null {
	if (!Array.isArray(samples) || samples.length < 2) return null;
	let best: number | null = null;
	let j = 0;
	for (let i = 1; i < samples.length; i++) {
		const ti = samples[i].t ?? 0;
		while (j + 1 < i && ti - (samples[j + 1].t ?? 0) >= RATE_WINDOW_MS) j++;
		const dt = ti - (samples[j].t ?? 0);
		if (dt <= 0) continue;
		const r = (((samples[i].coins ?? 0) - (samples[j].coins ?? 0)) * 3_600_000) / dt;
		if (best === null || r > best) best = r;
	}
	return best;
}

export interface RawExtras {
	efficiencyPercent: number | null;
	trackedMs: number;
	coleweight: number | null;
	bestStretch: number | null;
}

/** The parts of a session file the database has no column for. */
export function extrasOf(raw: any): RawExtras {
	const m = raw?.efficiency?.metrics;
	const eff = typeof m?.efficiencyPercent === 'number' ? m.efficiencyPercent : null;
	const cw = typeof raw?.coleweight?.gained === 'number' ? raw.coleweight.gained : null;
	return { efficiencyPercent: eff, trackedMs: typeof raw?.efficiency?.trackedMs === 'number' ? raw.efficiency.trackedMs : 0, coleweight: cw, bestStretch: bestStretch(raw?.samples) };
}

function rawExtras(db: DatabaseSync, uuids: string[]): Map<string, RawExtras> {
	const out = new Map<string, RawExtras>();
	const q = db.prepare('SELECT raw_json FROM sessions WHERE uuid = ?');
	for (const u of uuids) {
		const row = q.get(u) as { raw_json: string } | undefined;
		let raw: any = null;
		try {
			raw = row ? JSON.parse(row.raw_json) : null;
		} catch {
			raw = null;
		}
		out.set(u, extrasOf(raw));
	}
	return out;
}

/** A goal as listGoals returns it (only the fields used here). */
export interface GoalLike {
	id: number;
	kind: string;
	material: string | null;
	materialLabel: string | null;
	target: number;
	label: string | null;
	progress: number;
	reached: boolean;
	current: number | null;
}

/** Collection id -> the tracked materials that feed it (data.COLLECTIONS). */
export type CollectionMap = Record<string, { name: string; materials: string[] }>;

/** What a list of sessions added to a goal. */
export function goalGain(g: GoalLike, list: Session[], collections: CollectionMap, ex?: Map<string, RawExtras>): number {
	let t = 0;
	for (const s of list) {
		if (g.kind === 'profit') t += s.profit;
		else if (g.kind === 'coins') t += s.coins;
		else if (g.kind === 'coleweight') t += ex?.get(s.uuid)?.coleweight ?? 0;
		else if (g.kind === 'hours') t += s.activeMs / 3_600_000;
		else if (g.kind === 'units' && g.material) t += s.materials[g.material]?.units ?? 0;
		else if (g.kind === 'collection' && g.material) for (const k of collections[g.material]?.materials ?? []) t += s.materials[k]?.units ?? 0;
	}
	return t;
}

function goalLabel(g: GoalLike): string {
	return g.label || (g.kind === 'profit' ? 'Profit' : g.kind === 'coins' ? 'Coins' : g.kind === 'coleweight' ? 'Coleweight' : g.kind === 'hours' ? 'Mining hours' : g.kind === 'collection' ? `${g.materialLabel} collection` : g.materialLabel ?? g.material ?? '');
}

function goalsMoved(goals: GoalLike[], list: Session[], collections: CollectionMap, ex?: Map<string, RawExtras>) {
	const seen = new Set<string>();
	const out = [];
	for (const g of goals) {
		const label = goalLabel(g);
		const key = `${label}|${g.target}`;
		if (seen.has(key)) continue; // the same goal set both in the mod and on the website
		seen.add(key);
		const gained = goalGain(g, list, collections, ex);
		if (gained > 0) out.push({ id: g.id, label, kind: g.kind, target: g.target, gained, progress: g.current === null ? null : g.progress, reached: g.reached });
	}
	return out;
}

/** The mod's own goals (read from its config) in the website's goal shape; progress is not known here. */
export function modGoalsAsGoals(modGoals: { what: string; label: string; target: number; scope: string; reached: boolean }[], collections: CollectionMap): GoalLike[] {
	return modGoals.map((g, i) => {
		const isCollection = typeof g.what === 'string' && g.what.startsWith('COLLECTION:');
		const kind = g.what === 'COINS' ? 'coins' : g.what === 'COLEWEIGHT' ? 'coleweight' : isCollection ? 'collection' : 'units';
		const material = isCollection ? g.what.slice(11) : kind === 'units' ? g.what : null;
		return {
			id: -1 - i,
			kind,
			material,
			materialLabel: isCollection ? collections[material!]?.name ?? material : material ? MATERIAL_INFO[material]?.label ?? material : null,
			target: g.target,
			label: kind === 'collection' || kind === 'units' ? null : g.label,
			progress: 0,
			reached: !!g.reached,
			current: null,
		};
	});
}

function topDrops(s: Session, n: number) {
	return Object.entries(s.materials)
		.filter(([, m]) => m.units > 0)
		.sort((a, b) => b[1].coins - a[1].coins || b[1].units - a[1].units)
		.slice(0, n)
		.map(([k, m]) => ({ material: k, label: MATERIAL_INFO[k]?.label ?? k, units: m.units, coins: m.coins }));
}

/** Recap for one session: how it compares with the same mining method's average, best stretch, goals moved. */
export function sessionRecap(db: DatabaseSync, analytics: Analytics, uuid: string, goals: GoalLike[], collections: CollectionMap) {
	const all = analytics.sessions();
	const s = all.find((x) => x.uuid === uuid);
	if (!s) return null;
	const others = all.filter((x) => x.uuid !== uuid && x.method === s.method && x.activeMs >= 10_000);
	const avg = aggregate(others);
	const pph = perHour(s.profit, s.activeMs);
	const exMap = rawExtras(db, [uuid]);
	const ex = exMap.get(uuid)!;
	return {
		method: s.method,
		profit: s.profit,
		profitPerHour: pph,
		activeMs: s.activeMs,
		uptime: s.durationMs > 0 ? Math.min(1, s.activeMs / s.durationMs) : null,
		average: { sessions: others.length, profitPerHour: avg.profitPerHour },
		vsAverage: pph !== null && avg.profitPerHour ? pph / avg.profitPerHour - 1 : null,
		efficiencyPercent: ex.efficiencyPercent,
		coleweight: ex.coleweight,
		bestStretchPerHour: ex.bestStretch,
		topDrops: topDrops(s, 2),
		goals: goalsMoved(goals, [s], collections, exMap),
	};
}

interface WeekTotals {
	sessions: number;
	activeMs: number;
	profit: number;
	profitPerHour: number | null;
	units: number;
	coal: number;
	hardStone: number;
	coleweight: number;
	efficiencyPercent: number | null;
	byMaterial: { material: string; label: string; units: number; coins: number }[];
}

function totals(list: Session[], ex: Map<string, RawExtras>): WeekTotals {
	const a = aggregate(list);
	let cw = 0, effWeighted = 0, effMs = 0;
	const mats = new Map<string, { units: number; coins: number }>();
	for (const s of list) {
		const e = ex.get(s.uuid);
		if (e?.coleweight) cw += e.coleweight;
		if (e && e.efficiencyPercent !== null && e.trackedMs > 0) {
			effWeighted += e.efficiencyPercent * e.trackedMs;
			effMs += e.trackedMs;
		}
		for (const [k, m] of Object.entries(s.materials)) {
			const t = mats.get(k) ?? { units: 0, coins: 0 };
			t.units += m.units;
			t.coins += m.coins;
			mats.set(k, t);
		}
	}
	return {
		sessions: a.sessions,
		activeMs: a.activeMs,
		profit: a.profit,
		profitPerHour: a.profitPerHour,
		units: a.units,
		coal: mats.get('COAL')?.units ?? 0,
		hardStone: mats.get('HARD_STONE')?.units ?? 0,
		coleweight: cw,
		efficiencyPercent: effMs > 0 ? effWeighted / effMs : null,
		byMaterial: [...mats.entries()]
			.map(([k, m]) => ({ material: k, label: MATERIAL_INFO[k]?.label ?? k, ...m }))
			.filter((m) => m.units > 0)
			.sort((x, y) => y.coins - x.coins),
	};
}

function change(now: number | null, before: number | null): number | null {
	if (now === null || before === null || before === 0) return null;
	return now / before - 1;
}

/**
 * The weekly report for the week starting at `weekStart` (any time inside the week works).
 * The header's method and PC filters apply; the date range does not (the week is the range).
 */
export function weeklyReport(db: DatabaseSync, analytics: Analytics, f: Filter, goals: GoalLike[], collections: CollectionMap, at = Date.now()) {
	const start = weekStartOf(at);
	const end = addDays(start, 7);
	const prevStart = addDays(start, -7);
	const base: Filter = { method: f.method, source: f.source, area: f.area, profile: f.profile, activity: f.activity };
	const list = analytics.sessions({ ...base, from: start, to: end });
	const prev = analytics.sessions({ ...base, from: prevStart, to: start });
	const ex = rawExtras(db, [...list, ...prev].map((s) => s.uuid));
	const cur = totals(list, ex);
	const before = totals(prev, ex);

	const days = Array.from({ length: 7 }, (_, i) => {
		const ds = addDays(start, i), de = addDays(start, i + 1);
		const inDay = list.filter((s) => s.startedAt >= ds && s.startedAt < de);
		const a = aggregate(inDay);
		return { t: ds, label: new Date(ds).toLocaleDateString('en-US', { weekday: 'short' }), sessions: a.sessions, profit: a.profit, activeHours: a.activeMs / 3_600_000, profitPerHour: a.profitPerHour };
	});
	const bestDay = days.reduce<(typeof days)[number] | null>((b, d) => (d.sessions > 0 && (!b || d.profit > b.profit) ? d : b), null);
	const ranked = list.filter((s) => s.activeMs >= MIN_RATE_ACTIVE_MS && !s.oddLeft);
	const bestRate = ranked.reduce<Session | null>((b, s) => (!b || perHour(s.profit, s.activeMs)! > perHour(b.profit, b.activeMs)! ? s : b), null);
	const bestProfit = list.filter((s) => !s.oddLeft).reduce<Session | null>((b, s) => (!b || s.profit > b.profit ? s : b), null);

	const methods = new Map<string, Session[]>();
	for (const s of list) methods.set(s.method, [...(methods.get(s.method) ?? []), s]);

	// Weeks that have sessions, newest first, for the picker.
	const everything = analytics.sessions(base);
	const weekCounts = new Map<number, number>();
	for (const s of everything) {
		const w = weekStartOf(s.startedAt);
		weekCounts.set(w, (weekCounts.get(w) ?? 0) + 1);
	}
	const thisWeek = weekStartOf(Date.now());
	if (!weekCounts.has(thisWeek)) weekCounts.set(thisWeek, 0);

	return {
		weekStart: start,
		weekEnd: end,
		isCurrentWeek: start === thisWeek,
		totals: cur,
		previous: before,
		change: {
			profit: change(cur.profit, before.profit),
			activeMs: change(cur.activeMs, before.activeMs),
			profitPerHour: change(cur.profitPerHour, before.profitPerHour),
			coal: change(cur.coal, before.coal),
			coleweight: change(cur.coleweight, before.coleweight),
			efficiencyPoints: cur.efficiencyPercent !== null && before.efficiencyPercent !== null ? cur.efficiencyPercent - before.efficiencyPercent : null,
		},
		days,
		bestDay,
		bestSessionByRate: bestRate ? analytics.summary(bestRate) : null,
		bestSessionByProfit: bestProfit ? analytics.summary(bestProfit) : null,
		byMethod: [...methods.entries()]
			.map(([name, ss]) => {
				const a = aggregate(ss);
				return { name, sessions: a.sessions, activeMs: a.activeMs, profit: a.profit, profitPerHour: a.profitPerHour };
			})
			.sort((x, y) => y.profit - x.profit),
		goals: goalsMoved(goals, list, collections, ex),
		weeks: [...weekCounts.entries()].sort((a, b) => b[0] - a[0]).map(([t, n]) => ({ weekStart: t, sessions: n })),
		minRateMinutes: MIN_RATE_ACTIVE_MS / 60_000,
		dayMs: DAY,
	};
}
