import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, hostAllowed, type App } from '../src/app.js';
import type { AppConfig } from '../src/config.js';
import { resolveSessionsDir, validateSources } from '../src/sources.js';

process.env.NODE_ENV = 'test';

/**
 * Several gaming PCs feeding one server (app 1.11.0). Each PC's game folder is mirrored (by
 * Syncthing) into its own folder: <root>/<PC>/config/coaltracker/sessions, lifetime file at <root>/<PC>.
 */
const H = { 'x-mining-analytics': '1' };
let tmp: string, app: App;
const game = (pc: string) => path.join(tmp, 'sync', pc);
const sessions = (pc: string) => path.join(game(pc), 'config', 'coaltracker', 'sessions');

function session(uuid: string, start: string, coal: number) {
	const startedAt = new Date(start);
	const endedAt = new Date(startedAt.getTime() + 30 * 60_000);
	return {
		formatVersion: 2, id: `x-${uuid.slice(0, 8)}`, uuid, modVersion: '2.16.0', status: 'completed', inProgress: false,
		startedAt: startedAt.toISOString(), endedAt: endedAt.toISOString(), durationMs: 30 * 60_000, activeMs: 30 * 60_000,
		coins: coal * 2, expenses: 0, priceMode: 'INSTASELL', unresolvedStashItems: 0, areas: ['Crystal Hollows'], primaryArea: 'Crystal Hollows',
		method: 'untagged', blocksMined: coal / 4,
		materials: { COAL: { units: coal, coins: coal * 2, inventory: 0, sacks: coal, stash: 0, unitsConfirmed: coal, unitsEstimated: 0, pricePerUnit: 2, priceSource: 'INSTASELL', npcValue: coal } },
		samples: [{ t: 60_000, coins: 10 }],
	};
}

function write(pc: string, name: string, obj: unknown) {
	fs.mkdirSync(sessions(pc), { recursive: true });
	fs.writeFileSync(path.join(sessions(pc), name), JSON.stringify(obj));
}

function cfg(over: Partial<AppConfig> = {}): AppConfig {
	return { dataDir: path.join(tmp, 'data'), sessionsDir: sessions('LOLZ'), host: '127.0.0.1', port: 3999, webDir: null, network: false, allowedHosts: [], ...over };
}

async function start(over: Partial<AppConfig> = {}) {
	app = await buildApp(cfg(over));
	app.importer.stopAuto();
	return app;
}

async function req(method: 'GET' | 'POST' | 'PUT' | 'DELETE', url: string, payload?: unknown, remoteAddress = '127.0.0.1') {
	const r = await app.server.inject({ method, url, payload: payload as any, headers: method === 'GET' ? {} : H, remoteAddress });
	return { status: r.statusCode, body: r.json() };
}

async function useSources(list: { label: string; dir: string }[]) {
	const r = await req('PUT', '/api/settings', { sources: list });
	expect(r.status).toBe(200);
	await app.importer.scan('test');
}

beforeEach(() => {
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-src-'));
	fs.mkdirSync(path.join(tmp, 'data'));
	app = null as unknown as App;
});

afterEach(async () => {
	await app?.close();
	fs.rmSync(tmp, { recursive: true, force: true });
});

