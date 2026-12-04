/**
 * Mining Fiesta Profit Analyzer (app 1.5.0, mod 2.10.0+).
 *
 * Method (Tige's choice, 2026-11-16): the bonus is worked out from Hypixel's published numbers instead of a
 * historical baseline. Mining Fiesta gives +25% Mining Fortune, each Fiesta Flask another +25% (additive).
 * Drops scale with (1 + fortune / 100) and the tab list shows fortune with the bonuses included, so
 * base fortune = shown / (1.25 or 1.5). The Fiesta's share of drops is the step from base to base x 1.25, the
 * flask's share the step from there to the shown value; the steps never overlap. Must match the mod's FiestaMath.
 *
 * Raw data comes from the `fiesta` object in session files (stored in sessions.raw_json); every derived number is
 * computed here at request time, so changing the formula (METHOD_VERSION) recomputes history from the raw data.
 * Only time and drops inside FIESTA stretches are used; nothing is counted for sessions without fiesta data.
 */
import type { DatabaseSync } from 'node:sqlite';
import { parseTimeline } from '../import/efficiency.js';
import { MATERIAL_INFO } from './analytics.js';

export const METHOD_VERSION = 1;
export const FIESTA_BOOST = 0.25;
export const FLASK_BOOST = 0.25;
export const METHOD_TEXT =
	'Known fortune multiplier: Mining Fiesta adds +25% Mining Fortune and a Fiesta Flask another +25% (Hypixel 0.27.2 notes). ' +
	'Base fortune = tab-list Mining Fortune ÷ 1.25 (÷ 1.5 with a flask); drops scale with 1 + fortune/100. ' +
	'Coins use the prices recorded when each item was collected, the same as the profit tracker.';

export type FiestaState = 'FIESTA' | 'NOT_FIESTA' | 'UNKNOWN';
export type SessionStatus = 'CONFIRMED_FIESTA' | 'PARTIAL_FIESTA' | 'NOT_FIESTA' | 'UNKNOWN';
export type Confidence = 'HIGH' | 'MEDIUM' | 'LOW' | 'INSUFFICIENT';

export function split(shownFortune: number, fiesta: boolean, flask: boolean): { fiesta: number; flask: number } {
	if (!fiesta || !(shownFortune > 0) || !Number.isFinite(shownFortune)) return { fiesta: 0, flask: 0 };
	const base = shownFortune / (1 + FIESTA_BOOST + (flask ? FLASK_BOOST : 0));
	const withFiesta = base * (1 + FIESTA_BOOST);
	const drops = 1 + shownFortune / 100;
	return { fiesta: (withFiesta - base) / 100 / drops, flask: flask ? (shownFortune - withFiesta) / 100 / drops : 0 };
}

export interface RawMaterial {
	units: number;
	coins: number;
	unitsWithFortune: number;
	fortuneSum: number;
}

export interface RawInterval {
	start: number;
	end: number;
	state: FiestaState;
	mayor: string | null;
	minister: string | null;
	confirmedBy: string | null;
	flask: boolean;
	flaskSource: string;
	fortuneMin: number | null;
	fortuneMax: number | null;
	materials: Record<string, RawMaterial>;
}

const num = (v: unknown, f = 0) => (typeof v === 'number' && Number.isFinite(v) ? v : f);
const str = (v: unknown) => (typeof v === 'string' ? v : null);

/** Lenient reader for the session file's `fiesta` object. Returns null when there is none or it is unusable. */
export function parseFiesta(raw: unknown): RawInterval[] | null {
	if (!raw || typeof raw !== 'object' || !Array.isArray((raw as any).intervals)) return null;
	const out: RawInterval[] = [];
	for (const r of (raw as any).intervals) {
		if (!r || typeof r !== 'object') continue;
		const state = ['FIESTA', 'NOT_FIESTA', 'UNKNOWN'].includes(r.state) ? (r.state as FiestaState) : 'UNKNOWN';
		const start = num(r.start, NaN), end = num(r.end, NaN);
		if (!Number.isFinite(start) || !Number.isFinite(end) || end < start) continue;
		const materials: Record<string, RawMaterial> = {};
		for (const [k, m] of Object.entries((r.materials ?? {}) as Record<string, any>)) {
			const units = Math.max(0, num(m?.units));
			if (units <= 0) continue;
			const uwf = Math.min(units, Math.max(0, num(m?.unitsWithFortune)));
			materials[k] = { units, coins: Math.max(0, num(m?.coins)), unitsWithFortune: uwf, fortuneSum: uwf > 0 ? Math.max(0, num(m?.fortuneSum)) : 0 };
		}
		out.push({
			start, end, state, mayor: str(r.mayor), minister: str(r.minister), confirmedBy: str(r.confirmedBy),
			flask: r.flask === true, flaskSource: str(r.flaskSource) ?? 'manual',
			fortuneMin: typeof r.fortuneMin === 'number' ? r.fortuneMin : null, fortuneMax: typeof r.fortuneMax === 'number' ? r.fortuneMax : null,
			materials,
		});
	}
	return out.length ? out : null;
}

