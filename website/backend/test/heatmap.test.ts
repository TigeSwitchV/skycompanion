import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildApp, type App } from '../src/app.js';
import { coinsPerBlock, materialOfBlock, parseHeatmap } from '../src/services/heatmap.js';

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
	tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-hm-'));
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


/** As mod 2.24.0 writes it: lobby m20BC, two squares in Magma Fields, one in an unknown zone. */
const HEATMAP = {
	formatVersion: 1, cellSize: 4, bandSize: 10, blocks: 13, blocksNotMapped: 0,
	zones: ['Magma Fields', ''],
	blockTotals: { coal_ore: 10, stone: 2, cobweb: 1 },
	lobbies: [{ lobby: 'm20BC', area: 'Crystal Hollows', cells: [[125, 150, 31, 0, { coal_ore: 6, stone: 2 }], [126, 150, 22, 0, { coal_ore: 3 }], [10, 10, 64, 1, { coal_ore: 1, cobweb: 1 }]] }],
	bands: [[0, 30, 'coal_ore', 6], [0, 30, 'stone', 2], [0, 20, 'coal_ore', 3], [1, 60, 'coal_ore', 1], [1, 60, 'cobweb', 1]],
	route: { name: 'Coal loop', points: [[500, 31, 600], [510, 31, 600]] },
};

describe('heatmap parsing', () => {
	it('maps blocks to materials', () => {
		expect(materialOfBlock('coal_ore')).toBe('COAL');
		expect(materialOfBlock('stone')).toBe('HARD_STONE');
		expect(materialOfBlock('copper_ore')).toBe('COPPER');
		expect(materialOfBlock('raw_iron_block')).toBe('IRON');
		expect(materialOfBlock('light_blue_stained_glass_pane')).toBe('SAPPHIRE');
		expect(materialOfBlock('cobweb')).toBeNull();
	});
	it('reads the session part and spreads coins over the blocks that drop them', () => {
		const h = parseHeatmap({ heatmap: HEATMAP })!;
		expect(h.lobbies[0].cells[0]).toMatchObject({ x: 125, z: 150, y: 31, zone: 'Magma Fields', total: 8 });
		expect(h.lobbies[0].cells[2].zone).toBe('');
		expect(h.route?.points.length).toBe(2);
		const raw = { materials: { COAL: { coins: 100 }, HARD_STONE: { coins: 10 }, SULPHUR: { coins: 7 } } };
		const c = coinsPerBlock(raw, h.blockTotals);
		expect(c.perBlock.coal_ore).toBe(10);
		expect(c.perBlock.stone).toBe(5);
		expect(c.perBlock.cobweb).toBe(0);
		expect(c.placed).toBe(110);
		expect(c.unplaced).toBe(7);
		expect(parseHeatmap({})).toBeNull();
		expect(parseHeatmap({ heatmap: [] })).toBeNull();
	});
});

describe('heatmap api', () => {
	it('serves a session map and the zone and height chart', async () => {
		write('a.json', session('11111111-1111-4111-8111-111111111111', '2026-11-20T10:00:00', 30, 50, { modVersion: '2.24.0', heatmap: HEATMAP }));
		write('b.json', session('22222222-2222-4222-8222-222222222222', '2026-11-19T10:00:00', 30, 50));
		await app.importer.scan('test');

		const s = await get('/api/heatmap/sessions/11111111-1111-4111-8111-111111111111');
		expect(s.status).toBe(200);
		expect(s.body.available).toBe(true);
		// 100 coal coins over 10 coal ore = 10 per block; first square has 6 coal ore.
		expect(s.body.lobbies[0].cells[0].coins).toBeCloseTo(60);
		expect(s.body.coinsPlaced).toBeCloseTo(100);
		expect(s.body.blockKinds[0]).toMatchObject({ block: 'coal_ore', blocks: 10, material: 'COAL' });
		expect(s.body.route.name).toBe('Coal loop');

		const old = await get('/api/heatmap/sessions/22222222-2222-4222-8222-222222222222');
		expect(old.body.available).toBe(false);
		expect((await get('/api/heatmap/sessions/33333333-3333-4333-8333-333333333333')).status).toBe(404);

		const z = await get('/api/heatmap/zones');
		expect(z.body.sessions).toBe(1);
		expect(z.body.sessionsWithoutData).toBe(1);
		const magma = z.body.zones.find((x: any) => x.zone === 'Magma Fields');
		expect(magma.blocks).toBe(11);
		expect(magma.coins).toBeCloseTo(90);
		expect(magma.bands.map((b: any) => b.y)).toEqual([20, 30]);
		expect(magma.bands[1]).toMatchObject({ y: 30, yTo: 39, blocks: 8 });
		expect(z.body.zones.find((x: any) => x.zone === 'Unknown zone').coins).toBeCloseTo(10);
	});
});
