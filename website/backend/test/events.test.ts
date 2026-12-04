import { describe, expect, it } from 'vitest';
import { at, buffKey, inside, parseEvents, wallSamples } from '../src/services/events.js';

const raw = {
	events: {
		v: 1,
		skyMall: [
			{ start: 1000, end: 61_000, buff: '+50 Mining Fortune', key: 'FORTUNE', source: 'hotm' },
			{ start: 61_000, end: 121_000, key: 'UNKNOWN' },
		],
		events: [{ name: '2x Powder', start: 30_000, end: 90_000, startSeen: false, endSeen: true, nearbyAvg: 3 }],
	},
	samples: [
		{ t: 0, coins: 0, w: 1000 },
		{ t: 30_000, coins: 300, w: 31_000 },
		{ t: 30_000, coins: 300, w: 91_000 }, // paused
		{ t: 60_000, coins: 900, w: 121_000 },
		{ t: 5, coins: 1 }, // old sample without wall time: ignored
	],
};

describe('events', () => {
	it('parses stretches', () => {
		const s = parseEvents(raw)!;
		expect(s).toHaveLength(3);
		expect(s[0]).toMatchObject({ kind: 'SKY_MALL', key: 'FORTUNE', label: '+50 Mining Fortune' });
		expect(s[1]).toMatchObject({ key: 'UNKNOWN', name: null });
		expect(s[2]).toMatchObject({ kind: 'EVENT', label: '2x Powder', startSeen: false, nearbyAvg: 3 });
		expect(parseEvents({})).toBeNull();
		expect(buffKey('-20% Pickaxe Ability cooldowns')).toBe('COOLDOWN');
	});

	it('cuts mining time and coins out of timed samples', () => {
		const smp = wallSamples(raw)!;
		expect(smp).toHaveLength(4);
		expect(at(smp, 16_000)).toEqual({ t: 15_000, coins: 150 });
		expect(inside(smp, 1000, 61_000)).toEqual({ activeMs: 30_000, coins: 300 });
		expect(inside(smp, 61_000, 121_000)).toEqual({ activeMs: 30_000, coins: 600 });
		expect(wallSamples({ samples: [{ t: 1, coins: 1 }] })).toBeNull();
	});
});