export interface MaterialResult {
	material: string;
	label: string;
	actualUnits: number;
	baselineUnits: number;
	fiestaBonusUnits: number;
	flaskBonusUnits: number;
	bonusUnits: number;
	actualCoins: number;
	baselineCoins: number;
	fiestaBonusCoins: number;
	flaskBonusCoins: number;
	bonusCoins: number;
	unitsWithoutFortune: number;
	/** Extra over baseline, as a fraction of baseline; null when there is no baseline. */
	increase: number | null;
}

export interface SessionResult {
	uuid: string;
	startedAt: number;
	endedAt: number;
	durationMs: number;
	status: SessionStatus;
	fiestaStart: number | null;
	fiestaEnd: number | null;
	fiestaMs: number;
	flaskMs: number;
	unknownMs: number;
	/** Active mining time inside Fiesta stretches (efficiency timeline); null when the timeline was not saved. */
	activeFiestaMs: number | null;
	activeFlaskMs: number | null;
	actualCoins: number;
	baselineCoins: number;
	fiestaBonusCoins: number;
	flaskBonusCoins: number;
	combinedBonusCoins: number;
	unitsWithoutFortune: number;
	fortuneCoverage: number | null;
	fortuneMin: number | null;
	fortuneMax: number | null;
	confirmedBy: string[];
	flaskSources: string[];
	confidence: Confidence;
	notes: string[];
	materials: MaterialResult[];
}

function overlap(a0: number, a1: number, b0: number, b1: number) {
	return Math.max(0, Math.min(a1, b1) - Math.max(a0, b0));
}

function emptyMat(material: string): MaterialResult {
	return {
		material, label: MATERIAL_INFO[material]?.label ?? material, actualUnits: 0, baselineUnits: 0, fiestaBonusUnits: 0, flaskBonusUnits: 0, bonusUnits: 0,
		actualCoins: 0, baselineCoins: 0, fiestaBonusCoins: 0, flaskBonusCoins: 0, bonusCoins: 0, unitsWithoutFortune: 0, increase: null,
	};
}

function addMat(into: MaterialResult, m: MaterialResult) {
	for (const k of ['actualUnits', 'baselineUnits', 'fiestaBonusUnits', 'flaskBonusUnits', 'bonusUnits', 'actualCoins', 'baselineCoins', 'fiestaBonusCoins', 'flaskBonusCoins', 'bonusCoins', 'unitsWithoutFortune'] as const)
		into[k] += m[k];
	into.increase = into.baselineUnits > 0 ? into.bonusUnits / into.baselineUnits : null;
}

export function confidenceOf(coverage: number | null): Confidence {
	if (coverage === null || coverage <= 0) return 'INSUFFICIENT';
	if (coverage >= 0.95) return 'HIGH';
	if (coverage >= 0.7) return 'MEDIUM';
	return 'LOW';
}

