import type { DatabaseSync } from 'node:sqlite';
import { STALE_IN_PROGRESS_MS } from '../import/schema.js';
import MATERIALS from '../materials.json' with { type: 'json' };
import { judge, type OddFacts } from './oddSessions.js';
import { addSessionProfiles, profileLabel, readProfiles, type ProfileDirectory } from '../profiles.js';

/**
 * All statistics shown by the website. Every number is calculated from the imported session
 * records; nothing is estimated or filled in here. Old sessions keep the coins stored in their
 * files (valued at collection time) and are never revalued at today's prices.
 */

export const MATERIAL_INFO: Record<string, { label: string; group: string; npcPerUnit: number }> = Object.fromEntries(
	(MATERIALS as { key: string; label: string; group: string; npcPerUnit: number }[]).map((m) => [m.key, m]),
);

function parseJson(t: unknown): Record<string, unknown> | null {
	if (typeof t !== 'string' || !t) return null;
	try {
		const v = JSON.parse(t);
		return v && typeof v === 'object' ? v : null;
	} catch {
		return null;
	}
}

export interface MaterialAmount {
	units: number;
	unitsEstimated: number;
	coins: number;
	npcValue: number | null;
	pricePerUnit: number | null;
	priceSource: string | null;
	inventory: number;
	sacks: number;
	stash: number;
}

export interface Session {
	uuid: string;
	/** The mod's own session id (its file's "id"), which session-flags.json names. */
	fileId: string;
	fileName: string;
	/** Idea DS3: why the session looks odd, or null (also set when marked fine). */
	odd: string | null;
	/** Idea DS3: true when it is left out of averages, rates and records now. */
	oddLeft: boolean;
	/** Which PC (session source) the file came from; null only before the first scan by app 1.11.0. */
	source: string | null;
	/** SkyBlock profile id (app 1.16.0): the file's tag, or the legacy profile for files saved before mod 2.21.0. */
	profileId: string;
	/** Activity (app 1.17.0): 'mining' for every session saved before mod 2.23.0. */
	activity: string;
	/** The activity's own part of the file (e.g. fishing catches), or null. */
	activityData: Record<string, unknown> | null;
	/** True when the profile came from the file, false when the session was assigned to the legacy profile. */
	profileTagged: boolean;
	formatVersion: number;
	status: 'completed' | 'in_progress' | 'interrupted';
	startedAt: number;
	endedAt: number;
	durationMs: number;
	activeMs: number;
	coins: number;
	expenses: number;
	profit: number;
	blocksMined: number | null;
	primaryArea: string | null;
	areas: string[];
	method: string;
	methodSource: string | null;
	route: string | null;
	priceMode: string | null;
	unresolvedStash: number;
	hasPriceSnapshot: boolean;
	modVersion: string | null;
	materials: Record<string, MaterialAmount>;
}

export interface Filter {
	from?: number;
	to?: number;
	area?: string;
	method?: string;
	material?: string;
	source?: string;
	/** SkyBlock profile id (app 1.16.0); sessions without a tag count as the legacy profile's. */
	profile?: string;
	/** Activity (app 1.17.0): 'mining', 'fishing'...; undefined = every activity. Sessions without one are mining. */
	activity?: string;
}

/** Sessions shorter than this (active mining time) are left out of per-hour rankings and records, so a 20-second session cannot top the charts. */
export const MIN_RATE_ACTIVE_MS = 5 * 60_000;

const HOUR = 3_600_000;
const DAY = 86_400_000;

export function perHour(amount: number, activeMs: number): number | null {
	return activeMs >= 10_000 ? amount / (activeMs / HOUR) : null;
}

export function totalUnits(s: Session): number {
	let t = 0;
	for (const m of Object.values(s.materials)) t += m.units;
	return t;
}

export interface Aggregate {
	sessions: number;
	activeMs: number;
	durationMs: number;
	coins: number;
	expenses: number;
	profit: number;
	profitPerHour: number | null;
	units: number;
	unitsPerHour: number | null;
	blocksMined: number;
	blocksActiveMs: number;
	blocksPerHour: number | null;
	sessionsWithoutBlocks: number;
	unresolvedStash: number;
	incompleteSessions: number;
	/** Idea DS3: sessions in the totals that are left out of the per-hour rates. */
	oddSessions: number;
}

