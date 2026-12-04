/**
 * Reads the optional `efficiency` object that mod 2.9.0+ writes into session files (see the mod's
 * EfficiencyJson). Lenient: a malformed object never stops the session itself from importing; the
 * session is then imported without efficiency data and the reason is kept.
 */

export const ACTIVITIES = ['ACTIVE_MINING', 'TRAVELING', 'INVENTORY_MANAGEMENT', 'WAITING', 'IDLE', 'OTHER', 'UNKNOWN'] as const;
export type Activity = (typeof ACTIVITIES)[number];
/** One-letter codes used in saved timelines (fixed by the mod). */
export const ACTIVITY_CODES: Record<string, Activity> = { M: 'ACTIVE_MINING', T: 'TRAVELING', I: 'INVENTORY_MANAGEMENT', W: 'WAITING', D: 'IDLE', O: 'OTHER', U: 'UNKNOWN' };
export const CONFIDENCE_CODES: Record<string, Confidence> = { c: 'confirmed', e: 'estimated', u: 'unknown' };
export type Confidence = 'confirmed' | 'estimated' | 'unknown';

export type ByActivity<T> = Record<Activity, T>;

export interface TimelineRow {
	activity: Activity;
	startOffsetMs: number;
	durationMs: number;
	confidence: Confidence;
	label: string | null;
}

export interface BurstRow {
	startOffsetMs: number;
	durationMs: number;
	blocks: number;
	items: number;
	coins: number;
}

/** The additive totals of one session; aggregates are sums of these, then one division. */
export interface EfficiencyTotals {
	trackedMs: number;
	awayMs: number;
	ms: ByActivity<number>;
	intervals: ByActivity<number>;
	confidenceMs: Record<Confidence, number>;
	blocks: number;
	items: number;
	coins: number;
	inventoryOpens: number;
	travelDistance: number;
	burstCount: number;
	burstMsTotal: number;
	longestBurstMs: number;
	burstGapMsTotal: number;
	burstGapCount: number;
	burstBlocksTotal: number;
	breakIntervalMsTotal: number;
	breakIntervalCount: number;
	/**
	 * Coal share (mod 2.13.0+). Only sessions that saved coalBlocks and counted blocks add to these,
	 * so the efficiency % is never diluted by sessions that cannot report it.
	 */
	coalBlocks: number;
	coalBlocksOf: number;
	coalTrackedMs: number;
	coalActiveMs: number;
	/**
	 * Efficiency % (Tige, 2026-11-20): time spent breaking the session's mining method's blocks, and
	 * the tracked time of the sessions that can report it. Mod 2.16.0+ saves methodMs; older Coal
	 * sessions use the 2.13.0 estimate (active time x coal share); other old sessions add nothing.
	 */
	targetMs: number;
	targetTrackedMs: number;
	/** Coins from sessions that counted blocks (route quality uses only these). Missing = all coins, when blocks > 0. */
	coinsWithBlocks?: number;
}

export interface NormalizedEfficiency extends EfficiencyTotals {
	version: number;
	stretches: number;
	blocksSource: string;
	timelineStored: boolean;
	timelineFolded: number;
	/** Per activity, time by confidence; null when the timeline was not saved. */
	activityConfidence: ByActivity<Record<Confidence, number>> | null;
	bursts: BurstRow[];
	settings: Record<string, unknown>;
}

export function zeroByActivity(): ByActivity<number> {
	return Object.fromEntries(ACTIVITIES.map((a) => [a, 0])) as ByActivity<number>;
}

function n(v: unknown, fallback = 0): number {
	return typeof v === 'number' && Number.isFinite(v) ? v : fallback;
}

function nn(v: unknown): number | null {
	return typeof v === 'number' && Number.isFinite(v) ? v : null;
}

export function parseTimeline(raw: unknown): TimelineRow[] {
	if (!Array.isArray(raw)) return [];
	const out: TimelineRow[] = [];
	for (const r of raw) {
		if (!Array.isArray(r) || r.length < 4) continue;
		const activity = ACTIVITY_CODES[String(r[0])];
		const confidence = CONFIDENCE_CODES[String(r[3])];
		const start = n(r[1], NaN), dur = n(r[2], NaN);
		if (!activity || !confidence || !Number.isFinite(start) || !Number.isFinite(dur) || dur <= 0) continue;
		out.push({ activity, startOffsetMs: start, durationMs: dur, confidence, label: typeof r[4] === 'string' ? r[4] : null });
	}
	return out;
}