/** Works out one session from its raw intervals (and, if saved, its efficiency timeline). */
export function analyzeSession(
	s: { uuid: string; startedAt: number; endedAt: number; durationMs: number },
	intervals: RawInterval[],
	timeline: { activity: string; start: number; end: number }[] | null,
	materialFilter?: string,
): SessionResult {
	let fiestaMs = 0, flaskMs = 0, unknownMs = 0, notFiestaMs = 0;
	let fiestaStart: number | null = null, fiestaEnd: number | null = null;
	let activeFiesta = 0, activeFlask = 0;
	let fMin: number | null = null, fMax: number | null = null;
	const confirmedBy = new Set<string>(), flaskSources = new Set<string>();
	const mats = new Map<string, MaterialResult>();
	const mining = timeline?.filter((t) => t.activity === 'ACTIVE_MINING') ?? null;
	for (const iv of intervals) {
		const ms = iv.end - iv.start;
		if (iv.state === 'UNKNOWN') unknownMs += ms;
		if (iv.state === 'NOT_FIESTA') notFiestaMs += ms;
		if (iv.state !== 'FIESTA') continue;
		fiestaMs += ms;
		fiestaStart = fiestaStart === null ? iv.start : Math.min(fiestaStart, iv.start);
		fiestaEnd = fiestaEnd === null ? iv.end : Math.max(fiestaEnd, iv.end);
		if (iv.confirmedBy) confirmedBy.add(iv.confirmedBy);
		if (iv.flask) {
			flaskMs += ms;
			flaskSources.add(iv.flaskSource);
		}
		if (mining) {
			const a = mining.reduce((sum, t) => sum + overlap(iv.start, iv.end, t.start, t.end), 0);
			activeFiesta += a;
			if (iv.flask) activeFlask += a;
		}
		if (iv.fortuneMin !== null) fMin = fMin === null ? iv.fortuneMin : Math.min(fMin, iv.fortuneMin);
		if (iv.fortuneMax !== null) fMax = fMax === null ? iv.fortuneMax : Math.max(fMax, iv.fortuneMax);
		for (const [key, m] of Object.entries(iv.materials)) {
			if (materialFilter && key !== materialFilter) continue;
			const r = emptyMat(key);
			r.actualUnits = m.units;
			r.actualCoins = m.coins;
			r.unitsWithoutFortune = m.units - m.unitsWithFortune;
			if (m.unitsWithFortune > 0) {
				const sp = split(m.fortuneSum / m.unitsWithFortune, true, iv.flask);
				const price = m.coins / m.units;
				r.fiestaBonusUnits = m.unitsWithFortune * sp.fiesta;
				r.flaskBonusUnits = m.unitsWithFortune * sp.flask;
				r.bonusUnits = r.fiestaBonusUnits + r.flaskBonusUnits;
				r.fiestaBonusCoins = r.fiestaBonusUnits * price;
				r.flaskBonusCoins = r.flaskBonusUnits * price;
				r.bonusCoins = r.fiestaBonusCoins + r.flaskBonusCoins;
			}
			r.baselineUnits = r.actualUnits - r.bonusUnits;
			r.baselineCoins = r.actualCoins - r.bonusCoins;
			const into = mats.get(key) ?? emptyMat(key);
			addMat(into, r);
			mats.set(key, into);
		}
	}
	const materials = [...mats.values()].sort((a, b) => b.bonusCoins - a.bonusCoins);
	const sum = (k: keyof MaterialResult) => materials.reduce((t, m) => t + (m[k] as number), 0);
	const actualUnits = sum('actualUnits'), noFortune = sum('unitsWithoutFortune');
	const coverage = actualUnits > 0 ? (actualUnits - noFortune) / actualUnits : null;
	const status: SessionStatus = fiestaMs > 0 ? (unknownMs + notFiestaMs > 0 ? 'PARTIAL_FIESTA' : 'CONFIRMED_FIESTA') : unknownMs > 0 ? 'UNKNOWN' : 'NOT_FIESTA';
	const notes: string[] = [];
	if (noFortune > 0) notes.push(`${Math.round(noFortune).toLocaleString('en-US')} items were collected with no fresh Mining Fortune reading on the tab list, so no bonus is counted for them.`);
	if (flaskSources.has('manual')) notes.push('Flask time was marked by hand with /coaltracker fiesta flask on/off.');
	if (confirmedBy.has('user')) notes.push('The Fiesta was confirmed by hand (/coaltracker fiesta confirm), not read from the game.');
	if (status === 'PARTIAL_FIESTA') notes.push('Only the part of the session during the Fiesta is counted.');
	if (mining === null && fiestaMs > 0) notes.push('No efficiency timeline was saved, so active mining time inside the Fiesta is unavailable.');
	const fiestaBonusCoins = sum('fiestaBonusCoins'), flaskBonusCoins = sum('flaskBonusCoins'), actualCoins = sum('actualCoins');
	return {
		uuid: s.uuid, startedAt: s.startedAt, endedAt: s.endedAt, durationMs: s.durationMs, status, fiestaStart, fiestaEnd,
		fiestaMs, flaskMs, unknownMs, activeFiestaMs: mining ? activeFiesta : null, activeFlaskMs: mining ? activeFlask : null,
		actualCoins, baselineCoins: actualCoins - fiestaBonusCoins - flaskBonusCoins, fiestaBonusCoins, flaskBonusCoins,
		combinedBonusCoins: fiestaBonusCoins + flaskBonusCoins, unitsWithoutFortune: noFortune, fortuneCoverage: coverage,
		fortuneMin: fMin, fortuneMax: fMax, confirmedBy: [...confirmedBy], flaskSources: [...flaskSources],
		confidence: fiestaMs > 0 ? confidenceOf(coverage) : 'INSUFFICIENT', notes, materials,
	};
}