/** Totals over sessions. If `material` is given, coins and units are that material's only. */
export function aggregate(list: Session[], material?: string): Aggregate {
	const a: Aggregate = {
		sessions: 0, activeMs: 0, durationMs: 0, coins: 0, expenses: 0, profit: 0, profitPerHour: null, units: 0, unitsPerHour: null,
		blocksMined: 0, blocksActiveMs: 0, blocksPerHour: null, sessionsWithoutBlocks: 0, unresolvedStash: 0, incompleteSessions: 0, oddSessions: 0,
	};
	// Idea DS3: rates use only the sessions that count; totals use every session.
	let rateMs = 0, rateProfit = 0, rateUnits = 0, rateBlocks = 0, rateBlocksMs = 0;
	for (const s of list) {
		a.sessions++;
		a.activeMs += s.activeMs;
		a.durationMs += s.durationMs;
		a.unresolvedStash += s.unresolvedStash;
		if (s.status !== 'completed') a.incompleteSessions++;
		if (material) {
			const m = s.materials[material];
			a.coins += m?.coins ?? 0;
			a.units += m?.units ?? 0;
		} else {
			a.coins += s.coins;
			a.expenses += s.expenses;
			a.units += totalUnits(s);
		}
		if (s.blocksMined === null) a.sessionsWithoutBlocks++;
		else {
			a.blocksMined += s.blocksMined;
			a.blocksActiveMs += s.activeMs;
		}
		if (s.oddLeft) {
			a.oddSessions++;
			continue;
		}
		rateMs += s.activeMs;
		const m = material ? s.materials[material] : undefined;
		rateProfit += material ? (m?.coins ?? 0) : s.coins - s.expenses;
		rateUnits += material ? (m?.units ?? 0) : totalUnits(s);
		if (s.blocksMined !== null) {
			rateBlocks += s.blocksMined;
			rateBlocksMs += s.activeMs;
		}
	}
	a.profit = a.coins - a.expenses;
	a.profitPerHour = perHour(rateProfit, rateMs);
	a.unitsPerHour = perHour(rateUnits, rateMs);
	a.blocksPerHour = rateBlocksMs > 0 ? perHour(rateBlocks, rateBlocksMs) : null;
	return a;
}

/** Local calendar day start (the server runs on the player's PC, so local time is the player's time). */
function dayStart(t: number): number {
	const d = new Date(t);
	d.setHours(0, 0, 0, 0);
	return d.getTime();
}

function weekStart(t: number): number {
	const d = new Date(dayStart(t));
	const dow = (d.getDay() + 6) % 7; // Monday first
	d.setDate(d.getDate() - dow);
	return d.getTime();
}

export interface SeriesPoint {
	t: number;
	label: string;
	sessions: number;
	profit: number;
	activeHours: number;
	units: number;
	profitPerHour: number | null;
	unitsPerHour: number | null;
}

/** Buckets sessions by local day, or by week when the range is longer than 120 days. */
export function series(list: Session[], material?: string, range?: { from?: number; to?: number }): { bucket: 'day' | 'week'; points: SeriesPoint[] } {
	if (list.length === 0) return { bucket: 'day', points: [] };
	const first = range?.from ?? Math.min(...list.map((s) => s.startedAt));
	const last = Math.min(range?.to ?? Date.now(), Math.max(Date.now(), ...list.map((s) => s.startedAt)));
	const bucket: 'day' | 'week' = last - first > 120 * DAY ? 'week' : 'day';
	const key = bucket === 'day' ? dayStart : weekStart;
	const groups = new Map<number, Session[]>();
	for (const s of list) {
		const k = key(s.startedAt);
		if (!groups.has(k)) groups.set(k, []);
		groups.get(k)!.push(s);
	}
	// Continuous axis: empty days show as zero, so gaps are visible, capped to keep charts readable.
	const points: SeriesPoint[] = [];
	const start = key(Math.max(first, last - 730 * DAY));
	for (let t = start; t <= last; ) {
		const g = groups.get(t) ?? [];
		const a = aggregate(g, material);
		const d = new Date(t);
		points.push({
			t,
			label: d.toLocaleDateString('en-US', { month: 'short', day: 'numeric' }),
			sessions: a.sessions,
			profit: a.profit,
			activeHours: a.activeMs / HOUR,
			units: a.units,
			profitPerHour: a.profitPerHour,
			unitsPerHour: a.unitsPerHour,
		});
		const n = new Date(t);
		n.setDate(n.getDate() + (bucket === 'day' ? 1 : 7));
		t = n.getTime();
	}
	return { bucket, points };
}

