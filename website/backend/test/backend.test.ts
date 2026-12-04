import { recentRate, hoursPerDay } from '../src/services/data.js';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';
import { derivedUuid, parseSessionFile } from '../src/import/schema.js';

process.env.NODE_ENV = 'test';

const H = { 'x-mining-analytics': '1' };
let tmp: string, sessionsDir: string, app: App;

function v1(id: string, start: string, minutes: number, coal: number, stone: number, extra: Record<string, unknown> = {}) {
	const startedAt = new Date(start);
	const endedAt = new Date(startedAt.getTime() + minutes * 60_000);
	return {
		formatVersion: 1, id, modVersion: '2.5.2', startedAt: startedAt.toISOString(), endedAt: endedAt.toISOString(), inProgress: false,
		activeMs: minutes * 60_000, coins: coal * 2 + stone * 1, expenses: 0, priceMode: 'INSTASELL', unresolvedStashItems: 0, areas: ['Crystal Hollows'],
		materials: {
			...(coal ? { COAL: { units: coal, coins: coal * 2, inventory: 0, sacks: coal / 2, stash: coal / 2 } } : {}),
			...(stone ? { HARD_STONE: { units: stone, coins: stone, inventory: 0, sacks: stone, stash: 0 } } : {}),
		},
		samples: [{ t: 60_000, coins: 10 }],
		...extra,
	};
}

function v2(uuid: string, start: string, minutes: number, coal: number, extra: Record<string, unknown> = {}) {
	const base = v1(`x-${uuid.slice(0, 8)}`, start, minutes, coal, 0);
	return {
		...base, formatVersion: 2, uuid, status: 'completed', durationMs: minutes * 60_000, blocksMined: coal / 4, primaryArea: 'Crystal Hollows', method: 'untagged',
		materials: { COAL: { ...(base.materials as any).COAL, unitsConfirmed: coal, unitsEstimated: 0, pricePerUnit: 2, priceSource: 'INSTASELL', npcValue: coal } },
		...extra,
	};
}

function write(name: string, obj: unknown) {
	fs.writeFileSync(path.join(sessionsDir, name), typeof obj === 'string' ? obj : JSON.stringify(obj));
}

async function newApp() {
	app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir, host: '127.0.0.1', port: 3999, webDir: null, network: false, allowedHosts: [] });
	app.importer.stopAuto();
	return app;
}

async function get(url: string) {
	const r = await app.server.inject({ method: 'GET', url });
	return { status: r.statusCode, body: r.json() };
}

async function post(url: string, payload?: unknown, headers = H) {
	const r = await app.server.inject({ method: 'POST', url, payload: payload as any, headers });
	return { status: r.statusCode, body: r.json() };
}

beforeEach(async () => {
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-'));
	sessionsDir = path.join(tmp, 'sessions');
	fs.mkdirSync(sessionsDir);
	fs.mkdirSync(path.join(tmp, 'data'));
	await newApp();
});

afterEach(async () => {
	await app.close();
	fs.rmSync(tmp, { recursive: true, force: true });
});

describe('session file parsing', () => {
	it('accepts format 1 with a stable derived uuid and format 2 with its own', () => {
		const a = parseSessionFile(JSON.stringify(v1('20261114-100000', '2026-11-14T10:00:00Z', 30, 1000, 500)));
		expect(a.ok).toBe(true);
		if (a.ok) {
			expect(a.session.uuid).toBe(derivedUuid('20261114-100000'));
			expect(a.session.uuidSource).toBe('derived');
			expect(a.session.hasPriceSnapshot).toBe(false);
			expect(a.session.durationMs).toBe(30 * 60_000);
		}
		const b = parseSessionFile(JSON.stringify(v2('3f9c2a1b-0000-4000-8000-000000000001', '2026-11-15T10:00:00Z', 10, 400)));
		expect(b.ok && b.session.uuid).toBe('3f9c2a1b-0000-4000-8000-000000000001');
		expect(b.ok && b.session.hasPriceSnapshot).toBe(true);
	});

	it('rejects broken files with a reason', () => {
		expect(parseSessionFile('{{{').ok).toBe(false);
		const r = parseSessionFile(JSON.stringify({ formatVersion: 1, id: 'x' }));
		expect(r.ok).toBe(false);
		if (!r.ok) expect(r.error).toContain('startedAt');
	});

	it('marks an in-progress session that stopped being saved as interrupted', () => {
		const r = parseSessionFile(JSON.stringify(v1('a', '2026-11-14T10:00:00Z', 5, 10, 0, { inProgress: true })), Date.parse('2026-11-14T12:00:00Z'));
		expect(r.ok && r.session.status).toBe('interrupted');
	});
});