export interface FiestaFilter {
	from?: number;
	to?: number;
	/** Gaming PC (session source), app 1.11.0. */
	source?: string;
	/** SkyBlock profile id (app 1.16.0) and the legacy profile, which owns sessions without a tag. */
	profile?: string;
	legacyProfile?: string;
	material?: string;
	flask?: 'with' | 'without';
	confidence?: Confidence;
}

export interface FlaskSettings {
	enabled: boolean;
	flaskPrice: number;
	flaskHours: number;
}

/** Flask cost for an amount of flask time; null when price or duration is not set. */
export function flaskCost(flaskMs: number, s: FlaskSettings): number | null {
	if (!(s.flaskPrice > 0) || !(s.flaskHours > 0)) return null;
	return (flaskMs / 3_600_000 / s.flaskHours) * s.flaskPrice;
}

export class Fiesta {
	constructor(private db: DatabaseSync) {}

	private rows(filter: FiestaFilter) {
		const where: string[] = [];
		const args: (number | string)[] = [];
		if (filter.from !== undefined) {
			where.push('ended_at >= ?');
			args.push(filter.from);
		}
		if (filter.source) {
			where.push('source = ?');
			args.push(filter.source);
		}
		if (filter.profile) {
			where.push(filter.profile === filter.legacyProfile ? '(profile_id = ? OR profile_id IS NULL)' : 'profile_id = ?');
			args.push(filter.profile);
		}
		if (filter.to !== undefined) {
			where.push('started_at <= ?');
			args.push(filter.to);
		}
		return this.db
			.prepare(`SELECT uuid, started_at, ended_at, duration_ms, raw_json FROM sessions ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY started_at DESC`)
			.all(...args) as { uuid: string; started_at: number; ended_at: number; duration_ms: number; raw_json: string }[];
	}

	private analyze(r: { uuid: string; started_at: number; ended_at: number; duration_ms: number; raw_json: string }, material?: string) {
		let raw: any;
		try {
			raw = JSON.parse(r.raw_json);
		} catch {
			return { result: null, intervals: null };
		}
		const intervals = parseFiesta(raw?.fiesta);
		if (!intervals) return { result: null, intervals: null };
		const eff = raw?.efficiency;
		const timeline = eff?.timelineStored && Array.isArray(eff.timeline)
			? parseTimeline(eff.timeline).map((t) => ({ activity: t.activity, start: r.started_at + t.startOffsetMs, end: r.started_at + t.startOffsetMs + t.durationMs }))
			: null;
		return { result: analyzeSession({ uuid: r.uuid, startedAt: r.started_at, endedAt: r.ended_at, durationMs: r.duration_ms }, intervals, timeline, material), intervals };
	}

