import type { DatabaseSync } from 'node:sqlite';
import {
	ACTIVITIES,
	coalFields,
	type Activity,
	type ByActivity,
	type Confidence,
	type EfficiencyTotals,
	parseTimeline,
	zeroByActivity,
} from '../import/efficiency.js';
import type { Analytics, Filter, Session } from './analytics.js';

/**
 * Efficiency analytics. Every formula is here and matches the mod's EfficiencyCalculator
 * (checked by test/efficiency.test.ts against examples the mod itself wrote):
 *
 *  - tracked time = sum of all activity times (time mining in a tracked area, pauses excluded)
 *  - an activity's share = its time / tracked time; downtime = everything but ACTIVE_MINING
 *  - coverage = time classified as confirmed or estimated / tracked time
 *  - "per active" divides by ACTIVE_MINING time, "per total" by tracked time
 *  - profit = coins earned (as the mod's efficiency numbers; expenses are not taken off)
 *  - a rate with nothing to divide by is null
 *  - aggregates add up times and amounts first and divide once, so long sessions weigh more
 *
 * The website only displays what these functions return.
 */

const MINUTE = 60_000;
const HOUR = 3_600_000;

/** Opportunity cost is only estimated for sessions with at least this much active mining. */
export const MIN_ACTIVE_FOR_OPPORTUNITY_MS = 5 * 60_000;

export function share(part: number, whole: number): number | null {
	return whole > 0 ? (part * 100) / whole : null;
}

export function rate(amount: number, ms: number, unitMs: number): number | null {
	return ms > 0 ? (amount * unitMs) / ms : null;
}

export interface EfficiencyMetrics {
	totalMs: number;
	awayMs: number;
	ms: ByActivity<number>;
	percent: ByActivity<number | null>;
	activeMiningPercent: number | null;
	travelPercent: number | null;
	inventoryPercent: number | null;
	downtimePercent: number | null;
	coveragePercent: number | null;
	confidenceMs: Record<Confidence, number>;
	blocks: number;
	items: number;
	coins: number;
	blocksPerTotalMinute: number | null;
	blocksPerActiveMinute: number | null;
	/** Route quality: coins per block broken, from sessions that counted blocks only. */
	coinsPerBlock: number | null;
	/** Share of counted blocks that were coal ore, 0-100 (mod 2.13.0+ sessions only). */
	coalSharePercent: number | null;
	/** Efficiency % = share of tracked time spent breaking each session's method's blocks (Tige, 2026-11-20). */
	efficiencyPercent: number | null;
	/** Tracked time behind efficiencyPercent (sessions saved by mod 2.13.0+ with blocks). */
	efficiencyTrackedMs: number;
	/** Coins from sessions with no block count (no block hook); left out of coins per block. */
	coinsWithoutBlocks: number;
	itemsPerTotalHour: number | null;
	itemsPerActiveHour: number | null;
	profitPerTotalHour: number | null;
	profitPerActiveHour: number | null;
	avgBreakIntervalMs: number | null;
	burstCount: number;
	longestBurstMs: number;
	avgBurstMs: number | null;
	avgBurstBlocksPerMinute: number | null;
	avgGapBetweenBurstsMs: number | null;
	travelDistance: number;
	travelSpeed: number | null;
	inventoryOpens: number;
	intervals: ByActivity<number>;
}

export function emptyTotals(): EfficiencyTotals {
	return {
		trackedMs: 0, awayMs: 0, ms: zeroByActivity(), intervals: zeroByActivity(), confidenceMs: { confirmed: 0, estimated: 0, unknown: 0 },
		coalBlocks: 0, coalBlocksOf: 0, coalTrackedMs: 0, coalActiveMs: 0, targetMs: 0, targetTrackedMs: 0,
		blocks: 0, items: 0, coins: 0, inventoryOpens: 0, travelDistance: 0, burstCount: 0, burstMsTotal: 0, longestBurstMs: 0,
		burstGapMsTotal: 0, burstGapCount: 0, burstBlocksTotal: 0, breakIntervalMsTotal: 0, breakIntervalCount: 0,
	};
}

