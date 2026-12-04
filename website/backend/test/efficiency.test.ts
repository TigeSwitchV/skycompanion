import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';
import { MIGRATIONS, migrate } from '../src/db/database.js';
import { ACTIVITIES, parseEfficiency } from '../src/import/efficiency.js';
import { computeMetrics, opportunityCost, sumTotals } from '../src/services/efficiency.js';

process.env.NODE_ENV = 'test';

/** Efficiency objects written by the mod itself (copied from the mod's test resources). */
const GOLDEN = JSON.parse(fs.readFileSync(path.join(__dirname, 'fixtures', 'efficiency-golden.json'), 'utf8')) as {
	cases: { name: string; efficiency: any }[];
};
const golden = (name: string) => structuredClone(GOLDEN.cases.find((c) => c.name === name)!.efficiency);

let tmp: string, sessionsDir: string, app: App;

function session(uuid: string, start: string, minutes: number, extra: Record<string, unknown> = {}) {
	const startedAt = new Date(start);
	const endedAt = new Date(startedAt.getTime() + minutes * 60_000);
	return {
		formatVersion: 2, id: `x-${uuid.slice(0, 8)}`, uuid, status: 'completed', modVersion: '2.9.0',
		startedAt: startedAt.toISOString(), endedAt: endedAt.toISOString(), inProgress: false, durationMs: minutes * 60_000,
		activeMs: minutes * 60_000, coins: 1000, expenses: 0, priceMode: 'INSTASELL', unresolvedStashItems: 0,
		areas: ['Crystal Hollows'], primaryArea: 'Crystal Hollows', method: 'untagged',
		materials: { COAL: { units: 500, coins: 1000, inventory: 0, sacks: 500, stash: 0, unitsConfirmed: 500, unitsEstimated: 0, pricePerUnit: 2, priceSource: 'INSTASELL', npcValue: 500 } },
		samples: [],
		...extra,
	};
}

/** A minimal efficiency object with chosen activity times (ms) and coins. */
function eff(ms: Partial<Record<string, number>>, coins: number, blocks = 0) {
	const activityMs: Record<string, number> = {};
	let total = 0;
	for (const a of ACTIVITIES) {
		activityMs[a] = ms[a] ?? 0;
		total += activityMs[a];
	}
	return {
		efficiencyVersion: 1, trackedMs: total, awayMs: 0, stretches: 1, activityMs, activityIntervals: {},
		confidenceMs: { confirmed: total - (ms.UNKNOWN ?? 0), estimated: 0, unknown: ms.UNKNOWN ?? 0 },
		blocks, items: 0, coins, inventoryOpens: 0, travelDistance: 0,
		bursts: { count: 0, longestMs: 0, list: [] }, timelineStored: false, timelineFolded: 0,
	};
}

function write(name: string, obj: unknown) {
	fs.writeFileSync(path.join(sessionsDir, name), typeof obj === 'string' ? obj : JSON.stringify(obj));
}

async function get(url: string) {
	const r = await app.server.inject({ method: 'GET', url });
	return { status: r.statusCode, body: r.json() };
}

async function startApp() {
	app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir, host: '127.0.0.1', port: 3999, webDir: null, network: false, allowedHosts: [] });
	app.importer.stopAuto();
	await app.importer.scan('test');
}

beforeEach(() => {
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-eff-'));
	sessionsDir = path.join(tmp, 'sessions');
	fs.mkdirSync(sessionsDir);
	fs.mkdirSync(path.join(tmp, 'data'));
});

afterEach(async () => {
	if (app) await app.close();
	app = undefined as unknown as App;
	fs.rmSync(tmp, { recursive: true, force: true });
});

const H = 60 * 60_000;
const U1 = '11111111-1111-4111-8111-111111111111';
const U2 = '22222222-2222-4222-8222-222222222222';
const U3 = '33333333-3333-4333-8333-333333333333';

