import { DatabaseSync } from 'node:sqlite';
import { backfillCoalBlocks, backfillEfficiency, backfillMiningMethod } from '../import/efficiency-db.js';

/**
 * Database migrations. Each entry runs once, in order, inside a transaction; the applied version
 * is stored in `schema_migrations`. Never edit an applied migration: add a new one.
 * The database is rebuildable from the session JSON files at any time.
 */
export const MIGRATIONS: { version: number; name: string; sql: string; after?: (db: DatabaseSync) => void }[] = [
	{
		version: 1,
		name: 'initial',
		sql: `
CREATE TABLE sessions (
	uuid TEXT PRIMARY KEY,
	file_id TEXT NOT NULL,
	file_name TEXT NOT NULL,
	format_version INTEGER NOT NULL,
	uuid_source TEXT NOT NULL,           -- 'file' or 'derived' (format 1 files have no uuid)
	status TEXT NOT NULL,                -- completed | in_progress | interrupted
	started_at INTEGER NOT NULL,         -- epoch ms, UTC
	ended_at INTEGER NOT NULL,
	duration_ms INTEGER NOT NULL,
	active_ms INTEGER NOT NULL,
	utc_offset_min INTEGER,              -- null for format 1
	coins REAL NOT NULL,
	expenses REAL NOT NULL,
	blocks_mined INTEGER,                -- null when not observed
	primary_area TEXT,
	method TEXT NOT NULL,
	price_mode TEXT,
	bazaar_tax REAL,
	unresolved_stash INTEGER NOT NULL DEFAULT 0,
	has_price_snapshot INTEGER NOT NULL, -- 1 when per-material price and NPC value were saved (format 2)
	mod_version TEXT,
	imported_at INTEGER NOT NULL,
	raw_json TEXT NOT NULL
);
CREATE INDEX sessions_started ON sessions(started_at);

CREATE TABLE session_materials (
	session_uuid TEXT NOT NULL REFERENCES sessions(uuid) ON DELETE CASCADE,
	material TEXT NOT NULL,
	units INTEGER NOT NULL,
	units_confirmed INTEGER NOT NULL,
	units_estimated INTEGER NOT NULL,
	coins REAL NOT NULL,
	price_per_unit REAL,
	price_source TEXT,
	npc_value REAL,
	inventory INTEGER NOT NULL,
	sacks INTEGER NOT NULL,
	stash INTEGER NOT NULL,
	PRIMARY KEY (session_uuid, material)
);
CREATE INDEX session_materials_material ON session_materials(material);

CREATE TABLE session_areas (
	session_uuid TEXT NOT NULL REFERENCES sessions(uuid) ON DELETE CASCADE,
	area TEXT NOT NULL,
	active_ms INTEGER,
	PRIMARY KEY (session_uuid, area)
);

CREATE TABLE import_files (
	file_name TEXT PRIMARY KEY,
	size INTEGER NOT NULL,
	mtime_ms INTEGER NOT NULL,
	hash TEXT NOT NULL,
	result TEXT NOT NULL,                -- imported | updated | unchanged | duplicate | invalid
	session_uuid TEXT,
	error TEXT,
	checked_at INTEGER NOT NULL
);

CREATE TABLE import_runs (
	id INTEGER PRIMARY KEY AUTOINCREMENT,
	started_at INTEGER NOT NULL,
	finished_at INTEGER,
	trigger TEXT NOT NULL,
	scanned INTEGER NOT NULL DEFAULT 0,
	imported INTEGER NOT NULL DEFAULT 0,
	updated INTEGER NOT NULL DEFAULT 0,
	failed INTEGER NOT NULL DEFAULT 0,
	error TEXT
);

CREATE TABLE settings (
	key TEXT PRIMARY KEY,
	value TEXT NOT NULL
);

CREATE TABLE goals (
	id INTEGER PRIMARY KEY AUTOINCREMENT,
	kind TEXT NOT NULL,                  -- units | profit | hours
	material TEXT,
	target REAL NOT NULL,
	since INTEGER,                       -- count sessions started at or after this time (epoch ms), null = all time
	label TEXT,
	created_at INTEGER NOT NULL
);
`,
	},
	{
		// Efficiency analyzer (mod 2.9.0+). Old sessions simply have no rows here.
		version: 2,
		name: 'efficiency',
		sql: `
CREATE TABLE session_efficiency (
	session_uuid TEXT PRIMARY KEY REFERENCES sessions(uuid) ON DELETE CASCADE,
	efficiency_version INTEGER NOT NULL,
	tracked_ms INTEGER NOT NULL,           -- time mining in a tracked area (sum of the activity times)
	away_ms INTEGER NOT NULL,              -- session time not tracked (outside the area, paused, long breaks)
	stretches INTEGER NOT NULL,
	active_ms INTEGER NOT NULL,
	travel_ms INTEGER NOT NULL,
	inventory_ms INTEGER NOT NULL,
	waiting_ms INTEGER NOT NULL,
	idle_ms INTEGER NOT NULL,
	other_ms INTEGER NOT NULL,
	unknown_ms INTEGER NOT NULL,
	confirmed_ms INTEGER NOT NULL,
	estimated_ms INTEGER NOT NULL,
	unknown_conf_ms INTEGER NOT NULL,
	blocks INTEGER NOT NULL,
	blocks_source TEXT NOT NULL,
	items INTEGER NOT NULL,
	coins REAL NOT NULL,
	inventory_opens INTEGER NOT NULL,
	travel_distance REAL NOT NULL,
	burst_count INTEGER NOT NULL,
	burst_ms_total REAL NOT NULL,
	longest_burst_ms INTEGER NOT NULL,
	burst_gap_ms_total REAL NOT NULL,
	burst_gap_count INTEGER NOT NULL,
	burst_blocks_total REAL NOT NULL,
	break_interval_ms_total REAL NOT NULL,
	break_interval_count REAL NOT NULL,
	timeline_stored INTEGER NOT NULL,
	timeline_folded INTEGER NOT NULL,
	settings_json TEXT NOT NULL
);

CREATE TABLE session_activity (
	session_uuid TEXT NOT NULL REFERENCES sessions(uuid) ON DELETE CASCADE,
	activity TEXT NOT NULL,
	ms INTEGER NOT NULL,
	intervals INTEGER NOT NULL,
	confirmed_ms INTEGER,                  -- null when the timeline was not saved
	estimated_ms INTEGER,
	unknown_ms INTEGER,
	PRIMARY KEY (session_uuid, activity)
);

CREATE TABLE session_bursts (
	session_uuid TEXT NOT NULL REFERENCES sessions(uuid) ON DELETE CASCADE,
	idx INTEGER NOT NULL,
	start_offset_ms INTEGER NOT NULL,      -- from the session's started_at
	duration_ms INTEGER NOT NULL,
	blocks INTEGER NOT NULL,
	items INTEGER NOT NULL,                -- estimated
	coins REAL NOT NULL,                   -- estimated
	PRIMARY KEY (session_uuid, idx)
);
`,
		// Back-filling happens in migration 3, once every efficiency column exists.
	},
	{
		// Coal share for the efficiency % (mod 2.13.0+). Null = the session did not save a coal count.
		version: 3,
		name: 'efficiency coal blocks',
		sql: `ALTER TABLE session_efficiency ADD COLUMN coal_blocks INTEGER;`,
		after: (db) => {
			backfillEfficiency(db);
			backfillCoalBlocks(db);
		},
	},
	{
		// Mining method labels (app 1.10.0): sessions.method now holds Coal / Gemstones / ...; the route
		// moves to its own column; efficiency gets the time spent breaking the method's blocks.
		version: 4,
		name: 'mining method labels',
		sql: `ALTER TABLE sessions ADD COLUMN route TEXT;
ALTER TABLE sessions ADD COLUMN method_source TEXT;
ALTER TABLE session_efficiency ADD COLUMN target_ms INTEGER;
CREATE INDEX IF NOT EXISTS sessions_method ON sessions(method);`,
		after: (db) => {
			backfillMiningMethod(db);
		},
	},
	{
		// Several session sources (app 1.11.0: one per gaming PC on a server). The import cache is now
		// keyed by "source/file name", so it is emptied; the next scan re-checks every file once and
		// fills in the source of existing sessions without importing anything twice.
		version: 5,
		name: 'session sources',
		sql: `ALTER TABLE sessions ADD COLUMN source TEXT;
CREATE INDEX IF NOT EXISTS sessions_source ON sessions(source);
DELETE FROM import_files;`,
	},
	{
		// SkyBlock profile of each session (app 1.16.0, mod 2.21.0). Null = saved before the mod tracked
		// profiles; those sessions belong to the legacy profile (Grapes). Files already imported are
		// older than 2.21.0 and have no profile, so nothing needs re-reading.
		version: 6,
		name: 'session profiles',
		sql: `ALTER TABLE sessions ADD COLUMN profile_id TEXT;
ALTER TABLE sessions ADD COLUMN profile_name TEXT;
ALTER TABLE sessions ADD COLUMN profile_account TEXT;
CREATE INDEX IF NOT EXISTS sessions_profile ON sessions(profile_id);`,
	},
	{
		// Activity of each session (app 1.17.0, mod 2.23.0, activity framework). Null = mining, which is
		// every session saved before 2.23.0, so nothing already imported needs re-reading. activity_data is
		// the activity's own part of the file (e.g. fishing catches) as JSON.
		version: 7,
		name: 'session activities',
		sql: `ALTER TABLE sessions ADD COLUMN activity TEXT;
ALTER TABLE sessions ADD COLUMN activity_data TEXT;
CREATE INDEX IF NOT EXISTS sessions_activity ON sessions(activity);`,
	},
];

