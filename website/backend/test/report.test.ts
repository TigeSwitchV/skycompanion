import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';
import { bestStretch, weekStartOf } from '../src/services/report.js';

process.env.NODE_ENV = 'test';

const H = { 'x-mining-analytics': '1' };
let tmp: string, sessionsDir: string, app: App;

/** A format 2 session: coal at 2 coins, local start time `start` (no zone = local). */
function session(uuid: string, start: string, minutes: number, coal: number, extra: Record<string, unknown> = {}) {
	const startedAt = new Date(start);
	const endedAt = new Date(startedAt.getTime() + minutes * 75_000);
	return {
		formatVersion: 2, id: `x-${uuid.slice(0, 8)}`, uuid, status: 'completed', modVersion: '2.17.0', startedAt: startedAt.toISOString(), endedAt: endedAt.toISOString(),
		inProgress: false, durationMs: minutes * 75_000, activeMs: minutes * 60_000, coins: coal * 2, expenses: 0, priceMode: 'INSTASELL', unresolvedStashItems: 0,
		areas: ['Crystal Hollows'], primaryArea: 'Crystal Hollows', method: 'untagged', miningMethod: 'Coal',
		materials: { COAL: { units: coal, coins: coal * 2, inventory: 0, sacks: coal, stash: 0, unitsConfirmed: coal, unitsEstimated: 0, pricePerUnit: 2, priceSource: 'INSTASELL', npcValue: coal } },
		samples: [{ t: 0, coins: 0 }, { t: 120_000, coins: coal * 0.1 }, { t: 240_000, coins: coal * 0.6 }, { t: minutes * 60_000, coins: coal * 2 }],
		...extra,
	};
}

function write(name: string, obj: unknown) {
	fs.writeFileSync(path.join(sessionsDir, name), JSON.stringify(obj));
}

async function get(url: string) {
	const r = await app.server.inject({ method: 'GET', url });
	return { status: r.statusCode, body: r.json() };
}

beforeEach(async () => {
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-r-'));
	sessionsDir = path.join(tmp, 'sessions');
	fs.mkdirSync(sessionsDir);
	fs.mkdirSync(path.join(tmp, 'data'));
	app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir, host: '127.0.0.1', port: 3999, webDir: null, network: false, allowedHosts: [] });
	app.importer.stopAuto();
});

afterEach(async () => {
	await app.close();
	fs.rmSync(tmp, { recursive: true, force: true });
});

describe('weekly report and session recap', () => {
	it('weeks start on Monday at local midnight', () => {
		const sat = new Date(2026, 10, 21, 15, 0).getTime();
		expect(weekStartOf(sat)).toBe(new Date(2026, 10, 16).getTime());
		expect(weekStartOf(new Date(2026, 10, 16, 0, 0).getTime())).toBe(new Date(2026, 10, 16).getTime());
		expect(weekStartOf(new Date(2026, 10, 22, 23, 59).getTime())).toBe(new Date(2026, 10, 16).getTime());
	});

	it('best stretch is the fastest two minutes of mining', () => {
		expect(bestStretch([{ t: 0, coins: 0 }, { t: 120_000, coins: 100 }, { t: 240_000, coins: 600 }])).toBe(15_000);
		expect(bestStretch([{ t: 0, coins: 0 }])).toBeNull();
	});

	it('totals the week, compares with last week and lists goals moved', async () => {
		write('a.json', session('aaaaaaaa-0000-4000-8000-000000000001', '2026-11-17T12:00:00', 60, 10_000, { coleweight: { gained: 2.5 }, efficiency: { trackedMs: 3_600_000, metrics: { efficiencyPercent: 80 } } }));
		write('b.json', session('aaaaaaaa-0000-4000-8000-000000000002', '2026-11-19T12:00:00', 30, 8_000, { efficiency: { trackedMs: 1_800_000, metrics: { efficiencyPercent: 50 } } }));
		write('c.json', session('aaaaaaaa-0000-4000-8000-000000000003', '2026-11-11T12:00:00', 60, 6_000));
		await app.importer.scan('test');
		await app.server.inject({ method: 'POST', url: '/api/goals', payload: { kind: 'units', material: 'COAL', target: 100_000 }, headers: H });

		const w = (await get(`/api/weekly?week=${new Date(2026, 10, 18).getTime()}`)).body;
		expect(w.weekStart).toBe(new Date(2026, 10, 16).getTime());
		expect(w.totals.sessions).toBe(2);
		expect(w.totals.coal).toBe(18_000);
		expect(w.totals.profit).toBe(36_000);
		expect(w.totals.coleweight).toBe(2.5);
		expect(w.totals.efficiencyPercent).toBe(70); // weighted by tracked time
		expect(w.previous.coal).toBe(6_000);
		expect(w.change.coal).toBe(2);
		expect(w.days).toHaveLength(7);
		expect(w.days[0].label).toBe('Mon');
		expect(w.bestDay.t).toBe(new Date(2026, 10, 17).getTime());
		expect(w.bestSessionByRate.uuid).toBe('aaaaaaaa-0000-4000-8000-000000000002'); // 32k/h beats 20k/h
		expect(w.goals).toEqual([expect.objectContaining({ label: 'Coal', target: 100_000, gained: 18_000 })]);
		expect(w.weeks.map((x: any) => x.sessions)).toEqual(expect.arrayContaining([2, 1]));

		const empty = (await get(`/api/weekly?week=${new Date(2026, 9, 1).getTime()}`)).body;
		expect(empty.totals.sessions).toBe(0);
		expect(empty.bestDay).toBeNull();
	});

	it('recaps one session against the same method average', async () => {
		write('a.json', session('aaaaaaaa-0000-4000-8000-000000000001', '2026-11-17T12:00:00', 60, 12_000, { coleweight: { gained: 1.25 }, efficiency: { trackedMs: 3_600_000, metrics: { efficiencyPercent: 74 } } }));
		write('b.json', session('aaaaaaaa-0000-4000-8000-000000000002', '2026-11-16T12:00:00', 60, 10_000));
		await app.importer.scan('test');
		const r = (await get('/api/sessions/aaaaaaaa-0000-4000-8000-000000000001/recap')).body;
		expect(r.method).toBe('Coal');
		expect(r.average.sessions).toBe(1);
		expect(r.vsAverage).toBeCloseTo(0.2, 6);
		expect(r.efficiencyPercent).toBe(74);
		expect(r.coleweight).toBe(1.25);
		expect(r.uptime).toBeCloseTo(0.8, 6);
		expect(r.topDrops[0]).toMatchObject({ material: 'COAL', units: 12_000 });
		expect(r.bestStretchPerHour).toBeGreaterThan(0);
		expect((await get('/api/sessions/nope/recap')).status).toBe(404);
	});
});