export class Analytics {
	private cache = new Map<string, unknown>();
	private version = 0;

	constructor(private db: DatabaseSync) {}

	/** Idea DS3: session ids marked fine in the mod, and the mod's on/off switch; set by the app. */
	fineIds: () => Set<string> = () => new Set();
	oddOn: () => boolean = () => true;

	/** Idea DS3: every odd session over all sessions (uuid to reason), whatever the filter. */
	oddFlags(): Map<string, string> {
		return this.cached('odd', () => {
			const facts: OddFacts[] = this.load({}).map((s) => ({
				id: s.uuid,
				group: s.activity === 'mining' ? 'mining/' + s.method : s.activity,
				startedAt: s.startedAt,
				endedAt: s.endedAt,
				activeMs: s.activeMs,
				coins: s.coins,
				negative: s.coins < 0 || s.activeMs < 0 || s.expenses < 0 || Object.values(s.materials).some((m) => m.units < 0),
				inProgress: s.status !== 'completed',
			}));
			return judge(facts);
		});
	}

	/** Profiles from the mod configs (app 1.16.0); set by the app, which knows the session sources. */
	profiles: () => ProfileDirectory = () => readProfiles([]);

	/** The configs' profiles plus any named only in session files. */
	profileDirectory(): ProfileDirectory {
		const now = Date.now();
		if (this.dirMemo && this.dirMemo.version === this.version && now - this.dirMemo.at < 5_000) return this.dirMemo.dir;
		const dir = this.profiles();
		addSessionProfiles(dir, this.db.prepare('SELECT DISTINCT profile_id, profile_name, profile_account FROM sessions WHERE profile_id IS NOT NULL').all() as any[]);
		this.dirMemo = { at: now, version: this.version, dir };
		return dir;
	}
	private dirMemo: { at: number; version: number; dir: ProfileDirectory } | null = null;

	/** Called after every import that changed something; drops cached results. */
	invalidate() {
		this.version++;
		this.cache.clear();
	}

	get dataVersion() {
		return this.version;
	}

	/** Caches a result for the current data version (and at most 30 s, so stale in-progress status is re-evaluated). */
	cached<T>(key: string, fn: () => T): T {
		const k = `${key}|${Math.floor(Date.now() / 30_000)}`;
		if (this.cache.has(k)) return this.cache.get(k) as T;
		const v = fn();
		if (this.cache.size > 500) this.cache.clear();
		this.cache.set(k, v);
		return v;
	}

	/** Every session matching the filter, oldest first. */
	sessions(f: Filter = {}): Session[] {
		return this.cached('sessions:' + JSON.stringify(f), () => {
			const list = this.load(f);
			const flags = this.oddFlags();
			const fine = this.fineIds();
			const on = this.oddOn();
			for (const s of list) {
				s.odd = flags.get(s.uuid) ?? null;
				s.oddLeft = on && s.odd !== null && !fine.has(s.fileId);
			}
			return list;
		});
	}

