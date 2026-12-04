/**
 * Pickaxe ability usage (app 1.13.0, mod 2.18.0+; Tige's request of 2026-11-21).
 *
 * Raw data is the `ability` object in session files (stored in sessions.raw_json). The mod counts ready-but-unused
 * time only while the efficiency tracker runs, after 3 s of reaction time per ready stretch; blocks and coins lost
 * are the mod's estimates from that session's block rate with the ability on vs off. Nothing is estimated here for
 * sessions saved before 2.18.0: they are counted as "without data".
 */
import type { DatabaseSync } from 'node:sqlite';
import type { Analytics, Filter } from './analytics.js';

export interface AbilityData {
	name: string;
	casts: number;
	maxCasts: number | null;
	cooldownMs: number;
	readyUnusedMs: number;
	longestWaitMs: number;
	graceSeconds: number;
	notEnoughMana: number;
	abilityMiningMs: number;
	abilityBlocks: number;
	otherMiningMs: number;
	otherBlocks: number;
	blocksLost: number | null;
	coinsLost: number | null;
	miningMs: number;
}

const num = (v: unknown, f = 0) => (typeof v === 'number' && Number.isFinite(v) ? v : f);
const numOrNull = (v: unknown) => (typeof v === 'number' && Number.isFinite(v) ? v : null);

/** The `ability` object of a parsed session file, or null when there is none. */
export function parseAbility(raw: any): AbilityData | null {
	const a = raw?.ability;
	if (!a || typeof a !== 'object' || Array.isArray(a)) return null;
	const abilityMiningMs = Math.max(0, num(a.abilityMiningMs));
	const otherMiningMs = Math.max(0, num(a.otherMiningMs));
	return {
		name: typeof a.name === 'string' ? a.name : '',
		casts: Math.max(0, num(a.casts)),
		maxCasts: numOrNull(a.maxCasts),
		cooldownMs: num(a.cooldownMs),
		readyUnusedMs: Math.max(0, num(a.readyUnusedMs)),
		longestWaitMs: Math.max(0, num(a.longestWaitMs)),
		graceSeconds: num(a.graceSeconds, 3),
		notEnoughMana: Math.max(0, num(a.notEnoughMana)),
		abilityMiningMs,
		abilityBlocks: Math.max(0, num(a.abilityBlocks)),
		otherMiningMs,
		otherBlocks: Math.max(0, num(a.otherBlocks)),
		blocksLost: numOrNull(a.blocksLostEstimate),
		coinsLost: numOrNull(a.coinsLostEstimate),
		miningMs: abilityMiningMs + otherMiningMs,
	};
}

export interface AbilityTotals {
	sessions: number;
	miningMs: number;
	casts: number;
	/** Casts and max casts summed only over sessions whose max is known. */
	castsOfKnownMax: number;
	maxCasts: number;
	castShare: number | null;
	readyUnusedMs: number;
	unusedPerMiningHourMs: number | null;
	longestWaitMs: number;
	notEnoughMana: number;
	blocksLost: number | null;
	coinsLost: number | null;
	coinsLostPerMiningHour: number | null;
	abilityBlocksPerMinute: number | null;
	otherBlocksPerMinute: number | null;
}

const HOUR = 3_600_000;

export function totals(list: AbilityData[]): AbilityTotals {
	let miningMs = 0, casts = 0, knownCasts = 0, max = 0, unused = 0, longest = 0, mana = 0;
	let bl = 0, blN = 0, cl = 0, clMs = 0, aMs = 0, aB = 0, oMs = 0, oB = 0;
	for (const a of list) {
		miningMs += a.miningMs;
		casts += a.casts;
		if (a.maxCasts !== null) {
			knownCasts += a.casts;
			max += a.maxCasts;
		}
		unused += a.readyUnusedMs;
		longest = Math.max(longest, a.longestWaitMs);
		mana += a.notEnoughMana;
		if (a.blocksLost !== null) {
			bl += a.blocksLost;
			blN++;
		}
		if (a.coinsLost !== null) {
			cl += a.coinsLost;
			clMs += a.miningMs;
		}
		aMs += a.abilityMiningMs;
		aB += a.abilityBlocks;
		oMs += a.otherMiningMs;
		oB += a.otherBlocks;
	}
	return {
		sessions: list.length,
		miningMs,
		casts,
		castsOfKnownMax: knownCasts,
		maxCasts: max,
		castShare: max > 0 ? knownCasts / max : null,
		readyUnusedMs: unused,
		unusedPerMiningHourMs: miningMs > 0 ? (unused * HOUR) / miningMs : null,
		longestWaitMs: longest,
		notEnoughMana: mana,
		blocksLost: blN > 0 ? bl : null,
		coinsLost: clMs > 0 ? cl : null,
		coinsLostPerMiningHour: clMs > 0 ? (cl * HOUR) / clMs : null,
		abilityBlocksPerMinute: aMs > 0 ? (aB * 60_000) / aMs : null,
		otherBlocksPerMinute: oMs > 0 ? (oB * 60_000) / oMs : null,
	};
}

