import fs from 'node:fs';
import path from 'node:path';

/**
 * Odd session flag (idea DS3, app 1.39.0; the mod's `analytics/OddSessions`, decisions DS3-1 to DS3-8).
 * A session whose numbers can't be right, or whose coins/hr is over 5x the median of the same kind,
 * is left out of averages, rates, records, goal ETAs, the Coach and Compare Skills until the player
 * marks it fine in the mod (`config/coaltracker/session-flags.json`). Totals still count it.
 * The rules must stay identical to the mod's: both pass `odd-golden.json`.
 */
export const RATE_FACTOR = 5;
export const MIN_PEERS = 5;
export const PEER_MIN_MS = 10 * 60_000;
export const CLOCK_SLACK_MS = 60_000;
export const DAY_MS = 24 * 3_600_000;

export interface OddFacts {
	id: string;
	/** Activity, plus the mining method for mining ("mining/Coal"). */
	group: string;
	startedAt: number;
	endedAt: number;
	activeMs: number;
	coins: number;
	negative: boolean;
	inProgress: boolean;
}

function coinsPerHour(f: OddFacts): number {
	return f.activeMs < 10_000 ? 0 : f.coins / (f.activeMs / 3_600_000);
}

/** Why one session looks wrong on its own, or null. Running and unfinished sessions are never judged. */
export function selfReason(f: OddFacts): string | null {
	if (f.inProgress) return null;
	if (f.negative) return 'It has negative numbers.';
	if (f.startedAt > 0 && f.endedAt > 0 && f.endedAt < f.startedAt) return 'It ends before it starts.';
	if (f.activeMs > DAY_MS) return 'It has more than 24 hours of active time.';
	if (f.startedAt > 0 && f.endedAt > 0 && f.activeMs > f.endedAt - f.startedAt + CLOCK_SLACK_MS)
		return 'Its active time is longer than the time between its start and end.';
	return null;
}

function median(v: number[]): number {
	const s = [...v].sort((a, b) => a - b);
	const n = s.length;
	return n % 2 === 1 ? s[(n - 1) / 2] : (s[n / 2 - 1] + s[n / 2]) / 2;
}

/** Every flagged session: id to a one-line reason. */
export function judge(sessions: OddFacts[]): Map<string, string> {
	const out = new Map<string, string>();
	for (const f of sessions) {
		const r = selfReason(f);
		if (r !== null) out.set(f.id, r);
	}
	const groups = new Map<string, OddFacts[]>();
	for (const f of sessions) {
		if (f.inProgress || out.has(f.id)) continue;
		if (!groups.has(f.group)) groups.set(f.group, []);
		groups.get(f.group)!.push(f);
	}
	for (const g of groups.values()) {
		for (const f of g) {
			const rate = coinsPerHour(f);
			if (rate <= 0) continue;
			const peers = g.filter((p) => p !== f && p.activeMs >= PEER_MIN_MS && coinsPerHour(p) > 0).map(coinsPerHour);
			if (peers.length < MIN_PEERS) continue;
			const med = median(peers);
			// Java's Math.round: halves round up.
			if (med > 0 && rate > med * RATE_FACTOR)
				out.set(f.id, `Its coins/hr is ${Math.floor(rate / med + 0.5)}x your usual for this kind of session. A tracking error or a very lucky drop.`);
		}
	}
	return out;
}

/** The ids the player marked fine in the mod: session-flags.json next to each source's sessions folder. */
const memo = new Map<string, { mtime: number; ids: string[] }>();
export function readFineIds(sessionsDirs: string[]): Set<string> {
	const out = new Set<string>();
	for (const dir of sessionsDirs) {
		const file = path.join(path.dirname(dir), 'session-flags.json');
		try {
			const mtime = fs.statSync(file).mtimeMs;
			let m = memo.get(file);
			if (!m || m.mtime !== mtime) {
				const o = JSON.parse(fs.readFileSync(file, 'utf8'));
				m = { mtime, ids: Array.isArray(o?.fine) ? o.fine.filter((x: unknown) => typeof x === 'string') : [] };
				memo.set(file, m);
			}
			for (const id of m.ids) out.add(id);
		} catch {
			// No file yet (nothing marked fine) or unreadable: nothing is fine.
		}
	}
	return out;
}

/** The mod's Settings > Tracking switch (`oddSessions` in config/coaltracker.json); off in any source = off. */
const cfgMemo = new Map<string, { mtime: number; on: boolean }>();
export function readOddSwitch(gameDirs: string[]): boolean {
	for (const dir of gameDirs) {
		const file = path.join(dir, 'config', 'coaltracker.json');
		try {
			const mtime = fs.statSync(file).mtimeMs;
			let m = cfgMemo.get(file);
			if (!m || m.mtime !== mtime) {
				const o = JSON.parse(fs.readFileSync(file, 'utf8'));
				m = { mtime, on: o?.oddSessions !== false };
				cfgMemo.set(file, m);
			}
			if (!m.on) return false;
		} catch {
			// No config or unreadable: the default, on.
		}
	}
	return true;
}
