import { GROUPS, type MiningMethod, methodOfMaterial } from '../import/miningMethod.js';
import fs from 'node:fs';
import path from 'node:path';
import type { DatabaseSync } from 'node:sqlite';
import { isOldDefaultSessionsDir } from '../config.js';
import { type Source, type SourceSetting, newestFile, validateSources } from '../sources.js';
import { aggregate, MATERIAL_INFO, type Analytics, type Session } from './analytics.js';
import { profileSlot } from '../profiles.js';
import { CATALOG } from '../collectionCatalog.js';
import { SKILLS } from './goalsAll.js';

/**
 * Which profile the collection, goal and lifetime readers use (app 1.16.0). {@code id} null = the
 * default: the profile the mod is on now (else the legacy one) for per-profile files, all profiles
 * for session totals. {@code legacyId} owns untagged sessions and the old top level of the files.
 */
export interface ProfileScope {
	id: string | null;
	fileProfile: string;
	legacyId: string;
}

/** Settings shown on the Settings page, with their defaults. Stored in the `settings` table. */
export const DEFAULT_SETTINGS = {
	sessionsDir: '',
	/** One entry per gaming PC when the app runs on a server (app 1.11.0). Empty = just `sessionsDir`. */
	sources: [] as SourceSetting[],
	autoImport: true,
	refreshSeconds: 30,
	currency: 'short' as 'short' | 'full',
	defaultRange: 'all' as 'all' | 'today' | '7d' | '30d' | '90d',
	chartStyle: 'pie' as 'pie' | 'bar',
	/** Collection goals count the co-op's exact total ("coop") or the player's own rounded share ("mine"). */
	collectionBasis: 'mine' as 'coop' | 'mine',
	/** Mining Fiesta Profit Analyzer on or off. */
	fiestaEnabled: true,
	/** Coins paid per Fiesta Flask; 0 = not set. */
	flaskPrice: 0,
	/** How many hours one Fiesta Flask lasts; 0 = not set. */
	flaskHours: 0,
};
export type Settings = typeof DEFAULT_SETTINGS;

export function readSettings(db: DatabaseSync, defaultDir: string): Settings {
	const s: Settings = { ...DEFAULT_SETTINGS, sessionsDir: defaultDir };
	for (const r of db.prepare('SELECT key, value FROM settings').all() as { key: string; value: string }[]) {
		if (r.key in s) {
			try {
				(s as any)[r.key] = JSON.parse(r.value);
			} catch {
				// ignore a corrupt value, keep the default
			}
		}
	}
	// A folder saved back when TEST was the built-in default follows the new default instead.
	if (!s.sessionsDir || isOldDefaultSessionsDir(s.sessionsDir)) s.sessionsDir = defaultDir;
	return s;
}

export function writeSettings(db: DatabaseSync, patch: Partial<Settings>): string[] {
	const errors: string[] = [];
	const ok: Partial<Record<keyof Settings, unknown>> = {};
	if (patch.sessionsDir !== undefined) {
		if (typeof patch.sessionsDir !== 'string' || !path.isAbsolute(patch.sessionsDir)) errors.push('Session folder must be a full path');
		else ok.sessionsDir = patch.sessionsDir;
	}
	if (patch.sources !== undefined) {
		const errs = validateSources(patch.sources);
		if (errs.length) errors.push(...errs);
		else ok.sources = (patch.sources as SourceSetting[]).map((s) => ({ label: s.label.trim(), dir: s.dir.trim() }));
	}
	if (patch.autoImport !== undefined) ok.autoImport = !!patch.autoImport;
	if (patch.refreshSeconds !== undefined) {
		const n = Number(patch.refreshSeconds);
		if (!Number.isInteger(n) || n < 5 || n > 3600) errors.push('Refresh interval must be 5 to 3600 seconds');
		else ok.refreshSeconds = n;
	}
	if (patch.currency !== undefined) {
		if (!['short', 'full'].includes(patch.currency)) errors.push('Unknown currency format');
		else ok.currency = patch.currency;
	}
	if (patch.defaultRange !== undefined) {
		if (!['all', 'today', '7d', '30d', '90d'].includes(patch.defaultRange)) errors.push('Unknown default range');
		else ok.defaultRange = patch.defaultRange;
	}
	if (patch.chartStyle !== undefined) {
		if (!['pie', 'bar'].includes(patch.chartStyle)) errors.push('Unknown chart style');
		else ok.chartStyle = patch.chartStyle;
	}
	if (patch.collectionBasis !== undefined) {
		if (!['coop', 'mine'].includes(patch.collectionBasis)) errors.push('Unknown collection basis');
		else ok.collectionBasis = patch.collectionBasis;
	}
	if (patch.fiestaEnabled !== undefined) ok.fiestaEnabled = !!patch.fiestaEnabled;
	for (const k of ['flaskPrice', 'flaskHours'] as const) {
		if (patch[k] === undefined) continue;
		const n = Number(patch[k]);
		if (!Number.isFinite(n) || n < 0 || n > 1e12) errors.push(k === 'flaskPrice' ? 'Flask price must be 0 or more' : 'Flask duration must be 0 or more hours');
		else ok[k] = n;
	}
	if (errors.length) return errors;
	const st = db.prepare('INSERT INTO settings (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value');
	for (const [k, v] of Object.entries(ok)) st.run(k, JSON.stringify(v));
	return [];
}

