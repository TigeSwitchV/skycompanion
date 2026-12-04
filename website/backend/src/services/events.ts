/**
 * Sky Mall buffs and mining events (app 1.21.0, mod 3.6.0+; Tige's pick of idea M2 on 2026-11-23).
 *
 * Raw data is the `events` object in session files: `skyMall` stretches (one per SkyBlock day, same buff on
 * following days merged; `buff` missing = not read that day) and `events` stretches (banner STARTED/ENDED,
 * `startSeen` false when the player arrived during the event). All times are wall-clock ms.
 *
 * Coins and mining time inside a stretch come from the session's samples, which carry their wall time `w`
 * since mod 3.6.0: cumulative active time and coins are interpolated at the stretch's ends. Older sessions
 * (or samples without `w`) still show their stretches but are left out of the comparison.
 * Tige chose (2026-11-23) to log and compare only: averages, goal ETAs and the Upgrades baseline are unchanged.
 */
import type { DatabaseSync } from 'node:sqlite';
import type { Analytics, Filter } from './analytics.js';

export interface Stretch {
	kind: 'SKY_MALL' | 'EVENT';
	/** Buff text for Sky Mall (null = unknown), event name for events. */
	name: string | null;
	key: string;
	label: string;
	start: number;
	end: number;
	startSeen: boolean;
	endSeen: boolean;
	nearbyAvg: number | null;
}

const num = (v: unknown): number | null => (typeof v === 'number' && Number.isFinite(v) ? v : null);

/** Same grouping as the mod's EventText.buffKey. */
export function buffKey(buff: string | null): string {
	if (!buff) return 'UNKNOWN';
	const b = buff.toLowerCase();
	if (b.includes('mining speed')) return 'SPEED';
	if (b.includes('mining fortune')) return 'FORTUNE';
	if (b.includes('powder')) return 'POWDER';
	if (b.includes('cooldown')) return 'COOLDOWN';
	if (b.includes('goblin')) return 'GOBLINS';
	if (b.includes('titanium')) return 'TITANIUM';
	return 'OTHER';
}

export const BUFF_LABELS: Record<string, string> = {
	SPEED: '+100 Mining Speed',
	FORTUNE: '+50 Mining Fortune',
	POWDER: '+15% Powder',
	COOLDOWN: '-20% Ability cooldown',
	GOBLINS: '10x Goblin chance',
	TITANIUM: '5x Titanium',
	UNKNOWN: 'Unknown',
};

/** Buffs that can change coal/Hard Stone coins; the rest only change powder or goblins. */
export const COIN_BUFFS = new Set(['SPEED', 'FORTUNE', 'COOLDOWN']);

export function parseEvents(raw: any): Stretch[] | null {
	const e = raw?.events;
	if (!e || typeof e !== 'object' || Array.isArray(e)) return null;
	const out: Stretch[] = [];
	for (const j of Array.isArray(e.skyMall) ? e.skyMall : []) {
		const start = num(j?.start), end = num(j?.end);
		if (start === null || end === null || end <= start) continue;
		const name = typeof j.buff === 'string' ? j.buff : null;
		const key = buffKey(name);
		out.push({ kind: 'SKY_MALL', name, key, label: BUFF_LABELS[key] ?? name ?? 'Unknown', start, end, startSeen: true, endSeen: true, nearbyAvg: null });
	}
	for (const j of Array.isArray(e.events) ? e.events : []) {
		const start = num(j?.start), end = num(j?.end);
		if (start === null || end === null || end <= start || typeof j.name !== 'string') continue;
		out.push({
			kind: 'EVENT', name: j.name, key: j.name, label: j.name, start, end,
			startSeen: j.startSeen !== false, endSeen: j.endSeen !== false, nearbyAvg: num(j.nearbyAvg),
		});
	}
	return out;
}

export interface WallSample { w: number; t: number; coins: number }

/** Samples that carry their wall time (mod 3.6.0+), in time order; null when there are fewer than two. */
export function wallSamples(raw: any): WallSample[] | null {
	if (!Array.isArray(raw?.samples)) return null;
	const out: WallSample[] = [];
	for (const p of raw.samples) {
		const w = num(p?.w), t = num(p?.t), c = num(p?.coins);
		if (w === null || t === null || w <= 0) continue;
		out.push({ w, t, coins: c ?? 0 });
	}
	out.sort((a, b) => a.w - b.w);
	return out.length >= 2 ? out : null;
}

