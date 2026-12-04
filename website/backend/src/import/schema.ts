import crypto from 'node:crypto';
import { z } from 'zod';
import { type NormalizedEfficiency, parseEfficiency } from './efficiency.js';
import { classifyMethod, parseMethod } from './miningMethod.js';

/** "fishing" -> "Fishing" (app 1.17.0, activity framework). */
export function activityLabel(key: string): string {
	return key.charAt(0).toUpperCase() + key.slice(1).replace(/_/g, ' ');
}

/**
 * Validation for session files written by the mod. Format 1 (2.1.0 to 2.5.x) and format 2 (2.6.0+)
 * are accepted. Unknown fields are allowed (the mod only ever adds fields). Required fields are
 * the ones without which a session cannot be placed in time or valued.
 */
const num = z.number().finite();
const isoTime = z.string().refine((s) => !Number.isNaN(Date.parse(s)), 'not a valid ISO time');

const materialSchema = z
	.object({
		units: num.nonnegative(),
		coins: num.default(0),
		inventory: num.default(0),
		sacks: num.default(0),
		stash: num.default(0),
		unitsConfirmed: num.optional(),
		unitsEstimated: num.optional(),
		pricePerUnit: num.optional(),
		priceSource: z.string().optional(),
		npcValue: num.optional(),
	})
	.passthrough();

export const sessionFileSchema = z
	.object({
		formatVersion: z.number().int().min(1),
		id: z.string().min(1),
		uuid: z.string().uuid().optional(),
		status: z.enum(['completed', 'in_progress', 'interrupted']).optional(),
		modVersion: z.string().optional(),
		startedAt: isoTime,
		endedAt: isoTime,
		inProgress: z.boolean().default(false),
		durationMs: num.nonnegative().optional(),
		utcOffsetMinutes: num.optional(),
		activeMs: num.nonnegative(),
		coins: num,
		expenses: num.default(0),
		blocksMined: num.nonnegative().optional(),
		priceMode: z.string().optional(),
		pricing: z.object({ bazaarTaxPercent: num.optional() }).passthrough().optional(),
		unresolvedStashItems: num.nonnegative().default(0),
		areas: z.array(z.string()).default([]),
		areaActiveMs: z.record(z.string(), num).optional(),
		primaryArea: z.string().optional(),
		method: z.string().optional(),
		materials: z.record(z.string(), materialSchema).default({}),
		samples: z.array(z.object({ t: num, coins: num }).passthrough()).default([]),
	})
	.passthrough();

export type SessionFile = z.infer<typeof sessionFileSchema>;

export interface NormalizedMaterial {
	material: string;
	units: number;
	unitsConfirmed: number;
	unitsEstimated: number;
	coins: number;
	pricePerUnit: number | null;
	priceSource: string | null;
	npcValue: number | null;
	inventory: number;
	sacks: number;
	stash: number;
}

export interface NormalizedSession {
	uuid: string;
	uuidSource: 'file' | 'derived';
	fileId: string;
	formatVersion: number;
	status: 'completed' | 'in_progress' | 'interrupted';
	startedAt: number;
	endedAt: number;
	durationMs: number;
	activeMs: number;
	utcOffsetMin: number | null;
	coins: number;
	expenses: number;
	blocksMined: number | null;
	primaryArea: string | null;
	/** Mining method label: Coal, Gemstones, Mithril, Glacite, Other, Mixed or Unlabeled (app 1.10.0). */
	method: string;
	/** 'manual' (set in game), 'saved' (label saved by mod 2.16.0+) or 'drops' (worked out here from the drops). */
	methodSource: 'manual' | 'saved' | 'drops';
	/** Route followed (the mod's old "method" field), or null. */
	route: string | null;
	priceMode: string | null;
	bazaarTax: number | null;
	unresolvedStash: number;
	hasPriceSnapshot: boolean;
	modVersion: string | null;
	areas: { area: string; activeMs: number | null }[];
	materials: NormalizedMaterial[];
	/** Activity (mod 2.23.0+): 'mining', 'fishing'... Files without one are mining. */
	activity: string;
	/** The activity's own part of the file (e.g. the "fishing" object), as JSON text, or null. */
	activityData: string | null;
	/** SkyBlock profile (mod 2.21.0+), or null for older files. */
	profileId: string | null;
	profileName: string | null;
	profileAccount: string | null;
	/** Efficiency analyzer data (mod 2.9.0+), or null. */
	efficiency: NormalizedEfficiency | null;
	/** Why a present efficiency object could not be read, or null. */
	efficiencyError: string | null;
}

/**
 * A stable UUID for format 1 files, which have none: derived from the file's own id, so the same
 * file always maps to the same session, across rescans and rebuilds.
 */
