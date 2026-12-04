import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';

process.env.NODE_ENV = 'test';

/** Foraging sessions (app 1.23.0, mod 3.14.0): their own activity, never mixed into mining. */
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
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-for-'));
	fs.mkdirSync(path.join(tmp, 'data'));
	write('m.json', session('3f9c2a1b-0000-4000-8000-0000000000c1', '2026-11-21T10:00:00Z', {}, { COAL: 1000 }));
	write('g.json', session('3f9c2a1b-0000-4000-8000-0000000000c2', '2026-11-26T20:00:00Z', {
		activity: 'foraging', modVersion: '3.14.0', areas: ['Moonglade Marsh', 'Torrhus Canyon'], primaryArea: 'Moonglade Marsh',
		foraging: { version: 1, blocks: 327, trees: 21, averagePercent: 100, whispers: 9000, byTree: { Fig: 9, Mangrove: 1, Helix: 11 },
			giftRewards: { 'Forest Essence': 120, 'Foraging Experience': 40000 }, bonusDrops: { 'Stretching Sticks': 2 }, creatures: { Firefox: 2 } },
	}, { FIG_LOG: 20000, MANGROVE_LOG: 4000, HELIX_LOG: 11000, TENDER_WOOD: 6 }));
	app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir: sessionsDir(), host: '127.0.0.1', port: 3997, webDir: null, network: false, allowedHosts: [] });
	app.importer.stopAuto();
	await app.importer.scan('test');
});

afterEach(async () => {
	await app?.close();
	fs.rmSync(tmp, { recursive: true, force: true });
});

describe('foraging', () => {
	it('shows up in the activity switch', async () => {
		const meta = await get('/api/meta');
		expect(meta.activities).toContainEqual({ id: 'foraging', label: 'Foraging', sessions: 1 });
	});

	it('is filtered on its own and keeps its logs', async () => {
		const f = await get('/api/sessions?activity=foraging');
		expect(f.total).toBe(1);
		expect(f.sessions[0].method).toBe('Foraging');
		expect((await get('/api/sessions?activity=mining')).total).toBe(1);
		const d = await get('/api/sessions/3f9c2a1b-0000-4000-8000-0000000000c2');
		expect(d.activityData.trees).toBe(21);
		expect(d.activityData.byTree.Helix).toBe(11);
		const fig = d.materialDetail.find((m: any) => m.material === 'FIG_LOG');
		expect(fig.label).toBe('Fig Log');
	});
});