// ---------- goals ----------

export interface GoalInput {
	kind: 'collection' | 'units' | 'profit' | 'hours';
	material?: string | null;
	target: number;
	since?: number | null;
	label?: string | null;
}

export function validateGoal(g: GoalInput): string | null {
	if (!['collection', 'units', 'profit', 'hours'].includes(g.kind)) return 'Goal type must be collection, units, profit or hours';
	if (g.kind === 'collection' && (!g.material || !COLLECTIONS[g.material])) return 'Pick a collection';
	if (g.kind === 'units' && (!g.material || !MATERIAL_INFO[g.material])) return 'Pick a material for a collection goal';
	if (!(Number(g.target) > 0)) return 'Target must be more than 0';
	return null;
}

// ---------- Hypixel collection totals (read by the mod from the collection menus) ----------

/** Hypixel collections the session tracker feeds, by Hypixel's collection id (mod 3.16.0: Lapis is INK_SACK:4). */
const TRACKED: Record<string, { name: string; materials: string[] }> = {
	COAL: { name: 'Coal', materials: ['COAL'] },
	HARD_STONE: { name: 'Hard Stone', materials: ['HARD_STONE'] },
	MITHRIL_ORE: { name: 'Mithril', materials: ['MITHRIL'] },
	TITANIUM_ORE: { name: 'Titanium', materials: ['TITANIUM'] },
	GEMSTONE_COLLECTION: { name: 'Gemstone', materials: ['RUBY', 'AMBER', 'SAPPHIRE', 'JADE', 'AMETHYST', 'TOPAZ', 'JASPER', 'OPAL', 'AQUAMARINE', 'CITRINE', 'ONYX', 'PERIDOT'] },
	GLACITE: { name: 'Glacite', materials: ['GLACITE'] },
	TUNGSTEN: { name: 'Tungsten', materials: ['TUNGSTEN'] },
	UMBER: { name: 'Umber', materials: ['UMBER'] },
	IRON_INGOT: { name: 'Iron Ingot', materials: ['IRON'] },
	GOLD_INGOT: { name: 'Gold Ingot', materials: ['GOLD'] },
	REDSTONE: { name: 'Redstone', materials: ['REDSTONE'] },
	'INK_SACK:4': { name: 'Lapis Lazuli', materials: ['LAPIS'] },
	DIAMOND: { name: 'Diamond', materials: ['DIAMOND'] },
	EMERALD: { name: 'Emerald', materials: ['EMERALD'] },
	QUARTZ: { name: 'Nether Quartz', materials: ['QUARTZ'] },
	COBBLESTONE: { name: 'Cobblestone', materials: ['COBBLESTONE'] },
	OBSIDIAN: { name: 'Obsidian', materials: ['OBSIDIAN'] },
	SULPHUR_ORE: { name: 'Sulphur', materials: ['SULPHUR'] },
	COPPER_INGOT: { name: 'Copper Ingot', materials: ['COPPER'] },
	// Mining drops tracked since mod 3.48.0; the mod's pickup counter stopped counting them then.
	GLOWSTONE_DUST: { name: 'Glowstone Dust', materials: ['GLOWSTONE'] },
	ENDER_STONE: { name: 'End Stone', materials: ['END_STONE'] },
	NETHERRACK: { name: 'Netherrack', materials: ['NETHERRACK'] },
	MYCEL: { name: 'Mycelium', materials: ['MYCELIUM'] },
	SAND: { name: 'Sand', materials: ['SAND'] },
	'SAND:1': { name: 'Red Sand', materials: ['RED_SAND'] },
	ICE: { name: 'Ice', materials: ['ICE'] },
	GRAVEL: { name: 'Gravel', materials: ['GRAVEL'] },
};

