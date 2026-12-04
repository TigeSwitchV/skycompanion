import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';
import { profileSlot } from '../src/profiles.js';

process.env.NODE_ENV = 'test';

/** SkyBlock profiles (app 1.16.0, mod 2.21.0, idea A2). */
const GRAPES = '09c95b5e-bd8b-49e6-bf3d-19839fed6606';
const BANANA = '11111111-2222-3333-4444-555555555555';
let tmp: string, app: App;
const gameDir = () => path.join(tmp, 'minecraft');
const sessionsDir = () => path.join(gameDir(), 'config', 'coaltracker', 'sessions');

function session(uuid: string, start: string, coal: number, profile?: { id: string; name: string }) {
	const startedAt = new Date(start);
	const endedAt = new Date(startedAt.getTime() + 30 * 60_000);
	return {
		formatVersion: 2, id: `x-${uuid.slice(0, 8)}`, uuid, modVersion: profile ? '2.21.0' : '2.20.0', status: 'completed', inProgress: false,
		startedAt: startedAt.toISOString(), endedAt: endedAt.toISOString(), durationMs: 30 * 60_000, activeMs: 30 * 60_000,
		coins: coal * 2, expenses: 0, priceMode: 'INSTASELL', unresolvedStashItems: 0, areas: ['Crystal Hollows'], primaryArea: 'Crystal Hollows',
		method: 'untagged', blocksMined: coal / 4,
		materials: { COAL: { units: coal, coins: coal * 2, inventory: 0, sacks: coal, stash: 0, unitsConfirmed: coal, unitsEstimated: 0, pricePerUnit: 2, priceSource: 'INSTASELL', npcValue: coal } },
		samples: [{ t: 60_000, coins: 10 }],
		...(profile ? { profile: { id: profile.id, name: profile.name, coop: false, accountName: 'KoleeMC', source: 'chat' } } : {}),
	};
}

function write(name: string, obj: unknown) {
	fs.mkdirSync(sessionsDir(), { recursive: true });
	fs.writeFileSync(path.join(sessionsDir(), name), JSON.stringify(obj));
}

function writeModFile(name: string, obj: unknown) {
	fs.writeFileSync(path.join(gameDir(), 'config', name === 'coaltracker.json' ? '' : 'coaltracker', name), JSON.stringify(obj));
}

async function start() {
	app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir: sessionsDir(), host: '127.0.0.1', port: 3999, webDir: null, network: false, allowedHosts: [] });
	app.importer.stopAuto();
	await app.importer.scan('test');
	return app;
}

async function get(url: string) {
	const r = await app.server.inject({ method: 'GET', url, remoteAddress: '127.0.0.1' });
	return r.json();
}

beforeEach(() => {
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-prof-'));
	fs.mkdirSync(path.join(tmp, 'data'));
	app = null as unknown as App;
});

afterEach(async () => {
	await app?.close();
	fs.rmSync(tmp, { recursive: true, force: true });
});

describe('profiles', () => {
	it('puts old sessions under Grapes before any PC runs mod 2.21.0', async () => {
		write('a.json', session('3f9c2a1b-0000-4000-8000-0000000000a1', '2026-11-18T10:00:00Z', 10));
		await start();
		const meta = await get('/api/meta');
		expect(meta.profiles).toEqual([expect.objectContaining({ id: 'legacy', label: 'Grapes', sessions: 1, legacy: true })]);
		expect((await get('/api/sessions?profile=legacy')).total).toBe(1);
		expect((await get('/api/sessions')).sessions[0].profile).toBe('Grapes');
	});

	it('filters by profile; untagged sessions count as the legacy profile from the mod config', async () => {
		write('a.json', session('3f9c2a1b-0000-4000-8000-0000000000a1', '2026-11-18T10:00:00Z', 10));
		write('b.json', session('3f9c2a1b-0000-4000-8000-0000000000a2', '2026-11-22T10:00:00Z', 20, { id: GRAPES, name: 'Grapes' }));
		write('c.json', session('3f9c2a1b-0000-4000-8000-0000000000a3', '2026-11-22T12:00:00Z', 40, { id: BANANA, name: 'Banana' }));
		writeModFile('coaltracker.json', {
			legacyProfileId: GRAPES, lastProfile: { id: BANANA, name: 'Banana' },
			knownProfiles: { [GRAPES]: { id: GRAPES, name: 'Grapes', coop: true, accountName: 'KoleeMC' }, [BANANA]: { id: BANANA, name: 'Banana', accountName: 'KoleeMC' } },
			goals: [{ what: 'COAL', target: 100, lifetime: true }], goalsProfile: BANANA,
			profileGoals: { [GRAPES]: [{ what: 'COLLECTION:COAL', target: 1e9, lifetime: true }] },
		});
		writeModFile('collections.json', {
			formatVersion: 1, profileId: GRAPES, player: 'KoleeMC',
			collections: { COAL: { latest: { total: 1000, readAt: '2026-11-20T00:00:00Z', shares: {} } } },
			profiles: { [BANANA]: { player: 'KoleeMC', collections: { COAL: { latest: { total: 5, readAt: '2026-11-22T11:00:00Z', shares: {} } } } } },
		});
		fs.writeFileSync(path.join(gameDir(), 'coaltracker-lifetime.json'), JSON.stringify({
			formatVersion: 1, units: { COAL: 70 }, coins: 140, activeMs: 3,
			byProfile: { [GRAPES]: { name: 'Grapes', units: { COAL: 30 }, coins: 60, activeMs: 2 }, [BANANA]: { name: 'Banana', units: { COAL: 40 }, coins: 80, activeMs: 1 } },
		}));
		await start();

		expect((await get('/api/sessions')).total).toBe(3); // all profiles by default
		expect((await get(`/api/sessions?profile=${GRAPES}`)).total).toBe(2);
		expect((await get(`/api/sessions?profile=${BANANA}`)).total).toBe(1);
		const meta = await get('/api/meta');
		expect(meta.legacyProfileId).toBe(GRAPES);
		expect(meta.profiles.map((p: any) => [p.label, p.sessions])).toEqual([['Grapes', 2], ['Banana', 1]]);

		// Collections and the mod's goals follow the mod's current profile by default.
		expect((await get('/api/collections')).collections.find((c: any) => c.id === 'COAL').coopTotal).toBe(5);
		const g = (await get(`/api/collections?profile=${GRAPES}`)).collections.find((c: any) => c.id === 'COAL');
		expect(g.coopTotal).toBe(1000);
		expect(g.sinceReading).toBe(20); // only Grapes sessions after the reading
		expect((await get('/api/goals')).modGoals.map((x: any) => x.what)).toEqual(['COAL']);
		expect((await get(`/api/goals?profile=${GRAPES}`)).modGoals.map((x: any) => x.what)).toEqual(['COLLECTION:COAL']);

		// Lifetime: all profiles by default, one profile's part on request.
		expect((await get('/api/lifetime-file')).coins).toBe(140);
		expect((await get(`/api/lifetime-file?profile=${BANANA}`)).coins).toBe(80);
	});

	it('reads one profile part of a file', () => {
		const root = { player: 'a', profiles: { [BANANA]: { player: 'b' } } };
		expect(profileSlot(root, GRAPES, GRAPES).player).toBe('a');
		expect(profileSlot(root, BANANA, GRAPES).player).toBe('b');
		expect(profileSlot(root, 'other', GRAPES)).toBeNull();
		expect(profileSlot({ ...root, profileId: BANANA }, BANANA, GRAPES).player).toBe('a');
	});
});
