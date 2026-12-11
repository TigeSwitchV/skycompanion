import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { compute, covered, currentMp, loadBags, NO_EXTRAS, optionsFrom, parseCatalog, planToTarget, report, resale, statMultiplier, tuningPoints, type Options } from '../src/services/accessories.js';

const golden = JSON.parse(fs.readFileSync(new URL('./fixtures/accessories-golden.json', import.meta.url), 'utf8'));

describe('missing accessories (must match the mod MissingList)', () => {
	const cat = parseCatalog(golden.catalog);
	const owned = new Set<string>(golden.owned);
	const bin = (id: string) => golden.lowestBin[id] as number | undefined;

	it('golden cases', () => {
		for (const c of golden.cases) {
			const r = compute(cat, owned, new Set<string>(c.recombed), bin, golden.recombPrice, c.options as Options);
			expect(r.entries.map((e) => e.id), c.name).toEqual(c.expect.map((x: { id: string }) => x.id));
			c.expect.forEach((x: { kind: string; mpGain: number; price: number | null; upgradeFrom: string | null; recomb: boolean }, i: number) => {
				const e = r.entries[i];
				expect(e.kind, `${c.name} ${i}`).toBe(x.kind);
				expect(e.mpGain).toBe(x.mpGain);
				expect(e.price).toBe(x.price);
				expect(e.upgradeFrom).toBe(x.upgradeFrom);
				expect(e.recomb, `${c.name} ${i}`).toBe(x.recomb);
			});
			expect(r.ownedCount).toBe(c.ownedCount);
			expect(r.activeCount).toBe(c.activeCount);
			expect(r.missingCount, c.name).toBe(c.missingCount);
			expect(r.recombCount, c.name).toBe(c.recombCount);
			expect(r.mpToGain).toBe(c.mpToGain);
			expect(r.mpToMax, c.name).toBe(c.mpToMax);
			expect(r.pricedCost).toBeCloseTo(c.pricedCost, 6);
		}
	});

	it('golden Magical Power plans (must match the mod MpPlan)', () => {
		for (const c of golden.currentMp) expect(currentMp(cat, owned, new Set<string>(c.recombed))).toBe(c.mp);
		for (const c of golden.plans) {
			const rec = new Set<string>(c.recombed);
			const own = c.owned ? new Set<string>(c.owned) : owned;
			const start = c.startMp ?? currentMp(cat, own, rec);
			const p = planToTarget(cat, own, rec, bin, golden.recombPrice, c.options as Options, start, c.target, c.extras ?? NO_EXTRAS);
			expect(p.steps.map((s) => s.id + (s.recomb ? '(R)' : '')), c.name).toEqual(c.expect.map((x: { id: string; recomb: boolean }) => x.id + (x.recomb ? '(R)' : '')));
			c.expect.forEach((x: { mpGain: number; price: number; mpAfter: number; coinsAfter: number; upgradeFrom: string | null }, i: number) => {
				const s = p.steps[i];
				expect(s.mpGain, `${c.name} ${i}`).toBe(x.mpGain);
				expect(s.price).toBeCloseTo(x.price, 6);
				expect(s.mpAfter).toBe(x.mpAfter);
				expect(s.coinsAfter).toBeCloseTo(x.coinsAfter, 6);
				expect(s.upgradeFrom, `${c.name} ${i}`).toBe(x.upgradeFrom);
			});
			expect(p.reached, c.name).toBe(c.reached);
			expect(p.endMp, c.name).toBe(c.endMp);
			expect(p.cost).toBeCloseTo(c.cost, 6);
			expect(p.notCountedMp, c.name).toBe(c.notCountedMp);
			expect(p.notCountedCount, c.name).toBe(c.notCountedCount);
			if (c.slotsBought !== undefined) expect(p.slotsBought, c.name).toBe(c.slotsBought);
			if (c.freeSlotsLeft !== undefined) expect(p.freeSlotsLeft, c.name).toBe(c.freeSlotsLeft);
			if (c.dropped !== undefined) expect(p.dropped, c.name).toBe(c.dropped);
		}
	});

	it('stat multiplier, tuning points and resale (same numbers as the mod)', () => {
		expect(statMultiplier(0)).toBe(0);
		expect(statMultiplier(1101)).toBeCloseTo(34.65, 1);
		expect(statMultiplier(1500)).toBeCloseTo(42.89, 1);
		expect(tuningPoints(1109)).toBe(110);
		expect(resale(400)).toBeCloseTo(396, 6);
		expect(resale(5_000_000)).toBeCloseTo(4_900_000, 6);
		expect(resale(50_000_000)).toBeCloseTo(48_500_000, 6);
		expect(resale(200_000_000)).toBeCloseTo(193_000_000, 6);
	});

	it('uses the target and typed MP the mod saved, unless the page sends its own', () => {
		const d = fs.mkdtempSync(path.join(os.tmpdir(), 'acc-t-'));
		fs.writeFileSync(path.join(d, 'accessory-catalog.json'), JSON.stringify(golden.catalog));
		fs.writeFileSync(path.join(d, 'accessories.json'), JSON.stringify({ formatVersion: 1, profiles: { p1: { totalPages: 1, mpTarget: 20, pages: { '1': { readAt: 10, ids: ['FEATHER_TALISMAN'] } } } } }));
		fs.writeFileSync(path.join(d, 'ah-prices.json'), JSON.stringify({ fetchedAt: 7, lowestBin: golden.lowestBin }));
		fs.writeFileSync(path.join(d, 'prices.json'), JSON.stringify({ fetchedAt: 7, items: { RECOMBOBULATOR_3000: { buy: golden.recombPrice } } }));
		const r = report([d], 'p1', optionsFrom({}));
		expect(r.mp!.bagMp).toBe(3);
		expect(r.mp!.plan!.target).toBe(20);
		expect(r.mp!.plan!.cost).toBeCloseTo(5053000, 6);
		const r2 = report([d], 'p1', optionsFrom({}), 10, 50);
		expect(r2.mp!.plan!.steps).toEqual([]);
		expect(r2.mp!.plan!.startMp).toBe(50);
		expect(report([d], 'p1', optionsFrom({}), 0, null).mp!.plan).toBeNull();
	});

	it('families and coverage', () => {
		expect(cat.family.get('FEATHER_TALISMAN')).toBe(cat.family.get('FEATHER_ARTIFACT'));
		expect(covered(cat, 'FEATHER_TALISMAN', new Set(['FEATHER_ARTIFACT']))).toBe(true);
		expect(cat.items.get('HEGEMONY_ARTIFACT')!.mp).toBe(32);
	});

	it('reads the mod files and picks the newest bag', () => {
		const a = fs.mkdtempSync(path.join(os.tmpdir(), 'acc-a-'));
		const b = fs.mkdtempSync(path.join(os.tmpdir(), 'acc-b-'));
		fs.writeFileSync(path.join(a, 'accessory-catalog.json'), JSON.stringify({ ...golden.catalog, fetchedAt: 5 }));
		fs.writeFileSync(path.join(a, 'accessories.json'), JSON.stringify({ formatVersion: 1, profiles: { p1: { totalPages: 2, pages: { '1': { readAt: 10, ids: ['FEATHER_TALISMAN'], recombed: ['FEATHER_TALISMAN'] }, '3': { readAt: 11, ids: ['WOLF_RING'] } } } } }));
		fs.writeFileSync(path.join(b, 'accessories.json'), JSON.stringify({ formatVersion: 1, profiles: { p1: { totalPages: 1, pages: { '1': { readAt: 5, ids: [] } } }, p2: { totalPages: 1, pages: { '1': { readAt: 20, ids: ['WOLF_RING'] } } } } }));
		fs.writeFileSync(path.join(b, 'ah-prices.json'), JSON.stringify({ fetchedAt: 7, lowestBin: golden.lowestBin }));
		const bags = loadBags([a, b]);
		expect(bags.map((x) => x.profile)).toEqual(['p2', 'p1']);
		const p1 = bags.find((x) => x.profile === 'p1')!;
		expect([...p1.owned]).toEqual(['FEATHER_TALISMAN']); // page 3 is beyond the 2 pages
		expect(p1.pagesRead).toBe(1);
		const r = report([a, b], 'p1', optionsFrom({}));
		expect(r.catalog!.size).toBe(9);
		expect(r.result!.entries[0].id).toBe('WOLF_TALISMAN');
		expect(r.result!.recombCount).toBe(0); // the owned talisman is already recombobulated
		expect(r.result!.entries.find((e) => e.id === 'FEATHER_RING')!.mpGain).toBe(0);
		expect(r.ahAt).toBe(7);
		expect(report([a, b], '', optionsFrom({ maxTierOnly: '1' })).bag!.profile).toBe('p2');
	});
});

describe('gaps in the upgrade list (must match the mod AccessoryCatalog.complete)', () => {
	const l = golden.ladder;
	const cat = parseCatalog(l.catalog);
	it('links name ladders and closes links', () => {
		expect(cat.items.has('TEST_BUCKET_PLEASE_IGNORE')).toBe(false);
		for (const id of cat.items.keys()) expect([...(cat.higher.get(id) ?? [])].sort(), id).toEqual(((l.expectHigher[id] ?? []) as string[]).slice().sort());
		expect(cat.family.get('FISH_AFFINITY_TALISMAN')).toBe(cat.family.get('FISH_AFFINITY_HEIRLOOM'));
		expect(cat.family.get('ODD_TALISMAN')).not.toBe(cat.family.get('ODD_RING'));
	});
	it('max tier only lists one tier per family', () => {
		const opt: Options = { sort: 'CHEAPEST', maxTierOnly: true, soulboundFree: false, hideSoulbound: false, hideRift: false, showDiscontinued: false, showRecombs: false };
		const r = compute(cat, new Set<string>(l.owned), new Set<string>(), () => undefined, null, opt);
		expect(r.entries.map((e) => e.id).sort()).toEqual((l.maxTierIds as string[]).slice().sort());
	});
});