describe('import', () => {
	it('imports valid files, skips invalid ones without stopping, and never duplicates', async () => {
		write('20261114-100000.json', v1('20261114-100000', '2026-11-14T10:00:00Z', 30, 1000, 500));
		write('20261115-100000-3f9c2a1b.json', v2('3f9c2a1b-0000-4000-8000-000000000001', '2026-11-15T10:00:00Z', 10, 400));
		write('broken.json', '{ not json');
		write('notes.txt', 'ignored');

		let r = await app.importer.scan('test');
		expect(r).toMatchObject({ scanned: 3, imported: 2, failed: 1 });
		r = await app.importer.scan('test');
		expect(r).toMatchObject({ imported: 0, updated: 0, unchanged: 2 });

		// A copy of a file under another name is the same session.
		fs.copyFileSync(path.join(sessionsDir, '20261114-100000.json'), path.join(sessionsDir, 'copy.json'));
		r = await app.importer.scan('test');
		expect(r.duplicates).toBe(1);

		const st = (await get('/api/import/status')).body;
		expect(st.importedSessions).toBe(2);
		expect(st.pendingFiles).toBe(0);
		expect(st.failedFiles).toHaveLength(1);
		expect(st.failedFiles[0].fileName).toBe('broken.json');
		expect(st.lastSuccessAt).toBeGreaterThan(0);
	});

	it('updates a session as the mod autosaves it, and drops it if the mod discards it', async () => {
		const now = new Date(Date.now() - 60_000).toISOString();
		const s = v2('3f9c2a1b-0000-4000-8000-000000000002', now, 1, 100, { status: 'in_progress', inProgress: true, endedAt: new Date().toISOString() });
		write('run.json', s);
		await app.importer.scan('t');
		expect((await get('/api/sessions')).body.sessions[0].status).toBe('in_progress');

		write('run.json', { ...s, coins: 999, status: 'completed', inProgress: false, endedAt: new Date(Date.now() + 1000).toISOString() });
		fs.utimesSync(path.join(sessionsDir, 'run.json'), new Date(), new Date(Date.now() + 5000));
		expect((await app.importer.scan('t')).updated).toBe(1);
		const list = (await get('/api/sessions')).body;
		expect(list.total).toBe(1);
		expect(list.sessions[0]).toMatchObject({ status: 'completed', coins: 999 });

		// A session reset while running: the mod deletes its in-progress file.
		write('reset.json', { ...s, uuid: '3f9c2a1b-0000-4000-8000-000000000003' });
		await app.importer.scan('t');
		fs.rmSync(path.join(sessionsDir, 'reset.json'));
		expect((await app.importer.scan('t')).removed).toBe(1);
		expect((await get('/api/sessions')).body.total).toBe(1);
	});

	it('keeps the data after a restart and rebuilds to the same numbers', async () => {
		write('a.json', v1('a', '2026-11-14T10:00:00Z', 60, 1000, 500));
		write('b.json', v1('b', '2026-11-14T12:00:00Z', 30, 300, 0));
		await app.importer.scan('t');
		const before = (await get('/api/overview')).body.totals;
		await app.close();
		await newApp();
		expect((await get('/api/overview')).body.totals).toEqual(before);

		expect((await post('/api/rebuild', { confirm: 'nope' })).status).toBe(400);
		const rb = await post('/api/rebuild', { confirm: 'REBUILD' });
		expect(rb.status).toBe(200);
		expect(rb.body.scan.imported).toBe(2);
		expect((await get('/api/overview')).body.totals).toEqual(before);
	});

	it('backs up and restores the database', async () => {
		write('a.json', v1('a', '2026-11-14T10:00:00Z', 60, 1000, 500));
		await app.importer.scan('t');
		const b = await post('/api/backups');
		const name = path.basename(b.body.file);
		write('b.json', v1('b', '2026-11-14T12:00:00Z', 30, 300, 0));
		await app.importer.scan('t');
		expect((await get('/api/sessions')).body.total).toBe(2);
		const r = await post('/api/restore', { name, confirm: 'RESTORE' });
		expect(r.status).toBe(200);
		app.importer.stopAuto();
		expect((await get('/api/sessions')).body.total).toBe(1);
		expect((await post('/api/restore', { name: '../../etc/passwd', confirm: 'RESTORE' })).status).toBe(404);
	});
});

