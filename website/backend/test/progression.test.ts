import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { parse, report } from '../src/services/progression.js';

const file = {
	formatVersion: 1, updatedAt: 1000, viewProfile: 'p1',
	profiles: { p1: { hotmTier: 9, hotmAt: 5, powder: { gemstone: 2000 }, pets: [{}, {}], equipment: { belt: {} }, equipmentAt: 3, activePet: 'Scatha' } },
	views: [{
		id: 'mining-gemstone', title: 'Gemstone mining', suggested: 0,
		credit: { line: 'Based on the X by A and B (Mining Cult)', authors: ['A', 'B'], url: 'https://x', note: '' },
		stages: [{
			id: 's', name: 'Start', goal: 'g', complete: false, items: 2, itemsOwned: 1, enchants: 1, enchantsDone: 0, upgrades: 0, upgradesDone: 0, cost: 5, unpriced: 1, cheapest: 'Y',
			slots: [{ slot: 'helmet', item: 'DIVAN_HELMET', name: "Divan's Helmet", state: 'PARTIAL', stateLabel: 'Needs upgrades', ownedName: 'Glossy', where: 'worn', alt: true,
				enchants: [{ label: 'Growth VI', done: false, now: 'Growth V now' }], upgrades: [{ label: 'Recombobulated', done: true }] }],
			steps: [{ text: 'HotM 10', done: false, now: 'HotM 9' }, { text: 'Manual', manual: true }],
		}],
	}],
};

describe('progression (mod progression.json, format 1)', () => {
	it('parses the views the mod matched', () => {
		const p = parse(file);
		expect(p.guides[0].credit.authors).toEqual(['A', 'B']);
		const s = p.guides[0].stages[0];
		expect(s.slots[0].state).toBe('PARTIAL');
		expect(s.slots[0].enchants[0].now).toBe('Growth V now');
		expect(s.slots[0].upgrades[0].done).toBe(true);
		expect(s.steps[1].done).toBeNull();
		expect(p.read?.hotmTier).toBe(9);
		expect(p.read?.pets).toBe(2);
		expect(p.read?.equipment).toBe(1);
	});
	it('takes the newest file when two PCs sync', () => {
		const a = fs.mkdtempSync(path.join(os.tmpdir(), 'prog-')), b = fs.mkdtempSync(path.join(os.tmpdir(), 'prog-'));
		fs.writeFileSync(path.join(a, 'progression.json'), JSON.stringify({ ...file, updatedAt: 1 }));
		fs.writeFileSync(path.join(b, 'progression.json'), JSON.stringify({ ...file, updatedAt: 2, views: [] }));
		const r = report([a, b, '/nope']);
		expect(r.files).toBe(2);
		expect(r.updatedAt).toBe(2);
		expect(r.guides).toEqual([]);
	});
});
