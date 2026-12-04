import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { dedupe, report, totals, weekStart } from '../src/services/forge.js';

const H = 3_600_000;

function dir(json: unknown) {
	const d = fs.mkdtempSync(path.join(os.tmpdir(), 'forge-'));
	fs.writeFileSync(path.join(d, 'forge-ledger.json'), JSON.stringify(json));
	return d;
}

const now = new Date(2026, 10, 28, 12, 0, 0).getTime();
const e = (slot: number, item: string, readyAt: number, cost: number, value: number, startSeen = true) => ({
	slot, item, startedAt: readyAt - 5 * H, startSeen, readyAt, collectedAt: readyAt + H, cost, costComplete: true, value,
});

describe('forge ledger (mod forge-ledger.json, format 1)', () => {
	it('totals and per slot-hour', () => {
		const r = report([dir({ formatVersion: 1, profiles: { p1: { readAt: now, empty: [2], slots: [{ n: 1, item: 'Refined Diamond', startedAt: now - H, startSeen: true, endAt: now + 4 * H, readyAt: 0, cost: 200000, costComplete: true }],
			history: [e(1, 'Refined Diamond', now - 30 * H, 200000, 250000), e(2, 'Fuel Tank', now - 20 * 24 * H, 2000000, 1900000)] } } })], '', now);
		expect(r.profile).toBe('p1');
		expect(r.all.forges).toBe(2);
		expect(r.all.profit).toBe(50000 - 100000);
		expect(r.all.perHour).toBeCloseTo(-50000 / 10);
		expect(r.week.forges).toBe(1);
		expect(r.slots.map((s) => [s.n, s.empty])).toEqual([[1, false], [2, true]]);
		expect(r.weeks.length).toBe(2);
		expect(r.items[0].item).toBe('Refined Diamond');
	});

	it('same forge on two PCs counts once', () => {
		const a = e(1, 'Refined Diamond', now - 30 * H, 200000, 250000, true);
		const b = { ...e(1, 'Refined Diamond', now - 30 * H + 10 * 60_000, 200000, 251000, false), collectedAt: now - 2 * H };
		expect(dedupe([a, b].map((x) => ({ ...x, id: null, profit: x.value - x.cost, durationMs: 5 * H, perHour: null }))).length).toBe(1);
		const r = report([dir({ profiles: { p1: { readAt: 1, history: [a] } } }), dir({ profiles: { p1: { readAt: 2, history: [b] } } })], 'p1', now);
		expect(r.history.length).toBe(1);
		expect(r.history[0].startSeen).toBe(true);
	});

	it('unpriced forges and missing files', () => {
		expect(totals([]).perHour).toBeNull();
		const r = report([dir({ profiles: { p1: { history: [{ slot: 1, item: 'X', collectedAt: now, readyAt: now }] } } })], '', now);
		expect(r.all.priced).toBe(0);
		expect(report([path.join(os.tmpdir(), 'nope-forge')], '', now).files).toBe(0);
	});

	it('weeks start on Monday', () => {
		expect(new Date(weekStart(now)).getDay()).toBe(1);
	});
});
