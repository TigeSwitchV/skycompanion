/**
 * Mayor predictions (app 1.32.0, mod 3.42.0; Tige's pick of idea G29 on 2026-11-30).
 *
 * Data: the bundled wiki archive of past elections (years 300-527, mayorArchive.json), the elections the
 * mod has seen itself (election-history.json, add-only) and the running election with live votes
 * (election.json, Hypixel's public election resource as the mod read it). Nothing is fetched here.
 *
 * Model (simulation, decisions MP7-MP10 in TECHNICAL_DECISIONS.md):
 *  - Special mayors are a fixed schedule: Scorpius, Derpy, Jerry run every 8th election (year mod 24 = 0, 8, 16).
 *  - Normal elections: 5 candidates from the 8 regular mayors, never last term's mayor (213 of 214 past
 *    elections), each mayor drawn as often as they have been. In special years 4 regular + the special one.
 *  - Who wins and who comes second (minister): Plackett-Luce strengths fitted to the last 96 normal elections.
 *  - Perks: a mayor wins with each perk as often as their last 12 wins had it; a minister keeps a perk as
 *    often as past ministers of that mayor did.
 *  - The running election uses its real candidates, perks and votes; the share still to come is drawn
 *    around the current shares, tighter the closer the election is to closing.
 *  - Diaz's Long Term Investment: last term's minister runs again.
 */
import fs from 'node:fs';
import path from 'node:path';
import ARCHIVE from '../mayorArchive.json' with { type: 'json' };
import { DAY_MS, dayOf, EPOCH_MS } from './calendar.js';


export type Tag = 'Mining' | 'Fishing' | 'Foraging' | 'Hunting' | 'Slayer' | 'Dungeons' | 'Farming' | 'Pets' | 'Economy' | 'Events' | 'All skills' | 'Other';
export interface PerkInfo { name: string; mayor: string; tags: Tag[] }

/** Same table as the mod's PerkBook. */
export const PERKS: PerkInfo[] = [
	['Aatrox', 'SLASHED Pricing', 'Slayer'], ['Aatrox', 'Slayer XP Buff', 'Slayer'], ['Aatrox', 'Pathfinder', 'Slayer'],
	['Cole', 'Prospection', 'Mining'], ['Cole', 'Mining XP Buff', 'Mining'], ['Cole', 'Mining Fiesta', 'Mining'], ['Cole', 'Molten Forge', 'Mining'],
	['Diana', "Huntress' Intuition", 'Hunting'], ['Diana', 'Mythological Ritual', 'Events'], ['Diana', 'Pet XP Buff', 'Pets'], ['Diana', 'Sharing is Caring', 'Pets'], ['Diana', 'Lucky!', 'Pets'],
	['Diaz', 'Long Term Investment', 'Other'], ['Diaz', 'Volume Trading', 'Economy'], ['Diaz', 'Stock Exchange', 'Economy'], ['Diaz', 'Shopping Spree', 'Economy'], ['Diaz', 'Barrier Street', 'Economy'],
	['Finnegan', 'Grand Feast', 'Farming'], ['Finnegan', 'GOATed', 'Farming'], ['Finnegan', 'Blooming Business', 'Farming'], ['Finnegan', 'Pest Eradicator', 'Farming'], ['Finnegan', 'Pelt-pocalypse', 'Farming,Hunting'], ['Finnegan', 'Farming Simulator', 'Farming'],
	['Foxy', 'Sweet Benevolence', 'Events'], ['Foxy', 'Extra Event', 'Events'], ['Foxy', 'A Time for Giving', 'Events'], ['Foxy', 'Chivalrous Carnival', 'Events'],
	['Marina', 'Fishing XP Buff', 'Fishing'], ['Marina', 'Luck of the Sea 2.0', 'Fishing'], ['Marina', 'Fishing Festival', 'Fishing'], ['Marina', 'Double Trouble', 'Fishing'],
	['Paul', 'Marauder', 'Dungeons'], ['Paul', 'EZPZ', 'Dungeons'], ['Paul', 'Benediction', 'Dungeons'],
	['Derpy', 'QUAD TAXES!!!', 'Economy'], ['Derpy', 'TURBO MINIONS!!!', 'Other'], ['Derpy', 'DOUBLE MOBS HP!!!', 'Slayer,Dungeons'], ['Derpy', 'MOAR SKILLZ!!!', 'All skills'],
	['Jerry', 'Perkpocalypse', 'All skills'], ['Jerry', 'Statspocalypse', 'All skills'], ['Jerry', 'Jerrypocalypse', 'Other'],
	['Scorpius', 'Bribe', 'Economy'], ['Scorpius', 'Darker Auctions', 'Economy'],
].map(([mayor, name, tags]) => ({ mayor, name, tags: tags.split(',') as Tag[] }));

