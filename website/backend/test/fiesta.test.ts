import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';
import { analyzeSession, confidenceOf, flaskCost, parseFiesta, split, type RawInterval } from '../src/services/fiesta.js';

process.env.NODE_ENV = 'test';
const H = { 'x-mining-analytics': '1' };

function iv(start: number, end: number, state: RawInterval['state'], flask: boolean, units: number, coins: number, fortune: number | null): RawInterval {
	return {
		start, end, state, mayor: 'Cole', minister: null, confirmedBy: state === 'FIESTA' ? 'user' : null, flask, flaskSource: 'manual',
		fortuneMin: fortune, fortuneMax: fortune,
		materials: units ? { COAL: { units, coins, unitsWithFortune: fortune ? units : 0, fortuneSum: fortune ? units * fortune : 0 } } : {},
	};
}
const S = { uuid: 'u', startedAt: 0, endedAt: 120_000, durationMs: 120_000 };

describe('fiesta maths (must match the mod FiestaMath)', () => {
	it('splits without overlap', () => {
		expect(split(2217, false, true)).toEqual({ fiesta: 0, flask: 0 });
		expect(split(2217, true, false).fiesta).toBeCloseTo(1 - 18.736 / 23.17, 12);
		const both = split(2217, true, true);
		expect(both.fiesta).toBeCloseTo(both.flask, 12);
		expect(both.fiesta + both.flask).toBeCloseTo(1 - (1 + 2217 / 1.5 / 100) / 23.17, 12);
	});

	it('1. a session outside a Fiesta has no bonus', () => {
		const r = analyzeSession(S, [iv(0, 120_000, 'NOT_FIESTA', false, 1000, 2000, 2217)], null);
		expect(r.status).toBe('NOT_FIESTA');
		expect(r.combinedBonusCoins).toBe(0);
		expect(r.actualCoins).toBe(0);
	});

	it('2/3. whole session in a Fiesta, without and with a flask', () => {
		const a = analyzeSession(S, [iv(0, 120_000, 'FIESTA', false, 1000, 2000, 2217)], null);
		expect(a.status).toBe('CONFIRMED_FIESTA');
		expect(a.fiestaBonusCoins).toBeCloseTo(2000 * split(2217, true, false).fiesta, 6);
		expect(a.flaskBonusCoins).toBe(0);
		expect(a.baselineCoins + a.combinedBonusCoins).toBeCloseTo(a.actualCoins, 6);
		const b = analyzeSession(S, [iv(0, 120_000, 'FIESTA', true, 1000, 2000, 2217)], null);
		expect(b.flaskMs).toBe(120_000);
		expect(b.flaskBonusCoins).toBeCloseTo(2000 * split(2217, true, true).flask, 6);
	});

	it('4/5. flask on for part of the Fiesta only counts that part', () => {
		const r = analyzeSession(S, [iv(0, 60_000, 'FIESTA', false, 1000, 1000, 2217), iv(60_000, 90_000, 'FIESTA', true, 500, 500, 2217), iv(90_000, 120_000, 'FIESTA', false, 500, 500, 2217)], null);
		expect(r.flaskMs).toBe(30_000);
		expect(r.flaskBonusCoins).toBeCloseTo(500 * split(2217, true, true).flask, 6);
		expect(r.fiestaBonusCoins).toBeCloseTo(1500 * split(2217, true, false).fiesta + 500 * split(2217, true, true).fiesta, 6);
	});

	it('6/7. partial overlap counts only Fiesta time and drops', () => {
		const r = analyzeSession(S, [iv(0, 60_000, 'NOT_FIESTA', false, 1000, 1000, 2217), iv(60_000, 120_000, 'FIESTA', false, 1000, 3000, 2217)], null);
		expect(r.status).toBe('PARTIAL_FIESTA');
		expect(r.fiestaMs).toBe(60_000);
		expect(r.fiestaStart).toBe(60_000);
		expect(r.actualCoins).toBe(3000);
	});

	it('8. no fortune readings gives INSUFFICIENT and no invented bonus', () => {
		const r = analyzeSession(S, [iv(0, 120_000, 'FIESTA', false, 1000, 2000, null)], null);
		expect(r.confidence).toBe('INSUFFICIENT');
		expect(r.combinedBonusCoins).toBe(0);
		expect(r.unitsWithoutFortune).toBe(1000);
		expect(confidenceOf(0.8)).toBe('MEDIUM');
		expect(confidenceOf(0.5)).toBe('LOW');
	});

	it('9. active mining time comes from the efficiency timeline overlap', () => {
		const timeline = [{ activity: 'ACTIVE_MINING', start: 30_000, end: 90_000 }, { activity: 'TRAVELING', start: 90_000, end: 120_000 }];
		const r = analyzeSession(S, [iv(0, 60_000, 'NOT_FIESTA', false, 0, 0, null), iv(60_000, 120_000, 'FIESTA', true, 100, 100, 1000)], timeline);
		expect(r.activeFiestaMs).toBe(30_000);
		expect(r.activeFlaskMs).toBe(30_000);
	});

	it('10. unknown Fiesta status is not counted', () => {
		const r = analyzeSession(S, [iv(0, 120_000, 'UNKNOWN', true, 1000, 2000, 2217)], null);
		expect(r.status).toBe('UNKNOWN');
		expect(r.combinedBonusCoins).toBe(0);
	});

	it('flask cost needs price and duration', () => {
		expect(flaskCost(3_600_000, { enabled: true, flaskPrice: 2_500_000, flaskHours: 0 })).toBeNull();
		expect(flaskCost(1_800_000, { enabled: true, flaskPrice: 2_500_000, flaskHours: 1 })).toBe(1_250_000);
	});

	it('parser ignores junk', () => {
		expect(parseFiesta(undefined)).toBeNull();
		expect(parseFiesta({ intervals: [{ start: 5, end: 1 }] })).toBeNull();
		expect(parseFiesta({ intervals: [{ start: 0, end: 1, state: 'weird' }] })![0].state).toBe('UNKNOWN');
	});
});