describe('statistics', () => {
	beforeEach(async () => {
		write('a.json', v1('a', '2026-11-10T10:00:00Z', 60, 1000, 600)); // 2600 coins / 1 h
		write('b.json', v1('b', '2026-11-12T10:00:00Z', 30, 500, 0)); // 1000 coins / 0.5 h
		write('c.json', v2('3f9c2a1b-0000-4000-8000-000000000009', '2026-11-14T10:00:00Z', 120, 4000)); // 8000 / 2 h
		write('short.json', v1('short', '2026-11-14T15:00:00Z', 1, 500, 0)); // 1000 in 1 min, too short to rank
		await app.importer.scan('t');
	});

	it('lifetime totals equal the sum of the session records', async () => {
		const o = (await get('/api/overview')).body;
		expect(o.totals.sessions).toBe(4);
		expect(o.totals.coins).toBe(2600 + 1000 + 8000 + 1000);
		expect(o.totals.units).toBe(1600 + 500 + 4000 + 500);
		expect(o.totals.activeMs).toBe((60 + 30 + 120 + 1) * 60_000);
		expect(o.totals.blocksMined).toBe(1000); // only the format 2 session counted blocks
		expect(o.totals.sessionsWithoutBlocks).toBe(3);
		expect(o.bestProfitPerHour.uuid).toBe('3f9c2a1b-0000-4000-8000-000000000009'); // 4000/h; the 1-minute session is excluded
		expect(o.xp.available).toBe(false);
	});

	it('filters by date and material, and sorts the history', async () => {
		const from = Date.parse('2026-11-11T00:00:00Z');
		expect((await get(`/api/overview?from=${from}`)).body.totals.sessions).toBe(3);
		expect((await get('/api/sessions?material=HARD_STONE')).body.total).toBe(1);
		const byProfit = (await get('/api/sessions?sort=profit&order=desc')).body.sessions;
		expect(byProfit[0].coins).toBe(8000);
		const asc = (await get('/api/sessions?sort=date&order=asc')).body.sessions;
		expect(asc[0].startedAt).toBe(Date.parse('2026-11-10T10:00:00Z'));
		expect((await get('/api/sessions?q=hard')).body.total).toBe(1);
	});

	it('profit by material uses stored coins, and NPC value only where it was saved', async () => {
		const p = (await get('/api/profit')).body;
		const coal = p.byMaterial.find((m: any) => m.material === 'COAL');
		expect(coal.coins).toBe(2000 + 1000 + 8000 + 1000);
		expect(coal.npcValue).toBe(4000);
		expect(coal.npcCoverage).toBeCloseTo(4000 / 6000);
		expect(p.valuation.sessionsWithPriceSnapshot).toBe(1);
		expect(p.best.coins).toBe(8000);
	});

	it('records, comparisons and goals', async () => {
		const r = (await get('/api/records')).body;
		expect(r.mostCoal.value).toBe(4000);
		expect(r.mostHardStone.value).toBe(600);
		expect(r.longestSession.value).toBe(120 * 60_000);

		const cmp = (await get(`/api/compare/ranges?a.from=${Date.parse('2026-11-10T00:00:00Z')}&a.to=${Date.parse('2026-11-13T00:00:00Z')}&b.from=${Date.parse('2026-11-13T00:00:00Z')}&material=COAL`)).body;
		expect(cmp.a.units).toBe(1500);
		expect(cmp.b.units).toBe(4500);

		expect((await post('/api/goals', { kind: 'units', target: 10 })).status).toBe(400);
		const g = (await post('/api/goals', { kind: 'units', material: 'COAL', target: 12000 })).body.goals[0];
		expect(g.current).toBe(6000);
		expect(g.progress).toBe(0.5);
		expect(g.hoursToGo).toBeGreaterThan(0);
	});

	it('exports every session', async () => {
		const r = await app.server.inject({ method: 'GET', url: '/api/export/sessions.json' });
		expect(JSON.parse(r.body)).toHaveLength(4);
		const csv = await app.server.inject({ method: 'GET', url: '/api/export/analytics.csv' });
		expect(csv.body.trim().split('\n')).toHaveLength(5);
	});
});