/** Cumulative active ms and coins at a wall time, interpolated between samples (0 before the first). */
export function at(samples: WallSample[], wall: number): { t: number; coins: number } {
	if (wall <= samples[0].w) return { t: 0, coins: 0 };
	const last = samples[samples.length - 1];
	if (wall >= last.w) return { t: last.t, coins: last.coins };
	let lo = 0, hi = samples.length - 1;
	while (hi - lo > 1) {
		const mid = (lo + hi) >> 1;
		if (samples[mid].w <= wall) lo = mid;
		else hi = mid;
	}
	const a = samples[lo], b = samples[hi];
	const f = b.w > a.w ? (wall - a.w) / (b.w - a.w) : 0;
	return { t: a.t + (b.t - a.t) * f, coins: a.coins + (b.coins - a.coins) * f };
}

/** Active mining ms and coins inside [start, end]. */
export function inside(samples: WallSample[], start: number, end: number) {
	const a = at(samples, start), b = at(samples, end);
	return { activeMs: Math.max(0, b.t - a.t), coins: Math.max(0, b.coins - a.coins) };
}

const HOUR = 3_600_000;
/** Below this much active mining time a group gets no coins/hr verdict. */
export const MIN_COMPARE_MS = 2 * HOUR;

interface Group { label: string; key: string; kind: 'SKY_MALL' | 'EVENT'; activeMs: number; coins: number; wallMs: number; stretches: number; sessions: Set<string>; otherMs: number; otherCoins: number }

function rate(coins: number, ms: number) {
	return ms > 0 ? (coins * HOUR) / ms : null;
}

export class Events {
	constructor(private db: DatabaseSync, private analytics: Analytics) {}

	private parsed(): Map<string, { stretches: Stretch[] | null; samples: WallSample[] | null }> {
		return this.analytics.cached('events:raw', () => {
			const rows = this.db.prepare('SELECT uuid, raw_json FROM sessions').all() as { uuid: string; raw_json: string }[];
			const m = new Map<string, { stretches: Stretch[] | null; samples: WallSample[] | null }>();
			for (const r of rows) {
				try {
					const raw = JSON.parse(r.raw_json);
					m.set(r.uuid, { stretches: parseEvents(raw), samples: wallSamples(raw) });
				} catch {
					m.set(r.uuid, { stretches: null, samples: null });
				}
			}
			return m;
		});
	}