export const SCHEMA_VERSION = MIGRATIONS[MIGRATIONS.length - 1].version;

export function openDatabase(file: string): DatabaseSync {
	const db = new DatabaseSync(file);
	db.exec('PRAGMA journal_mode = WAL; PRAGMA foreign_keys = ON; PRAGMA busy_timeout = 5000;');
	migrate(db);
	return db;
}

export function migrate(db: DatabaseSync): number {
	db.exec('CREATE TABLE IF NOT EXISTS schema_migrations (version INTEGER PRIMARY KEY, name TEXT NOT NULL, applied_at INTEGER NOT NULL)');
	const row = db.prepare('SELECT MAX(version) AS v FROM schema_migrations').get() as { v: number | null };
	const current = row.v ?? 0;
	if (current > SCHEMA_VERSION) {
		throw new Error(`Database schema ${current} is newer than this app (${SCHEMA_VERSION}). Update the app or rebuild the database.`);
	}
	for (const m of MIGRATIONS) {
		if (m.version <= current) continue;
		transaction(db, () => {
			db.exec(m.sql);
			m.after?.(db);
			db.prepare('INSERT INTO schema_migrations (version, name, applied_at) VALUES (?, ?, ?)').run(m.version, m.name, Date.now());
		});
	}
	return SCHEMA_VERSION;
}

export function transaction<T>(db: DatabaseSync, fn: () => T): T {
	db.exec('BEGIN');
	try {
		const out = fn();
		db.exec('COMMIT');
		return out;
	} catch (e) {
		db.exec('ROLLBACK');
		throw e;
	}
}