describe('several session sources', () => {
	it('imports every PC, labels each session, filters by PC and counts a copied file once', async () => {
		write('LOLZ', 'a.json', session('3f9c2a1b-0000-4000-8000-0000000000a1', '2026-11-18T10:00:00Z', 1000));
		write('LOLZ', 'shared.json', session('3f9c2a1b-0000-4000-8000-0000000000c1', '2026-11-17T10:00:00Z', 50));
		write('Laptop', 'b.json', session('3f9c2a1b-0000-4000-8000-0000000000b1', '2026-11-19T10:00:00Z', 400));
		write('Laptop', 'shared.json', session('3f9c2a1b-0000-4000-8000-0000000000c1', '2026-11-17T10:00:00Z', 50));
		await start();
		// The game folder is accepted as well as the sessions folder.
		await useSources([{ label: 'LOLZ', dir: game('LOLZ') }, { label: 'Laptop', dir: sessions('Laptop') }]);

		const all = (await req('GET', '/api/sessions')).body;
		expect(all.total).toBe(3);
		const bySource = Object.fromEntries(all.sessions.map((s: any) => [s.uuid.slice(-2), s.source]));
		expect(bySource).toEqual({ a1: 'LOLZ', b1: 'Laptop', c1: 'LOLZ' });
		expect((await req('GET', '/api/sessions?source=Laptop')).body.total).toBe(1);
		expect((await req('GET', '/api/overview?source=LOLZ')).body).toBeTruthy();
		expect((await req('GET', '/api/meta')).body.sources).toEqual(['LOLZ', 'Laptop'].sort());

		const st = (await req('GET', '/api/import/status')).body;
		expect(st.sources.map((s: any) => [s.label, s.sessions, s.folderExists])).toEqual([['LOLZ', 2, true], ['Laptop', 1, true]]);
		expect(st.pendingFiles).toBe(0);
		// A second scan changes nothing.
		const again = await app.importer.scan('test');
		expect(again).toMatchObject({ imported: 0, updated: 0 });
	});

	it('keeps going when one PC has not synced yet', async () => {
		write('LOLZ', 'a.json', session('3f9c2a1b-0000-4000-8000-0000000000a2', '2026-11-18T10:00:00Z', 10));
		await start();
		await useSources([{ label: 'LOLZ', dir: game('LOLZ') }, { label: 'Laptop', dir: game('Laptop') }]);
		const r = await app.importer.scan('test');
		expect(r.error).toContain('Laptop');
		expect((await req('GET', '/api/sessions')).body.total).toBe(1);
	});

	it('an existing single-folder database upgrades without importing anything twice', async () => {
		write('LOLZ', 'a.json', session('3f9c2a1b-0000-4000-8000-0000000000a3', '2026-11-18T10:00:00Z', 10));
		await start();
		await app.importer.scan('test');
		// What a database from app 1.10.0 looks like right after migration 5.
		app.db.exec('UPDATE sessions SET source = NULL; DELETE FROM import_files;');
		const r = await app.importer.scan('test');
		expect(r).toMatchObject({ imported: 0, updated: 0, duplicates: 0, unchanged: 1 });
		expect((await req('GET', '/api/sessions')).body.sessions[0].source).toBe('This PC');
	});

	it('adds up each PC lifetime file and uses the newest collection reading', async () => {
		write('LOLZ', 'a.json', session('3f9c2a1b-0000-4000-8000-0000000000a4', '2026-11-18T10:00:00Z', 10));
		write('Laptop', 'b.json', session('3f9c2a1b-0000-4000-8000-0000000000b4', '2026-11-19T10:00:00Z', 10));
		fs.writeFileSync(path.join(game('LOLZ'), 'coaltracker-lifetime.json'), JSON.stringify({ formatVersion: 1, units: { COAL: 100 }, coins: 200, activeMs: 1000 }));
		fs.writeFileSync(path.join(game('Laptop'), 'coaltracker-lifetime.json'), JSON.stringify({ formatVersion: 1, units: { COAL: 50, HARD_STONE: 7 }, coins: 20, activeMs: 500 }));
		const reading = (total: number) => ({ player: 'P', collections: { COAL: { latest: { total, readAt: '2026-11-20T00:00:00Z', shares: {} } } } });
		fs.writeFileSync(path.join(game('LOLZ'), 'config', 'coaltracker', 'collections.json'), JSON.stringify(reading(111)));
		const newer = path.join(game('Laptop'), 'config', 'coaltracker', 'collections.json');
		fs.writeFileSync(newer, JSON.stringify(reading(222)));
		fs.utimesSync(newer, new Date(), new Date(Date.now() + 60_000));
		await start();
		await useSources([{ label: 'LOLZ', dir: game('LOLZ') }, { label: 'Laptop', dir: game('Laptop') }]);

		const life = (await req('GET', '/api/lifetime-file')).body;
		expect(life).toMatchObject({ found: true, coins: 220, activeMs: 1500 });
		expect(life.units.find((u: any) => u.material === 'COAL').units).toBe(150);
		expect(life.sources.map((s: any) => [s.label, s.coins])).toEqual([['LOLZ', 200], ['Laptop', 20]]);

		const cols = (await req('GET', '/api/collections')).body.collections;
		expect(cols.find((c: any) => c.id === 'COAL').coopTotal).toBe(222);
	});

	it('rejects bad source lists', () => {
		expect(validateSources([{ label: 'A', dir: '/x' }, { label: 'a', dir: '/y' }])[0]).toContain('twice');
		expect(validateSources([{ label: '', dir: '/x' }])).toHaveLength(1);
		expect(validateSources([{ label: 'A', dir: 'relative' }])[0]).toContain('full path');
		expect(validateSources([])).toEqual([]);
	});

	it('finds the sessions folder inside a game or instance folder', () => {
		fs.mkdirSync(sessions('X'), { recursive: true });
		expect(resolveSessionsDir(game('X'))).toBe(sessions('X'));
		expect(resolveSessionsDir(sessions('X'))).toBe(sessions('X'));
	});
});

describe('server mode', () => {
	it('lets other devices view and set goals, but keeps folders and the database on the server PC', async () => {
		write('LOLZ', 'a.json', session('3f9c2a1b-0000-4000-8000-0000000000a5', '2026-11-18T10:00:00Z', 10));
		await start({ network: true, host: '0.0.0.0' });
		await app.importer.scan('test');
		const phone = '192.168.1.40';
		expect((await req('GET', '/api/sessions', undefined, phone)).body.total).toBe(1);
		expect((await req('GET', '/api/settings', undefined, phone)).body.server).toEqual({ network: true, port: 3999, admin: false, service: false });
		expect((await req('GET', '/api/settings')).body.server.admin).toBe(true);
		expect((await req('POST', '/api/goals', { kind: 'units', material: 'COAL', target: 1000 }, phone)).status).toBe(200);
		expect((await req('PUT', '/api/settings', { currency: 'full' }, phone)).status).toBe(200);
		expect((await req('PUT', '/api/settings', { sources: [{ label: 'Evil', dir: '/etc' }] }, phone)).status).toBe(403);
		expect((await req('POST', '/api/rebuild', { confirm: 'REBUILD' }, phone)).status).toBe(403);
		expect((await req('POST', '/api/shutdown', undefined, phone)).status).toBe(403);
		expect((await req('POST', '/api/backups', undefined, phone)).status).toBe(403);
	});

	it('accepts the server by IP, machine name or Tailscale name only in server mode', () => {
		const local = cfg();
		const net = cfg({ network: true, allowedHosts: ['mining.example.com'] });
		expect(hostAllowed('127.0.0.1:3999', local)).toBe(true);
		expect(hostAllowed('192.168.1.10:3999', local)).toBe(false);
		for (const h of ['192.168.1.10:3999', 'server:3999', 'server.tail1234.ts.net:3999', '[fd7a::1]:3999', 'mining.example.com:3999']) expect(hostAllowed(h, net)).toBe(true);
		for (const h of ['evil.com:3999', '192.168.1.10:4000', 'attacker.example.org:3999']) expect(hostAllowed(h, net)).toBe(false);
	});
});
