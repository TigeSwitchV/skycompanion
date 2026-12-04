import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import type { DatabaseSync } from 'node:sqlite';
import { transaction } from '../db/database.js';
import { parseSessionFile, type NormalizedSession } from './schema.js';
import { writeEfficiency } from './efficiency-db.js';
import type { Source } from '../sources.js';

export interface ScanReport {
	trigger: string;
	scanned: number;
	imported: number;
	updated: number;
	unchanged: number;
	duplicates: number;
	failed: number;
	removed: number;
	error: string | null;
}

export interface ImportStatus {
	/** The first source's sessions folder (kept for older pages). */
	sessionsDir: string;
	folderExists: boolean;
	sources: { label: string; dir: string; sessionsDir: string; folderExists: boolean; sessions: number; lastSessionAt: number | null }[];
	importedSessions: number;
	pendingFiles: number;
	lastRun: { startedAt: number; finishedAt: number | null; trigger: string; imported: number; updated: number; failed: number; error: string | null } | null;
	lastSuccessAt: number | null;
	failedFiles: { fileName: string; source: string | null; error: string; checkedAt: number }[];
	scanning: boolean;
	autoImport: boolean;
}

/** Import-cache key of a file: source label and file name, since two PCs can hold files of the same name. */
export function fileKey(label: string, name: string): string {
	return `${label}/${name}`;
}

type Log = (level: 'info' | 'warn' | 'error', msg: string) => void;

/**
 * Imports the mod's session files into SQLite. Safe to run any number of times: files are
 * recognised by size, modification time and content hash, sessions by UUID, so nothing is ever
 * imported twice. A bad file is recorded and skipped; it never stops the rest of the scan.
 */
export class Importer {
	private running: Promise<ScanReport> | null = null;
	private watchers: fs.FSWatcher[] = [];
	private timer: NodeJS.Timeout | null = null;
	private debounce: NodeJS.Timeout | null = null;
	onChange: () => void = () => {};

	constructor(
		private db: DatabaseSync,
		private getSources: () => Source[],
		private log: Log = () => {},
	) {}

	get scanning(): boolean {
		return this.running !== null;
	}

	/** Runs one scan; if one is already running, waits for it instead of starting a second. */
	scan(trigger: string): Promise<ScanReport> {
		if (!this.running) {
			this.running = this.doScan(trigger).finally(() => {
				this.running = null;
			});
		}
		return this.running;
	}

	private async doScan(trigger: string): Promise<ScanReport> {
		const sources = this.getSources();
		const report: ScanReport = { trigger, scanned: 0, imported: 0, updated: 0, unchanged: 0, duplicates: 0, failed: 0, removed: 0, error: null };
		const runId = Number(this.db.prepare('INSERT INTO import_runs (started_at, trigger) VALUES (?, ?)').run(Date.now(), trigger).lastInsertRowid);
		const known = new Map<string, { size: number; mtime_ms: number; hash: string; result: string }>();
		for (const r of this.db.prepare('SELECT file_name, size, mtime_ms, hash, result FROM import_files').all() as any[]) known.set(r.file_name, r);
		const errors: string[] = [];
		for (const src of sources) {
			let names: string[];
			try {
				names = (await fs.promises.readdir(src.sessionsDir)).filter((n) => n.endsWith('.json'));
			} catch (e) {
				// One unreachable source (a PC that never synced yet) does not stop the others.
				errors.push(`Session folder for ${src.label} not readable: ${src.sessionsDir} (${(e as NodeJS.ErrnoException).code ?? (e as Error).message})`);
				continue;
			}
			for (const name of names) {
				report.scanned++;
				const key = fileKey(src.label, name);
				try {
					await this.importOne(src, name, known.get(key), report);
				} catch (e) {
					report.failed++;
					this.recordFile(key, 0, 0, '', 'invalid', null, 'Could not read: ' + (e as Error).message);
					this.log('warn', `Import of ${key} failed: ${(e as Error).message}`);
				}
			}
			try {
				report.removed += this.removeDiscarded(src.label, new Set(names), sources.length === 1);
			} catch (e) {
				errors.push((e as Error).message);
			}
		}
		if (errors.length) {
			report.error = errors.join('; ');
			this.log('warn', report.error);
		}
		this.db
			.prepare('UPDATE import_runs SET finished_at = ?, scanned = ?, imported = ?, updated = ?, failed = ?, error = ? WHERE id = ?')
			.run(Date.now(), report.scanned, report.imported, report.updated, report.failed, report.error, runId);
		if (report.imported || report.updated || report.removed) {
			this.log('info', `Import (${trigger}): ${report.imported} new, ${report.updated} updated, ${report.removed} removed, ${report.failed} failed`);
			this.onChange();
		}
		return report;
	}