describe('same numbers as the mod', () => {
	for (const c of GOLDEN.cases) {
		it(`reproduces the mod's metrics: ${c.name}`, () => {
			const { efficiency, error } = parseEfficiency(c.efficiency);
			expect(error).toBeNull();
			const m = computeMetrics(efficiency!);
			const want = c.efficiency.metrics as Record<string, number | undefined>;
			const got: Record<string, number | null> = {
				activeMiningPercent: m.activeMiningPercent, travelPercent: m.travelPercent, inventoryPercent: m.inventoryPercent,
				downtimePercent: m.downtimePercent, coveragePercent: m.coveragePercent, blocksPerTotalMinute: m.blocksPerTotalMinute,
				blocksPerActiveMinute: m.blocksPerActiveMinute, itemsPerTotalHour: m.itemsPerTotalHour, itemsPerActiveHour: m.itemsPerActiveHour,
				profitPerTotalHour: m.profitPerTotalHour, profitPerActiveHour: m.profitPerActiveHour,
				coalSharePercent: m.coalSharePercent, efficiencyPercent: m.efficiencyPercent,
			};
			for (const [k, v] of Object.entries(got)) {
				// The mod leaves out a metric when there is nothing to divide by; we must give null then.
				if (want[k] === undefined) expect(v, k).toBeNull();
				else expect(v, k).toBeCloseTo(want[k]!, 2);
			}
			const b = c.efficiency.bursts;
			expect(m.burstCount).toBe(b.count);
			expect(m.longestBurstMs).toBe(b.longestMs);
			for (const [k, mine] of [['avgMs', m.avgBurstMs], ['avgGapMs', m.avgGapBetweenBurstsMs], ['avgBreakIntervalMs', m.avgBreakIntervalMs], ['blocksPerMinute', m.avgBurstBlocksPerMinute]] as const) {
				if (b[k] === undefined) expect(mine, k).toBeNull();
				else expect(mine, k).toBeCloseTo(b[k], 2);
			}
			// Durations add up to tracked time.
			expect(ACTIVITIES.reduce((s, a) => s + m.ms[a], 0)).toBe(c.efficiency.trackedMs);
		});
	}
});