	private load(f: Filter): Session[] {
		const where: string[] = [];
		const args: (string | number)[] = [];
		if (f.from !== undefined) {
			where.push('s.started_at >= ?');
			args.push(f.from);
		}
		if (f.to !== undefined) {
			where.push('s.started_at < ?');
			args.push(f.to);
		}
		if (f.source) {
			where.push('s.source = ?');
			args.push(f.source);
		}
		const legacy = this.profileDirectory().legacyId;
		if (f.profile) {
			if (f.profile === legacy) where.push('(s.profile_id = ? OR s.profile_id IS NULL)');
			else where.push('s.profile_id = ?');
			args.push(f.profile);
		}
		if (f.activity) {
			if (f.activity === 'mining') where.push("(s.activity IS NULL OR s.activity = 'mining')");
			else {
				where.push('s.activity = ?');
				args.push(f.activity);
			}
		}
		if (f.method) {
			where.push('s.method = ?');
			args.push(f.method);
		}
		if (f.area) {
			where.push('(s.primary_area = ? OR EXISTS (SELECT 1 FROM session_areas a WHERE a.session_uuid = s.uuid AND a.area = ?))');
			args.push(f.area, f.area);
		}
		if (f.material) {
			where.push('EXISTS (SELECT 1 FROM session_materials m WHERE m.session_uuid = s.uuid AND m.material = ? AND m.units > 0)');
			args.push(f.material);
		}
		const rows = this.db
			.prepare(`SELECT * FROM sessions s ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY s.started_at ASC`)
			.all(...args) as any[];
		if (rows.length === 0) return [];
		const byUuid = new Map<string, Session>();
		const now = Date.now();
		const out: Session[] = rows.map((r) => {
			let status = r.status as Session['status'];
			if (status === 'in_progress' && now - r.ended_at > STALE_IN_PROGRESS_MS) status = 'interrupted';
			const s: Session = {
				uuid: r.uuid,
				fileId: r.file_id,
				fileName: r.file_name,
				odd: null,
				oddLeft: false,
				source: r.source ?? null,
				profileId: r.profile_id ?? legacy,
				profileTagged: !!r.profile_id,
				activity: r.activity ?? 'mining',
				activityData: parseJson(r.activity_data),
				formatVersion: r.format_version,
				status,
				startedAt: r.started_at,
				endedAt: r.ended_at,
				durationMs: r.duration_ms,
				activeMs: r.active_ms,
				coins: r.coins,
				expenses: r.expenses,
				profit: r.coins - r.expenses,
				blocksMined: r.blocks_mined,
				primaryArea: r.primary_area,
				areas: [],
				method: r.method,
				methodSource: r.method_source ?? null,
				route: r.route ?? null,
				priceMode: r.price_mode,
				unresolvedStash: r.unresolved_stash,
				hasPriceSnapshot: !!r.has_price_snapshot,
				modVersion: r.mod_version,
				materials: {},
			};
			byUuid.set(s.uuid, s);
			return s;
		});
		// Children for the matched sessions (read all and keep the matched ones: cheap at this scale).
		for (const m of this.db.prepare('SELECT * FROM session_materials').all() as any[]) {
			const s = byUuid.get(m.session_uuid);
			if (!s) continue;
			s.materials[m.material] = {
				units: m.units,
				unitsEstimated: m.units_estimated,
				coins: m.coins,
				npcValue: m.npc_value,
				pricePerUnit: m.price_per_unit,
				priceSource: m.price_source,
				inventory: m.inventory,
				sacks: m.sacks,
				stash: m.stash,
			};
		}
		for (const a of this.db.prepare('SELECT session_uuid, area FROM session_areas').all() as any[]) byUuid.get(a.session_uuid)?.areas.push(a.area);
		return out;
	}

	summary(s: Session) {
		const units = totalUnits(s);
		let top: string | null = null;
		for (const [k, m] of Object.entries(s.materials)) if (!top || m.coins > s.materials[top].coins) top = k;
		return {
			uuid: s.uuid,
			startedAt: s.startedAt,
			endedAt: s.endedAt,
			durationMs: s.durationMs,
			activeMs: s.activeMs,
			status: s.status,
			area: s.primaryArea ?? (s.areas.length ? s.areas.join(', ') : null),
			method: s.method,
			methodSource: s.methodSource,
			route: s.route,
			source: s.source,
			activity: s.activity,
			profileId: s.profileId,
			profile: profileLabel(this.profileDirectory(), s.profileId),
			coins: s.coins,
			profit: s.profit,
			profitPerHour: perHour(s.profit, s.activeMs),
			units,
			unitsPerHour: perHour(units, s.activeMs),
			blocksMined: s.blocksMined,
			blocksPerHour: s.blocksMined === null ? null : perHour(s.blocksMined, s.activeMs),
			topMaterial: top,
			materials: Object.fromEntries(Object.entries(s.materials).map(([k, m]) => [k, { units: m.units, coins: m.coins }])),
			unresolvedStash: s.unresolvedStash,
			odd: s.odd,
			oddLeft: s.oddLeft,
			xp: null,
		};
	}