	private async importOne(src: Source, name: string, prev: { size: number; mtime_ms: number; hash: string; result: string } | undefined, report: ScanReport) {
		const full = path.join(src.sessionsDir, name);
		const key = fileKey(src.label, name);
		const st = await fs.promises.stat(full);
		const mtime = Math.floor(st.mtimeMs);
		if (prev && prev.size === st.size && prev.mtime_ms === mtime) {
			// Same file as last time: nothing to do (a known-bad file is not re-reported every scan).
			if (prev.result === 'invalid') report.failed++;
			else report.unchanged++;
			return;
		}
		const text = await fs.promises.readFile(full, 'utf8');
		const hash = crypto.createHash('sha256').update(text).digest('hex');
		if (prev && prev.hash === hash && prev.result !== 'invalid') {
			this.db.prepare('UPDATE import_files SET size = ?, mtime_ms = ?, checked_at = ? WHERE file_name = ?').run(st.size, mtime, Date.now(), key);
			report.unchanged++;
			return;
		}
		const parsed = parseSessionFile(text);
		if (!parsed.ok) {
			report.failed++;
			this.recordFile(key, st.size, mtime, hash, 'invalid', null, parsed.error);
			this.log('warn', `${key}: ${parsed.error}`);
			return;
		}
		const s = parsed.session;
		const existing = this.db.prepare('SELECT file_name, ended_at, status, source, raw_json FROM sessions WHERE uuid = ?').get(s.uuid) as
			| { file_name: string; ended_at: number; status: string; source: string | null; raw_json: string }
			| undefined;
		if (!existing) {
			transaction(this.db, () => this.writeSession(s, name, text, src.label));
			this.recordFile(key, st.size, mtime, hash, 'imported', s.uuid, null);
			report.imported++;
			return;
		}
		// Exactly the same content already imported: a file seen again after the import cache was
		// cleared (app 1.11.0 upgrade), or the same file present on two PCs (a copied game folder).
		if (existing.raw_json === text) {
			if (existing.file_name === name && (existing.source === null || existing.source === src.label)) {
				if (existing.source === null) this.db.prepare('UPDATE sessions SET source = ? WHERE uuid = ?').run(src.label, s.uuid);
				this.recordFile(key, st.size, mtime, hash, 'imported', s.uuid, null);
				report.unchanged++;
			} else {
				this.recordFile(key, st.size, mtime, hash, 'duplicate', s.uuid, `Same session as ${existing.source}/${existing.file_name}; not imported again`);
				report.duplicates++;
			}
			return;
		}
		// Same UUID seen before. The same file changing (an in-progress session being autosaved,
		// or marked interrupted) replaces the row. A different file with the same UUID is a copy:
		// it only replaces the row if it is a later state of that session, otherwise it is ignored.
		const sameFile = existing.file_name === name && (existing.source === null || existing.source === src.label);
		const later = s.endedAt > existing.ended_at || (existing.status === 'in_progress' && s.status !== 'in_progress');
		if (sameFile || later) {
			transaction(this.db, () => {
				this.db.prepare('DELETE FROM sessions WHERE uuid = ?').run(s.uuid);
				this.writeSession(s, name, text, src.label);
			});
			this.recordFile(key, st.size, mtime, hash, 'updated', s.uuid, null);
			report.updated++;
		} else {
			this.recordFile(key, st.size, mtime, hash, 'duplicate', s.uuid, `Same session as ${existing.source ?? ''}/${existing.file_name}; not imported again`);
			report.duplicates++;
		}
	}