export const SPECIAL = ['Scorpius', 'Derpy', 'Jerry'];
export const REGULAR = ['Aatrox', 'Cole', 'Diana', 'Diaz', 'Finnegan', 'Foxy', 'Marina', 'Paul'];
export const key = (s: string) => s.replace(/§./g, '').replace(/[^A-Za-z0-9]/g, '').toLowerCase();
const ALIAS: Record<string, string> = { luckofthesea: 'luckofthesea20', sweettooth: 'sweetbenevolence', benevolence: 'sweetbenevolence' };
const BY_KEY = new Map(PERKS.map((p) => [key(p.name), p]));
/** The book entry for a perk name (wiki codes like "LuckOfTheSea" or Hypixel names), or null. */
export function perkOf(name: string): PerkInfo | null {
	const k = key(name);
	return BY_KEY.get(ALIAS[k] ?? k) ?? null;
}
export const perkName = (name: string) => perkOf(name)?.name ?? name;
export const isSpecial = (m: string) => SPECIAL.some((s) => s.toLowerCase() === m.toLowerCase());
export function specialFor(year: number): string | null {
	const m = ((year % 24) + 24) % 24;
	return m === 0 ? 'Scorpius' : m === 8 ? 'Derpy' : m === 16 ? 'Jerry' : null;
}
/** Start of the term of the mayor elected in election `year` (Late Spring 27 of year+1). */
export const termStart = (year: number) => EPOCH_MS + dayOf(year + 1, 3, 27) * DAY_MS;
/** When election `year` opens (Late Summer 27 of that year). */
export const electionOpens = (year: number) => EPOCH_MS + dayOf(year, 6, 27) * DAY_MS;
/** The election year whose mayor is in office at `ms`. */
export function officeYearAt(ms: number): number {
	let y = Math.floor((ms - EPOCH_MS) / (372 * DAY_MS)) + 1;
	while (termStart(y - 1) > ms) y--;
	while (termStart(y) <= ms) y++;
	return y - 1;
}

export interface Cand { name: string; votes: number; perks: string[]; ministerPerk?: string }
export interface Elected { year: number; mayor: string; perks: string[]; minister?: string; ministerPerk?: string; candidates: Cand[]; from: 'wiki' | 'mod' }

