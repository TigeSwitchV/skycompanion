import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';

process.env.NODE_ENV = 'test';

/** Activity framework (app 1.17.0, mod 2.23.0): sessions of other activities, filtered by an activity switch. */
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
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-act-'));
	fs.mkdirSync(path.join(tmp, 'data'));
	write('m.json', session('3f9c2a1b-0000-4000-8000-0000000000b1', '2026-11-21T10:00:00Z', {}, { COAL: 1000 }));
	write('f.json', session('3f9c2a1b-0000-4000-8000-0000000000b2', '2026-11-22T10:00:00Z', {
		activity: 'fishing',
		fishing: { version: 1, seaCreatures: 120, doubleHooks: 4, byCreature: { 'Lava Leech': 40 }, trophyFish: { Blobfish: { SILVER: 1 } }, rareDrops: ['Slug Boots'] },
	}, { MAGMAFISH: 5000, SULPHUR: 53 }));
	app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir: sessionsDir(), host: '127.0.0.1', port: 3998, webDir: null, network: false, allowedHosts: [] });
	app.importer.stopAuto();
	await app.importer.scan('test');
});

afterEach(async () => {
	await app?.close();
	fs.rmSync(tmp, { recursive: true, force: true });
});

describe('activities', () => {
	it('lists the activities with their session counts; old files are mining', async () => {
		const meta = await get('/api/meta');
		expect(meta.activities).toEqual([
			{ id: 'fishing', label: 'Fishing', sessions: 1 },
			{ id: 'mining', label: 'Mining', sessions: 1 },
		]);
	});

	it('filters every session list by activity', async () => {
		expect((await get('/api/sessions')).total).toBe(2);
		const mining = await get('/api/sessions?activity=mining');
		expect(mining.total).toBe(1);
		expect(mining.sessions[0].activity).toBe('mining');
		const fishing = await get('/api/sessions?activity=fishing');
		expect(fishing.total).toBe(1);
		expect(fishing.sessions[0].method).toBe('Fishing'); // never mixed into a mining method
	});

	it('keeps the fishing part for the session page', async () => {
		const d = await get('/api/sessions/3f9c2a1b-0000-4000-8000-0000000000b2');
		expect(d.activity).toBe('fishing');
		expect(d.activityData.seaCreatures).toBe(120);
		expect(d.activityData.rareDrops).toEqual(['Slug Boots']);
	});
});