describe('fiesta API', () => {
	let app: App, tmp: string;
	afterEach(async () => {
		await app?.close();
		fs.rmSync(tmp, { recursive: true, force: true });
	});

	it('lists only Fiesta sessions, keeps old sessions working, respects the switch', async () => {
		tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-f-'));
		const dir = path.join(tmp, 'sessions');
		fs.mkdirSync(dir);
		fs.mkdirSync(path.join(tmp, 'data'));
		const t0 = Date.parse('2026-11-20T10:00:00Z');
		const mk = (uuid: string, fiesta: unknown) => ({
			formatVersion: 2, uuid, id: 'x-' + uuid.slice(0, 8), modVersion: '2.10.0', status: 'completed', startedAt: new Date(t0).toISOString(), endedAt: new Date(t0 + 120_000).toISOString(),
			durationMs: 120_000, activeMs: 120_000, coins: 2000, expenses: 0, priceMode: 'INSTASELL', unresolvedStashItems: 0, areas: ['Crystal Hollows'], primaryArea: 'Crystal Hollows', method: 'untagged',
			materials: { COAL: { units: 1000, coins: 2000, unitsConfirmed: 1000, unitsEstimated: 0, pricePerUnit: 2, priceSource: 'INSTASELL', npcValue: 1000, inventory: 0, sacks: 1000, stash: 0 } },
			samples: [], ...(fiesta ? { fiesta } : {}),
		});
		const mat = { COAL: { units: 1000, coins: 2000, unitsWithFortune: 1000, fortuneSum: 2_217_000 } };
		fs.writeFileSync(path.join(dir, 'a.json'), JSON.stringify(mk('11111111-1111-4111-8111-111111111111', { fiestaVersion: 1, intervals: [{ start: t0, end: t0 + 120_000, state: 'FIESTA', flask: true, flaskSource: 'manual', materials: mat }] })));
		fs.writeFileSync(path.join(dir, 'b.json'), JSON.stringify(mk('22222222-2222-4222-8222-222222222222', { fiestaVersion: 1, intervals: [{ start: t0, end: t0 + 120_000, state: 'NOT_FIESTA', flask: false, materials: mat }] })));
		fs.writeFileSync(path.join(dir, 'c.json'), JSON.stringify(mk('33333333-3333-4333-8333-333333333333', null)));
		app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir: dir, host: '127.0.0.1', port: 3998, webDir: null, network: false, allowedHosts: [] });
		app.importer.stopAuto();
		await app.importer.scan('test');
		let r = (await app.server.inject({ method: 'GET', url: '/api/fiesta' })).json();
		expect(r.sessions).toHaveLength(1);
		expect(r.sessionsOutsideFiesta).toBe(1);
		expect(r.sessionsWithoutData).toBe(1);
		expect(r.totals.flaskBonusCoins).toBeCloseTo(2000 * split(2217, true, true).flask, 6);
		expect(r.flask.netCoins).toBeNull();
		await app.server.inject({ method: 'PUT', url: '/api/settings', payload: { flaskPrice: 2_500_000, flaskHours: 1 }, headers: H });
		r = (await app.server.inject({ method: 'GET', url: '/api/fiesta' })).json();
		expect(r.flask.cost).toBeCloseTo(2_500_000 / 30, 3);
		const d = (await app.server.inject({ method: 'GET', url: '/api/fiesta/sessions/11111111-1111-4111-8111-111111111111' })).json();
		expect(d.available).toBe(true);
		expect(d.intervals).toHaveLength(1);
		expect((await app.server.inject({ method: 'GET', url: '/api/fiesta/sessions/33333333-3333-4333-8333-333333333333' })).json().available).toBe(false);
		// existing analytics unchanged: all three sessions still count
		expect((await app.server.inject({ method: 'GET', url: '/api/sessions' })).json().total ?? 3).toBe(3);
		await app.server.inject({ method: 'PUT', url: '/api/settings', payload: { fiestaEnabled: false }, headers: H });
		r = (await app.server.inject({ method: 'GET', url: '/api/fiesta' })).json();
		expect(r.enabled).toBe(false);
		expect(r.sessions).toHaveLength(0);
	});
});