/** Past elections: wiki archive, then the mod's own history on top (it has every candidate's perks). */
export function loadHistory(dirs: string[]): Map<number, Elected> {
	const out = new Map<number, Elected>();
	const arch = ARCHIVE as unknown as { elections: { y: number; m: string; p: string[]; n?: string; np?: string; c?: [string, number][] }[] };
	for (const e of arch.elections) {
		if (!e.m) continue;
		out.set(e.y, { year: e.y, mayor: e.m, perks: e.p.map(perkName), minister: e.n || undefined, ministerPerk: e.np ? perkName(e.np) : undefined,
			candidates: (e.c ?? []).map(([name, votes]) => ({ name, votes, perks: [] })), from: 'wiki' });
	}
	for (const dir of dirs) {
		let raw: any;
		try {
			raw = JSON.parse(fs.readFileSync(path.join(dir, 'election-history.json'), 'utf8'));
		} catch {
			continue;
		}
		for (const v of Object.values(raw?.elections ?? {}) as any[]) {
			if (typeof v?.year !== 'number' || typeof v?.mayor !== 'string') continue;
			out.set(v.year, { year: v.year, mayor: v.mayor, perks: (v.perks ?? []).map(String), minister: v.minister, ministerPerk: v.ministerPerk,
				candidates: (v.candidates ?? []).map((c: any) => ({ name: String(c.name), votes: Number(c.votes) || 0, perks: (c.perks ?? []).map(String), ministerPerk: c.ministerPerk })), from: 'mod' });
		}
	}
	return out;
}

export interface Live { fetchedAt: number; mayorYear: number; mayor: string | null; mayorPerks: { name: string; description: string }[]; minister: string | null;
	ministerPerk: { name: string; description: string } | null; runningYear: number; running: Cand[]; mayorElection: Cand[] }

const perkList = (a: any): { name: string; description: string; minister: boolean }[] =>
	(Array.isArray(a) ? a : []).map((p: any) => ({ name: String(p?.name ?? '?'), description: String(p?.description ?? ''), minister: !!p?.minister }));
const cands = (a: any): Cand[] => (Array.isArray(a) ? a : []).map((c: any) => {
	const perks = perkList(c?.perks);
	return { name: String(c?.name ?? '?'), votes: Number(c?.votes) || 0, perks: perks.map((p) => p.name), ministerPerk: perks.find((p) => p.minister)?.name };
});

/** The newest election.json of all mod folders. */
export function loadLive(dirs: string[]): Live | null {
	let best: Live | null = null;
	for (const dir of dirs) {
		let raw: any;
		try {
			raw = JSON.parse(fs.readFileSync(path.join(dir, 'election.json'), 'utf8'));
		} catch {
			continue;
		}
		const r = raw?.response, m = r?.mayor;
		if (!m || typeof raw.fetchedAt !== 'number' || (best && best.fetchedAt >= raw.fetchedAt)) continue;
		best = {
			fetchedAt: raw.fetchedAt,
			mayorYear: Number(m.election?.year) || 0,
			mayor: m.name ?? null,
			mayorPerks: perkList(m.perks),
			minister: m.minister?.name ?? null,
			ministerPerk: m.minister?.perk ? { name: String(m.minister.perk.name), description: String(m.minister.perk.description ?? '') } : null,
			runningYear: Number(r.current?.year) || 0,
			running: cands(r.current?.candidates),
			mayorElection: cands(m.election?.candidates),
		};
	}
	return best;
}

/** History plus the live file's finished election (its final votes and perks). */
export function merged(dirs: string[]): { history: Map<number, Elected>; live: Live | null } {
	const history = loadHistory(dirs);
	const live = loadLive(dirs);
	if (live?.mayor && live.mayorYear && !history.has(live.mayorYear)) {
		history.set(live.mayorYear, { year: live.mayorYear, mayor: live.mayor, perks: live.mayorPerks.map((p) => p.name), minister: live.minister ?? undefined,
			ministerPerk: live.ministerPerk?.name, candidates: live.mayorElection, from: 'mod' });
	}
	return { history, live };
}

// ---- model ------------------------------------------------------------------------------------

export interface Model {
	strength: Record<string, number>;
	/** Multiplier by years since the last win (GAP_LABELS). */
	gap: number[];
	runRate: Record<string, number>;
	perkRate: Record<string, Record<string, number>>;
	ministerPerkRate: Record<string, Record<string, number>>;
	specialWins: Record<string, [number, number]>;
	trainedOn: number;
	backtest: { elections: number; favouriteWon: number };
}

