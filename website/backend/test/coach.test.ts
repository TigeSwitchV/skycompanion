import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';
import { coachFacts, coachTips, fadeOf, short, warpSplit } from '../src/services/coach.js';

process.env.NODE_ENV = 'test';

const golden = JSON.parse(fs.readFileSync(new URL('./fixtures/coach-golden.json', import.meta.url), 'utf8'));

describe('session coach rules (golden file shared with the mod)', () => {
	for (const c of golden.cases) {
		it(c.name, () => {
			const tips = coachTips(coachFacts(c.session), c.base.map(coachFacts), c.method);
			expect(tips.map((t) => ({ id: t.id, coinsLost: t.coinsLost, values: t.values }))).toEqual(c.expected);
			for (const t of tips) expect(t.text.length).toBeGreaterThan(10);
		});
	}

	it('finds the minute coins per hour dropped', () => {
		const s: [number, number][] = [];
		for (let m = 1; m <= 60; m++) s.push([m * 60_000, m <= 30 ? m * 200_000 : 6_000_000 + (m - 30) * 100_000]);
		const f = fadeOf(s, 60 * 60_000)!;
		expect(f.atMs).toBe(30 * 60_000);
		expect(Math.round(f.before)).toBe(12_000_000);
		expect(Math.round(f.after)).toBe(6_000_000);
		expect(fadeOf(s, 20 * 60_000)).toBeNull();
	});

	it('splits time after loading screens', () => {
		const w = warpSplit([['M', 0, 60_000, 'c'], ['W', 60_000, 10_000, 'c'], ['D', 70_000, 120_000, 'c'], ['M', 190_000, 300_000, 'c']])!;
		expect(w.count).toBe(1);
		expect(w.afterMs).toBe(180_000);
		expect(w.afterMiningMs).toBe(60_000);
		expect(w.otherMs).toBe(300_000);
		expect(warpSplit(undefined)).toBeNull();
	});

	it('formats coins short', () => {
		expect(short(1_234_567)).toBe('1.2m');
		expect(short(850_400)).toBe('850k');
		expect(short(640)).toBe('640');
	});
});

const H = { 'x-mining-analytics': '1' };
let tmp: string, sessionsDir: string, app: App;

function session(uuid: string, start: string, extra: Record<string, unknown> = {}) {
	const minutes = 60;
	const startedAt = new Date(start);
	const endedAt = new Date(startedAt.getTime() + minutes * 60_000);
	const coal = 5_000_000;
	return {
		formatVersion: 2, id: `x-${uuid.slice(0, 8)}`, uuid, status: 'completed', modVersion: '3.25.0', startedAt: startedAt.toISOString(), endedAt: endedAt.toISOString(),
		inProgress: false, durationMs: minutes * 60_000, activeMs: minutes * 60_000, coins: coal * 2, expenses: 0, priceMode: 'INSTASELL', unresolvedStashItems: 0,
		areas: ['Crystal Hollows'], primaryArea: 'Crystal Hollows', method: 'untagged', miningMethod: 'Coal',
		materials: { COAL: { units: coal, coins: coal * 2, inventory: 0, sacks: coal, stash: 0, unitsConfirmed: coal, unitsEstimated: 0, pricePerUnit: 2, priceSource: 'INSTASELL', npcValue: coal } },
		samples: Array.from({ length: 60 }, (_, i) => ({ t: (i + 1) * 60_000, coins: (i + 1) * (coal * 2) / 60 })),
		...extra,
	};
}

beforeEach(async () => {
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-coach-'));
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

async function get(url: string) {
	const r = await app.server.inject({ method: 'GET', url, headers: H });
	return { status: r.statusCode, body: r.json() };
}

describe('coach API', () => {
	it('gives session tips and recurring tips', async () => {
		const ability = (unused: number) => ({ ability: { name: 'Mining Speed Boost', readyUnusedMs: unused, abilityMiningMs: 600_000, otherMiningMs: 3_000_000, notEnoughMana: 0, coinsLostEstimate: 500_000 } });
		const u = ['11111111-1111-4111-8111-111111111111', '22222222-2222-4222-8222-222222222222', '33333333-3333-4333-8333-333333333333'];
		fs.writeFileSync(path.join(sessionsDir, 'a.json'), JSON.stringify(session(u[0], '2026-11-20T10:00:00', ability(10 * 60_000))));
		fs.writeFileSync(path.join(sessionsDir, 'b.json'), JSON.stringify(session(u[1], '2026-11-21T10:00:00', ability(60_000))));
		fs.writeFileSync(path.join(sessionsDir, 'c.json'), JSON.stringify(session(u[2], '2026-11-22T10:00:00', { ...ability(12 * 60_000), activity: 'fishing' })));
		await app.importer.scan('test');

		const a = await get(`/api/coach/sessions/${u[0]}`);
		expect(a.status).toBe(200);
		expect(a.body.available).toBe(true);
		expect(a.body.tips.map((t: any) => t.id)).toEqual(['ability']);
		expect(a.body.tips[0].coinsLost).toBe(500_000);

		const b = await get(`/api/coach/sessions/${u[1]}`);
		expect(b.body.tips).toEqual([]);

		const c = await get(`/api/coach/sessions/${u[2]}`);
		expect(c.body.available).toBe(false);

		expect((await get('/api/coach/sessions/44444444-4444-4444-8444-444444444444')).status).toBe(404);

		const o = await get('/api/coach');
		expect(o.body.sessions).toBe(2);
		expect(o.body.sessionsWithTips).toBe(1);
		expect(o.body.recurring[0]).toMatchObject({ id: 'ability', sessions: 1, coinsLost: 500_000, sharePercent: 50 });
		expect(o.body.recent[0].uuid).toBe(u[1]);
	});
});
