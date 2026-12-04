import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';

process.env.NODE_ENV = 'test';

/** Dungeon sessions (app 1.31.0, mod 3.37.0): their own activity, never mixed into mining. */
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
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-dg-'));
	fs.mkdirSync(path.join(tmp, 'data'));
	write('m.json', session('3f9c2a1b-0000-4000-8000-0000000000e1', '2026-11-21T10:00:00Z', {}, { COAL: 1000 }));
	write('d.json', session('3f9c2a1b-0000-4000-8000-0000000000e2', '2026-11-29T20:00:00Z', {
		activity: 'dungeons', modVersion: '3.37.0', areas: ['Dungeon Hub'], primaryArea: 'Dungeon Hub', coins: 150_000_000, expenses: 4_030_000,
		dungeons: { version: 1, runs: 6, finished: 5, sPlus: 4, avgRunMs: 390000, cataXp: 1250000, chestsBought: 5, lootValue: 150000000,
			chestCost: 4000000, kismetCost: 0, consumedCost: 30000, mainFloor: 'F7',
			byFloor: { F7: { label: 'Floor VII', runs: 6, finished: 5, sPlus: 4, avgMs: 390000, bestMs: 350000, avgScore: 301, profit: 145970000 } },
			runList: [{ id: 1764446400000, floor: 'F7', finished: true, bossKilled: true, runMs: 390000, score: 304, grade: 'S+', deaths: 1, ownDeaths: 0,
				cataXp: 250000, class: 'Mage', classXp: 56000, chests: [{ chest: 'Bedrock', at: 1764446800000, croesus: false, coinCost: 4000000, value: 150000000,
				items: [{ name: "Necron's Handle", count: 1, value: 150000000 }] }], consumed: { 'Ender Pearl': 3 }, consumedCost: 30000, lootValue: 150000000, costs: 4030000, profit: 145970000 }],
			croesusLater: [] },
	}, {}));
	app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir: sessionsDir(), host: '127.0.0.1', port: 3995, webDir: null, network: false, allowedHosts: [] });
	app.importer.stopAuto();
	await app.importer.scan('test');
});

afterEach(async () => {
	await app?.close();
	fs.rmSync(tmp, { recursive: true, force: true });
});

describe('dungeons', () => {
	it('shows up in the activity switch', async () => {
		const meta = await get('/api/meta');
		expect(meta.activities).toContainEqual({ id: 'dungeons', label: 'Dungeons', sessions: 1 });
	});

	it('is filtered on its own and keeps its run data', async () => {
		expect((await get('/api/sessions?activity=dungeons')).total).toBe(1);
		expect((await get('/api/sessions?activity=mining')).total).toBe(1);
		const d = await get('/api/sessions/3f9c2a1b-0000-4000-8000-0000000000e2');
		expect(d.activityData.finished).toBe(5);
		expect(d.activityData.runList[0].chests[0].chest).toBe('Bedrock');
		expect(d.activityData.byFloor.F7.bestMs).toBe(350000);
	});
});