const normal = (e: Elected) => !isSpecial(e.mayor) && e.mayor !== 'Aura' && e.candidates.length >= 4 && e.candidates.filter((c) => c.votes > 0).length >= 2;
const rankOf = (e: Elected) => [...e.candidates].sort((a, b) => b.votes - a.votes);

/** Years since a mayor last won, in buckets: 1-2, 3-5, 6-8, 9-11, 12 or more (never = 12+). */
export const gapBucket = (gap: number) => (gap <= 2 ? 0 : gap <= 5 ? 1 : gap <= 8 ? 2 : gap <= 11 ? 3 : 4);
export const GAP_LABELS = ['1-2 years', '3-5 years', '6-8 years', '9-11 years', '12+ years'];

/** Year each mayor last won before `year`. */
function lastWins(history: Map<number, Elected>, year: number): Record<string, number> {
	const out: Record<string, number> = {};
	for (const [y, e] of history) if (y < year && (out[e.mayor] ?? -1) < y) out[e.mayor] = y;
	return out;
}

/**
 * Plackett-Luce over winner then runner-up, each candidate weighted strength[name] x gap[years since their
 * last win] (MM algorithm, both factors fitted together). Voters rotate: someone who won 1-2 years ago
 * has not won again in the archive, while 6+ years out wins about a third of the time.
 */
export function fitStrength(elections: Elected[], names: string[], history: Map<number, Elected>): { strength: Record<string, number>; gap: number[] } {
	const w: Record<string, number> = Object.fromEntries(names.map((n) => [n, 1]));
	const g = [1, 1, 1, 1, 1];
	const prepared = elections.map((e) => {
		const lw = lastWins(history, e.year);
		return rankOf(e).filter((c) => c.name in w).map((c) => ({ name: c.name, b: gapBucket(lw[c.name] === undefined ? 99 : e.year - lw[c.name]) }));
	});
	for (let it = 0; it < 300; it++) {
		const cw: Record<string, number> = Object.fromEntries(names.map((n) => [n, 0.5])), dw: Record<string, number> = Object.fromEntries(names.map((n) => [n, 0.5]));
		const cg = [0.5, 0.5, 0.5, 0.5, 0.5], dg = [0.5, 0.5, 0.5, 0.5, 0.5];
		for (const r of prepared) {
			for (let stage = 0; stage < 2 && stage < r.length - 1; stage++) {
				const avail = r.slice(stage);
				const sum = avail.reduce((s, c) => s + w[c.name] * g[c.b], 0);
				cw[r[stage].name] += 1;
				cg[r[stage].b] += 1;
				for (const c of avail) {
					dw[c.name] += g[c.b] / sum;
					dg[c.b] += w[c.name] / sum;
				}
			}
		}
		let tw = 0;
		for (const n of names) tw += (w[n] = cw[n] / dw[n]);
		for (const n of names) w[n] = (w[n] * names.length) / tw;
		for (let b = 0; b < 5; b++) g[b] = cg[b] / dg[b];
		const top = Math.max(...g);
		for (let b = 0; b < 5; b++) g[b] /= top;
	}
	return { strength: w, gap: g };
}