/**
 * Every Hypixel collection (mod 3.16.0). Collections with no tracked materials are counted by the mod's
 * pickup counter (collections.json "counter") instead of from sessions.
 */
export const COLLECTIONS: Record<string, { name: string; materials: string[]; category: string; tiers: number[]; counted: boolean }> = (() => {
	const out: Record<string, { name: string; materials: string[]; category: string; tiers: number[]; counted: boolean }> = {};
	for (const [id, c] of Object.entries(CATALOG)) {
		const t = TRACKED[id];
		out[id] = { name: c.name, materials: t?.materials ?? [], category: c.category, tiers: c.tiers, counted: !t && id !== 'GEMSTONE_COLLECTION' };
	}
	for (const [id, t] of Object.entries(TRACKED)) if (!out[id]) out[id] = { ...t, category: 'Mining', tiers: [], counted: false };
	return out;
})();

/** Older mod versions saved Lapis under the menu item's id. */
const LEGACY_KEYS: Record<string, string> = { 'INK_SACK:4': 'INK_SACK' };

/** Per day of collecting: per hour (last 10 days that collected it) and per day (last 14 calendar days), like the mod. */
export function counterRate(entry: any, now: number): { perHour: number; perDay: number; days: number } {
	const days: Record<string, [number, number]> = entry?.days ?? {};
	const keys = Object.keys(days).sort();
	if (keys.length === 0) return { perHour: 0, perDay: 0, days: 0 };
	let units = 0, ms = 0, n = 0;
	for (const k of [...keys].reverse()) {
		if (n >= 10) break;
		const [u, m] = days[k];
		if (!(u > 0)) continue;
		units += u;
		ms += m ?? 0;
		n++;
	}
	const day = (t: number) => { const d = new Date(t); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`; };
	const today = day(now);
	const fromWindow = day(now - 13 * DAY_MS);
	const from = keys[0] > fromWindow ? keys[0] : fromWindow;
	let inWindow = 0;
	for (const k of keys) if (k >= from && k <= today) inWindow += days[k][0];
	const dayCount = Math.max(1, Math.round((Date.parse(today) - Date.parse(from)) / DAY_MS) + 1);
	return { perHour: ms >= 60_000 ? units / (ms / HOUR_MS) : 0, perDay: inWindow / dayCount, days: n };
}

export function collectionsFile(sessionsDir: string) {
	return path.join(path.dirname(sessionsDir), 'collections.json');
}

export interface CollectionStatus {
	id: string;
	name: string;
	read: boolean;
	readAt: number | null;
	/** Exact co-op total at the last reading. */
	coopTotal: number | null;
	/** The player's own share at the last reading, as Hypixel rounds it. */
	yourShare: number | null;
	player: string | null;
	/** Tracked gains since the reading (yours only; not confirmed by Hypixel until the menu is opened again). */
	sinceReading: number;
	/** Reading plus tracked gains, for the chosen basis. */
	current: number | null;
	basis: 'coop' | 'mine';
	/** Mod 3.16.0: skill, Hypixel tier now and next tier amount. */
	category?: string;
	tier?: number;
	nextTier?: number | null;
	/** From a skill's overview menu: only a rounded share (open the item's own menu for the exact number). */
	approx?: boolean;
	/** Counted by the mod's pickup counter, not from sessions. */
	counted?: boolean;
	rate?: { perHour: number; perDay: number; days: number } | null;
}

/**
 * Current collection per Hypixel collection: the last menu reading plus what the tracker counted
 * afterwards. The part of a session counted before the reading is subtracted, so nothing is added twice.
 */
export function collectionStatus(sessionsDir: string, analytics: Analytics, basis: 'coop' | 'mine', scope?: ProfileScope): CollectionStatus[] {
	let root: any = {};
	try {
		root = JSON.parse(fs.readFileSync(collectionsFile(sessionsDir), 'utf8'));
	} catch {
		root = {};
	}
	// Mod 2.21.0 keeps each profile's readings apart; only that profile's sessions count after them.
	const file: any = (scope ? profileSlot(root, scope.fileProfile, scope.legacyId) : root) ?? {};
	const player: string | null = file.player ?? null;
	const sessions = analytics.sessions(scope ? { profile: scope.fileProfile } : {});
	const now = Date.now();
	const legacy = (id: string) => {
		const k = LEGACY_KEYS[id];
		const e = k ? file.collections?.[k] : null;
		return e && e.name === COLLECTIONS[id]?.name ? e : null;
	};
	// Every tracked collection (as before) and every other collection once it has been read.
	const ids = Object.keys(COLLECTIONS).filter((id) => !COLLECTIONS[id].counted || file.collections?.[id]?.latest);
	return ids.map((id) => {
		const c = COLLECTIONS[id];
		const latest = (file.collections?.[id] ?? legacy(id))?.latest;
		const extra = { category: c.category, counted: c.counted };
		if (!latest || typeof latest.total !== 'number') {
			return { id, name: c.name, read: false, readAt: null, coopTotal: null, yourShare: null, player, sinceReading: 0, current: null, basis, ...extra };
		}
		const readAt = Date.parse(latest.readAt);
		let since = 0;
		const counter = c.counted ? file.counter?.[id] : null;
		if (c.counted) since = Math.max(0, (counter?.units ?? 0) - (latest.counterAt ?? 0));
		else for (const s of sessions) {
			let units = 0;
			for (const k of c.materials) units += s.materials[k]?.units ?? 0;
			if (s.uuid === latest.sessionUuid) since += Math.max(0, units - (latest.sessionUnits ?? 0));
			else if (s.startedAt > readAt) since += units;
		}
		// Hypixel shows each member's share rounded (253.6M). The exact total minus the other members'
		// (much smaller) rounded shares gives the player's own number far more precisely.
		let yourShare: number | null = typeof latest.yourShare === 'number' ? latest.yourShare : null;
		const shares: Record<string, number> = latest.shares ?? {};
		if (player && player in shares) {
			let others = 0;
			for (const [name, v] of Object.entries(shares)) if (name !== player) others += v;
			yourShare = Math.max(0, Math.round(latest.total - others));
		}
		const base = basis === 'mine' ? yourShare : latest.total;
		const current = base === null ? null : base + since;
		const tier = current === null ? 0 : c.tiers.filter((t) => current >= t).length;
		const nextTier = current === null ? null : c.tiers.find((t) => current < t) ?? null;
		return {
			id, name: c.name, read: true, readAt, coopTotal: latest.approx ? null : latest.total, yourShare, player, sinceReading: since, current, basis,
			...extra, tier, nextTier, approx: !!latest.approx, rate: c.counted ? counterRate(counter, now) : null,
		};
	});
}

/** Time-to-goal settings (Tige's choice of 2026-11-16, matching the mod 2.11.0). */
export const RATE_SESSIONS = 10;
export const MIN_RATE_SESSION_MS = 60_000;
export const DAY_WINDOW_DAYS = 14;
const HOUR_MS = 3_600_000;
const DAY_MS = 86_400_000;

/** Average per active hour over the last RATE_SESSIONS sessions that collected some of it. */
export function recentRate(sessions: Session[], amountOf: (s: Session) => number): { perHour: number; sessions: number } | null {
	const used = sessions
		.filter((s) => s.activeMs >= MIN_RATE_SESSION_MS && !s.oddLeft && amountOf(s) > 0)
		.sort((a, b) => b.startedAt - a.startedAt)
		.slice(0, RATE_SESSIONS);
	let total = 0;
	let ms = 0;
	for (const s of used) {
		total += amountOf(s);
		ms += s.activeMs;
	}
	return ms > 0 ? { perHour: total / (ms / HOUR_MS), sessions: used.length } : null;
}

/**
 * Rate from sessions of one mining method only (Tige, 2026-11-20), falling back to every session when
 * none of that method collected it. Item and collection goals use the item's method; profit goals use
 * the method of the latest session, like the mod uses the live one.
 */
export function methodRate(sessions: Session[], method: string | null, amountOf: (s: Session) => number) {
	if (method && GROUPS.includes(method as MiningMethod)) {
		const r = recentRate(sessions.filter((s) => s.method === method), amountOf);
		if (r) return { ...r, method };
	}
	const r = recentRate(sessions, amountOf);
	return r ? { ...r, method: null } : null;
}

/** Hours of mining per calendar day over the last DAY_WINDOW_DAYS days (fewer days when the history is younger). */
export function hoursPerDay(sessions: Session[], now: number): number {
	if (sessions.length === 0) return 0;
	const from = now - DAY_WINDOW_DAYS * DAY_MS;
	let first = Infinity;
	let ms = 0;
	for (const s of sessions) {
		if (s.startedAt > 0) first = Math.min(first, s.startedAt);
		if (s.startedAt >= from) ms += s.activeMs;
	}
	if (ms <= 0 || !Number.isFinite(first)) return 0;
	const days = Math.max(1, Math.min(DAY_WINDOW_DAYS, (now - first) / DAY_MS));
	return ms / HOUR_MS / days;
}

/** Hours of mining left, the rough date, and what they are based on. */
function eta(remaining: number | null, rate: { perHour: number; sessions: number; method?: string | null } | null, perDay: number, now: number) {
	const hoursToGo = remaining === null ? null : remaining === 0 ? 0 : rate && rate.perHour > 0 ? remaining / rate.perHour : null;
	const etaDate = hoursToGo && perDay > 0 ? now + (hoursToGo / perDay) * DAY_MS : null;
	return { hoursToGo, etaDate, rate, hoursPerDay: perDay };
}

export function listGoals(db: DatabaseSync | null, analytics: Analytics, sessionsDir = '', basis: 'coop' | 'mine' = 'coop', now = Date.now(), scope?: ProfileScope, rowsIn?: any[]) {
	// App 1.28.0: rowsIn lets in-game collection goals use the same maths as website goals.
	const rows = rowsIn ?? (db!.prepare('SELECT * FROM goals ORDER BY id').all() as any[]);
	const cols = rows.some((g) => g.kind === 'collection') ? collectionStatus(sessionsDir, analytics, basis, scope) : [];
	const pf = scope?.id ? { profile: scope.id } : {};
	const everything = analytics.sessions(pf);
	const perDay = hoursPerDay(everything, now);
	const units = (s: Session, keys: string[]) => keys.reduce((t, k) => t + (s.materials[k]?.units ?? 0), 0);
	return rows.map((g) => {
		if (g.kind === 'collection') {
			const c = cols.find((x) => x.id === g.material);
			const keys = COLLECTIONS[g.material]?.materials ?? [];
			const current = c?.current ?? null;
			const remaining = current === null ? null : Math.max(0, g.target - current);
			const out: any = {
				id: g.id,
				kind: g.kind,
				material: g.material,
				materialLabel: COLLECTIONS[g.material]?.name ?? g.material,
				target: g.target,
				since: null,
				label: g.label,
				current,
				progress: current === null ? 0 : Math.min(1, current / g.target),
				reached: current !== null && current >= g.target,
				...eta(remaining, methodRate(everything, keys.length ? methodOfMaterial(keys[0]) : null, (s) => units(s, keys)), perDay, now),
				collection: c ?? null,
			};
			if (COLLECTIONS[g.material]?.counted) {
				// Mod 3.16.0: hours of collecting from the pickup counter, date from its per day average.
				const r = c?.rate ?? null;
				out.hoursToGo = remaining === null ? null : remaining === 0 ? 0 : r && r.perHour > 0 ? remaining / r.perHour : null;
				out.etaDate = remaining && r && r.perDay > 0 ? now + (remaining / r.perDay) * DAY_MS : null;
				out.rate = r ? { perHour: r.perHour, sessions: 0, days: r.days, perDay: r.perDay } : null;
				out.hoursPerDay = r && r.perHour > 0 ? r.perDay / r.perHour : 0;
			}
			return out;
		}
		const list = analytics.sessions(g.since ? { ...pf, from: g.since } : pf);
		const a = aggregate(list, g.kind === 'units' ? g.material : undefined);
		const current = g.kind === 'units' ? a.units : g.kind === 'profit' ? a.profit : a.activeMs / 3_600_000;
		const remaining = Math.max(0, g.target - current);
		const latest = everything.reduce<Session | null>((a, b) => (!a || b.startedAt > a.startedAt ? b : a), null);
		const rate = g.kind === 'units' ? methodRate(everything, methodOfMaterial(g.material), (s) => units(s, [g.material]))
			: g.kind === 'profit' ? methodRate(everything, latest?.method ?? null, (s) => s.profit)
			: { perHour: 1, sessions: 0 }; // an hours goal: one hour of mining per hour
		return {
			id: g.id,
			kind: g.kind,
			material: g.material,
			materialLabel: g.material ? MATERIAL_INFO[g.material]?.label ?? g.material : null,
			target: g.target,
			since: g.since,
			label: g.label,
			current,
			progress: Math.min(1, current / g.target),
			reached: current >= g.target,
			// Hours of mining still needed at the recent average rate (null when there is no rate yet).
			...eta(remaining, rate, perDay, now),
		};
	});
}

// ---------- files next to the session folder (read only) ----------

/** The mod's own goals from `config/coaltracker.json`, read only. */
export function readModGoals(sessionsDir: string, profileId?: string | null, legacyId?: string) {
	try {
		const cfg = JSON.parse(fs.readFileSync(path.join(path.dirname(path.dirname(sessionsDir)), 'coaltracker.json'), 'utf8'));
		// Mod 2.21.0: "goals" are the goals of "goalsProfile" (unset = the legacy profile); the
		// other profiles' goals are under "profileGoals".
		const owner = typeof cfg.goalsProfile === 'string' ? cfg.goalsProfile : typeof cfg.legacyProfileId === 'string' ? cfg.legacyProfileId : legacyId;
		const list = !profileId || profileId === owner || !owner ? cfg.goals : cfg.profileGoals?.[profileId];
		if (!Array.isArray(list)) return [];
		return list.filter((g: any) => g && typeof g.what === 'string').map((g: any) => ({
			what: g.what,
			label: g.what === 'COINS' ? 'Coins'
				: g.what === 'COLEWEIGHT' ? 'Coleweight'
				: g.what.startsWith('SKILL:') ? `${SKILLS[g.what.slice(6)]?.label ?? g.what.slice(6)} XP`
				: g.what.startsWith('COLLECTION:') ? `${COLLECTIONS[g.what.slice(11)]?.name ?? g.what.slice(11)} collection`
				: MATERIAL_INFO[g.what]?.label ?? g.what,
			target: g.target,
			// Mod 3.29.0 adds skill goals ("SKILL:FARMING", target = total XP).
			scope: g.what.startsWith('COLLECTION:') ? 'collection' : g.what.startsWith('SKILL:') ? 'skill' : g.what === 'COLEWEIGHT' ? 'coleweight' : g.lifetime ? 'lifetime' : 'session',
			pinned: !!g.pinned,
			reached: !!g.reached,
		}));
	} catch {
		return [];
	}
}

/** The mod's lifetime counter file, shown separately and never mixed into session statistics. */
export function readLifetimeFile(sessionsDir: string, profileId?: string | null, legacyId?: string) {
	const file = path.join(path.dirname(path.dirname(path.dirname(sessionsDir))), 'coaltracker-lifetime.json');
	try {
		const top = JSON.parse(fs.readFileSync(file, 'utf8'));
		// Mod 2.21.0 adds "byProfile" beside the all-profile totals. Before a PC runs it, everything
		// in its file is the legacy profile's (Tige: old data is Grapes).
		const by = top.byProfile && typeof top.byProfile === 'object' ? top.byProfile : {};
		const raw = !profileId ? top : by[profileId] ?? (profileId === legacyId ? top : { units: {}, coins: 0, activeMs: 0 });
		const units = Object.entries((raw.units ?? {}) as Record<string, number>)
			.filter(([, v]) => v > 0)
			.map(([k, v]) => ({ material: k, label: MATERIAL_INFO[k]?.label ?? k, units: v }))
			.sort((a, b) => b.units - a.units);
		return {
			found: true,
			file,
			coins: raw.coins ?? 0,
			activeMs: raw.activeMs ?? 0,
			createdAt: top.createdAt ?? null,
			units,
			note: 'Running totals kept by the mod since it was installed. Totals from before 1.3.2 include double-counted sack gains, and stash overflow was not counted before 1.5.0, so these do not match the session history.',
		};
	} catch {
		return { found: false, file };
	}
}

// ---------- backup, restore, rebuild, export ----------

export function backupDir(dataDir: string) {
	const d = path.join(dataDir, 'backups');
	fs.mkdirSync(d, { recursive: true });
	return d;
}

function stamp() {
	const d = new Date();
	const p = (n: number) => String(n).padStart(2, '0');
	return `${d.getFullYear()}${p(d.getMonth() + 1)}${p(d.getDate())}-${p(d.getHours())}${p(d.getMinutes())}${p(d.getSeconds())}`;
}

/** Consistent copy of the live database (VACUUM INTO works while the database is open). */
export function backupDatabase(db: DatabaseSync, dataDir: string, reason = 'manual'): string {
	let file = path.join(backupDir(dataDir), `analytics-${stamp()}-${reason}.db`);
	for (let n = 2; fs.existsSync(file); n++) file = path.join(backupDir(dataDir), `analytics-${stamp()}-${reason}-${n}.db`);
	db.prepare('VACUUM INTO ?').run(file);
	return file;
}

export function listBackups(dataDir: string) {
	const d = backupDir(dataDir);
	return fs
		.readdirSync(d)
		.filter((f) => f.endsWith('.db'))
		.map((f) => {
			const st = fs.statSync(path.join(d, f));
			return { name: f, size: st.size, createdAt: st.mtimeMs };
		})
		.sort((a, b) => b.createdAt - a.createdAt);
}

/** Only plain backup file names from the backups folder are accepted (no paths). */
export function resolveBackup(dataDir: string, name: string): string | null {
	if (!/^[\w.-]+\.db$/.test(name)) return null;
	const f = path.join(backupDir(dataDir), name);
	return fs.existsSync(f) ? f : null;
}

export function exportSessionsJson(db: DatabaseSync): string {
	const rows = db.prepare('SELECT raw_json FROM sessions ORDER BY started_at').all() as { raw_json: string }[];
	return '[\n' + rows.map((r) => r.raw_json.trim()).join(',\n') + '\n]\n';
}

function csvCell(v: unknown): string {
	const s = v === null || v === undefined ? '' : String(v);
	return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}

/** One row per session with every material's units and coins, for spreadsheets. */
export function exportAnalyticsCsv(analytics: Analytics): string {
	const list = analytics.sessions();
	const mats = [...new Set(list.flatMap((s) => Object.keys(s.materials)))];
	const head = ['uuid', 'started_at_utc', 'ended_at_utc', 'status', 'active_minutes', 'area', 'method', 'coins', 'expenses', 'profit', 'profit_per_hour', 'blocks_mined', 'unresolved_stash_items'];
	for (const m of mats) head.push(`${m.toLowerCase()}_units`, `${m.toLowerCase()}_coins`);
	const lines = [head.join(',')];
	for (const s of list) {
		const sum = analytics.summary(s);
		const row: unknown[] = [s.uuid, new Date(s.startedAt).toISOString(), new Date(s.endedAt).toISOString(), s.status, (s.activeMs / 60_000).toFixed(1), sum.area, s.method,
			s.coins.toFixed(2), s.expenses.toFixed(2), s.profit.toFixed(2), sum.profitPerHour?.toFixed(2) ?? '', s.blocksMined ?? '', s.unresolvedStash];
		for (const m of mats) row.push(s.materials[m]?.units ?? 0, s.materials[m]?.coins.toFixed(2) ?? '0');
		lines.push(row.map(csvCell).join(','));
	}
	return lines.join('\n') + '\n';
}

export function writeExport(dataDir: string, name: string, content: string): string {
	const d = path.join(dataDir, 'exports');
	fs.mkdirSync(d, { recursive: true });
	const f = path.join(d, name.replace('{stamp}', stamp()));
	fs.writeFileSync(f, content);
	return f;
}

/** Copies chosen session files into the session folder, never replacing an existing file. */
export function importFiles(sessionsDir: string, files: { name: string; content: string }[]) {
	fs.mkdirSync(sessionsDir, { recursive: true });
	const out: { name: string; result: string }[] = [];
	for (const f of files) {
		const base = path.basename(f.name).replace(/[^\w.-]/g, '_');
		if (!base.endsWith('.json')) {
			out.push({ name: f.name, result: 'skipped: not a .json file' });
			continue;
		}
		let target = path.join(sessionsDir, base);
		for (let n = 2; fs.existsSync(target); n++) target = path.join(sessionsDir, base.replace(/\.json$/, `-imported-${n}.json`));
		fs.writeFileSync(target, f.content, { flag: 'wx' });
		out.push({ name: f.name, result: 'copied as ' + path.basename(target) });
	}
	return out;
}

// ---------- several sources (app 1.11.0) ----------

/**
 * The sessions folder whose collections.json was written last. Both PCs read the same Hypixel
 * collection menus, so the newest reading is the right one; sessions from every PC count after it.
 */
export function collectionsSessionsDir(sources: Source[]): string {
	const files = sources.map((s) => collectionsFile(s.sessionsDir));
	const best = newestFile(files);
	return best ? sources[files.indexOf(best)].sessionsDir : sources[0]?.sessionsDir ?? '';
}

/** The sessions folder whose config/coaltracker.json (the mod's own goals) was saved last. */
export function modGoalsSessionsDir(sources: Source[]): string {
	const files = sources.map((s) => path.join(s.gameDir, 'config', 'coaltracker.json'));
	const best = newestFile(files);
	return best ? sources[files.indexOf(best)].sessionsDir : sources[0]?.sessionsDir ?? '';
}

/**
 * Every PC's lifetime counter. Each PC keeps its own coaltracker-lifetime.json (read only here),
 * so the combined numbers are a plain sum. The top-level fields are the combined ones, in the same
 * shape as one file, so older pages keep working.
 */
export function readLifetimeFiles(sources: Source[], profileId?: string | null, legacyId?: string) {
	const per = sources.map((s) => ({ label: s.label, ...readLifetimeFile(s.sessionsDir, profileId, legacyId) }));
	const found = per.filter((p): p is typeof p & { found: true; coins: number; activeMs: number; units: { material: string; label: string; units: number }[] } => p.found === true);
	if (found.length === 0) return { found: false, file: per[0]?.file ?? '', sources: per };
	if (per.length === 1) return { ...found[0], sources: per };
	const units = new Map<string, { material: string; label: string; units: number }>();
	for (const p of found) for (const u of p.units) {
		const cur = units.get(u.material) ?? { ...u, units: 0 };
		cur.units += u.units;
		units.set(u.material, cur);
	}
	return {
		found: true,
		file: found.map((p) => p.file).join('; '),
		coins: found.reduce((a, p) => a + (p.coins ?? 0), 0),
		activeMs: found.reduce((a, p) => a + (p.activeMs ?? 0), 0),
		createdAt: null,
		units: [...units.values()].sort((a, b) => b.units - a.units),
		note: (found[0] as any).note + ' Each PC keeps its own counter; the totals here add them up.',
		sources: per,
	};
}