/** Adds sessions' totals together. */
export function sumTotals(list: EfficiencyTotals[]): EfficiencyTotals {
	const t = emptyTotals();
	for (const x of list) {
		t.trackedMs += x.trackedMs;
		t.awayMs += x.awayMs;
		for (const a of ACTIVITIES) {
			t.ms[a] += x.ms[a];
			t.intervals[a] += x.intervals[a];
		}
		for (const c of ['confirmed', 'estimated', 'unknown'] as Confidence[]) t.confidenceMs[c] += x.confidenceMs[c];
		t.blocks += x.blocks;
		t.items += x.items;
		t.coins += x.coins;
		t.coalBlocks += x.coalBlocks;
		t.coalBlocksOf += x.coalBlocksOf;
		t.coalTrackedMs += x.coalTrackedMs;
		t.coalActiveMs += x.coalActiveMs;
		t.targetMs += x.targetMs ?? 0;
		t.targetTrackedMs += x.targetTrackedMs ?? 0;
		t.coinsWithBlocks = (t.coinsWithBlocks ?? 0) + coinsWithBlocks(x);
		t.inventoryOpens += x.inventoryOpens;
		t.travelDistance += x.travelDistance;
		t.burstCount += x.burstCount;
		t.burstMsTotal += x.burstMsTotal;
		t.longestBurstMs = Math.max(t.longestBurstMs, x.longestBurstMs);
		t.burstGapMsTotal += x.burstGapMsTotal;
		t.burstGapCount += x.burstGapCount;
		t.burstBlocksTotal += x.burstBlocksTotal;
		t.breakIntervalMsTotal += x.breakIntervalMsTotal;
		t.breakIntervalCount += x.breakIntervalCount;
	}
	return t;
}

/** Coins that have a block count behind them. */
function coinsWithBlocks(t: EfficiencyTotals): number {
	if (t.coinsWithBlocks !== undefined) return t.coinsWithBlocks;
	return t.blocks > 0 ? t.coins : 0;
}

export function computeMetrics(t: EfficiencyTotals): EfficiencyMetrics {
	let total = 0;
	for (const a of ACTIVITIES) total += t.ms[a];
	const active = t.ms.ACTIVE_MINING;
	const percent = Object.fromEntries(ACTIVITIES.map((a) => [a, share(t.ms[a], total)])) as ByActivity<number | null>;
	return {
		totalMs: total,
		awayMs: t.awayMs,
		ms: { ...t.ms },
		percent,
		activeMiningPercent: percent.ACTIVE_MINING,
		travelPercent: percent.TRAVELING,
		inventoryPercent: percent.INVENTORY_MANAGEMENT,
		downtimePercent: share(total - active, total),
		coveragePercent: share(total - t.confidenceMs.unknown, total),
		confidenceMs: { ...t.confidenceMs },
		blocks: t.blocks,
		items: t.items,
		coins: t.coins,
		blocksPerTotalMinute: rate(t.blocks, total, MINUTE),
		blocksPerActiveMinute: rate(t.blocks, active, MINUTE),
		coalSharePercent: share(t.coalBlocks, t.coalBlocksOf),
		efficiencyPercent: t.targetTrackedMs > 0 ? Math.min(100, (t.targetMs * 100) / t.targetTrackedMs) : null,
		efficiencyTrackedMs: t.targetTrackedMs,
		coinsPerBlock: t.blocks > 0 ? coinsWithBlocks(t) / t.blocks : null,
		coinsWithoutBlocks: Math.max(0, t.coins - coinsWithBlocks(t)),
		itemsPerTotalHour: rate(t.items, total, HOUR),
		itemsPerActiveHour: rate(t.items, active, HOUR),
		profitPerTotalHour: rate(t.coins, total, HOUR),
		profitPerActiveHour: rate(t.coins, active, HOUR),
		avgBreakIntervalMs: t.breakIntervalCount > 0 ? t.breakIntervalMsTotal / t.breakIntervalCount : null,
		burstCount: t.burstCount,
		longestBurstMs: t.longestBurstMs,
		avgBurstMs: t.burstCount > 0 ? t.burstMsTotal / t.burstCount : null,
		avgBurstBlocksPerMinute: rate(t.burstBlocksTotal, t.burstMsTotal, MINUTE),
		avgGapBetweenBurstsMs: t.burstGapCount > 0 ? t.burstGapMsTotal / t.burstGapCount : null,
		travelDistance: t.travelDistance,
		travelSpeed: t.ms.TRAVELING > 0 ? t.travelDistance / (t.ms.TRAVELING / 1000) : null,
		inventoryOpens: t.inventoryOpens,
		intervals: { ...t.intervals },
	};
}