export function buildModel(history: Map<number, Elected>, before = Infinity, window = 96, withBacktest = true): Model {
	const years = [...history.keys()].filter((y) => y < before).sort((a, b) => a - b);
	const all = years.map((y) => history.get(y)!);
	const norm = all.filter(normal).slice(-window);
	const { strength, gap } = fitStrength(norm, REGULAR, history);
	// How often each regular mayor is a candidate when allowed (not last term's mayor).
	const runRate: Record<string, number> = {};
	for (const n of REGULAR) {
		let ran = 0, could = 0;
		for (const e of norm) {
			const prev = history.get(e.year - 1);
			if (prev && prev.mayor === n) continue;
			could++;
			if (e.candidates.some((c) => c.name === n)) ran++;
		}
		runRate[n] = could ? (ran + 0.5) / (could + 1) : 0.5;
	}
	const perkRate: Record<string, Record<string, number>> = {};
	const ministerPerkRate: Record<string, Record<string, number>> = {};
	for (const n of REGULAR) {
		const wins = all.filter((e) => e.mayor === n).slice(-12);
		const rate: Record<string, number> = {};
		for (const e of wins) for (const p of e.perks) rate[perkName(p)] = (rate[perkName(p)] ?? 0) + 1 / wins.length;
		perkRate[n] = rate;
		const mins = all.filter((e) => e.minister === n && e.ministerPerk).slice(-12);
		const mr: Record<string, number> = {};
		for (const e of mins) mr[perkName(e.ministerPerk!)] = (mr[perkName(e.ministerPerk!)] ?? 0) + 1 / mins.length;
		ministerPerkRate[n] = mins.length ? mr : rate;
	}
	const specialWins: Record<string, [number, number]> = {};
	for (const s of SPECIAL) {
		const ys = all.filter((e) => specialFor(e.year) === s && e.year >= 300);
		specialWins[s] = [ys.filter((e) => e.mayor === s).length, ys.length];
	}
	// Backtest: fit on what came before each of the last 48 normal elections; with its candidates known, does the favourite win?
	let tested = 0, right = 0;
	if (withBacktest) {
		for (const e of norm.slice(-48)) {
			const m = buildModel(history, e.year, window, false);
			const lw = lastWins(history, e.year);
			const score = (n: string) => (m.strength[n] ?? 0) * m.gap[gapBucket(lw[n] === undefined ? 99 : e.year - lw[n])];
			const fav = e.candidates.filter((c) => REGULAR.includes(c.name)).sort((a, b) => score(b.name) - score(a.name))[0];
			if (!fav) continue;
			tested++;
			if (fav.name === e.mayor) right++;
		}
	}
	return { strength, gap, runRate, perkRate, ministerPerkRate, specialWins, trainedOn: norm.length, backtest: { elections: tested, favouriteWon: right } };
}

// ---- simulation -------------------------------------------------------------------------------

/** Small seeded generator so a page refresh shows the same numbers for the same data. */
export function rng(seed: number) {
	let s = seed >>> 0 || 1;
	return () => {
		s ^= s << 13;
		s >>>= 0;
		s ^= s >>> 17;
		s ^= s << 5;
		s >>>= 0;
		return s / 4294967296;
	};
}

function gamma(shape: number, r: () => number): number {
	if (shape < 1) return gamma(shape + 1, r) * Math.pow(r() || 1e-12, 1 / shape);
	const d = shape - 1 / 3, c = 1 / Math.sqrt(9 * d);
	for (;;) {
		let x: number, v: number;
		do {
			const u1 = r() || 1e-12, u2 = r();
			x = Math.sqrt(-2 * Math.log(u1)) * Math.cos(2 * Math.PI * u2);
			v = 1 + c * x;
		} while (v <= 0);
		v = v * v * v;
		const u = r();
		if (u < 1 - 0.0331 * x * x * x * x || Math.log(u || 1e-12) < 0.5 * x * x + d * (1 - v + Math.log(v))) return d * v;
	}
}

function pickWeighted(names: string[], weight: (n: string) => number, r: () => number): string {
	const total = names.reduce((s, n) => s + weight(n), 0);
	let x = r() * total;
	for (const n of names) {
		x -= weight(n);
		if (x <= 0) return n;
	}
	return names[names.length - 1];
}

export interface Term { year: number; mayor: string; perks: string[]; minister: string; ministerPerk: string | null }

/** Fraction of the running election that has passed (0 at opening, 1 at closing). */
export function electionProgress(year: number, now: number): number {
	const a = electionOpens(year), b = termStart(year);
	return Math.min(1, Math.max(0, (now - a) / (b - a)));
}