	overview(f: Filter) {
		return this.analytics.cached('events:overview:' + JSON.stringify(f), () => {
			const data = this.parsed();
			const groups = new Map<string, Group>();
			let withData = 0, withoutData = 0, notComparable = 0, allMs = 0, allCoins = 0;
			const sessions: { uuid: string; startedAt: number; activeMs: number; stretches: (Stretch & { activeMs: number | null; coins: number | null })[] }[] = [];
			for (const s of this.analytics.sessions(f)) {
				const d = data.get(s.uuid);
				if (!d?.stretches || d.stretches.length === 0) {
					withoutData++;
					continue;
				}
				withData++;
				const smp = d.samples;
				if (!smp) notComparable++;
				let sMs = 0, sCoins = 0;
				if (smp) {
					const whole = inside(smp, smp[0].w, smp[smp.length - 1].w);
					sMs = whole.activeMs;
					sCoins = whole.coins;
					allMs += sMs;
					allCoins += sCoins;
				}
				const rows = d.stretches.map((x) => {
					const io = smp ? inside(smp, x.start, x.end) : null;
					return { ...x, activeMs: io ? io.activeMs : null, coins: io ? io.coins : null };
				});
				sessions.push({ uuid: s.uuid, startedAt: s.startedAt, activeMs: s.activeMs, stretches: rows });
				const seenHere = new Set<string>();
				for (const x of rows) {
					const id = x.kind + ':' + x.key;
					let g = groups.get(id);
					if (!g) {
						g = { label: x.label, key: x.key, kind: x.kind, activeMs: 0, coins: 0, wallMs: 0, stretches: 0, sessions: new Set(), otherMs: 0, otherCoins: 0 };
						groups.set(id, g);
					}
					g.wallMs += x.end - x.start;
					g.stretches++;
					g.sessions.add(s.uuid);
					if (x.activeMs !== null) {
						g.activeMs += x.activeMs;
						g.coins += x.coins ?? 0;
					}
					seenHere.add(id);
				}
				// "Without" = the rest of the same sessions' mining (only for events: Sky Mall always has some buff).
				if (smp) {
					for (const id of seenHere) {
						const g = groups.get(id)!;
						if (g.kind !== 'EVENT') continue;
						let inMs = 0, inCoins = 0;
						for (const x of rows) if (x.kind + ':' + x.key === id && x.activeMs !== null) {
							inMs += x.activeMs;
							inCoins += x.coins ?? 0;
						}
						g.otherMs += Math.max(0, sMs - inMs);
						g.otherCoins += Math.max(0, sCoins - inCoins);
					}
				}
			}
			// Sky Mall buffs compare with the time-weighted rate of all known Sky Mall days.
			let knownMs = 0, knownCoins = 0;
			for (const g of groups.values()) if (g.kind === 'SKY_MALL' && g.key !== 'UNKNOWN') {
				knownMs += g.activeMs;
				knownCoins += g.coins;
			}
			const out = [...groups.values()].map((g) => {
				const r = rate(g.coins, g.activeMs);
				let baseMs: number, baseCoins: number;
				if (g.kind === 'SKY_MALL') {
					// Unknown days are not in the known total, so they compare with all of it.
					baseMs = g.key === 'UNKNOWN' ? knownMs : knownMs - g.activeMs;
					baseCoins = g.key === 'UNKNOWN' ? knownCoins : knownCoins - g.coins;
				} else {
					baseMs = g.otherMs;
					baseCoins = g.otherCoins;
				}
				const base = rate(baseCoins, baseMs);
				const enough = g.activeMs >= MIN_COMPARE_MS && baseMs >= MIN_COMPARE_MS;
				return {
					kind: g.kind,
					key: g.key,
					label: g.label,
					affectsCoins: g.kind === 'SKY_MALL' && g.key !== 'UNKNOWN' ? COIN_BUFFS.has(g.key) : null,
					stretches: g.stretches,
					sessions: g.sessions.size,
					wallMs: g.wallMs,
					activeMs: g.activeMs,
					coins: g.coins,
					coinsPerHour: r,
					baselineCoinsPerHour: base,
					baselineMs: baseMs,
					differencePercent: enough && r !== null && base ? (r / base - 1) * 100 : null,
					enoughData: enough,
				};
			});
			out.sort((a, b) => (a.kind === b.kind ? b.activeMs - a.activeMs || b.wallMs - a.wallMs : a.kind === 'SKY_MALL' ? -1 : 1));
			const notes = [
				'Mining time and coins inside each buff or event come from the session samples (every 15 s of mining), so edges are approximate.',
				'Sky Mall buffs are compared with your other known Sky Mall days; events with the rest of the same sessions.',
				`A difference is shown only with at least ${MIN_COMPARE_MS / HOUR} hours of mining on both sides. Results are noisy: lobbies, routes and gear change too.`,
				'Only +100 Mining Speed, +50 Mining Fortune and -20% Ability cooldown can change coal coins; the others change powder or goblins.',
				'"Unknown" Sky Mall means its buff was not read that SkyBlock day: open /hotm once in a day (20 minutes) to label it.',
			];
			if (notComparable > 0) notes.push(`${notComparable} session(s) have stretches but no timed samples (saved before mod 3.6.0), so their coins are left out.`);
			if (withoutData > 0) notes.push(`${withoutData} session(s) in this range have no buff or event data (saved before mod 3.6.0, or nothing seen).`);
			return {
				sessions: withData,
				sessionsWithoutData: withoutData,
				overallCoinsPerHour: rate(allCoins, allMs),
				groups: out,
				recent: sessions.slice(0, 30),
				notes,
			};
		});
	}

	/** One session's stretches, or a reason it has none. Null when the session does not exist. */
	session(uuid: string) {
		const row = this.db.prepare('SELECT uuid FROM sessions WHERE uuid = ?').get(uuid.toLowerCase()) as { uuid: string } | undefined;
		if (!row) return null;
		const d = this.parsed().get(row.uuid);
		if (!d?.stretches || d.stretches.length === 0)
			return { uuid: row.uuid, available: false as const, reason: 'No Sky Mall or event data: saved before mod 3.6.0, or nothing was seen.' };
		const smp = d.samples;
		return {
			uuid: row.uuid,
			available: true as const,
			stretches: d.stretches.map((x) => {
				const io = smp ? inside(smp, x.start, x.end) : null;
				return { ...x, activeMs: io ? io.activeMs : null, coins: io ? io.coins : null, coinsPerHour: io ? rate(io.coins, io.activeMs) : null };
			}),
		};
	}
}