export const NOTES = [
	'Ready unused counts only while you were mining in a tracked area, after 3 seconds of reaction time each time the ability became ready.',
	'Max casts is the mining time divided by your measured cooldown, rounded up. It is never below the casts you made.',
	"Blocks and coins lost are estimates: wasted time × (your blocks per minute with the ability on − without it), using that session's own numbers, then × that session's coins per block. Sessions with under 20 s on either side have no estimate.",
];

export class Ability {
	constructor(private db: DatabaseSync, private analytics: Analytics) {}

	private rawAbility(): Map<string, AbilityData | null> {
		return this.analytics.cached('ability:raw', () => {
			const rows = this.db.prepare('SELECT uuid, raw_json FROM sessions').all() as { uuid: string; raw_json: string }[];
			const m = new Map<string, AbilityData | null>();
			for (const r of rows) {
				try {
					m.set(r.uuid, parseAbility(JSON.parse(r.raw_json)));
				} catch {
					m.set(r.uuid, null);
				}
			}
			return m;
		});
	}

	overview(f: Filter) {
		return this.analytics.cached('ability:overview:' + JSON.stringify(f), () => {
			const raw = this.rawAbility();
			const withData: { s: { uuid: string; startedAt: number; method: string | null }; a: AbilityData }[] = [];
			let without = 0;
			for (const s of this.analytics.sessions(f)) {
				const a = raw.get(s.uuid);
				if (a && (a.miningMs > 0 || a.casts > 0)) withData.push({ s: s as any, a });
				else without++;
			}
			const points = withData.map(({ s, a }) => ({
				uuid: s.uuid,
				t: s.startedAt,
				casts: a.casts,
				maxCasts: a.maxCasts,
				castSharePercent: a.maxCasts ? (a.casts / a.maxCasts) * 100 : null,
				readyUnusedMs: a.readyUnusedMs,
				unusedPerMiningHourMs: a.miningMs > 0 ? (a.readyUnusedMs * HOUR) / a.miningMs : null,
				coinsLost: a.coinsLost,
				coinsLostPerMiningHour: a.coinsLost !== null && a.miningMs > 0 ? (a.coinsLost * HOUR) / a.miningMs : null,
				blocksLost: a.blocksLost,
				notEnoughMana: a.notEnoughMana,
				name: a.name,
			}));
			const name = [...withData].reverse().find((x) => x.a.name)?.a.name ?? null;
			return {
				sessions: withData.length,
				sessionsWithoutData: without,
				abilityName: name,
				totals: totals(withData.map((x) => x.a)),
				points,
				notes: [
					...NOTES,
					...(without > 0 ? [`${without} session(s) in this range were saved before mod 2.18.0 (or never saw the ability) and have no ability data.`] : []),
				],
			};
		});
	}

	/** One session's ability data, or a reason it has none. Null when the session does not exist. */
	session(uuid: string) {
		const row = this.db.prepare('SELECT uuid FROM sessions WHERE uuid = ?').get(uuid.toLowerCase()) as { uuid: string } | undefined;
		if (!row) return null;
		const a = this.rawAbility().get(row.uuid) ?? null;
		if (!a) return { uuid: row.uuid, available: false as const, reason: 'This session was saved before mod 2.18.0 or never saw the pickaxe ability.' };
		return {
			uuid: row.uuid,
			available: true as const,
			...a,
			unusedPerMiningHourMs: a.miningMs > 0 ? (a.readyUnusedMs * HOUR) / a.miningMs : null,
			abilityBlocksPerMinute: a.abilityMiningMs > 0 ? (a.abilityBlocks * 60_000) / a.abilityMiningMs : null,
			otherBlocksPerMinute: a.otherMiningMs > 0 ? (a.otherBlocks * 60_000) / a.otherMiningMs : null,
		};
	}
}