describe('formulas', () => {
	it('aggregates weigh sessions by time, not by count', () => {
		const a = parseEfficiency(eff({ ACTIVE_MINING: 0.8 * H, IDLE: 0.2 * H }, 0)).efficiency!;
		const b = parseEfficiency(eff({ ACTIVE_MINING: 1.2 * H, IDLE: 1.8 * H }, 0)).efficiency!;
		expect(computeMetrics(sumTotals([a, b])).activeMiningPercent).toBeCloseTo(50, 9);
	});

	it('zero tracked time gives no numbers, not errors', () => {
		const m = computeMetrics(sumTotals([]));
		expect(m.totalMs).toBe(0);
		expect(m.activeMiningPercent).toBeNull();
		expect(m.profitPerActiveHour).toBeNull();
		expect(m.coveragePercent).toBeNull();
	});

	it('opportunity cost uses each session\'s own active rate and skips thin sessions', () => {
		const good = parseEfficiency(eff({ ACTIVE_MINING: H, TRAVELING: 0.25 * H, IDLE: 0.5 * H }, 2_000_000)).efficiency!;
		const thin = parseEfficiency(eff({ ACTIVE_MINING: 2 * 60_000, IDLE: H }, 50_000)).efficiency!;
		const o = opportunityCost([good, thin]);
		expect(o.sessionsUsed).toBe(1);
		expect(o.sessionsSkipped).toBe(1);
		expect(o.byActivity.TRAVELING).toBeCloseTo(500_000, 6);
		expect(o.byActivity.IDLE).toBeCloseTo(1_000_000, 6);
		expect(o.total).toBeCloseTo(1_500_000, 6);
		expect(o.assumption).toMatch(/Estimate/);
	});

	it('coins per block measures route quality and skips sessions without a block count', () => {
		const good = parseEfficiency(eff({ ACTIVE_MINING: 0.8 * H, IDLE: 0.2 * H }, 2_736_000, 7200)).efficiency!;
		const bad = parseEfficiency(eff({ ACTIVE_MINING: 0.8 * H, IDLE: 0.2 * H }, 720_000, 7200)).efficiency!;
		const noHook = parseEfficiency(eff({ ACTIVE_MINING: H }, 5_000_000, 0)).efficiency!;
		const g = computeMetrics(good), b = computeMetrics(bad);
		expect(g.blocksPerActiveMinute).toBe(b.blocksPerActiveMinute);
		expect(g.coinsPerBlock).toBeCloseTo(380);
		expect(b.coinsPerBlock).toBeCloseTo(100);
		// profit per tracked hour = active share x blocks per active minute x 60 x coins per block
		expect((g.activeMiningPercent! / 100) * g.blocksPerActiveMinute! * 60 * g.coinsPerBlock!).toBeCloseTo(g.profitPerTotalHour!);
		const all = computeMetrics(sumTotals([good, bad, noHook]));
		expect(all.coinsPerBlock).toBeCloseTo(240);
		expect(all.coinsWithoutBlocks).toBe(5_000_000);
		expect(computeMetrics(noHook).coinsPerBlock).toBeNull();
		expect(computeMetrics(sumTotals([sumTotals([good]), bad])).coinsPerBlock).toBeCloseTo(240);
	});

	it('efficiency % is uptime x coal share and only uses sessions that saved a coal count', () => {
		const withCoal = (coal: number, blocks: number) => ({ ...eff({ ACTIVE_MINING: 0.8 * H, IDLE: 0.2 * H }, 1_000_000, blocks), coalBlocks: coal });
		const good = parseEfficiency(withCoal(4320, 7200)).efficiency!;
		const bad = parseEfficiency(withCoal(1080, 7200)).efficiency!;
		const old = parseEfficiency(eff({ ACTIVE_MINING: 0.1 * H, IDLE: 0.9 * H }, 1_000_000, 500)).efficiency!;
		expect(computeMetrics(good).efficiencyPercent).toBeCloseTo(48);
		expect(computeMetrics(bad).efficiencyPercent).toBeCloseTo(12);
		expect(computeMetrics(bad).coalSharePercent).toBeCloseTo(15);
		expect(computeMetrics(old).efficiencyPercent).toBeNull();
		const all = computeMetrics(sumTotals([good, bad, old]));
		expect(all.coalSharePercent).toBeCloseTo(37.5);
		expect(all.efficiencyPercent).toBeCloseTo(30);
		expect(all.efficiencyTrackedMs).toBe(2 * H);
	});

	it('a malformed efficiency object is rejected without inventing numbers', () => {
		const bad = eff({ ACTIVE_MINING: 1000 }, 0);
		bad.trackedMs = 5000; // does not match the activity times
		expect(parseEfficiency(bad).efficiency).toBeNull();
		expect(parseEfficiency('nope').efficiency).toBeNull();
		expect(parseEfficiency(undefined)).toEqual({ efficiency: null, error: null });
	});
});