	overview(f: Filter) {
		return this.cached('overview:' + JSON.stringify(f), () => {
			const list = this.sessions(f);
			const a = aggregate(list);
			const ranked = list.filter((s) => s.activeMs >= MIN_RATE_ACTIVE_MS && !s.oddLeft);
			const best = ranked.reduce<Session | null>((b, s) => (!b || perHour(s.profit, s.activeMs)! > perHour(b.profit, b.activeMs)! ? s : b), null);
			return {
				totals: a,
				bestProfitPerHour: best ? this.summary(best) : null,
				topMaterials: this.materialTotals(list),
				recent: list.slice(-6).reverse().map((s) => this.summary(s)),
				series: series(list, undefined, f),
				xp: { available: false, reason: 'Mining XP is not shown by the game at Mining 60, so the mod cannot record it.' },
			};
		});
	}

	/** Per-material totals over the sessions, sorted by coins. */
	materialTotals(list: Session[]) {
		const map = new Map<string, { units: number; unitsEstimated: number; coins: number; npcValue: number; npcUnits: number; inventory: number; sacks: number; stash: number; sessions: number; activeMs: number }>();
		for (const s of list) {
			for (const [k, m] of Object.entries(s.materials)) {
				const t = map.get(k) ?? { units: 0, unitsEstimated: 0, coins: 0, npcValue: 0, npcUnits: 0, inventory: 0, sacks: 0, stash: 0, sessions: 0, activeMs: 0 };
				t.units += m.units;
				t.unitsEstimated += m.unitsEstimated;
				t.coins += m.coins;
				if (m.npcValue !== null) {
					t.npcValue += m.npcValue;
					t.npcUnits += m.units;
				}
				t.inventory += m.inventory;
				t.sacks += m.sacks;
				t.stash += m.stash;
				t.sessions++;
				t.activeMs += s.activeMs;
				map.set(k, t);
			}
		}
		return [...map.entries()]
			.map(([material, t]) => ({
				material,
				label: MATERIAL_INFO[material]?.label ?? material,
				group: MATERIAL_INFO[material]?.group ?? 'Other',
				units: t.units,
				unitsConfirmed: t.units - t.unitsEstimated,
				unitsEstimated: t.unitsEstimated,
				coins: t.coins,
				avgPricePerUnit: t.units ? t.coins / t.units : null,
				// NPC value only for sessions that saved it (format 2); coverage says how much of the quantity that is.
				npcValue: t.npcUnits ? t.npcValue : null,
				npcCoverage: t.units ? t.npcUnits / t.units : 0,
				bySource: { inventory: t.inventory, sacks: t.sacks, stash: t.stash },
				sessions: t.sessions,
				perHour: perHour(t.units, t.activeMs),
				perSession: t.sessions ? t.units / t.sessions : null,
			}))
			.sort((x, y) => y.coins - x.coins || y.units - x.units);
	}

	private groupBy(list: Session[], key: (s: Session) => string, material?: string) {
		const groups = new Map<string, Session[]>();
		for (const s of list) {
			const k = key(s);
			if (!groups.has(k)) groups.set(k, []);
			groups.get(k)!.push(s);
		}
		return [...groups.entries()]
			.map(([name, g]) => ({ name, ...aggregate(g, material), rateSessions: g.filter((s) => s.activeMs >= MIN_RATE_ACTIVE_MS && !s.oddLeft).length }))
			.sort((x, y) => y.profit - x.profit);
	}

	private areaKey = (s: Session) => s.primaryArea ?? (s.areas.length === 1 ? s.areas[0] : s.areas.length ? 'Several areas' : 'Unknown');