export function derivedUuid(fileId: string): string {
	const h = crypto.createHash('sha1').update('coaltracker-session-v1:' + fileId).digest();
	h[6] = (h[6] & 0x0f) | 0x50; // version 5 layout
	h[8] = (h[8] & 0x3f) | 0x80;
	const x = h.subarray(0, 16).toString('hex');
	return `${x.slice(0, 8)}-${x.slice(8, 12)}-${x.slice(12, 16)}-${x.slice(16, 20)}-${x.slice(20, 32)}`;
}

/** An in-progress file not written to for this long is treated as interrupted (the mod autosaves every minute). */
export const STALE_IN_PROGRESS_MS = 5 * 60_000;

export type ParseResult = { ok: true; session: NormalizedSession } | { ok: false; error: string };

export function parseSessionFile(text: string, now = Date.now()): ParseResult {
	let json: unknown;
	try {
		json = JSON.parse(text);
	} catch (e) {
		return { ok: false, error: 'Not valid JSON: ' + (e as Error).message };
	}
	const r = sessionFileSchema.safeParse(json);
	if (!r.success) {
		const first = r.error.issues.slice(0, 3).map((i) => `${i.path.join('.') || '(root)'}: ${i.message}`);
		return { ok: false, error: 'Does not match the session format: ' + first.join('; ') };
	}
	const f = r.data;
	const startedAt = Date.parse(f.startedAt);
	const endedAt = Date.parse(f.endedAt);
	if (endedAt < startedAt) return { ok: false, error: 'endedAt is before startedAt' };

	let status: NormalizedSession['status'] = f.status ?? (f.inProgress ? 'in_progress' : 'completed');
	if (status === 'in_progress' && now - endedAt > STALE_IN_PROGRESS_MS) status = 'interrupted';

	const materials: NormalizedMaterial[] = Object.entries(f.materials)
		.filter(([, m]) => m.units > 0)
		.map(([key, m]) => ({
			material: key,
			units: Math.round(m.units),
			// Format 1 records only confirmed quantities (nothing was estimated before format 2).
			unitsConfirmed: Math.round(m.unitsConfirmed ?? m.units),
			unitsEstimated: Math.round(m.unitsEstimated ?? 0),
			coins: m.coins,
			pricePerUnit: m.pricePerUnit ?? null,
			priceSource: m.priceSource ?? null,
			npcValue: m.npcValue ?? null,
			inventory: Math.round(m.inventory),
			sacks: Math.round(m.sacks),
			stash: Math.round(m.stash),
		}));

	let primary = f.primaryArea ?? null;
	if (!primary && f.areas.length === 1) primary = f.areas[0];
	const areas = f.areas.map((a) => ({ area: a, activeMs: f.areaActiveMs?.[a] ?? null }));
	const fx = f as Record<string, unknown>;
	const activity = typeof fx.activity === 'string' && /^[a-z_]{1,32}$/.test(fx.activity) ? fx.activity : 'mining';
	const own = activity !== 'mining' && fx[activity] && typeof fx[activity] === 'object' ? JSON.stringify(fx[activity]) : null;
	const savedMethod = parseMethod(fx.miningMethod);
	// Other activities (app 1.17.0) use their name as the method, so they never mix into mining methods.
	const method = activity !== 'mining' ? activityLabel(activity) : savedMethod ?? classifyMethod(materials);
	const methodSource: NormalizedSession['methodSource'] = savedMethod ? (fx.miningMethodSource === 'manual' ? 'manual' : 'saved') : 'drops';
	const route = f.method && f.method !== 'untagged' ? f.method : null;
	const eff = parseEfficiency(fx.efficiency, method);
	const prof = fx.profile && typeof fx.profile === 'object' ? (fx.profile as Record<string, unknown>) : null;
	const profileId = prof && typeof prof.id === 'string' && prof.id ? prof.id.toLowerCase() : null;

	return {
		ok: true,
		session: {
			uuid: (f.uuid ?? derivedUuid(f.id)).toLowerCase(),
			uuidSource: f.uuid ? 'file' : 'derived',
			fileId: f.id,
			formatVersion: f.formatVersion,
			status,
			startedAt,
			endedAt,
			durationMs: f.durationMs ?? endedAt - startedAt,
			activeMs: f.activeMs,
			utcOffsetMin: f.utcOffsetMinutes ?? null,
			coins: f.coins,
			expenses: f.expenses,
			blocksMined: f.blocksMined ?? null,
			primaryArea: primary,
			method,
			methodSource,
			route,
			priceMode: f.priceMode ?? null,
			bazaarTax: f.pricing?.bazaarTaxPercent ?? null,
			unresolvedStash: Math.round(f.unresolvedStashItems),
			hasPriceSnapshot: materials.length > 0 && materials.every((m) => m.pricePerUnit !== null && m.npcValue !== null),
			modVersion: f.modVersion ?? null,
			areas,
			materials,
			activity,
			activityData: own,
			profileId,
			profileName: profileId && typeof prof!.name === 'string' ? prof!.name : null,
			profileAccount: profileId && typeof prof!.accountName === 'string' ? prof!.accountName : null,
			efficiency: eff.efficiency,
			efficiencyError: eff.error,
		},
	};
}
