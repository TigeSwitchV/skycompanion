import fs from 'node:fs';
import path from 'node:path';
import type { Source } from './sources.js';

/**
 * SkyBlock profiles (app 1.16.0, mod 2.21.0, idea A2). The mod tags each new session with the profile
 * Hypixel named in chat and keeps the profiles it has seen in config/coaltracker.json. Sessions saved
 * before that have no tag; they belong to the legacy profile (the first profile the mod saw after the
 * update), which Tige said is Grapes. Until a PC runs mod 2.21.0 the legacy id is not known, so the
 * untagged sessions are shown under the placeholder below, named Grapes.
 */
export const LEGACY_PLACEHOLDER_ID = 'legacy';
export const LEGACY_PLACEHOLDER_NAME = 'Grapes';

export interface ProfileEntry {
	id: string;
	name: string;
	coop: boolean;
	accountName: string | null;
	accountUuid: string | null;
}

export interface ProfileDirectory {
	/** Profile that owns untagged sessions and the top level of collections.json / coleweight.json. */
	legacyId: string;
	/** The profile the mod last saw (newest config across PCs), or null. */
	currentId: string | null;
	profiles: Map<string, ProfileEntry>;
}

function readJson(file: string): any {
	try {
		return JSON.parse(fs.readFileSync(file, 'utf8'));
	} catch {
		return null;
	}
}

function modConfigFile(src: Source) {
	return path.join(src.gameDir, 'config', 'coaltracker.json');
}

function mtime(file: string): number {
	try {
		return fs.statSync(file).mtimeMs;
	} catch {
		return -1;
	}
}

/** Reads every PC's mod config for its profiles. Never throws. */
export function readProfiles(sources: Source[]): ProfileDirectory {
	const profiles = new Map<string, ProfileEntry>();
	let legacyId: string | null = null;
	let currentId: string | null = null;
	let newest = -1;
	for (const src of sources) {
		const file = modConfigFile(src);
		const cfg = readJson(file);
		if (!cfg || typeof cfg !== 'object') continue;
		if (!legacyId && typeof cfg.legacyProfileId === 'string') legacyId = cfg.legacyProfileId;
		const known = cfg.knownProfiles && typeof cfg.knownProfiles === 'object' ? cfg.knownProfiles : {};
		for (const p of Object.values(known) as any[]) {
			if (!p || typeof p.id !== 'string') continue;
			profiles.set(p.id, {
				id: p.id,
				name: typeof p.name === 'string' ? p.name : p.id.slice(0, 8),
				coop: !!p.coop,
				accountName: typeof p.accountName === 'string' ? p.accountName : null,
				accountUuid: typeof p.accountUuid === 'string' ? p.accountUuid : null,
			});
		}
		const t = mtime(file);
		if (cfg.lastProfile && typeof cfg.lastProfile.id === 'string' && t > newest) {
			newest = t;
			currentId = cfg.lastProfile.id;
		}
	}
	const id = legacyId ?? LEGACY_PLACEHOLDER_ID;
	if (!profiles.has(id)) profiles.set(id, { id, name: LEGACY_PLACEHOLDER_NAME, coop: false, accountName: null, accountUuid: null });
	return { legacyId: id, currentId, profiles };
}

/** Adds profiles seen only in session files (a PC whose config is not synced). */
export function addSessionProfiles(dir: ProfileDirectory, rows: { profile_id: string | null; profile_name: string | null; profile_account: string | null }[]) {
	for (const r of rows) {
		if (!r.profile_id || dir.profiles.has(r.profile_id)) continue;
		dir.profiles.set(r.profile_id, { id: r.profile_id, name: r.profile_name ?? r.profile_id.slice(0, 8), coop: false, accountName: r.profile_account, accountUuid: null });
	}
}

/** "Grapes", or "Grapes (KoleeMC)" when more than one account is known. */
export function profileLabel(dir: ProfileDirectory, id: string): string {
	const p = dir.profiles.get(id);
	if (!p) return id.slice(0, 8);
	const accounts = new Set([...dir.profiles.values()].map((x) => x.accountName).filter(Boolean));
	return accounts.size > 1 && p.accountName ? `${p.name} (${p.accountName})` : p.name;
}

/**
 * One profile's part of a file that keeps the legacy profile at the top level and the others under
 * "profiles" (mod 2.21.0 collections.json and coleweight.json). Null when the profile has nothing yet.
 */
export function profileSlot(root: any, profileId: string | null | undefined, legacyId: string): any {
	if (!root || typeof root !== 'object') return null;
	const owner = typeof root.profileId === 'string' ? root.profileId : legacyId;
	if (!profileId || profileId === owner || (owner === LEGACY_PLACEHOLDER_ID && profileId === LEGACY_PLACEHOLDER_ID)) return root;
	// Files written before any profile was known have no owner: they are the legacy profile's.
	if (typeof root.profileId !== 'string' && profileId === legacyId) return root;
	const slot = root.profiles?.[profileId];
	return slot && typeof slot === 'object' ? slot : null;
}
