import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';
import { parseAbility, totals } from '../src/services/ability.js';

process.env.NODE_ENV = 'test';

const H = { 'x-mining-analytics': '1' };
let tmp: string, sessionsDir: string, app: App;

/** A format 2 session: coal at 2 coins, local start time `start` (no zone = local). */
function session(uuid: string, start: string, minutes: number, coal: number, extra: Record<string, unknown> = {}) {
	const startedAt = new Date(start);
	const endedAt = new Date(startedAt.getTime() + minutes * 75_000);
	return {
		formatVersion: 2, id: `x-${uuid.slice(0, 8)}`, uuid, status: 'completed', modVersion: '2.17.0', startedAt: startedAt.toISOString(), endedAt: endedAt.toISOString(),
		inProgress: false, durationMs: minutes * 75_000, activeMs: minutes * 60_000, coins: coal * 2, expenses: 0, priceMode: 'INSTASELL', unresolvedStashItems: 0,
		areas: ['Crystal Hollows'], primaryArea: 'Crystal Hollows', method: 'untagged', miningMethod: 'Coal',
		materials: { COAL: { units: coal, coins: coal * 2, inventory: 0, sacks: coal, stash: 0, unitsConfirmed: coal, unitsEstimated: 0, pricePerUnit: 2, priceSource: 'INSTASELL', npcValue: coal } },
		samples: [{ t: 0, coins: 0 }, { t: 120_000, coins: coal * 0.1 }, { t: 240_000, coins: coal * 0.6 }, { t: minutes * 60_000, coins: coal * 2 }],
		...extra,
	};
}

function write(name: string, obj: unknown) {
	fs.writeFileSync(path.join(sessionsDir, name), JSON.stringify(obj));
}

async function get(url: string) {
	const r = await app.server.inject({ method: 'GET', url });
	return { status: r.statusCode, body: r.json() };
}

beforeEach(async () => {
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-ab-'));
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

const ABILITY = {
	abilityVersion: 1, name: 'Maniac Miner', casts: 18, maxCasts: 22, cooldownMs: 97000, readyUnusedMs: 190000, longestWaitMs: 40000, graceSeconds: 3,
	notEnoughMana: 2, abilityMiningMs: 1000000, abilityBlocks: 3000, otherMiningMs: 2600000, otherBlocks: 3900, blocksLostEstimate: 285, coinsLostEstimate: 45000,
};

describe('pickaxe ability usage', () => {
	it('parses the ability object and ignores sessions without one', () => {
		expect(parseAbility({})).toBeNull();
		expect(parseAbility({ ability: [] })).toBeNull();
		const a = parseAbility({ ability: ABILITY })!;
		expect(a.miningMs).toBe(3_600_000);
		expect(a.coinsLost).toBe(45000);
		expect(parseAbility({ ability: { ...ABILITY, coinsLostEstimate: null } })!.coinsLost).toBeNull();
	});

	it('totals are time-weighted and keep unknown estimates out', () => {
		const a = parseAbility({ ability: ABILITY })!;
		const b = parseAbility({ ability: { ...ABILITY, maxCasts: null, coinsLostEstimate: null, blocksLostEstimate: null, readyUnusedMs: 0 } })!;
		const t = totals([a, b]);
		expect(t.sessions).toBe(2);
		expect(t.maxCasts).toBe(22);
		expect(t.castShare).toBeCloseTo(18 / 22);
		expect(t.unusedPerMiningHourMs).toBeCloseTo(95_000);
		expect(t.coinsLost).toBe(45000);
		expect(t.coinsLostPerMiningHour).toBeCloseTo(45000);
		expect(t.abilityBlocksPerMinute).toBeCloseTo(180);
	});

	it('serves the overview and the session card', async () => {
		write('a.json', session('aaaaaaaa-0000-4000-8000-000000000001', '2026-11-20T10:00:00', 60, 1000, { ability: ABILITY }));
		write('b.json', session('aaaaaaaa-0000-4000-8000-000000000002', '2026-11-19T10:00:00', 60, 1000));
		await app.importer.scan('test');
		const o = await get('/api/ability');
		expect(o.status).toBe(200);
		expect(o.body.sessions).toBe(1);
		expect(o.body.sessionsWithoutData).toBe(1);
		expect(o.body.abilityName).toBe('Maniac Miner');
		expect(o.body.points[0].castSharePercent).toBeCloseTo((18 / 22) * 100);
		const s = await get('/api/ability/sessions/aaaaaaaa-0000-4000-8000-000000000001');
		expect(s.body.available).toBe(true);
		expect(s.body.casts).toBe(18);
		const old = await get('/api/ability/sessions/aaaaaaaa-0000-4000-8000-000000000002');
		expect(old.body.available).toBe(false);
		expect((await get('/api/ability/sessions/aaaaaaaa-0000-4000-8000-00000000ffff')).status).toBe(404);
	});
});
