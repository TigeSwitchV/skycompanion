import { describe, expect, it } from 'vitest';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import * as m from '../src/services/mayors.js';
import * as cal from '../src/services/calendar.js';

const dir = path.join(path.dirname(fileURLToPath(import.meta.url)), 'fixtures', 'mayors');
const at = (y: number, mo: number, d: number) => cal.dayStart(cal.dayOf(y, mo, d));
const NOW = 1796013459684 + 60_000; // just after the sample was read (Spring of year 529)

describe('mayor predictions', () => {
	it('term arithmetic and special schedule (same as the mod MayorTest)', () => {
		expect(m.termStart(527)).toBe(at(528, 3, 27));
		expect(m.officeYearAt(at(529, 2, 1))).toBe(527);
		expect(m.officeYearAt(at(529, 3, 27))).toBe(528);
		expect(m.specialFor(528)).toBe('Scorpius');
		expect(m.specialFor(536)).toBe('Derpy');
		expect(m.specialFor(544)).toBe('Jerry');
		expect(m.perkName('LuckOfTheSea')).toBe('Luck of the Sea 2.0');
		expect(m.perkName('SharingisCaring')).toBe('Sharing is Caring');
	});
	it('archive covers the recent years', () => {
		const h = m.loadHistory([]);
		expect(h.get(527)!.mayor).toBe('Diaz');
		expect(h.get(504)!.mayor).toBe('Scorpius');
		expect(h.size).toBeGreaterThan(200);
	});
	it('loads the live file and adds its finished election', () => {
		const { history, live } = m.merged([dir]);
		expect(live!.mayor).toBe('Diaz');
		expect(live!.runningYear).toBe(528);
		expect(live!.running.find((c) => c.name === 'Marina')!.ministerPerk).toBe('Fishing Festival');
		expect(history.get(527)!.mayor).toBe('Diaz');
	});
	it('model: previous mayor never runs, strengths are sane, backtest beats chance', () => {
		const h = m.loadHistory([]);
		const model = m.buildModel(h, 528);
		expect(model.trainedOn).toBeGreaterThan(60);
		for (const n of m.REGULAR) expect(model.strength[n]).toBeGreaterThan(0);
		// 5 candidates: picking at random would be right 20% of the time.
		expect(model.backtest.favouriteWon / model.backtest.elections).toBeGreaterThan(0.3);
		const r = m.rng(1);
		const terms = m.simulate(model, null, 527, 'Diaz', 'Diana', ['Long Term Investment'], 20, NOW, r);
		expect(terms[0].year).toBe(528);
		for (let i = 1; i < terms.length; i++) expect(terms[i].mayor).not.toBe(terms[i - 1].mayor);
	});
	it('report: running election, specials and every perk', () => {
		const rep = m.report([dir], NOW);
		expect(rep.running!.year).toBe(528);
		expect(rep.running!.candidates[0].name).toBe('Diana');
		const total = rep.running!.candidates.reduce((s, c) => s + c.pWin, 0);
		expect(total).toBeGreaterThan(0.99);
		expect(rep.specials.map((s) => s.mayor)).toEqual(['Scorpius', 'Derpy', 'Jerry']);
		expect(rep.specials[0].elections[0]).toMatchObject({ year: 528, running: true });
		expect(rep.specials[1].elections[0].year).toBe(536);
		const fiesta = rep.perks.find((p) => p.perk === 'Mining Fiesta')!;
		expect(fiesta.pWithin).toBeGreaterThan(0.5);
		expect(fiesta.medianYear).toBeGreaterThan(528);
	});
	it('calendar uses the perks in office from election.json', () => {
		const o = cal.withElection({ mayor: 'Diaz', minister: 'Diana', readAt: NOW - 1000 }, [dir], NOW);
		expect(o.mayorPerks).toContain('stockexchange');
		const se = cal.next(cal.EVENTS.find((e) => e.key === 'STOCK_EXCHANGE')!, NOW, o);
		expect(se!.sure).toBe('MAYOR');
		const myth = cal.next(cal.EVENTS.find((e) => e.key === 'MYTHOLOGICAL')!, NOW, o);
		expect(myth).toBeNull(); // Diana kept Huntress' Intuition, not the ritual
	});
});