	overview(filter: FiestaFilter, settings: FlaskSettings) {
		const base = { enabled: settings.enabled, methodVersion: METHOD_VERSION, method: METHOD_TEXT, estimated: true };
		if (!settings.enabled) return { ...base, sessions: [], sessionsWithoutData: 0, sessionsOutsideFiesta: 0, unknownSessions: 0, totals: null, flask: null, materials: [] };
		const all = this.rows(filter);
		let withoutData = 0, outside = 0, unknown = 0;
		const sessions: SessionResult[] = [];
		for (const r of all) {
			const { result } = this.analyze(r, filter.material);
			if (!result) {
				withoutData++;
				continue;
			}
			if (result.status === 'NOT_FIESTA') {
				outside++;
				continue;
			}
			if (result.status === 'UNKNOWN') {
				unknown++;
				continue;
			}
			if (filter.flask === 'with' && result.flaskMs <= 0) continue;
			if (filter.flask === 'without' && result.flaskMs > 0) continue;
			if (filter.confidence && result.confidence !== filter.confidence) continue;
			sessions.push(result);
		}
		const sum = (k: keyof SessionResult) => sessions.reduce((t, s) => t + ((s[k] as number | null) ?? 0), 0);
		const activeKnown = sessions.length > 0 && sessions.every((s) => s.activeFiestaMs !== null);
		const fiestaMs = sum('fiestaMs'), flaskMs = sum('flaskMs');
		const activeFiestaMs = activeKnown ? sum('activeFiestaMs') : null;
		const activeFlaskMs = activeKnown ? sum('activeFlaskMs') : null;
		const combined = sum('combinedBonusCoins');
		const mats = new Map<string, MaterialResult>();
		for (const s of sessions) for (const m of s.materials) {
			const into = mats.get(m.material) ?? emptyMat(m.material);
			addMat(into, m);
			mats.set(m.material, into);
		}
		const grossFlask = sum('flaskBonusCoins');
		const cost = flaskCost(flaskMs, settings);
		return {
			...base,
			sessions,
			sessionsWithoutData: withoutData,
			sessionsOutsideFiesta: outside,
			unknownSessions: unknown,
			totals: {
				actualCoins: sum('actualCoins'),
				baselineCoins: sum('baselineCoins'),
				fiestaBonusCoins: sum('fiestaBonusCoins'),
				flaskBonusCoins: grossFlask,
				combinedBonusCoins: combined,
				fiestaMs,
				flaskMs,
				activeFiestaMs,
				activeFlaskMs,
				bonusPerActiveHour: activeFiestaMs ? combined / (activeFiestaMs / 3_600_000) : null,
				bonusPerFiestaHour: fiestaMs > 0 ? combined / (fiestaMs / 3_600_000) : null,
			},
			flask: {
				flaskMs,
				activeFlaskMs,
				grossBonusCoins: grossFlask,
				cost,
				netCoins: cost === null ? null : grossFlask - cost,
				bonusPerHour: flaskMs > 0 ? grossFlask / (flaskMs / 3_600_000) : null,
				costPerActiveHour: cost !== null && activeFlaskMs ? cost / (activeFlaskMs / 3_600_000) : null,
				roi: cost ? (grossFlask - cost) / cost : null,
				priceSet: settings.flaskPrice > 0,
				hoursSet: settings.flaskHours > 0,
			},
			materials: [...mats.values()].sort((a, b) => b.bonusCoins - a.bonusCoins),
		};
	}

	session(uuid: string, settings: FlaskSettings) {
		const r = this.db.prepare('SELECT uuid, started_at, ended_at, duration_ms, raw_json FROM sessions WHERE uuid = ?').get(uuid.toLowerCase()) as any;
		if (!r) return null;
		const { result, intervals } = this.analyze(r);
		if (!result || !intervals) return { uuid: r.uuid, available: false as const, reason: 'This session has no Mining Fiesta data (saved before mod 2.10.0).' };
		const cost = flaskCost(result.flaskMs, settings);
		return {
			available: true as const,
			methodVersion: METHOD_VERSION,
			method: METHOD_TEXT,
			...result,
			flaskCost: cost,
			flaskNetCoins: cost === null ? null : result.flaskBonusCoins - cost,
			intervals: intervals.map((iv) => ({
				start: iv.start, end: iv.end, state: iv.state, mayor: iv.mayor, minister: iv.minister, confirmedBy: iv.confirmedBy,
				flask: iv.flask, flaskSource: iv.flaskSource, fortuneMin: iv.fortuneMin, fortuneMax: iv.fortuneMax,
				units: Object.values(iv.materials).reduce((t, m) => t + m.units, 0),
				coins: Object.values(iv.materials).reduce((t, m) => t + m.coins, 0),
			})),
		};
	}
}