	/**
	 * When the mod resets a session it deletes that session's in-progress file on purpose. Such
	 * sessions are removed here too. Completed sessions are kept even if their file is deleted,
	 * so an accidental delete does not lose history (Rebuild from files would drop them).
	 */
	private removeDiscarded(label: string, present: Set<string>, onlySource: boolean): number {
		// Sessions without a source predate app 1.11.0; with a single source they belong to it.
		const rows = this.db
			.prepare(`SELECT uuid, file_name FROM sessions WHERE status = 'in_progress' AND (source = ?${onlySource ? ' OR source IS NULL' : ''})`)
			.all(label) as { uuid: string; file_name: string }[];
		let n = 0;
		for (const r of rows) {
			if (present.has(r.file_name)) continue;
			this.db.prepare('DELETE FROM sessions WHERE uuid = ?').run(r.uuid);
			this.db.prepare('DELETE FROM import_files WHERE file_name = ?').run(fileKey(label, r.file_name));
			n++;
		}
		return n;
	}

	private writeSession(s: NormalizedSession, fileName: string, raw: string, source: string) {
		this.db
			.prepare(
				`INSERT INTO sessions (uuid, file_id, file_name, format_version, uuid_source, status, started_at, ended_at, duration_ms, active_ms,
				utc_offset_min, coins, expenses, blocks_mined, primary_area, method, price_mode, bazaar_tax, unresolved_stash, has_price_snapshot,
				mod_version, imported_at, raw_json, route, method_source, source, profile_id, profile_name, profile_account, activity, activity_data)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
			)
			.run(
				s.uuid, s.fileId, fileName, s.formatVersion, s.uuidSource, s.status, s.startedAt, s.endedAt, s.durationMs, s.activeMs,
				s.utcOffsetMin, s.coins, s.expenses, s.blocksMined, s.primaryArea, s.method, s.priceMode, s.bazaarTax, s.unresolvedStash,
				s.hasPriceSnapshot ? 1 : 0, s.modVersion, Date.now(), raw, s.route, s.methodSource, source,
				s.profileId, s.profileName, s.profileAccount, s.activity === 'mining' ? null : s.activity, s.activityData,
			);
		const mat = this.db.prepare(
			`INSERT INTO session_materials (session_uuid, material, units, units_confirmed, units_estimated, coins, price_per_unit, price_source,
			npc_value, inventory, sacks, stash) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
		);
		for (const m of s.materials) {
			mat.run(s.uuid, m.material, m.units, m.unitsConfirmed, m.unitsEstimated, m.coins, m.pricePerUnit, m.priceSource, m.npcValue, m.inventory, m.sacks, m.stash);
		}
		const area = this.db.prepare('INSERT OR IGNORE INTO session_areas (session_uuid, area, active_ms) VALUES (?, ?, ?)');
		for (const a of s.areas) area.run(s.uuid, a.area, a.activeMs);
		if (s.efficiency) writeEfficiency(this.db, s.uuid, s.efficiency);
		else if (s.efficiencyError) this.log('warn', `${fileName}: efficiency data skipped (${s.efficiencyError}); the session itself was imported`);
	}

	private recordFile(name: string, size: number, mtime: number, hash: string, result: string, uuid: string | null, error: string | null) {
		this.db
			.prepare(
				`INSERT INTO import_files (file_name, size, mtime_ms, hash, result, session_uuid, error, checked_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
				ON CONFLICT(file_name) DO UPDATE SET size = excluded.size, mtime_ms = excluded.mtime_ms, hash = excluded.hash, result = excluded.result,
				session_uuid = excluded.session_uuid, error = excluded.error, checked_at = excluded.checked_at`,
			)
			.run(name, size, mtime, hash, result, uuid, error, Date.now());
	}

