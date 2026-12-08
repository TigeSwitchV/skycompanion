/**
 * Session coach (app 1.27.0, idea M22, Tige's pick of 2026-11-28). Mining sessions only.
 *
 * Up to three plain tips per session, worked out only from what the session file already holds
 * (samples, efficiency timeline, ability object) and compared with the same mining method's last
 * ten earlier sessions. The rules are duplicated in the mod (analytics/Coach.java); both are checked
 * against test/fixtures/coach-golden.json so they give the same tips.
 */
import type { DatabaseSync } from 'node:sqlite';
import type { Analytics, Filter, Session } from './analytics.js';

const MIN = 60_000;
const HOUR = 3_600_000;

/** Rule ids, in the order used to break ties. Fixed: the mod and the golden file use the same ids. */
export const TIP_IDS = ['ability', 'fade', 'warps', 'coalShare', 'inventory', 'idle', 'mana'] as const;
export type TipId = (typeof TIP_IDS)[number];

export const TIP_TITLES: Record<TipId, string> = {
	ability: 'Ability ready but unused',
	fade: 'Coins per hour faded',
	warps: 'Slow restart after warps',
	coalShare: 'Coal share below usual',
	inventory: 'Lots of inventory time',
	idle: 'Lots of idle time',
	mana: 'Ability blocked by low mana',
};

/** Limits. Fallbacks are used when fewer than MIN_BASELINE earlier sessions have the number. */
export const LIMITS = {
	baselineSessions: 10,
	minBaseline: 3,
	minSessionMs: 10 * MIN,
	abilityMinUnusedMs: 5 * MIN,
	abilityOverUsual: 1.25,
	fadeMinSessionMs: 30 * MIN,
	fadeStartMs: 10 * MIN,
	fadeStepMs: 5 * MIN,
	fadeMinTailMs: 10 * MIN,
	fadeDrop: 0.2,
	warpWindowMs: 3 * MIN,
	warpMinCount: 2,
	warpMinWindowMs: 2 * MIN,
	warpGap: 0.15,
	coalMinBlocks: 200,
	coalFallback: 0.7,
	coalGap: 0.08,
	inventoryFallback: 0.04,
	inventoryGap: 0.03,
	inventoryMin: 0.05,
	idleFallback: 0.05,
	idleGap: 0.05,
	idleMin: 0.08,
	manaMin: 3,
	maxTips: 3,
};

export interface CoachFacts {
	activeMs: number;
	coins: number;
	/** Efficiency tracker time, or null when the session has no efficiency object. */
	trackedMs: number | null;
	miningMs: number | null;
	inventoryMs: number | null;
	idleMs: number | null;
	blocks: number | null;
	coalBlocks: number | null;
	coalCoins: number;
	hardStoneCoins: number;
	abilityUnusedMs: number | null;
	abilityMiningMs: number | null;
	abilityCoinsLost: number | null;
	mana: number | null;
	/** [active ms, cumulative coins], in time order. */
	samples: [number, number][];
	/** Time after loading screens vs the rest; null without a saved timeline. */
	warps: { count: number; afterMs: number; afterMiningMs: number; otherMs: number; otherMiningMs: number } | null;
}

const num = (v: unknown): number | null => (typeof v === 'number' && Number.isFinite(v) ? v : null);

/** Overlap of [a, b) with [c, d). */
const overlap = (a: number, b: number, c: number, d: number) => Math.max(0, Math.min(b, d) - Math.max(a, c));

/** Loading-screen windows from a saved timeline ([code, start, duration, confidence, label] rows). */
export function warpSplit(timeline: unknown, windowMs = LIMITS.warpWindowMs): CoachFacts['warps'] {
	if (!Array.isArray(timeline)) return null;
	const rows: { c: string; s: number; e: number }[] = [];
	for (const r of timeline) {
		if (!Array.isArray(r) || r.length < 3) continue;
		const s = num(r[1]), d = num(r[2]);
		if (s === null || d === null || d <= 0) continue;
		rows.push({ c: String(r[0]), s, e: s + d });
	}
	rows.sort((x, y) => x.s - y.s);
	const waits = rows.filter((r) => r.c === 'W');
	const windows: [number, number][] = [];
	for (let i = 0; i < waits.length; i++) {
		const start = waits[i].e;
		const nextWait = i + 1 < waits.length ? waits[i + 1].s : Infinity;
		const end = Math.min(start + windowMs, nextWait);
		if (end > start) windows.push([start, end]);
	}
	let afterMs = 0, afterMiningMs = 0, totalMs = 0, totalMiningMs = 0;
	for (const r of rows) {
		if (r.c === 'W') continue;
		const len = r.e - r.s;
		totalMs += len;
		if (r.c === 'M') totalMiningMs += len;
		for (const [a, b] of windows) {
			const o = overlap(r.s, r.e, a, b);
			afterMs += o;
			if (r.c === 'M') afterMiningMs += o;
		}
	}
	return { count: windows.length, afterMs, afterMiningMs, otherMs: totalMs - afterMs, otherMiningMs: totalMiningMs - afterMiningMs };
}

