import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';

process.env.NODE_ENV = 'test';

/** Slayer sessions (app 1.30.0, mod 3.36.0): their own activity, never mixed into mining. */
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
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-sl-'));
	fs.mkdirSync(path.join(tmp, 'data'));
	write('m.json', session('3f9c2a1b-0000-4000-8000-0000000000d1', '2026-11-21T10:00:00Z', {}, { COAL: 1000 }));
	write('s.json', session('3f9c2a1b-0000-4000-8000-0000000000d2', '2026-11-29T20:00:00Z', {
		activity: 'slayer', modVersion: '3.36.0', areas: ['Graveyard'], primaryArea: 'Graveyard', expenses: 2_000_000,
		slayer: { version: 1, bosses: 20, questsStarted: 21, questsCompleted: 20, questsFailed: 1, questCost: 2_000_000, dropCoins: 900_000,
			slayerXp: 30000, avgKillMs: 21000, avgSpawnMs: 64000, mainQuest: 'Revenant Horror V',
			byQuest: { zombie5: { type: 'zombie', tier: 5, label: 'Revenant Horror V', started: 21, slain: 20, failed: 1, avgSpawnMs: 64000, avgKillMs: 21000 } },
			drops: { 'Foul Flesh': 6 }, dropValue: { 'Foul Flesh': 900000 }, rareDrops: ['Foul Flesh'],
			levels: { zombie: { level: 9, xpToNext: 0, maxed: true } }, rngMeter: { zombie: { stored: 1200000, drop: 'Warden Heart', goal: 3000000 } } },
	}, { REVENANT_FLESH: 40000 }));
	app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir: sessionsDir(), host: '127.0.0.1', port: 3996, webDir: null, network: false, allowedHosts: [] });
	app.importer.stopAuto();
	await app.importer.scan('test');
});

afterEach(async () => {
	await app?.close();
	fs.rmSync(tmp, { recursive: true, force: true });
});

describe('slayer', () => {
	it('shows up in the activity switch', async () => {
		const meta = await get('/api/meta');
		expect(meta.activities).toContainEqual({ id: 'slayer', label: 'Slayer', sessions: 1 });
	});

	it('is filtered on its own and keeps its boss data', async () => {
		const f = await get('/api/sessions?activity=slayer');
		expect(f.total).toBe(1);
		expect((await get('/api/sessions?activity=mining')).total).toBe(1);
		const d = await get('/api/sessions/3f9c2a1b-0000-4000-8000-0000000000d2');
		expect(d.activityData.bosses).toBe(20);
		expect(d.activityData.byQuest.zombie5.label).toBe('Revenant Horror V');
		const flesh = d.materialDetail.find((m: any) => m.material === 'REVENANT_FLESH');
		expect(flesh.label).toBe('Revenant Flesh');
	});
});