	/** Counts files that are new or changed since they were last checked, without importing them. */
	async pendingCount(): Promise<number> {
		const known = new Map<string, { size: number; mtime_ms: number }>();
		for (const r of this.db.prepare('SELECT file_name, size, mtime_ms FROM import_files').all() as any[]) known.set(r.file_name, r);
		let n = 0;
		for (const src of this.getSources()) {
			let names: string[];
			try {
				names = (await fs.promises.readdir(src.sessionsDir)).filter((x) => x.endsWith('.json'));
			} catch {
				continue;
			}
			for (const name of names) {
				const k = known.get(fileKey(src.label, name));
				if (!k) {
					n++;
					continue;
				}
				try {
					const st = await fs.promises.stat(path.join(src.sessionsDir, name));
					if (st.size !== k.size || Math.floor(st.mtimeMs) !== k.mtime_ms) n++;
				} catch {
					// vanished between listing and stat
				}
			}
		}
		return n;
	}

	async status(autoImport: boolean): Promise<ImportStatus> {
		const sources = this.getSources();
		const dir = sources[0]?.sessionsDir ?? '';
		const last = this.db.prepare('SELECT * FROM import_runs ORDER BY id DESC LIMIT 1').get() as any;
		const ok = this.db.prepare('SELECT MAX(finished_at) AS t FROM import_runs WHERE error IS NULL AND finished_at IS NOT NULL').get() as { t: number | null };
		const failed = this.db.prepare("SELECT file_name, error, checked_at FROM import_files WHERE result = 'invalid' ORDER BY file_name").all() as any[];
		return {
			sessionsDir: dir,
			folderExists: fs.existsSync(dir),
			sources: sources.map((src) => {
				const row = this.db
					.prepare(`SELECT COUNT(*) AS n, MAX(started_at) AS last FROM sessions WHERE source = ?${sources.length === 1 ? ' OR source IS NULL' : ''}`)
					.get(src.label) as { n: number; last: number | null };
				return { label: src.label, dir: src.dir, sessionsDir: src.sessionsDir, folderExists: fs.existsSync(src.sessionsDir), sessions: row.n, lastSessionAt: row.last };
			}),
			importedSessions: (this.db.prepare('SELECT COUNT(*) AS n FROM sessions').get() as { n: number }).n,
			pendingFiles: await this.pendingCount(),
			lastRun: last
				? { startedAt: last.started_at, finishedAt: last.finished_at, trigger: last.trigger, imported: last.imported, updated: last.updated, failed: last.failed, error: last.error }
				: null,
			lastSuccessAt: ok.t,
			// The cache key is "source/file"; with one source just the file name is shown, as before 1.11.0.
			failedFiles: failed.map((f) => ({
				fileName: sources.length === 1 ? String(f.file_name).replace(/^[^/]*\//, '') : f.file_name,
				source: String(f.file_name).includes('/') ? String(f.file_name).split('/')[0] : null,
				error: f.error,
				checkedAt: f.checked_at,
			})),
			scanning: this.scanning,
			autoImport,
		};
	}

	/** Watches the folder (debounced) and also rescans every `intervalSec` seconds as a safety net. */
	startAuto(intervalSec: number) {
		this.stopAuto();
		const kick = (why: string) => {
			if (this.debounce) clearTimeout(this.debounce);
			this.debounce = setTimeout(() => void this.scan(why), 1500);
		};
		for (const src of this.getSources()) {
			try {
				const w = fs.watch(src.sessionsDir, (_ev, file) => {
					if (!file || String(file).endsWith('.json')) kick('watch');
				});
				w.on('error', () => w.close());
				this.watchers.push(w);
			} catch {
				// Folder missing: the interval scan reports it and picks it up once it exists.
			}
		}
		this.timer = setInterval(() => void this.scan('interval'), Math.max(5, intervalSec) * 1000);
	}

	stopAuto() {
		for (const w of this.watchers) w.close();
		this.watchers = [];
		if (this.timer) clearInterval(this.timer);
		if (this.debounce) clearTimeout(this.debounce);
		this.timer = null;
		this.debounce = null;
	}

	async idle() {
		if (this.running) await this.running;
	}
}