/** The numbers the coach needs, from a session file as the mod wrote it. */
export function coachFacts(raw: any): CoachFacts {
	const eff = raw?.efficiency && typeof raw.efficiency === 'object' ? raw.efficiency : null;
	const am = eff?.activityMs && typeof eff.activityMs === 'object' ? eff.activityMs : null;
	const ab = raw?.ability && typeof raw.ability === 'object' && !Array.isArray(raw.ability) ? raw.ability : null;
	const mats = raw?.materials && typeof raw.materials === 'object' ? raw.materials : {};
	const samples: [number, number][] = [];
	if (Array.isArray(raw?.samples)) {
		for (const p of raw.samples) {
			const t = num(p?.t), c = num(p?.coins);
			if (t !== null && c !== null) samples.push([t, c]);
		}
		samples.sort((a, b) => a[0] - b[0]);
	}
	const abilityMiningMs = ab ? (num(ab.abilityMiningMs) ?? 0) + (num(ab.otherMiningMs) ?? 0) : null;
	return {
		activeMs: num(raw?.activeMs) ?? 0,
		coins: num(raw?.coins) ?? 0,
		trackedMs: am ? num(eff.trackedMs) : null,
		miningMs: am ? num(am.ACTIVE_MINING) ?? 0 : null,
		inventoryMs: am ? num(am.INVENTORY_MANAGEMENT) ?? 0 : null,
		idleMs: am ? num(am.IDLE) ?? 0 : null,
		blocks: eff ? num(eff.blocks) : null,
		coalBlocks: eff ? num(eff.coalBlocks) : null,
		coalCoins: num(mats.COAL?.coins) ?? 0,
		hardStoneCoins: num(mats.HARD_STONE?.coins) ?? 0,
		abilityUnusedMs: ab ? Math.max(0, num(ab.readyUnusedMs) ?? 0) : null,
		abilityMiningMs,
		abilityCoinsLost: ab ? num(ab.coinsLostEstimate) : null,
		mana: ab ? Math.max(0, num(ab.notEnoughMana) ?? 0) : null,
		samples,
		warps: eff?.timelineStored ? warpSplit(eff.timeline) : null,
	};
}

export interface Tip {
	id: TipId;
	title: string;
	/** One plain sentence with the numbers. */
	text: string;
	/** Estimated coins lost, or null when no fair estimate exists. */
	coinsLost: number | null;
	/** The numbers behind the tip (shared with the mod's golden test). */
	values: Record<string, number>;
}

function coinsAt(samples: [number, number][], t: number): number {
	if (t <= 0 || samples.length === 0) return 0;
	let prevT = 0, prevC = 0;
	for (const [st, sc] of samples) {
		if (st >= t) return st === prevT ? sc : prevC + ((sc - prevC) * (t - prevT)) / (st - prevT);
		prevT = st;
		prevC = sc;
	}
	return prevC;
}

/** Sharpest lasting drop in coins per hour: rate before minute s vs rate from s to the end (checked every 5 min from minute 10; ties go to the earlier minute). */
export function fadeOf(samples: [number, number][], endMs: number) {
	if (endMs < LIMITS.fadeMinSessionMs || samples.length < 4) return null;
	const endCoins = coinsAt(samples, endMs);
	let best: { atMs: number; before: number; after: number; drop: number; lost: number } | null = null;
	for (let s = LIMITS.fadeStartMs; endMs - s >= LIMITS.fadeMinTailMs; s += LIMITS.fadeStepMs) {
		const c = coinsAt(samples, s);
		const before = (c / s) * HOUR;
		const after = ((endCoins - c) / (endMs - s)) * HOUR;
		if (before <= 0 || after > before * (1 - LIMITS.fadeDrop)) continue;
		const drop = 1 - after / before;
		if (!best || drop > best.drop) best = { atMs: s, before, after, drop, lost: ((before - after) * (endMs - s)) / HOUR };
	}
	return best;
}