export function parseEfficiency(raw: unknown, method?: string): { efficiency: NormalizedEfficiency | null; error: string | null } {
	if (raw === undefined || raw === null) return { efficiency: null, error: null };
	if (typeof raw !== 'object' || Array.isArray(raw)) return { efficiency: null, error: 'efficiency is not an object' };
	const o = raw as Record<string, any>;
	if (typeof o.efficiencyVersion !== 'number' || o.efficiencyVersion < 1) return { efficiency: null, error: 'efficiency has no efficiencyVersion' };
	if (typeof o.trackedMs !== 'number' || o.trackedMs < 0 || typeof o.activityMs !== 'object' || !o.activityMs) {
		return { efficiency: null, error: 'efficiency is missing trackedMs or activityMs' };
	}
	const ms = zeroByActivity(), intervals = zeroByActivity();
	for (const a of ACTIVITIES) {
		ms[a] = Math.max(0, n(o.activityMs[a]));
		intervals[a] = Math.max(0, n(o.activityIntervals?.[a]));
	}
	const sum = ACTIVITIES.reduce((s, a) => s + ms[a], 0);
	if (Math.abs(sum - o.trackedMs) > 1) return { efficiency: null, error: `efficiency activity times add up to ${sum}, not trackedMs ${o.trackedMs}` };

	const timeline = parseTimeline(o.timeline);
	let activityConfidence: NormalizedEfficiency['activityConfidence'] = null;
	if (o.timelineStored && Array.isArray(o.timeline)) {
		activityConfidence = Object.fromEntries(ACTIVITIES.map((a) => [a, { confirmed: 0, estimated: 0, unknown: 0 }])) as any;
		for (const r of timeline) activityConfidence![r.activity][r.confidence] += r.durationMs;
	}

	const b = o.bursts ?? {};
	const bursts: BurstRow[] = Array.isArray(b.list)
		? b.list
				.filter((r: unknown) => Array.isArray(r) && r.length >= 3)
				.map((r: any[]) => ({ startOffsetMs: n(r[0]), durationMs: n(r[1]), blocks: n(r[2]), items: n(r[3]), coins: n(r[4]) }))
		: [];
	const count = Math.max(0, Math.round(n(b.count)));
	const complete = bursts.length === count;
	// With the full list the totals are exact; if the mod had to shorten it, the saved averages are used.
	const burstMsTotal = complete ? bursts.reduce((s, x) => s + x.durationMs, 0) : n(b.avgMs) * count;
	let gapTotal = 0;
	if (complete) for (let i = 1; i < bursts.length; i++) gapTotal += Math.max(0, bursts[i].startOffsetMs - (bursts[i - 1].startOffsetMs + bursts[i - 1].durationMs));
	else gapTotal = n(b.avgGapMs) * Math.max(0, count - 1);
	const burstBlocks = complete ? bursts.reduce((s, x) => s + x.blocks, 0) : nn(b.blocksPerMinute) !== null ? (n(b.blocksPerMinute) * burstMsTotal) / 60_000 : 0;
	const breakCount = Math.max(0, burstBlocks - count);
	const conf = o.confidenceMs ?? {};

	return {
		efficiency: {
			version: o.efficiencyVersion,
			trackedMs: o.trackedMs,
			awayMs: Math.max(0, n(o.awayMs)),
			stretches: Math.max(0, n(o.stretches)),
			ms,
			intervals,
			confidenceMs: { confirmed: n(conf.confirmed), estimated: n(conf.estimated), unknown: n(conf.unknown) },
			blocks: Math.max(0, n(o.blocks)),
			...coalFields(o, ms),
			...targetFields(o, ms, method),
			blocksSource: typeof o.blocksSource === 'string' ? o.blocksSource : 'unavailable',
			items: Math.max(0, n(o.items)),
			coins: n(o.coins),
			inventoryOpens: Math.max(0, n(o.inventoryOpens)),
			travelDistance: Math.max(0, n(o.travelDistance)),
			burstCount: count,
			burstMsTotal,
			longestBurstMs: Math.max(0, n(b.longestMs)),
			burstGapMsTotal: gapTotal,
			burstGapCount: Math.max(0, count - 1),
			burstBlocksTotal: burstBlocks,
			breakIntervalMsTotal: n(b.avgBreakIntervalMs) * breakCount,
			breakIntervalCount: breakCount,
			timelineStored: !!o.timelineStored,
			timelineFolded: Math.max(0, n(o.timelineFolded)),
			activityConfidence,
			bursts,
			settings: typeof o.settings === 'object' && o.settings ? o.settings : {},
		},
		error: null,
	};
}

/** Coal share fields for one saved efficiency object; zeros when the mod did not save coalBlocks (before 2.13.0). */
export function coalFields(o: any, ms: Record<string, number>): { coalBlocks: number; coalBlocksOf: number; coalTrackedMs: number; coalActiveMs: number } {
	const blocks = Number(o?.blocks);
	const coal = Number(o?.coalBlocks);
	if (typeof o?.coalBlocks !== 'number' || !Number.isFinite(coal) || !Number.isFinite(blocks) || blocks <= 0)
		return { coalBlocks: 0, coalBlocksOf: 0, coalTrackedMs: 0, coalActiveMs: 0 };
	const tracked = Object.values(ms).reduce((a, b) => a + b, 0);
	return { coalBlocks: Math.min(Math.max(0, coal), blocks), coalBlocksOf: blocks, coalTrackedMs: tracked, coalActiveMs: ms.ACTIVE_MINING ?? 0 };
}

/**
 * Time breaking the method's blocks for one saved efficiency object. {@code method} is the session's
 * mining method; without one, the method saved in the object (or Coal, for old files) is used.
 */
export function targetFields(o: any, ms: Record<string, number>, method?: string): { targetMs: number; targetTrackedMs: number } {
	const tracked = Object.values(ms).reduce((a, b) => a + b, 0);
	const label = method ?? (typeof o?.miningMethod === 'string' ? o.miningMethod : 'Coal');
	if (label === 'Unlabeled' || tracked <= 0) return { targetMs: 0, targetTrackedMs: 0 };
	const mm = o?.methodMs;
	if (mm && typeof mm === 'object') {
		const vals = Object.values(mm).map(Number).filter((v) => Number.isFinite(v) && v > 0);
		const t = label === 'Mixed' ? vals.reduce((a, b) => a + b, 0) : Math.max(0, Number(mm[label]) || 0);
		return { targetMs: Math.min(t, tracked), targetTrackedMs: tracked };
	}
	if (label !== 'Coal') return { targetMs: 0, targetTrackedMs: 0 };
	const c = coalFields(o, ms);
	if (c.coalBlocksOf <= 0) return { targetMs: 0, targetTrackedMs: 0 };
	return { targetMs: (c.coalActiveMs * c.coalBlocks) / c.coalBlocksOf, targetTrackedMs: tracked };
}