/** One possible future: the running election, then `horizon` more. */
export function simulate(model: Model, live: Live | null, lastYear: number, lastMayor: string, lastMinister: string | null, lastPerks: string[],
	horizon: number, now: number, r: () => number, lastWin: Record<string, number> = {}): Term[] {
	const out: Term[] = [];
	const won: Record<string, number> = { ...lastWin, [lastMayor]: lastYear };
	let prevMayor = lastMayor, prevMinister = lastMinister, prevPerks = lastPerks;
	for (let y = lastYear + 1; y <= lastYear + 1 + horizon; y++) {
		if (live && y === live.runningYear && live.running.length >= 2) {
			// Real candidates and votes: draw the final shares around the current ones.
			const total = live.running.reduce((s, c) => s + c.votes, 0) || 1;
			const conc = 20 + 800 * electionProgress(y, now) ** 2;
			const finals = live.running.map((c) => ({ c, v: gamma(Math.max(0.05, (c.votes / total) * conc), r) }));
			finals.sort((a, b) => b.v - a.v);
			const win = finals[0].c, second = finals[1].c;
			const t: Term = { year: y, mayor: win.name, perks: win.perks.map(perkName), minister: second.name, ministerPerk: second.ministerPerk ? perkName(second.ministerPerk) : null };
			out.push(t);
			won[t.mayor] = y;
			prevMayor = t.mayor; prevMinister = t.minister; prevPerks = t.perks;
			continue;
		}
		const special = specialFor(y);
		const pool = REGULAR.filter((n) => n !== prevMayor);
		const cands: string[] = [];
		if (special) cands.push(special);
		if (prevPerks.includes('Long Term Investment') && prevMinister && pool.includes(prevMinister)) cands.push(prevMinister);
		while (cands.length < 5) {
			const left = pool.filter((n) => !cands.includes(n));
			if (!left.length) break;
			cands.push(pickWeighted(left, (n) => model.runRate[n] ?? 0.5, r));
		}
		let mayor: string, minister: string;
		const regular = cands.filter((n) => !isSpecial(n));
		const w = (n: string) => (model.strength[n] ?? 0.1) * model.gap[gapBucket(won[n] === undefined ? 99 : y - won[n])];
		if (special) {
			const [won, of] = model.specialWins[special] ?? [0, 0];
			const pSpecial = (won + 1) / (of + 2);
			if (r() < pSpecial) {
				mayor = special;
				minister = pickWeighted(regular, w, r);
			} else {
				mayor = pickWeighted(regular, w, r);
				minister = r() < 0.5 ? special : pickWeighted(regular.filter((n) => n !== mayor), w, r);
			}
		} else {
			mayor = pickWeighted(regular, w, r);
			minister = pickWeighted(regular.filter((n) => n !== mayor), w, r);
		}
		let perks: string[];
		if (isSpecial(mayor)) perks = PERKS.filter((p) => p.mayor === mayor).map((p) => p.name);
		else {
			const rate = model.perkRate[mayor] ?? {};
			perks = Object.entries(rate).filter(([, p]) => r() < p).map(([n]) => n);
			if (!perks.length) {
				const ks = Object.keys(rate);
				if (ks.length) perks = [pickWeighted(ks, (k) => rate[k], r)];
			}
		}
		let ministerPerk: string | null = null;
		if (!isSpecial(minister)) {
			const mr = model.ministerPerkRate[minister] ?? {};
			const ks = Object.keys(mr);
			if (ks.length) ministerPerk = pickWeighted(ks, (k) => mr[k], r);
		}
		out.push({ year: y, mayor, perks, minister, ministerPerk });
		won[mayor] = y;
		prevMayor = mayor; prevMinister = minister; prevPerks = perks;
	}
	return out;
}