const share = (part: number, whole: number) => (whole > 0 ? part / whole : 0);

/** Pooled share across earlier sessions (sum of parts / sum of wholes), or null with too few. */
function pooled(base: CoachFacts[], part: (f: CoachFacts) => number | null, whole: (f: CoachFacts) => number | null, minWhole = 1) {
	let p = 0, w = 0, n = 0;
	for (const f of base) {
		const a = part(f), b = whole(f);
		if (a === null || b === null || b < minWhole) continue;
		p += a;
		w += b;
		n++;
	}
	return n >= LIMITS.minBaseline && w > 0 ? p / w : null;
}

const r0 = (x: number) => Math.round(x);
const pc = (x: number) => Math.round(x * 100);
const mins = (ms: number) => Math.round(ms / MIN);

/** Short coins text: 1.2m, 850k, 640. */
export function short(n: number): string {
	const a = Math.abs(n);
	if (a >= 1e9) return (n / 1e9).toFixed(1) + 'b';
	if (a >= 999_500) return (n / 1e6).toFixed(1) + 'm';
	if (a >= 1e3) return Math.round(n / 1e3) + 'k';
	return String(Math.round(n));
}

/**
 * Tips for one session. `base` is up to ten earlier sessions of the same mining method (newest
 * first or any order). `method` is the session's mining method label ("Coal", "Gemstones"...).
 */
