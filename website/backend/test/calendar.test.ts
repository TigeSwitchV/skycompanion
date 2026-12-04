import { describe, expect, it } from 'vitest';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import * as cal from '../src/services/calendar.js';

const MIN = 60_000;
const at = (y: number, m: number, d: number) => cal.dayStart(cal.dayOf(y, m, d));
const find = (k: string) => cal.EVENTS.find((e) => e.key === k)!;

describe('calendar (same dates as the mod CalendarTest)', () => {
	it('clock', () => {
		expect(cal.date(0)).toBe('Early Spring 1, Year 1');
		expect(cal.date(372)).toBe('Early Spring 1, Year 2');
		expect(cal.clock(cal.EPOCH_MS + cal.DAY_MS / 2)).toBe('12:00');
	});
	it('Dark Auction at :55, Jacob at :15', () => {
		const now = Date.UTC(2026, 10, 26, 2, 0, 0);
		const da = cal.next(find('DARK_AUCTION'), now, cal.NO_OFFICE)!;
		expect(new Date(da.start).getUTCMinutes()).toBe(55);
		expect(da.end - da.start).toBe(5 * MIN);
		const j = cal.next(find('JACOB'), now, cal.NO_OFFICE)!;
		expect(new Date(j.start).getUTCMinutes()).toBe(15);
	});
	it('stretches and cult', () => {
		expect(cal.next(find('CULT'), at(500, 4, 1), cal.NO_OFFICE)!.start).toBe(at(500, 4, 7));
		const sp = cal.next(find('SPOOKY'), at(500, 1, 1), cal.NO_OFFICE)!;
		expect([sp.start, sp.end]).toEqual([at(500, 8, 29), at(500, 9, 1)]);
		const hop = cal.next(find('HOPPITY'), at(500, 2, 10), cal.NO_OFFICE)!;
		expect([hop.start, hop.end]).toEqual([at(500, 1, 1), at(500, 4, 1)]);
		expect(cal.next(find('ZOO'), at(500, 5, 1), cal.NO_OFFICE)!.start).toBe(at(500, 10, 1));
	});
	it('mayor events', () => {
		const now = at(500, 5, 10);
		const marina = { mayor: 'Marina', minister: 'Cole', readAt: at(500, 3, 27) + MIN };
		const ff = cal.next(find('FISHING_FESTIVAL'), now, marina)!;
		expect([ff.start, ff.sure]).toEqual([at(500, 6, 1), 'MAYOR']);
		expect(cal.next(find('STOCK_EXCHANGE'), now, marina)).toBeNull();
		expect(cal.next(find('MINING_FIESTA'), now, marina)!.sure).toBe('MINISTER');
		expect(cal.next(find('FISHING_FESTIVAL'), now, { ...marina, readAt: at(500, 3, 27) - MIN })!.sure).toBe('UNKNOWN');
	});
	it('reads and merges the mod files', () => {
		const a = fs.mkdtempSync(path.join(os.tmpdir(), 'cal-a-'));
		const b = fs.mkdtempSync(path.join(os.tmpdir(), 'cal-b-'));
		fs.writeFileSync(path.join(a, 'event-calendar.json'), JSON.stringify({ formatVersion: 1, writtenAt: 10, jacob: [{ day: 4, crops: ['Wheat'] }], office: { mayor: 'Diana', readAt: 5 }, reminders: { CULT: 5 } }));
		fs.writeFileSync(path.join(b, 'event-calendar.json'), JSON.stringify({ formatVersion: 1, writtenAt: 20, jacob: [{ day: 4, crops: ['Wheat', 'Cactus', 'Melon'] }], office: { mayor: 'Marina', readAt: 9 }, reminders: { JACOB: 10 } }));
		const f = cal.loadModFiles([a, b, path.join(a, 'missing')]);
		expect(f.files).toBe(2);
		expect(f.jacob.get(4)).toEqual(['Wheat', 'Cactus', 'Melon']);
		expect(f.office.mayor).toBe('Marina');
		expect(f.reminders).toEqual({ JACOB: 10 });
		const r = cal.report([b], cal.dayStart(4) - 10 * MIN);
		expect(r.jacob[0].crops).toEqual(['Wheat', 'Cactus', 'Melon']);
		expect(r.jacob[0].reminder).toBe(10);
		expect(r.events.length).toBeGreaterThan(10);
	});
});