export interface PerkForecast {
	perk: string; mayor: string; tags: Tag[];
	/** Chance it is in office (as mayor or minister perk) in the next term (the running election). */
	pNext: number;
	/** Chance it is in office at least once within the horizon. */
	pWithin: number;
	/** Median election year of its first term in office (null when under half the runs see it). */
	medianYear: number | null;
	/** Share of runs where its first time is as the minister's perk. */
	ministerShare: number;
	/** Expected number of terms within the horizon. */
	expectedTerms: number;
	inOfficeNow: boolean;
}

export interface MayorForecast { mayor: string; special: boolean; pNext: number; medianYear: number | null; pWithin: number; nextScheduled: number | null }

export function forecast(model: Model, live: Live | null, history: Map<number, Elected>, now: number, runs = 3000, horizon = 30) {
	const officeYear = live?.mayorYear || officeYearAt(now);
	const last = history.get(officeYear);
	const lastMayor = live?.mayor ?? last?.mayor ?? '';
	const lastMinister = live?.minister ?? last?.minister ?? null;
	const lastPerks = live?.mayorPerks.map((p) => p.name) ?? last?.perks ?? [];
	const lw = lastWins(history, officeYear + 1);
	const r = rng(officeYear * 7919 + (live?.running.reduce((s, c) => s + c.votes, 0) ?? 0));
	const firsts = new Map<string, number[]>(), asMinister = new Map<string, number>(), termsCount = new Map<string, number>(), nextHits = new Map<string, number>();
	const mayorFirst = new Map<string, number[]>(), mayorNext = new Map<string, number>();
	for (let i = 0; i < runs; i++) {
		const terms = simulate(model, live, officeYear, lastMayor, lastMinister, lastPerks, horizon, now, r, lw);
		const seen = new Set<string>(), seenMayor = new Set<string>();
		terms.forEach((t, idx) => {
			const active: [string, boolean][] = t.perks.map((p) => [p, false]);
			if (t.ministerPerk) active.push([t.ministerPerk, true]);
			for (const [p, min] of active) {
				termsCount.set(p, (termsCount.get(p) ?? 0) + 1);
				if (idx === 0) nextHits.set(p, (nextHits.get(p) ?? 0) + 1);
				if (seen.has(p)) continue;
				seen.add(p);
				if (!firsts.has(p)) firsts.set(p, []);
				firsts.get(p)!.push(t.year);
				if (min) asMinister.set(p, (asMinister.get(p) ?? 0) + 1);
			}
			if (idx === 0) mayorNext.set(t.mayor, (mayorNext.get(t.mayor) ?? 0) + 1);
			if (!seenMayor.has(t.mayor)) {
				seenMayor.add(t.mayor);
				if (!mayorFirst.has(t.mayor)) mayorFirst.set(t.mayor, []);
				mayorFirst.get(t.mayor)!.push(t.year);
			}
		});
	}
	const median = (ys: number[] | undefined) => {
		if (!ys || ys.length < runs / 2) return null;
		const s = [...ys].sort((a, b) => a - b);
		return s[Math.floor(runs / 2)] ?? s[s.length - 1];
	};
	const inOffice = new Set([...(live?.mayorPerks.map((p) => perkName(p.name)) ?? last?.perks ?? []), ...(live?.ministerPerk ? [perkName(live.ministerPerk.name)] : [])]);
	const perks: PerkForecast[] = PERKS.filter((p) => !['Lucky!', 'Barrier Street', 'Pelt-pocalypse', 'Farming Simulator'].includes(p.name) || firsts.has(p.name)).map((p) => ({
		perk: p.name, mayor: p.mayor, tags: p.tags,
		pNext: (nextHits.get(p.name) ?? 0) / runs,
		pWithin: (firsts.get(p.name)?.length ?? 0) / runs,
		medianYear: median(firsts.get(p.name)),
		ministerShare: firsts.get(p.name)?.length ? (asMinister.get(p.name) ?? 0) / firsts.get(p.name)!.length : 0,
		expectedTerms: (termsCount.get(p.name) ?? 0) / runs,
		inOfficeNow: inOffice.has(p.name),
	}));
	const nextSpecial = (s: string) => {
		for (let y = officeYear + 1; y < officeYear + 100; y++) if (specialFor(y) === s) return y;
		return null;
	};
	const mayors: MayorForecast[] = [...REGULAR, ...SPECIAL].map((m) => ({
		mayor: m, special: isSpecial(m),
		pNext: (mayorNext.get(m) ?? 0) / runs,
		pWithin: (mayorFirst.get(m)?.length ?? 0) / runs,
		medianYear: median(mayorFirst.get(m)),
		nextScheduled: isSpecial(m) ? nextSpecial(m) : null,
	}));
	return { officeYear, horizon, runs, perks, mayors };
}

