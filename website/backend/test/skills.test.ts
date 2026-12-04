import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';

process.env.NODE_ENV = 'test';

/** Compare skills (app 1.24.0): every activity side by side, never blended. */
let tmp: string, app: App;
const sessionsDir = () => path.join(tmp, 'minecraft', 'config', 'coaltracker', 'sessions');

function session(uuid: string, start: string, extra: Record<string, unknown>, materials: Record<string, number>) {
	const startedAt = new Date(start);
	const endedAt = new Date(startedAt.getTime() + 60 * 60_000);
	const mats: Record<string, unknown> = {};
	let coins = 0;
	for (const [k, u] of Object.entries(materials)) {
		mats[k] = { units: u, coins: u * 2, inventory: 0, sacks: u, stash: 0, unitsConfirmed: u, unitsEstimated: 0, pricePerUnit: 2, priceSource: 'INSTASELL', npcValue: u };
		coins += u * 2;
	}
	return {
		formatVersion: 2, id: `x-${uuid.slice(0, 8)}`, uuid, modVersion: '2.23.0', status: 'completed', inProgress: false,
		startedAt: startedAt.toISOString(), endedAt: endedAt.toISOString(), durationMs: 3_600_000, activeMs: 3_600_000,
		coins, expenses: 0, priceMode: 'INSTASELL', unresolvedStashItems: 0, areas: ['Crimson Isle'], primaryArea: 'Crimson Isle',
		method: 'untagged', materials: mats, samples: [{ t: 60_000, coins: 10 }], ...extra,
	};
}

function write(name: string, obj: unknown) {
	fs.mkdirSync(sessionsDir(), { recursive: true });
	fs.writeFileSync(path.join(sessionsDir(), name), JSON.stringify(obj));
}

async function get(url: string) {
	const r = await app.server.inject({ method: 'GET', url, remoteAddress: '127.0.0.1' });
	return r.json();
}

beforeEach(async () => {
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-sk-'));
	fs.mkdirSync(path.join(tmp, 'data'));
	write('m.json', session('3f9c2a1b-0000-4000-8000-0000000000c1', '2026-11-21T10:00:00Z', {}, { COAL: 1000 }));
	write('g.json', session('3f9c2a1b-0000-4000-8000-0000000000c2', '2026-11-26T20:00:00Z', {
		activity: 'foraging', modVersion: '3.14.0', areas: ['Moonglade Marsh', 'Torrhus Canyon'], primaryArea: 'Moonglade Marsh',
		foraging: { version: 1, blocks: 327, trees: 21, averagePercent: 100, whispers: 9000, byTree: { Fig: 9, Mangrove: 1, Helix: 11 },
			giftRewards: { 'Forest Essence': 120, 'Foraging Experience': 40000 }, bonusDrops: { 'Stretching Sticks': 2 }, creatures: { Firefox: 2 } },
	}, { FIG_LOG: 20000, MANGROVE_LOG: 4000, HELIX_LOG: 11000, TENDER_WOOD: 6 }));
	write('f.json', session('3f9c2a1b-0000-4000-8000-0000000000c3', '2026-11-25T10:00:00Z', { activity: 'fishing', fishing: { seaCreatures: 120 } }, { MAGMA_FISH: 100 }));
	app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir: sessionsDir(), host: '127.0.0.1', port: 3997, webDir: null, network: false, allowedHosts: [] });
	app.importer.stopAuto();
	await app.importer.scan('test');
});

afterEach(async () => {
	await app?.close();
	fs.rmSync(tmp, { recursive: true, force: true });
});

describe('compare skills', () => {
	it('keeps every skill to its own sessions', async () => {
		const r = await get('/api/skills?window=all');
		const by = Object.fromEntries(r.lines.map((l: any) => [l.activity, l]));
		expect(by.mining.now.coinsPerHour).toBe(2000);
		expect(by.mining.now.mainPerHour).toBe(1000);
		expect(by.foraging.now.mainPerHour).toBe(327);
		expect(by.foraging.now.coinsPerHour).toBe(70012);
		expect(by.fishing.now.mainPerHour).toBe(120);
		expect(by.foraging.best.coinsPerHour).toBe(70012);
		expect(r.best).toBe('foraging');
		expect(by.mining.change).toBeNull();
	});

	it('weeks start on Monday and compare with the week before', async () => {
		const { windowStart } = await import('../src/services/skills.js');
		const at = new Date(2026, 10, 26, 15).getTime(); // Thursday
		const w = windowStart('week', at);
		expect(new Date(w.start).getDay()).toBe(1);
		expect(new Date(w.start).getDate()).toBe(23);
		expect(new Date(w.prevStart!).getDate()).toBe(16);
		const m = windowStart('month', at);
		expect(new Date(m.prevStart!).getMonth()).toBe(9);
	});

	it('ignores the menu activity switch', async () => {
		const r = await get('/api/skills?window=all&activity=mining');
		expect(r.lines.length).toBe(3);
	});
});