	profit(f: Filter) {
		return this.cached('profit:' + JSON.stringify(f), () => {
			const list = this.sessions(f);
			const a = aggregate(list);
			const byProfit = list.filter((s) => !s.oddLeft).sort((x, y) => y.profit - x.profit);
			const snapshot = list.filter((s) => s.hasPriceSnapshot).length;
			return {
				totals: a,
				averagePerSession: a.sessions ? a.profit / a.sessions : null,
				best: byProfit[0] ? this.summary(byProfit[0]) : null,
				worst: byProfit.length > 1 ? this.summary(byProfit[byProfit.length - 1]) : null,
				byMaterial: this.materialTotals(list),
				byMethod: this.groupBy(list, (s) => s.method),
				byArea: this.groupBy(list, this.areaKey),
				series: series(list, undefined, f),
				valuation: {
					basis: 'Market value at collection time, as stored by the mod. Old sessions are never revalued at today\'s prices.',
					sessionsWithPriceSnapshot: snapshot,
					sessionsWithoutPriceSnapshot: list.length - snapshot,
					actualSales: 'Not recorded: the mod does not observe sales, and items are often sold long after the session.',
				},
			};
		});
	}

	collection(f: Filter & { focus?: string }) {
		return this.cached('collection:' + JSON.stringify(f), () => {
			const base = { ...f, material: undefined, focus: undefined };
			const list = this.sessions(base);
			const totals = this.materialTotals(list);
			const focus = f.focus ?? totals[0]?.material;
			const withFocus = focus ? list.filter((s) => s.materials[focus]) : [];
			const exactArea = withFocus.filter((s) => s.areas.length <= 1).length;
			return {
				materials: totals,
				focus: focus ?? null,
				focusSeries: focus ? series(withFocus, focus, f) : null,
				focusByArea: focus ? this.groupBy(withFocus, this.areaKey, focus) : [],
				focusByMethod: focus ? this.groupBy(withFocus, (s) => s.method, focus) : [],
				areaNote:
					withFocus.length - exactArea > 0
						? `${withFocus.length - exactArea} of ${withFocus.length} sessions visited several areas; their whole amount is credited to the area mined longest.`
						: null,
				unresolvedStash: aggregate(list).unresolvedStash,
				confidence:
					'Quantities are confirmed counts from inventory, sacks and Material Stash readings, already de-duplicated by the mod. Stash overflow that was never read from the View Stash menu is listed as unresolved, without a material.',
			};
		});
	}

	performance(f: Filter) {
		return this.cached('performance:' + JSON.stringify(f), () => {
			const list = this.sessions(f);
			const a = aggregate(list);
			const ranked = list.filter((s) => s.activeMs >= MIN_RATE_ACTIVE_MS && !s.oddLeft);
			const trend = ranked.map((s) => ({
				t: s.startedAt,
				uuid: s.uuid,
				profitPerHour: perHour(s.profit, s.activeMs),
				unitsPerHour: perHour(totalUnits(s), s.activeMs),
				blocksPerHour: s.blocksMined === null ? null : perHour(s.blocksMined, s.activeMs),
				uptime: s.durationMs > 0 ? s.activeMs / s.durationMs : null,
			}));
			const top = [...ranked].sort((x, y) => perHour(y.profit, y.activeMs)! - perHour(x.profit, x.activeMs)!).slice(0, 5);
			return {
				totals: a,
				averageActiveMs: a.sessions ? a.activeMs / a.sessions : null,
				averageDurationMs: a.sessions ? a.durationMs / a.sessions : null,
				uptime: a.durationMs > 0 ? a.activeMs / a.durationMs : null,
				trend,
				best: top.map((s) => this.summary(s)),
				byArea: this.groupBy(ranked, this.areaKey),
				byMethod: this.groupBy(ranked, (s) => s.method),
				minRateMinutes: MIN_RATE_ACTIVE_MS / 60_000,
				excludedShortSessions: list.length - ranked.length,
				notes: [
					a.sessionsWithoutBlocks > 0
						? `${a.sessionsWithoutBlocks} session(s) have no block count (saved before 2.4.0 or the block hook was inactive); blocks per hour uses only sessions that have one.`
						: null,
					'Mining XP per hour is not available (Mining 60 shows no XP).',
				].filter(Boolean),
			};
		});
	}

