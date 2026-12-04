import fs from 'node:fs';
import path from 'node:path';

/**
 * Where session files come from. Normally one folder on this PC. On a server fed by several gaming
 * PCs (Tige's plan of 2026-11-20: Syncthing copies each PC's files into its own folder), one source
 * per PC, each with a short label such as "LOLZ" or "Laptop". Labels are stored with every session.
 */
export interface SourceSetting {
	label: string;
	/** A sessions folder, a Minecraft game folder, or a Prism instance folder (resolved below). */
	dir: string;
}

export interface Source {
	label: string;
	/** The folder as the user entered it. */
	dir: string;
	/** The mod's sessions folder inside it. */
	sessionsDir: string;
	/** The game folder (holds coaltracker-lifetime.json and config/). */
	gameDir: string;
}

/** Label used when only the single, classic session folder is set. */
export const DEFAULT_SOURCE_LABEL = 'This PC';

/**
 * Accepts the sessions folder itself, a game folder (…/minecraft) or a Prism instance folder, so a
 * Syncthing folder that mirrors part of the game folder can be added as it is.
 */
export function resolveSessionsDir(dir: string): string {
	const inGame = path.join(dir, 'config', 'coaltracker', 'sessions');
	const inInstance = path.join(dir, 'minecraft', 'config', 'coaltracker', 'sessions');
	const inDotMc = path.join(dir, '.minecraft', 'config', 'coaltracker', 'sessions');
	for (const c of [inGame, inInstance, inDotMc]) if (fs.existsSync(c)) return c;
	return dir;
}

/** The game folder three levels above a sessions folder (…/minecraft/config/coaltracker/sessions). */
export function gameDirOf(sessionsDir: string): string {
	return path.dirname(path.dirname(path.dirname(sessionsDir)));
}

export function toSource(s: SourceSetting): Source {
	const sessionsDir = resolveSessionsDir(s.dir);
	return { label: s.label, dir: s.dir, sessionsDir, gameDir: gameDirOf(sessionsDir) };
}

/** The sources in use: the list from Settings, or the single classic folder when the list is empty. */
export function effectiveSources(settings: { sessionsDir: string; sources?: SourceSetting[] }): Source[] {
	const list = settings.sources && settings.sources.length ? settings.sources : [{ label: DEFAULT_SOURCE_LABEL, dir: settings.sessionsDir }];
	return list.map(toSource);
}

/** Checks a source list from Settings; returns error messages (empty when fine). */
export function validateSources(v: unknown): string[] {
	if (!Array.isArray(v)) return ['Sources must be a list'];
	if (v.length > 10) return ['At most 10 sources'];
	const errors: string[] = [];
	const seen = new Set<string>();
	for (const s of v as any[]) {
		const label = typeof s?.label === 'string' ? s.label.trim() : '';
		if (!label || label.length > 40 || /[\\/|]/.test(label)) errors.push(`Source name "${label}" must be 1 to 40 characters without / \\ or |`);
		else if (seen.has(label.toLowerCase())) errors.push(`Source name "${label}" is used twice`);
		seen.add(label.toLowerCase());
		if (typeof s?.dir !== 'string' || !path.isAbsolute(s.dir)) errors.push(`Folder for "${label}" must be a full path`);
	}
	return errors;
}

/** The file with the latest modification time among candidates, or null when none exists. */
export function newestFile(files: string[]): string | null {
	let best: string | null = null;
	let bestT = -Infinity;
	for (const f of files) {
		try {
			const t = fs.statSync(f).mtimeMs;
			if (t > bestT) {
				bestT = t;
				best = f;
			}
		} catch {
			// missing on this source
		}
	}
	return best;
}