describe('import, API and migration', () => {
	it('imports efficiency data and serves the overview, session timeline and trend', async () => {
		write('a.json', session(U1, '2026-11-15T10:00:00Z', 10, { efficiency: golden('mixed session') }));
		write('old.json', session(U2, '2026-11-14T10:00:00Z', 30)); // saved before 2.9.0
		await startApp();
		const o = (await get('/api/efficiency')).body;
		expect(o.sessions).toBe(1);
		expect(o.sessionsWithoutData).toBe(1);
		const g = golden('mixed session');
		expect(o.totals.totalMs).toBe(g.trackedMs);
		expect(o.totals.activeMiningPercent).toBeCloseTo(g.metrics.activeMiningPercent, 2);
		expect(o.allocation.reduce((s: number, x: any) => s + x.ms, 0)).toBe(g.trackedMs);
		expect(o.notes.join(' ')).toMatch(/before mod 2.9.0/);

		const s = (await get(`/api/efficiency/sessions/${U1}`)).body;
		expect(s.available).toBe(true);
		const start = Date.parse('2026-11-15T10:00:00Z');
		expect(s.timeline.length).toBe(g.timeline.length);
		let sum = 0, prevEnd = 0;
		for (const r of s.timeline) {
			expect(r.start).toBeGreaterThanOrEqual(start);
			expect(r.start).toBeGreaterThanOrEqual(prevEnd);
			expect(r.end - r.start).toBe(r.durationMs);
			prevEnd = r.end;
			sum += r.durationMs;
		}
		expect(sum).toBe(g.trackedMs);
		expect(s.bursts.length).toBe(g.bursts.count);
		expect(s.timeline.some((r: any) => r.label === 'Mining Sack' && r.activity === 'INVENTORY_MANAGEMENT')).toBe(true);

		const old = (await get(`/api/efficiency/sessions/${U2}`)).body;
		expect(old.available).toBe(false);
		expect((await get('/api/efficiency/sessions/99999999-9999-4999-8999-999999999999')).status).toBe(404);

		const t = (await get('/api/efficiency/trend?bucket=day')).body;
		expect(t.points.length).toBe(1);
	});

	it('a copy of the same session file is not counted twice', async () => {
		const s = session(U1, '2026-11-15T10:00:00Z', 10, { efficiency: golden('mixed session') });
		write('a.json', s);
		write('a-copy.json', s);
		await startApp();
		const o = (await get('/api/efficiency')).body;
		expect(o.sessions).toBe(1);
		expect(o.totals.totalMs).toBe(golden('mixed session').trackedMs);
	});

	it('an autosaved in-progress file replaces its efficiency rows instead of adding to them', async () => {
		write('a.json', session(U1, '2026-11-15T10:00:00Z', 10, { status: 'in_progress', efficiency: eff({ ACTIVE_MINING: 60_000 }, 10) }));
		await startApp();
		expect((await get('/api/efficiency')).body.totals.totalMs).toBe(60_000);
		write('a.json', session(U1, '2026-11-15T10:00:00Z', 11, { efficiency: eff({ ACTIVE_MINING: 120_000, IDLE: 30_000 }, 20) }));
		fs.utimesSync(path.join(sessionsDir, 'a.json'), new Date(), new Date(Date.now() + 5000));
		await app.importer.scan('test');
		app.analytics.invalidate();
		expect((await get('/api/efficiency')).body.totals.totalMs).toBe(150_000);
	});

	it('filters by date, area and method, and compares sessions, ranges and groups', async () => {
		write('a.json', session(U1, '2026-11-10T10:00:00Z', 60, { method: 'route A', efficiency: eff({ ACTIVE_MINING: 0.9 * H, TRAVELING: 0.1 * H }, 3_000_000, 9000) }));
		write('b.json', session(U2, '2026-11-15T10:00:00Z', 60, { method: 'route B', materials: { RUBY: { units: 50, coins: 1000 } }, primaryArea: 'Dwarven Mines', areas: ['Dwarven Mines'], efficiency: eff({ ACTIVE_MINING: 0.5 * H, IDLE: 0.5 * H }, 1_000_000, 3000) }));
		write('c.json', session(U3, '2026-11-15T12:00:00Z', 30)); // no efficiency
		await startApp();
		const from = Date.parse('2026-11-14T00:00:00Z');
		const recent = (await get(`/api/efficiency?from=${from}`)).body;
		expect(recent.sessions).toBe(1);
		expect(recent.totals.activeMiningPercent).toBeCloseTo(50, 6);
		expect((await get('/api/efficiency?method=Coal')).body.totals.activeMiningPercent).toBeCloseTo(90, 6);
		expect((await get('/api/efficiency?area=Dwarven%20Mines')).body.sessions).toBe(1);

		const cs = (await get(`/api/compare/sessions?a=${U1}&b=${U3}`)).body;
		expect(cs.efficiency.a.activeMiningPercent).toBeCloseTo(90, 6);
		expect(cs.efficiency.b).toBeNull();

		const cr = (await get(`/api/compare/ranges?a.to=${from}&b.from=${from}`)).body;
		expect(cr.efficiency.a.metrics.profitPerActiveHour).toBeCloseTo(3_000_000 / 0.9, 3);
		expect(cr.efficiency.b.sessionsWithoutData).toBe(1);

		const groups = (await get('/api/compare/groups?by=method')).body;
		expect(groups.efficiency.map((g: any) => g.name).sort()).toEqual(['Coal', 'Gemstones']);
		const all = (await get('/api/efficiency')).body;
		expect(all.totals.activeMiningPercent).toBeCloseTo(70, 6); // 1.4 h of 2 h
		expect(all.opportunityCost.sessionsUsed).toBe(2);
	});

	it('a broken efficiency object does not stop the session importing', async () => {
		const bad = eff({ ACTIVE_MINING: 1000 }, 0);
		bad.trackedMs = 9999;
		write('a.json', session(U1, '2026-11-15T10:00:00Z', 10, { efficiency: bad }));
		await startApp();
		expect((await get('/api/sessions')).body.total).toBe(1);
		expect((await get('/api/efficiency')).body.sessionsWithoutData).toBe(1);
	});

	it('migrations 2 and 3 back-fill sessions already in an older database, and leaves old sessions alone', () => {
		const file = path.join(tmp, 'old.db');
		const db = new DatabaseSync(file);
		db.exec('PRAGMA foreign_keys = ON; CREATE TABLE schema_migrations (version INTEGER PRIMARY KEY, name TEXT NOT NULL, applied_at INTEGER NOT NULL)');
		db.exec(MIGRATIONS[0].sql);
		db.prepare('INSERT INTO schema_migrations VALUES (1, ?, ?)').run('initial', Date.now());
		const insert = db.prepare(
			`INSERT INTO sessions (uuid, file_id, file_name, format_version, uuid_source, status, started_at, ended_at, duration_ms, active_ms, coins, expenses, method, has_price_snapshot, imported_at, raw_json)
			VALUES (?, 'x', ?, 2, 'file', 'completed', 0, 1, 1, 1, 0, 0, 'untagged', 0, 0, ?)`,
		);
		insert.run(U1, 'a.json', JSON.stringify({ efficiency: golden('mixed session') }));
		insert.run(U2, 'b.json', JSON.stringify({ formatVersion: 1 }));
		migrate(db);
		const rows = db.prepare('SELECT session_uuid, tracked_ms FROM session_efficiency').all() as any[];
		expect(rows).toEqual([{ session_uuid: U1, tracked_ms: golden('mixed session').trackedMs }]);
		expect((db.prepare('SELECT COUNT(*) AS n FROM session_activity WHERE session_uuid = ?').get(U1) as any).n).toBe(7);
		expect((db.prepare('SELECT MAX(version) AS v FROM schema_migrations').get() as any).v).toBe(7);
		expect((db.prepare('SELECT coal_blocks FROM session_efficiency WHERE session_uuid = ?').get(U1) as any).coal_blocks).toBe(golden('mixed session').coalBlocks);
		db.close();
	});

	it('migration 3 adds the coal count to a database already at version 2', () => {
		const file = path.join(tmp, 'v2.db');
		const db = new DatabaseSync(file);
		db.exec('PRAGMA foreign_keys = ON; CREATE TABLE schema_migrations (version INTEGER PRIMARY KEY, name TEXT NOT NULL, applied_at INTEGER NOT NULL)');
		db.exec(MIGRATIONS[0].sql);
		db.exec(MIGRATIONS[1].sql);
		db.prepare('INSERT INTO schema_migrations VALUES (1, ?, ?), (2, ?, ?)').run('initial', 0, 'efficiency', 0);
		const insert = db.prepare(
			`INSERT INTO sessions (uuid, file_id, file_name, format_version, uuid_source, status, started_at, ended_at, duration_ms, active_ms, coins, expenses, method, has_price_snapshot, imported_at, raw_json)
			VALUES (?, 'x', ?, 2, 'file', 'completed', 0, 1, 1, 1, 0, 0, 'untagged', 0, 0, ?)`,
		);
		const noCoal = golden('break in the middle');
		delete noCoal.coalBlocks;
		insert.run(U1, 'a.json', JSON.stringify({ efficiency: golden('mixed session') }));
		insert.run(U2, 'b.json', JSON.stringify({ efficiency: noCoal }));
		migrate(db);
		const rows = db.prepare('SELECT session_uuid, coal_blocks FROM session_efficiency ORDER BY session_uuid').all() as any[];
		expect(rows).toEqual([{ session_uuid: U1, coal_blocks: 40 }, { session_uuid: U2, coal_blocks: null }]);
		db.close();
	});
});