	session(uuid: string) {
		const row = this.db.prepare('SELECT uuid FROM sessions WHERE uuid = ?').get(uuid) as { uuid: string } | undefined;
		if (!row) return null;
		const s = this.sessions().find((x) => x.uuid === uuid)!;
		const raw = JSON.parse((this.db.prepare('SELECT raw_json FROM sessions WHERE uuid = ?').get(uuid) as { raw_json: string }).raw_json);
		const samples = Array.isArray(raw.samples)
			? raw.samples.map((p: any) => ({ activeMinutes: (p.t ?? 0) / 60_000, coins: p.coins ?? 0, units: p.units ? Object.values(p.units as Record<string, number>).reduce((x: number, y: number) => x + y, 0) : null }))
			: [];
		return {
			...this.summary(s),
			fileName: s.fileName,
			profileTagged: s.profileTagged,
			activityData: s.activityData,
			formatVersion: s.formatVersion,
			modVersion: s.modVersion,
			priceMode: s.priceMode,
			hasPriceSnapshot: s.hasPriceSnapshot,
			areas: s.areas,
			expenses: s.expenses,
			materialDetail: Object.entries(s.materials)
				.map(([k, m]) => ({ material: k, label: MATERIAL_INFO[k]?.label ?? k, ...m, perHour: perHour(m.units, s.activeMs) }))
				.sort((x, y) => y.coins - x.coins),
			samples,
			confidence: raw.confidence ?? null,
			blocksByType: raw.blocksByType ?? null,
		};
	}

	listSessions(f: Filter & { q?: string; sort?: string; order?: 'asc' | 'desc'; limit?: number; offset?: number; status?: string }) {
		let list = this.sessions({ from: f.from, to: f.to, area: f.area, method: f.method, material: f.material, source: f.source, profile: f.profile, activity: f.activity }).map((s) => this.summary(s));
		if (f.status) list = list.filter((s) => s.status === f.status);
		if (f.q) {
			const q = f.q.toLowerCase();
			list = list.filter(
				(s) =>
					(s.area ?? '').toLowerCase().includes(q) ||
					s.method.toLowerCase().includes(q) ||
					Object.keys(s.materials).some((k) => k.toLowerCase().includes(q) || (MATERIAL_INFO[k]?.label ?? '').toLowerCase().includes(q)),
			);
		}
		const keys: Record<string, (s: ReturnType<Analytics['summary']>) => number | string> = {
			date: (s) => s.startedAt,
			duration: (s) => s.activeMs,
			profit: (s) => s.profit,
			profitPerHour: (s) => s.profitPerHour ?? -Infinity,
			units: (s) => s.units,
			blocks: (s) => s.blocksMined ?? -1,
			area: (s) => s.area ?? '',
			method: (s) => s.method,
		};
		const k = keys[f.sort ?? 'date'] ?? keys.date;
		const dir = f.order === 'asc' ? 1 : -1;
		list.sort((x, y) => {
			const a = k(x), b = k(y);
			return (a < b ? -1 : a > b ? 1 : 0) * dir;
		});
		const total = list.length;
		const offset = Math.max(0, f.offset ?? 0);
		const limit = Math.min(500, Math.max(1, f.limit ?? 50));
		return { total, offset, limit, sessions: list.slice(offset, offset + limit) };
	}

	compareSessions(a: string, b: string) {
		const sa = this.session(a), sb = this.session(b);
		if (!sa || !sb) return null;
		const keys = new Set([...sa.materialDetail.map((m) => m.material), ...sb.materialDetail.map((m) => m.material)]);
		return {
			a: sa,
			b: sb,
			materials: [...keys].map((k) => {
				const ma = sa.materialDetail.find((m) => m.material === k);
				const mb = sb.materialDetail.find((m) => m.material === k);
				return { material: k, label: MATERIAL_INFO[k]?.label ?? k, a: ma ? { units: ma.units, coins: ma.coins, perHour: ma.perHour } : null, b: mb ? { units: mb.units, coins: mb.coins, perHour: mb.perHour } : null };
			}),
		};
	}

	compareRanges(a: Filter, b: Filter, material?: string) {
		return {
			material: material ?? null,
			a: { filter: a, ...aggregate(this.sessions({ ...a, material }), material) },
			b: { filter: b, ...aggregate(this.sessions({ ...b, material }), material) },
		};
	}