export interface OpportunityCost {
	/** Estimated coins per non-mining activity, at each session's own active-mining rate. */
	byActivity: Partial<ByActivity<number>>;
	total: number;
	sessionsUsed: number;
	sessionsSkipped: number;
	assumption: string;
}

const NON_MINING: Activity[] = ['TRAVELING', 'INVENTORY_MANAGEMENT', 'WAITING', 'IDLE', 'OTHER', 'UNKNOWN'];

/**
 * Estimated opportunity cost: observed profit per active hour times non-mining hours, per session
 * (each at its own rate), then added up. Not actual lost profit. Sessions with under five minutes
 * of active mining or no coins are skipped.
 */
export function opportunityCost(list: EfficiencyTotals[]): OpportunityCost {
	const byActivity: Partial<ByActivity<number>> = Object.fromEntries(NON_MINING.map((a) => [a, 0]));
	let used = 0, skipped = 0;
	for (const t of list) {
		const perActiveMs = t.ms.ACTIVE_MINING >= MIN_ACTIVE_FOR_OPPORTUNITY_MS && t.coins > 0 ? t.coins / t.ms.ACTIVE_MINING : null;
		if (perActiveMs === null) {
			if (t.trackedMs > 0) skipped++;
			continue;
		}
		used++;
		for (const a of NON_MINING) byActivity[a]! += perActiveMs * t.ms[a];
	}
	const total = NON_MINING.reduce((s, a) => s + (byActivity[a] ?? 0), 0);
	return {
		byActivity,
		total,
		sessionsUsed: used,
		sessionsSkipped: skipped,
		assumption:
			'Estimate only: what the non-mining time would have earned if it had been mined at that session\'s own profit per active hour. ' +
			`Sessions with under ${MIN_ACTIVE_FOR_OPPORTUNITY_MS / 60_000} minutes of active mining or no coins are left out.`,
	};
}

// ------------------------------------------------------------------------------------------------
// Reading from the database

export interface EfficiencyRow extends EfficiencyTotals {
	uuid: string;
	version: number;
	timelineStored: boolean;
	blocksSource: string;
}

function rowToTotals(r: any): EfficiencyRow {
	const ms = zeroByActivity(), intervals = zeroByActivity();
	ms.ACTIVE_MINING = r.active_ms;
	ms.TRAVELING = r.travel_ms;
	ms.INVENTORY_MANAGEMENT = r.inventory_ms;
	ms.WAITING = r.waiting_ms;
	ms.IDLE = r.idle_ms;
	ms.OTHER = r.other_ms;
	ms.UNKNOWN = r.unknown_ms;
	return {
		uuid: r.session_uuid,
		version: r.efficiency_version,
		timelineStored: !!r.timeline_stored,
		blocksSource: r.blocks_source,
		trackedMs: r.tracked_ms,
		awayMs: r.away_ms,
		ms,
		intervals,
		confidenceMs: { confirmed: r.confirmed_ms, estimated: r.estimated_ms, unknown: r.unknown_conf_ms },
		blocks: r.blocks,
		...coalFields({ blocks: r.blocks, coalBlocks: r.coal_blocks ?? undefined }, ms),
		targetMs: r.target_ms ?? 0,
		targetTrackedMs: r.target_ms == null ? 0 : r.tracked_ms,
		items: r.items,
		coins: r.coins,
		inventoryOpens: r.inventory_opens,
		travelDistance: r.travel_distance,
		burstCount: r.burst_count,
		burstMsTotal: r.burst_ms_total,
		longestBurstMs: r.longest_burst_ms,
		burstGapMsTotal: r.burst_gap_ms_total,
		burstGapCount: r.burst_gap_count,
		burstBlocksTotal: r.burst_blocks_total,
		breakIntervalMsTotal: r.break_interval_ms_total,
		breakIntervalCount: r.break_interval_count,
	};
}