// ---- report -----------------------------------------------------------------------------------

export function report(dirs: string[], now = Date.now()) {
	const { history, live } = merged(dirs);
	const officeYear = live?.mayorYear || officeYearAt(now);
	const model = buildModel(history, officeYear + 1);
	const f = forecast(model, live, history, now);
	const runningYear = live?.runningYear && termStart(live.runningYear) > now ? live.runningYear : 0;
	const specials = SPECIAL.map((s) => {
		const years: number[] = [];
		for (let y = officeYear + 1; years.length < 3; y++) if (specialFor(y) === s) years.push(y);
		const [won, of] = model.specialWins[s];
		return { mayor: s, perks: PERKS.filter((p) => p.mayor === s).map((p) => p.name), elections: years.map((y) => ({ year: y, termStart: termStart(y), termEnd: termStart(y + 1), electionEnds: termStart(y), running: y === runningYear })), won, of };
	}).sort((a, b) => a.elections[0].year - b.elections[0].year);
	const past = [...history.values()].sort((a, b) => b.year - a.year).slice(0, 24).map((e) => ({ year: e.year, mayor: e.mayor, perks: e.perks, minister: e.minister ?? null, ministerPerk: e.ministerPerk ?? null, termStart: termStart(e.year), from: e.from }));
	const tot = live?.running.reduce((s, c) => s + c.votes, 0) || 1;
	return {
		now,
		live: live ? { fetchedAt: live.fetchedAt, mayor: live.mayor, mayorYear: live.mayorYear, minister: live.minister, mayorPerks: live.mayorPerks, ministerPerk: live.ministerPerk } : null,
		running: runningYear ? {
			year: runningYear, ends: termStart(runningYear), progress: electionProgress(runningYear, now),
			candidates: [...live!.running].sort((a, b) => b.votes - a.votes).map((c) => ({ ...c, share: c.votes / tot, special: isSpecial(c.name),
				pWin: f.mayors.find((m) => m.mayor === c.name)?.pNext ?? 0 })),
		} : null,
		officeYear,
		years: { first: Math.min(...history.keys()), last: Math.max(...history.keys()), count: history.size, fromMod: [...history.values()].filter((e) => e.from === 'mod').length },
		model: { trainedOn: model.trainedOn, backtest: model.backtest, strength: model.strength, runRate: model.runRate, gap: model.gap.map((x, i) => ({ label: GAP_LABELS[i], factor: x })) },
		horizon: f.horizon,
		runs: f.runs,
		specials,
		mayors: f.mayors.map((m) => ({ ...m, medianStart: m.medianYear ? termStart(m.medianYear) : null, nextScheduledStart: m.nextScheduled ? termStart(m.nextScheduled) : null })),
		perks: f.perks.map((p) => ({ ...p, medianStart: p.medianYear ? termStart(p.medianYear) : null })).sort((a, b) => (a.medianYear ?? 1e9) - (b.medianYear ?? 1e9) || b.pWithin - a.pWithin),
		past,
		source: 'Past elections: Hypixel SkyBlock Wiki (CC BY-NC-SA 3.0) plus the elections the mod has read from Hypixel itself.',
	};
}