describe('collection goals', () => {
	it('start from the Hypixel total read in game and add only gains counted after the reading', async () => {
		const A = '3f9c2a1b-0000-4000-8000-0000000000a1';
		write('old.json', v1('old', '2026-11-10T10:00:00Z', 60, 999, 0)); // before the reading: already inside Hypixel's total
		write('a.json', v2(A, '2026-11-15T10:00:00Z', 60, 300)); // reading taken during this session, when it had 100 coal
		write('b.json', v2('3f9c2a1b-0000-4000-8000-0000000000b2', '2026-11-15T12:00:00Z', 30, 50));
		fs.writeFileSync(path.join(tmp, 'collections.json'), JSON.stringify({
			formatVersion: 1, player: 'KoleeMC',
			collections: { COAL: { name: 'Coal', materials: ['COAL'], latest: { readAt: '2026-11-15T10:20:00Z', total: 1000, yourShare: 900, shares: { KoleeMC: 900, lilRusto: 100 }, sessionUuid: A, sessionUnits: 100 } } },
		}));
		await app.importer.scan('t');
		const cols = (await get('/api/collections')).body.collections;
		const coal = cols.find((c: any) => c.id === 'COAL');
		expect(coal).toMatchObject({ read: true, coopTotal: 1000, yourShare: 900, sinceReading: 250, current: 1150 });
		expect(cols.find((c: any) => c.id === 'HARD_STONE').read).toBe(false);

		const g = (await post('/api/goals', { kind: 'collection', material: 'COAL', target: 2300 })).body.goals[0];
		expect(g).toMatchObject({ current: 1150, progress: 0.5, reached: false });
		expect((await post('/api/goals', { kind: 'collection', material: 'NOPE', target: 5 })).status).toBe(400);

		// Own number = exact co-op total minus the other members' shares (more precise than Hypixel's rounded own share).
		fs.writeFileSync(path.join(tmp, 'collections.json'), JSON.stringify({
			formatVersion: 1, player: 'KoleeMC',
			collections: { COAL: { latest: { readAt: '2026-11-15T10:20:00Z', total: 255018267, yourShare: 253600000, shares: { KoleeMC: 253600000, lilRusto: 1400000, ZphynxWinxy: 74, uhKaido: 0 }, sessionUuid: A, sessionUnits: 100 } } },
		}));
		expect((await get('/api/collections')).body.collections.find((c: any) => c.id === 'COAL').yourShare).toBe(255018267 - 1400000 - 74);
	});

	it('mod 3.16.0: any collection, from the pickup counter, approximate readings and old Lapis keys', async () => {
		const today = new Date();
		const d = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`;
		fs.writeFileSync(path.join(tmp, 'collections.json'), JSON.stringify({
			formatVersion: 1, player: 'KoleeMC',
			collections: {
				WHEAT: { name: 'Wheat', latest: { readAt: '2026-11-15T10:20:00Z', total: 8600000, yourShare: 8600000, shares: { KoleeMC: 8600000 }, approx: true, counterAt: 1000 } },
				INK_SACK: { name: 'Lapis Lazuli', latest: { readAt: '2026-11-15T10:20:00Z', total: 50, yourShare: 50, shares: { KoleeMC: 50 } } },
			},
			counter: { WHEAT: { units: 31000, activeMs: 1800000, days: { [d]: [30000, 1800000] } } },
		}));
		const cols = (await get('/api/collections')).body.collections;
		const wheat = cols.find((c: any) => c.id === 'WHEAT');
		expect(wheat).toMatchObject({ read: true, category: 'Farming', counted: true, approx: true, sinceReading: 30000, current: 8630000, coopTotal: null });
		expect(wheat.rate.perHour).toBeCloseTo(60000);
		expect(cols.find((c: any) => c.id === 'INK_SACK:4')).toMatchObject({ read: true, name: 'Lapis Lazuli', current: 50 });
		expect(cols.find((c: any) => c.id === 'ROTTEN_FLESH')).toBeUndefined(); // never read: not listed
		const g = (await post('/api/goals', { kind: 'collection', material: 'WHEAT', target: 8690000 })).body.goals.find((x: any) => x.material === 'WHEAT');
		expect(g.current).toBe(8630000);
		expect(g.hoursToGo).toBeCloseTo(1); // 60k left at 60k per hour of collecting
		expect(g.etaDate).toBeGreaterThan(Date.now());
		expect(g.rate.days).toBe(1);
	});
});

describe('safety', () => {
	it('refuses changes without the app header', async () => {
		expect((await post('/api/import/scan', undefined, {} as any)).status).toBe(403);
		expect((await post('/api/import/scan')).status).toBe(200);
	});
});

describe('time to goal', () => {
	const H = 3_600_000;
	const D = 86_400_000;
	const now = Date.parse('2026-11-16T20:00:00Z');
	const s = (startedAt: number, activeMs: number, mats: Record<string, number>) =>
		({ startedAt, activeMs, profit: 0, materials: Object.fromEntries(Object.entries(mats).map(([k, v]) => [k, { units: v }])) }) as any;

	it('averages the last 10 sessions that mined it, per active hour', () => {
		const list = [s(now - H, 2 * H, { RUBY: 500 })];
		for (let i = 0; i < 12; i++) list.push(s(now - (i + 2) * D, H, { COAL: i < 10 ? 100 : 100_000 }));
		list.push(s(now - 30_000, 30_000, { COAL: 99_999 })); // too short to count
		const r = recentRate(list, (x) => x.materials.COAL?.units ?? 0);
		expect(r).toEqual({ perHour: 100, sessions: 10 });
		expect(recentRate(list, (x) => x.materials.MITHRIL?.units ?? 0)).toBeNull();
	});

	it('hours a day over the last two weeks, or since the first session', () => {
		expect(hoursPerDay([s(now - D / 2, 3 * H, {}), s(now - 2 * D, H, {})], now)).toBeCloseTo(2);
		expect(hoursPerDay([s(now - D, 7 * H, {}), s(now - 30 * D, 50 * H, {})], now)).toBeCloseTo(0.5);
		expect(hoursPerDay([], now)).toBe(0);
	});
});

describe('default session folder', () => {
	it('treats the old TEST instance folder as a built-in default, not a user choice', async () => {
		const { isOldDefaultSessionsDir } = await import('../src/config.js');
		expect(isOldDefaultSessionsDir('C:\\Users\\krbat\\AppData\\Roaming\\PrismLauncher\\instances\\TEST\\minecraft\\config\\coaltracker\\sessions')).toBe(true);
		expect(isOldDefaultSessionsDir('C:\\Users\\krbat\\AppData\\Roaming\\PrismLauncher\\instances\\26.2\\minecraft\\config\\coaltracker\\sessions')).toBe(false);
		expect(isOldDefaultSessionsDir('D:\\my\\sessions')).toBe(false);
	});

	it('prefers the 26.2 Prism instance', async () => {
		const { defaultSessionsDir } = await import('../src/config.js');
		const old = process.env.APPDATA;
		const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-appdata-'));
		try {
			process.env.APPDATA = tmp;
			const want = path.join(tmp, 'PrismLauncher', 'instances', '26.2', 'minecraft', 'config', 'coaltracker', 'sessions');
			expect(defaultSessionsDir()).toBe(want);
			fs.mkdirSync(path.join(tmp, 'PrismLauncher', 'instances', 'TEST', 'minecraft', 'config', 'coaltracker', 'sessions'), { recursive: true });
			fs.mkdirSync(want, { recursive: true });
			expect(defaultSessionsDir()).toBe(want);
		} finally {
			if (old === undefined) delete process.env.APPDATA;
			else process.env.APPDATA = old;
			fs.rmSync(tmp, { recursive: true, force: true });
		}
	});
});