function pick(m: EfficiencyMetrics) {
	return {
		activeMiningPercent: m.activeMiningPercent,
		travelPercent: m.travelPercent,
		inventoryPercent: m.inventoryPercent,
		downtimePercent: m.downtimePercent,
		coveragePercent: m.coveragePercent,
		blocksPerActiveMinute: m.blocksPerActiveMinute,
		coinsPerBlock: m.coinsPerBlock,
		coalSharePercent: m.coalSharePercent,
		efficiencyPercent: m.efficiencyPercent,
		profitPerActiveHour: m.profitPerActiveHour,
		profitPerTotalHour: m.profitPerTotalHour,
		avgBurstMs: m.avgBurstMs,
		burstCount: m.burstCount,
		totalMs: m.totalMs,
		activeMs: m.ms.ACTIVE_MINING,
	};
}

/** Day start in local time (the server runs on the player's PC). */
function dayStart(t: number): number {
	const d = new Date(t);
	d.setHours(0, 0, 0, 0);
	return d.getTime();
}

export class Efficiency {
	constructor(
		private db: DatabaseSync,
		private analytics: Analytics,
	) {}

	/** Efficiency rows by session uuid (all of them; cheap at this scale). */
	private rows(): Map<string, EfficiencyRow> {
		return this.analytics.cached('efficiency:rows', () => {
			const map = new Map<string, EfficiencyRow>();
			for (const r of this.db.prepare('SELECT * FROM session_efficiency').all() as any[]) map.set(r.session_uuid, rowToTotals(r));
			for (const r of this.db.prepare('SELECT session_uuid, activity, intervals FROM session_activity').all() as any[]) {
				const row = map.get(r.session_uuid);
				if (row && (ACTIVITIES as readonly string[]).includes(r.activity)) row.intervals[r.activity as Activity] = r.intervals;
			}
			return map;
		});
	}

	/** Sessions matching the filter, split into those with and without efficiency data. */
	private split(f: Filter): { sessions: Session[]; withData: { s: Session; e: EfficiencyRow }[]; without: number } {
		const sessions = this.analytics.sessions(f);
		const rows = this.rows();
		const withData: { s: Session; e: EfficiencyRow }[] = [];
		let without = 0;
		for (const s of sessions) {
			const e = rows.get(s.uuid);
			if (e) withData.push({ s, e });
			else without++;
		}
		return { sessions, withData, without };
	}

	overview(f: Filter) {
		return this.analytics.cached('efficiency:overview:' + JSON.stringify(f), () => {
			const { withData, without } = this.split(f);
			const list = withData.map((x) => x.e);
			const m = computeMetrics(sumTotals(list));
			return {
				sessions: withData.length,
				sessionsWithoutData: without,
				totals: m,
				allocation: ACTIVITIES.map((a) => ({ activity: a, ms: m.ms[a], percent: m.percent[a] })),
				opportunityCost: opportunityCost(list),
				perSession: withData
					.slice()
					.reverse()
					.map(({ s, e }) => ({ uuid: s.uuid, startedAt: s.startedAt, area: s.primaryArea, method: s.method, ...pick(computeMetrics(e)) })),
				notes: [
					'Tracked time only counts time mining in a tracked area; breaks of 5+ minutes, time paused and time outside the area are left out.',
					'Profit here is coins earned, before expenses.',
					'Coins per block is route quality: coins earned divided by every block broken, Hard Stone included. It follows market prices, so a price drop lowers it even on the same route.',
					...(() => {
						const n = list.filter((e) => e.trackedMs > 0 && e.blocks === 0 && e.coins > 0).length;
						return n > 0 ? [`${n} session(s) counted no blocks, so their coins are left out of coins per block.`] : [];
					})(),
					...(without > 0 ? [`${without} session(s) in this range were saved before mod 2.9.0 and have no efficiency data. Nothing is estimated for them.`] : []),
				],
			};
		});
	}

