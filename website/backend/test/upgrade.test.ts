import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { blockLines, buildBaseline, evaluate, nextBreakpoint, priceItem, ticks, type Baseline } from '../src/services/upgrade.js';

const golden = JSON.parse(fs.readFileSync(new URL('./fixtures/upgrade-golden.json', import.meta.url), 'utf8'));

describe('upgrade maths (must match the mod UpgradeMath)', () => {
	it('ticks match the golden fixture', () => {
		for (const t of golden.ticks) expect(ticks(t.strength, t.ore, t.speed)).toBe(t.ticks);
	});

	it('cases match the golden fixture', () => {
		for (const c of golden.cases) {
			const b: Baseline = { ...c.baseline, activeHours: 1, fortuneSource: 't', speedSource: 't', pristineSource: 't', blockMixGuessed: false };
			const r = evaluate(b, c.candidate);
			const e = c.expected;
			expect(r.fortuneFactor).toBeCloseTo(e.fortuneFactor, 9);
			expect(r.speedFactor).toBeCloseTo(e.speedFactor, 9);
			expect(r.pristineFactor).toBeCloseTo(e.pristineFactor, 9);
			expect(r.coinsPerHourNew).toBeCloseTo(e.coinsPerHourNew, 3);
			expect(r.gainPerHour).toBeCloseTo(e.gainPerHour, 3);
			if (e.paybackHours === null) expect(r.paybackHours).toBeNull();
			else expect(r.paybackHours!).toBeCloseTo(e.paybackHours, 6);
		}
	});

	it('breakpoints', () => {
		expect(nextBreakpoint(3800, false, 9000)).toBe(9121);
		expect(nextBreakpoint(3800, false, 30000)).toBe(114000);
		expect(nextBreakpoint(30, true, 8400)).toBe(-1);
		const lines = blockLines({ yellow_stained_glass: 70, yellow_stained_glass_pane: 20, stone: 10 }, 9000);
		expect(lines[0]).toMatchObject({ name: 'Topaz', count: 90, ticks: 12, nextSpeed: 9131 });
		expect(lines[1]).toMatchObject({ name: 'Hard Stone', ticks: 1, nextSpeed: null });
	});
});

describe('upgrade baseline', () => {
	it('uses the gear record, then fiesta fortune, and guesses the mix for old sessions', () => {
		const b = buildBaseline('Coal', [
			{ activeMs: 3_600_000, coins: 4e6, blocksMined: 3600, materials: [{ material: 'COAL', units: 1000, coins: 4e6 }],
				raw: { gear: { sampledMs: 3_600_000, avgMiningFortune: 1800, avgMiningSpeed: 8400, blockTypes: { coal_ore: 3000, stone: 600 } } } },
			{ activeMs: 30_000, coins: 99e6, blocksMined: null, materials: [], raw: {} },
		]);
		expect(b.sessions).toBe(1);
		expect(b.coinsPerHour).toBeCloseTo(4e6, 6);
		expect(b.fortune).toBe(1800);
		expect(b.speed).toBe(8400);
		expect(b.pristine).toBeNull();
		expect(b.blockMix).toEqual({ coal_ore: 3000, stone: 600 });
		expect(b.blockSeconds).toBe(3600);

		const g = buildBaseline('Gemstones', [
			{ activeMs: 3_600_000, coins: 1e7, blocksMined: 1000, materials: [{ material: 'TOPAZ', units: 500, coins: 8e6 }, { material: 'COAL', units: 10, coins: 2e6 }],
				raw: { fiesta: { intervals: [{ materials: { TOPAZ: { unitsWithFortune: 100, fortuneSum: 120000 } } }] } } },
		]);
		expect(g.fortune).toBe(1200);
		expect(g.fortuneSource).toBe('average at each drop');
		expect(g.gemCoinShare).toBeCloseTo(0.8, 9);
		expect(g.blockMixGuessed).toBe(true);
		expect(g.blockMix).toEqual({ yellow_stained_glass: 1 });
	});

	it('prices items from the mod price files only', () => {
		const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'upg-'));
		fs.writeFileSync(path.join(dir, 'prices.json'), JSON.stringify({ fetchedAt: 1, items: { FINE_TOPAZ_GEM: { sell: 90, buy: 100 } } }));
		fs.writeFileSync(path.join(dir, 'ah-prices.json'), JSON.stringify({ fetchedAt: 2, lowestBin: { TOPAZ_DRILL: 5e6 } }));
		expect(priceItem([dir], 'fine_topaz_gem', 3)).toMatchObject({ cost: 300 });
		expect(priceItem([dir], 'TOPAZ_DRILL')).toMatchObject({ cost: 5e6 });
		expect(priceItem([dir], 'NOPE')).toHaveProperty('error');
	});
});
