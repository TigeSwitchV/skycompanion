import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';
import { judge } from '../src/services/oddSessions.js';

process.env.NODE_ENV = 'test';

const golden = JSON.parse(fs.readFileSync(new URL('./fixtures/odd-golden.json', import.meta.url), 'utf8'));

describe('odd session rules (golden file shared with the mod)', () => {
	for (const c of golden.cases) {
		it(c.name, () => {
			expect(Object.fromEntries(judge(c.sessions))).toEqual(c.expected);
		});
	}
});

/** Idea DS3 end to end: an odd session counts in totals but not in rates or records, until marked fine in the mod. */
let tmp: string, app: App;
const sessionsDir = () => path.join(tmp, 'minecraft', 'config', 'coaltracker', 'sessions');

function session(n: number, coins: number) {
	const uuid = `3f9c2a1b-0000-4000-8000-00000000000${n}`;
	const startedAt = new Date(Date.UTC(2026, 10, 20 + n, 10));
	return {
		formatVersion: 2, id: `s-${n}`, uuid, modVersion: '4.0.0-beta.4', status: 'completed', inProgress: false,
		startedAt: startedAt.toISOString(), endedAt: new Date(startedAt.getTime() + 3_660_000).toISOString(), durationMs: 3_660_000, activeMs: 3_600_000,
		coins, expenses: 0, priceMode: 'INSTASELL', unresolvedStashItems: 0, areas: ['Crystal Hollows'], primaryArea: 'Crystal Hollows',
		method: 'untagged', miningMethod: 'Coal',
		materials: { COAL: { units: coins / 2, coins, inventory: 0, sacks: coins / 2, stash: 0, unitsConfirmed: coins / 2, unitsEstimated: 0, pricePerUnit: 2, priceSource: 'INSTASELL', npcValue: 0 } },
		samples: [{ t: 60_000, coins: 10 }],
	};
}

async function get(url: string) {
	const r = await app.server.inject({ method: 'GET', url, remoteAddress: '127.0.0.1' });
	return r.json();
}

beforeEach(async () => {
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-odd-'));
	fs.mkdirSync(path.join(tmp, 'data'));
	fs.mkdirSync(sessionsDir(), { recursive: true });
	for (let i = 1; i <= 5; i++) fs.writeFileSync(path.join(sessionsDir(), `s${i}.json`), JSON.stringify(session(i, 1_000_000)));
	fs.writeFileSync(path.join(sessionsDir(), 's6.json'), JSON.stringify(session(6, 9_000_000)));
	app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir: sessionsDir(), host: '127.0.0.1', port: 3996, webDir: null, network: false, allowedHosts: [] });
	app.importer.stopAuto();
	await app.importer.scan('test');
});

afterEach(async () => {
	await app?.close();
	fs.rmSync(tmp, { recursive: true, force: true });
});

describe('odd sessions on the website', () => {
	it('counts in totals, not in the rate or records, until marked fine', async () => {
		let o = await get('/api/overview');
		expect(o.totals.sessions).toBe(6);
		expect(o.totals.profit).toBe(14_000_000);
		expect(o.totals.oddSessions).toBe(1);
		expect(o.totals.profitPerHour).toBeCloseTo(1_000_000, 0);
		expect(o.bestProfitPerHour.profit).toBe(1_000_000);
		const list = await get('/api/sessions');
		const odd = list.sessions.find((s: any) => s.profit === 9_000_000);
		expect(odd.oddLeft).toBe(true);
		expect(odd.odd).toContain('9x');

		fs.writeFileSync(path.join(sessionsDir(), '..', 'session-flags.json'), JSON.stringify({ formatVersion: 1, fine: ['s-6'] }));
		app.analytics.invalidate();
		o = await get('/api/overview');
		expect(o.totals.oddSessions).toBe(0);
		expect(o.totals.profitPerHour).toBeCloseTo(14_000_000 / 6, 0);
	});

	it('the mod switch off counts every session', async () => {
		fs.writeFileSync(path.join(tmp, 'minecraft', 'config', 'coaltracker.json'), JSON.stringify({ oddSessions: false }));
		app.analytics.invalidate();
		const o = await get('/api/overview');
		expect(o.totals.oddSessions).toBe(0);
	});
});
