import type { DatabaseSync } from 'node:sqlite';
import { ACTIVITIES, type NormalizedEfficiency, parseEfficiency } from './efficiency.js';
import { parseSessionFile } from './schema.js';

/** Writes one session's efficiency data (the session row must already exist). */
export function writeEfficiency(db: DatabaseSync, uuid: string, e: NormalizedEfficiency) {
	// Migration 3 back-fills before migration 4 adds target_ms; migration 4 then fills it.
	const hasTarget = !!db.prepare("SELECT 1 FROM pragma_table_info('session_efficiency') WHERE name = 'target_ms'").get();
	db.prepare(
		`INSERT OR REPLACE INTO session_efficiency (session_uuid, efficiency_version, tracked_ms, away_ms, stretches,
		active_ms, travel_ms, inventory_ms, waiting_ms, idle_ms, other_ms, unknown_ms, confirmed_ms, estimated_ms, unknown_conf_ms,
		blocks, blocks_source, items, coins, inventory_opens, travel_distance, burst_count, burst_ms_total, longest_burst_ms,
		burst_gap_ms_total, burst_gap_count, burst_blocks_total, break_interval_ms_total, break_interval_count, timeline_stored,
		timeline_folded, settings_json, coal_blocks${hasTarget ? ', target_ms' : ''}) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?${hasTarget ? ', ?' : ''})`,
	).run(
		uuid, e.version, e.trackedMs, e.awayMs, e.stretches,
		e.ms.ACTIVE_MINING, e.ms.TRAVELING, e.ms.INVENTORY_MANAGEMENT, e.ms.WAITING, e.ms.IDLE, e.ms.OTHER, e.ms.UNKNOWN,
		e.confidenceMs.confirmed, e.confidenceMs.estimated, e.confidenceMs.unknown,
		e.blocks, e.blocksSource, e.items, e.coins, e.inventoryOpens, e.travelDistance, e.burstCount, e.burstMsTotal, e.longestBurstMs,
		e.burstGapMsTotal, e.burstGapCount, e.burstBlocksTotal, e.breakIntervalMsTotal, e.breakIntervalCount, e.timelineStored ? 1 : 0,
		e.timelineFolded, JSON.stringify(e.settings), e.coalBlocksOf > 0 ? e.coalBlocks : null,
		...(hasTarget ? [e.targetTrackedMs > 0 ? Math.round(e.targetMs) : null] : []),
	);
	const act = db.prepare(
		'INSERT OR REPLACE INTO session_activity (session_uuid, activity, ms, intervals, confirmed_ms, estimated_ms, unknown_ms) VALUES (?, ?, ?, ?, ?, ?, ?)',
	);
	for (const a of ACTIVITIES) {
		const c = e.activityConfidence?.[a];
		act.run(uuid, a, e.ms[a], e.intervals[a], c ? c.confirmed : null, c ? c.estimated : null, c ? c.unknown : null);
	}
	const burst = db.prepare(
		'INSERT OR REPLACE INTO session_bursts (session_uuid, idx, start_offset_ms, duration_ms, blocks, items, coins) VALUES (?, ?, ?, ?, ?, ?, ?)',
	);
	e.bursts.forEach((b, i) => burst.run(uuid, i, b.startOffsetMs, b.durationMs, b.blocks, b.items, b.coins));
}

/**
 * Fills the efficiency tables from sessions already in the database (their stored raw_json).
 * Old sessions without an efficiency object get nothing: no efficiency numbers are invented.
 */
export function backfillEfficiency(db: DatabaseSync): number {
	const rows = db
		.prepare('SELECT uuid, raw_json FROM sessions WHERE uuid NOT IN (SELECT session_uuid FROM session_efficiency)')
		.all() as { uuid: string; raw_json: string }[];
	let n = 0;
	for (const r of rows) {
		let raw: any;
		try {
			raw = JSON.parse(r.raw_json);
		} catch {
			continue;
		}
		const { efficiency } = parseEfficiency(raw?.efficiency);
		if (!efficiency) continue;
		writeEfficiency(db, r.uuid, efficiency);
		n++;
	}
	return n;
}

/** Migration 3: reads coalBlocks (mod 2.13.0+) from the stored raw_json of sessions already imported. */
export function backfillCoalBlocks(db: DatabaseSync): number {
	const rows = db
		.prepare('SELECT s.uuid, s.raw_json FROM sessions s JOIN session_efficiency e ON e.session_uuid = s.uuid')
		.all() as { uuid: string; raw_json: string }[];
	const upd = db.prepare('UPDATE session_efficiency SET coal_blocks = ? WHERE session_uuid = ?');
	let n = 0;
	for (const r of rows) {
		let raw: any;
		try {
			raw = JSON.parse(r.raw_json);
		} catch {
			continue;
		}
		const { efficiency } = parseEfficiency(raw?.efficiency);
		if (!efficiency || efficiency.coalBlocksOf <= 0) continue;
		upd.run(efficiency.coalBlocks, r.uuid);
		n++;
	}
	return n;
}

/**
 * Migration 4 (app 1.10.0): every session gets its mining method (from the saved label, else worked
 * out from its drops) and the route moves to its own column; efficiency gets the time spent breaking
 * that method's blocks. All read again from the stored raw_json, so nothing is invented.
 */
export function backfillMiningMethod(db: DatabaseSync): number {
	const rows = db.prepare('SELECT uuid, raw_json FROM sessions').all() as { uuid: string; raw_json: string }[];
	const upd = db.prepare('UPDATE sessions SET method = ?, method_source = ?, route = ? WHERE uuid = ?');
	const updEff = db.prepare('UPDATE session_efficiency SET target_ms = ? WHERE session_uuid = ?');
	let n = 0;
	for (const r of rows) {
		const p = parseSessionFile(r.raw_json, Number.MAX_SAFE_INTEGER);
		if (!p.ok) continue;
		upd.run(p.session.method, p.session.methodSource, p.session.route, r.uuid);
		const e = p.session.efficiency;
		if (e) updEff.run(e.targetTrackedMs > 0 ? Math.round(e.targetMs) : null, r.uuid);
		n++;
	}
	return n;
}