export function coachTips(f: CoachFacts, base: CoachFacts[], method: string): Tip[] {
	const out: Tip[] = [];
	if (f.activeMs < LIMITS.minSessionMs) return out;
	const perMiningMs = f.miningMs && f.miningMs > 0 ? f.coins / f.miningMs : f.activeMs > 0 ? f.coins / f.activeMs : 0;

	// 1. Ability ready but unused.
	if (f.abilityUnusedMs !== null && f.abilityUnusedMs >= LIMITS.abilityMinUnusedMs) {
		const usual = pooled(base, (b) => b.abilityUnusedMs, (b) => b.abilityMiningMs, MIN);
		const rate = f.abilityMiningMs && f.abilityMiningMs > 0 ? f.abilityUnusedMs / f.abilityMiningMs : null;
		if (usual === null || rate === null || rate >= usual * LIMITS.abilityOverUsual) {
			const usualText = usual === null ? '' : ` Usually about ${mins(usual * HOUR)} min per hour of mining.`;
			out.push({
				id: 'ability',
				title: TIP_TITLES.ability,
				text: `Your pickaxe ability sat ready for ${mins(f.abilityUnusedMs)} min without being used.${usualText}`,
				coinsLost: f.abilityCoinsLost !== null && f.abilityCoinsLost > 0 ? f.abilityCoinsLost : null,
				values: { unusedMin: mins(f.abilityUnusedMs), ...(usual === null ? {} : { usualMinPerHour: mins(usual * HOUR) }) },
			});
		}
	}

	// 2. Coins per hour faded late in the session.
	const fade = fadeOf(f.samples, f.activeMs);
	if (fade) {
		out.push({
			id: 'fade',
			title: TIP_TITLES.fade,
			text: `Coins/hr fell ${pc(1 - fade.after / fade.before)}% after ${mins(fade.atMs)} min of mining (${short(fade.before)}/hr to ${short(fade.after)}/hr). Try a new lobby around then.`,
			coinsLost: fade.lost,
			values: { atMin: mins(fade.atMs), dropPercent: pc(1 - fade.after / fade.before) },
		});
	}

	// 3. Slow restart after warps / loading screens.
	const w = f.warps;
	if (w && w.count >= LIMITS.warpMinCount && w.afterMs >= LIMITS.warpMinWindowMs && w.otherMs > 0) {
		const after = share(w.afterMiningMs, w.afterMs), other = share(w.otherMiningMs, w.otherMs);
		if (other - after >= LIMITS.warpGap) {
			out.push({
				id: 'warps',
				title: TIP_TITLES.warps,
				text: `In the first ${mins(LIMITS.warpWindowMs)} min after ${w.count} loading screens you were mining ${pc(after)}% of the time, vs ${pc(other)}% the rest of the session.`,
				coinsLost: (other - after) * w.afterMs * perMiningMs,
				values: { warps: w.count, afterPercent: pc(after), otherPercent: pc(other) },
			});
		}
	}

	// 4. Coal share (Coal sessions only).
	if (method === 'Coal' && f.blocks !== null && f.coalBlocks !== null && f.blocks >= LIMITS.coalMinBlocks) {
		const s = share(f.coalBlocks, f.blocks);
		const usual = pooled(base, (b) => b.coalBlocks, (b) => (b.blocks !== null && b.blocks >= LIMITS.coalMinBlocks ? b.blocks : null));
		const ref = usual ?? LIMITS.coalFallback;
		if (s <= ref - LIMITS.coalGap) {
			const other = f.blocks - f.coalBlocks;
			const perCoal = f.coalBlocks > 0 ? f.coalCoins / f.coalBlocks : null;
			const perOther = other > 0 ? f.hardStoneCoins / other : null;
			const lost = perCoal !== null && perOther !== null && perCoal > perOther ? (ref - s) * f.blocks * (perCoal - perOther) : null;
			out.push({
				id: 'coalShare',
				title: TIP_TITLES.coalShare,
				text: `${pc(s)}% of the blocks you broke were coal, vs ${usual === null ? 'a typical' : 'your usual'} ${pc(ref)}%. The route hit more Hard Stone than normal.`,
				coinsLost: lost,
				values: { sharePercent: pc(s), usualPercent: pc(ref) },
			});
		}
	}

	// 5 and 6. Inventory and idle time, as a share of tracked time.
	const timeShare = (id: 'inventory' | 'idle', part: (b: CoachFacts) => number | null, fallback: number, gap: number, min: number, what: string) => {
		const p = part(f);
		if (p === null || f.trackedMs === null || f.trackedMs < LIMITS.minSessionMs) return;
		const s = share(p, f.trackedMs);
		const usual = pooled(base, part, (b) => b.trackedMs, MIN);
		const ref = usual ?? fallback;
		if (s < min || s < ref + gap) return;
		out.push({
			id,
			title: TIP_TITLES[id],
			text: `${pc(s)}% of your time (${mins(p)} min) was ${what}, vs ${usual === null ? 'a typical' : 'your usual'} ${pc(ref)}%.`,
			coinsLost: (s - ref) * f.trackedMs * perMiningMs,
			values: { sharePercent: pc(s), usualPercent: pc(ref) },
		});
	};
	timeShare('inventory', (b) => b.inventoryMs, LIMITS.inventoryFallback, LIMITS.inventoryGap, LIMITS.inventoryMin, 'spent in menus and your inventory');
	timeShare('idle', (b) => b.idleMs, LIMITS.idleFallback, LIMITS.idleGap, LIMITS.idleMin, 'idle in a mining area');

	// 7. Ability blocked by low mana.
	if (f.mana !== null && f.mana >= LIMITS.manaMin) {
		out.push({
			id: 'mana',
			title: TIP_TITLES.mana,
			text: `Your pickaxe ability failed ${f.mana} times from not enough mana. More mana or Intelligence would let it fire on time.`,
			coinsLost: null,
			values: { times: f.mana },
		});
	}

	return out
		.sort((a, b) => (b.coinsLost ?? -1) - (a.coinsLost ?? -1) || TIP_IDS.indexOf(a.id) - TIP_IDS.indexOf(b.id))
		.slice(0, LIMITS.maxTips)
		.map((t) => (t.coinsLost === null ? t : { ...t, coinsLost: r0(t.coinsLost) }));
}

export const NOTES = [
	'Mining sessions only. Each tip compares the session with your last 10 earlier sessions of the same mining method and profile. With fewer than 3 of those, fixed limits are used instead.',
	'Coins lost are rough estimates from that session’s own coins per minute of mining. Tips without an estimate are listed after those with one.',
	'Coins/hr fading and slow restarts after warps need the saved timeline and samples; sessions without them just skip those tips.',
];

const isMining = (s: Session) => (s.activity ?? 'mining') === 'mining';