	trend(f: Filter, bucket: 'session' | 'day') {
		return this.analytics.cached(`efficiency:trend:${bucket}:` + JSON.stringify(f), () => {
			const { withData } = this.split(f);
			const groups = new Map<number, { t: number; list: EfficiencyRow[]; uuid?: string }>();
			for (const { s, e } of withData) {
				if (e.trackedMs <= 0) continue;
				const key = bucket === 'day' ? dayStart(s.startedAt) : s.startedAt;
				const g = groups.get(key) ?? { t: key, list: [], uuid: bucket === 'session' ? s.uuid : undefined };
				g.list.push(e);
				groups.set(key, g);
			}
			const points = [...groups.values()]
				.sort((a, b) => a.t - b.t)
				.map((g) => ({ t: g.t, uuid: g.uuid ?? null, sessions: g.list.length, ...pick(computeMetrics(sumTotals(g.list))) }));
			return { bucket, points };
		});
	}

	/** One session: its numbers, timeline (UTC times) and bursts. Null if the session does not exist. */
	session(uuid: string) {
		const s = this.db.prepare('SELECT uuid, started_at, raw_json FROM sessions WHERE uuid = ?').get(uuid.toLowerCase()) as
			| { uuid: string; started_at: number; raw_json: string }
			| undefined;
		if (!s) return null;
		const e = this.rows().get(s.uuid);
		if (!e) return { uuid: s.uuid, available: false as const, reason: 'This session was saved before mod 2.9.0 and has no efficiency data.' };
		let raw: any = {};
		try {
			raw = JSON.parse(s.raw_json).efficiency ?? {};
		} catch {
			raw = {};
		}
		const timeline = parseTimeline(raw.timeline).map((r) => ({
			activity: r.activity,
			start: s.started_at + r.startOffsetMs,
			end: s.started_at + r.startOffsetMs + r.durationMs,
			durationMs: r.durationMs,
			confidence: r.confidence,
			label: r.label,
		}));
		const bursts = (this.db.prepare('SELECT * FROM session_bursts WHERE session_uuid = ? ORDER BY idx').all(s.uuid) as any[]).map((b) => ({
			start: s.started_at + b.start_offset_ms,
			durationMs: b.duration_ms,
			blocks: b.blocks,
			items: b.items,
			coins: b.coins,
			coinsAreEstimated: true,
		}));
		const confidence = this.db.prepare('SELECT * FROM session_activity WHERE session_uuid = ?').all(s.uuid) as any[];
		return {
			uuid: s.uuid,
			available: true as const,
			metrics: computeMetrics(e),
			opportunityCost: opportunityCost([e]),
			timelineStored: e.timelineStored,
			blocksSource: e.blocksSource,
			timeline,
			bursts,
			activityConfidence: Object.fromEntries(
				confidence.map((c) => [c.activity, { confirmed: c.confirmed_ms, estimated: c.estimated_ms, unknown: c.unknown_ms }]),
			),
		};
	}

	/** Two sessions side by side. Missing data is null, never zero. */
	compareSessions(a: string, b: string) {
		const rows = this.rows();
		const one = (u: string) => {
			const e = rows.get(String(u ?? '').toLowerCase());
			return e ? computeMetrics(e) : null;
		};
		return { a: one(a), b: one(b) };
	}

	/** Totals for a filter (used for range comparisons). */
	aggregate(f: Filter) {
		const { withData, without } = this.split(f);
		const list = withData.map((x) => x.e);
		return { sessions: withData.length, sessionsWithoutData: without, metrics: computeMetrics(sumTotals(list)), opportunityCost: opportunityCost(list) };
	}

	/** Grouped by area or mining method. */
	groups(by: 'area' | 'method', f: Filter) {
		const { withData } = this.split(f);
		const groups = new Map<string, EfficiencyRow[]>();
		for (const { s, e } of withData) {
			const key = by === 'method' ? s.method : (s.primaryArea ?? 'Unknown area');
			const g = groups.get(key) ?? [];
			g.push(e);
			groups.set(key, g);
		}
		return [...groups.entries()]
			.map(([name, list]) => ({ name, sessions: list.length, metrics: computeMetrics(sumTotals(list)) }))
			.sort((x, y) => y.metrics.totalMs - x.metrics.totalMs);
	}
}