	compareGroups(by: 'area' | 'method' | 'material', f: Filter) {
		const list = this.sessions(f);
		if (by === 'material') return { by, groups: this.materialTotals(list) };
		return { by, groups: this.groupBy(list, by === 'area' ? this.areaKey : (s) => s.method, f.material) };
	}

	records() {
		return this.cached('records', () => {
			// Idea DS3: odd sessions set no records.
			const all = this.sessions().filter((s) => !s.oddLeft);
			const ranked = all.filter((s) => s.activeMs >= MIN_RATE_ACTIVE_MS);
			const max = (list: Session[], v: (s: Session) => number | null) => {
				let best: Session | null = null, bv = -Infinity;
				for (const s of list) {
					const x = v(s);
					if (x !== null && x > bv) {
						bv = x;
						best = s;
					}
				}
				return best ? { value: bv, session: this.summary(best) } : null;
			};
			const perMaterial = Object.keys(MATERIAL_INFO)
				.map((k) => ({ material: k, label: MATERIAL_INFO[k].label, record: max(all, (s) => s.materials[k]?.units ?? null) }))
				.filter((r) => r.record);
			return {
				highestProfitPerHour: max(ranked, (s) => perHour(s.profit, s.activeMs)),
				highestProfit: max(all, (s) => s.profit),
				mostCoal: max(all, (s) => s.materials.COAL?.units ?? null),
				mostHardStone: max(all, (s) => s.materials.HARD_STONE?.units ?? null),
				longestSession: max(all, (s) => s.activeMs),
				mostBlocks: max(all, (s) => s.blocksMined),
				perMaterial,
				minRateMinutes: MIN_RATE_ACTIVE_MS / 60_000,
			};
		});
	}

	meta() {
		const areas = this.db.prepare('SELECT DISTINCT area FROM session_areas ORDER BY area').all() as { area: string }[];
		const methods = this.db.prepare('SELECT DISTINCT method FROM sessions ORDER BY method').all() as { method: string }[];
		const mats = this.db.prepare('SELECT DISTINCT material FROM session_materials').all() as { material: string }[];
		const sources = this.db.prepare('SELECT DISTINCT source FROM sessions WHERE source IS NOT NULL ORDER BY source').all() as { source: string }[];
		const dir = this.profileDirectory();
		const counts = new Map<string, number>();
		for (const r of this.db.prepare('SELECT profile_id, COUNT(*) AS n FROM sessions GROUP BY profile_id').all() as { profile_id: string | null; n: number }[]) {
			const id = r.profile_id ?? dir.legacyId;
			counts.set(id, (counts.get(id) ?? 0) + r.n);
		}
		const range = this.db.prepare('SELECT MIN(started_at) AS first, MAX(started_at) AS last, COUNT(*) AS n FROM sessions').get() as any;
		const activities = (this.db.prepare("SELECT COALESCE(activity, 'mining') AS a, COUNT(*) AS n FROM sessions GROUP BY 1 ORDER BY 1").all() as { a: string; n: number }[])
			.map((r) => ({ id: r.a, label: r.a.charAt(0).toUpperCase() + r.a.slice(1), sessions: r.n }));
		if (!activities.some((a) => a.id === 'mining')) activities.unshift({ id: 'mining', label: 'Mining', sessions: 0 });
		return {
			activities,
			areas: areas.map((a) => a.area),
			methods: methods.map((m) => m.method),
			sources: sources.map((r) => r.source),
			profiles: [...dir.profiles.values()]
				.map((p) => ({ id: p.id, label: profileLabel(dir, p.id), coop: p.coop, sessions: counts.get(p.id) ?? 0, legacy: p.id === dir.legacyId, current: p.id === dir.currentId }))
				.sort((a, b) => b.sessions - a.sessions || a.label.localeCompare(b.label)),
			legacyProfileId: dir.legacyId,
			currentProfileId: dir.currentId,
			materials: mats.map((m) => ({ key: m.material, label: MATERIAL_INFO[m.material]?.label ?? m.material })).sort((a, b) => a.label.localeCompare(b.label)),
			allMaterials: Object.entries(MATERIAL_INFO).map(([key, m]) => ({ key, label: m.label })),
			firstSessionAt: range.first,
			lastSessionAt: range.last,
			sessionCount: range.n,
		};
	}
}