export class Coach {
	constructor(private db: DatabaseSync, private analytics: Analytics) {}

	private facts(): Map<string, CoachFacts> {
		return this.analytics.cached('coach:facts', () => {
			const rows = this.db.prepare('SELECT uuid, raw_json FROM sessions').all() as { uuid: string; raw_json: string }[];
			const m = new Map<string, CoachFacts>();
			for (const r of rows) {
				try {
					m.set(r.uuid, coachFacts(JSON.parse(r.raw_json)));
				} catch {
					/* unreadable raw file: no tips */
				}
			}
			return m;
		});
	}

	/** Tips for every mining session, by uuid (cached until the next import). */
	private all(): Map<string, Tip[]> {
		return this.analytics.cached('coach:all', () => {
			const facts = this.facts();
			const list = this.analytics.sessions({ activity: 'mining' }).filter(isMining).sort((a, b) => a.startedAt - b.startedAt);
			const out = new Map<string, Tip[]>();
			for (let i = 0; i < list.length; i++) {
				const s = list[i];
				const f = facts.get(s.uuid);
				if (!f || s.status === 'in_progress') continue;
				const base: CoachFacts[] = [];
				for (let j = i - 1; j >= 0 && base.length < LIMITS.baselineSessions; j--) {
					const o = list[j];
					if (o.method !== s.method || o.profileId !== s.profileId || o.activeMs < LIMITS.minSessionMs || o.oddLeft) continue;
					const of = facts.get(o.uuid);
					if (of) base.push(of);
				}
				out.set(s.uuid, coachTips(f, base, s.method));
			}
			return out;
		});
	}

	/** One session's tips; null when the session does not exist. */
	session(uuid: string) {
		const s = this.analytics.sessions().find((x) => x.uuid === uuid.toLowerCase());
		if (!s) return null;
		if (!isMining(s)) return { uuid: s.uuid, available: false as const, reason: 'The coach only looks at mining sessions for now.', tips: [] as Tip[] };
		if (s.status === 'in_progress') return { uuid: s.uuid, available: false as const, reason: 'Tips appear once this session has ended.', tips: [] as Tip[] };
		if (s.activeMs < LIMITS.minSessionMs) return { uuid: s.uuid, available: false as const, reason: 'Sessions under 10 minutes of mining get no tips.', tips: [] as Tip[] };
		return { uuid: s.uuid, available: true as const, method: s.method, tips: this.all().get(s.uuid) ?? [] };
	}

	/** Tips that keep coming back across the filtered sessions. */
	overview(f: Filter) {
		return this.analytics.cached('coach:overview:' + JSON.stringify(f), () => {
			const all = this.all();
			const list = this.analytics.sessions({ ...f, activity: 'mining' }).filter((s) => isMining(s) && all.has(s.uuid) && s.activeMs >= LIMITS.minSessionMs);
			const counts = new Map<TipId, { sessions: number; coinsLost: number; lastAt: number; lastUuid: string }>();
			let withTips = 0;
			for (const s of list) {
				const tips = all.get(s.uuid)!;
				if (tips.length) withTips++;
				for (const t of tips) {
					const c = counts.get(t.id) ?? { sessions: 0, coinsLost: 0, lastAt: 0, lastUuid: s.uuid };
					c.sessions++;
					c.coinsLost += t.coinsLost ?? 0;
					if (s.startedAt >= c.lastAt) {
						c.lastAt = s.startedAt;
						c.lastUuid = s.uuid;
					}
					counts.set(t.id, c);
				}
			}
			const recurring = [...counts.entries()]
				.map(([id, c]) => ({ id, title: TIP_TITLES[id], ...c, coinsLost: Math.round(c.coinsLost), sharePercent: list.length ? Math.round((c.sessions / list.length) * 100) : 0 }))
				.sort((a, b) => b.sessions - a.sessions || b.coinsLost - a.coinsLost);
			const recent = [...list]
				.sort((a, b) => b.startedAt - a.startedAt)
				.slice(0, 15)
				.map((s) => ({ uuid: s.uuid, startedAt: s.startedAt, method: s.method, activeMs: s.activeMs, tips: all.get(s.uuid)! }));
			return { sessions: list.length, sessionsWithTips: withTips, recurring, recent, notes: NOTES };
		});
	}
}
