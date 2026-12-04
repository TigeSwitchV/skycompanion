import { describe, expect, it } from 'vitest';
import { duration, materialColor, MISC_COLOR, resolveRange, short, topTwoAndMisc } from './lib';

describe('formatting', () => {
	it('shortens numbers', () => {
		expect(short(1_234_567)).toBe('1.23M');
		expect(short(950)).toBe('950');
		expect(short(12_500)).toBe('12.5k');
		expect(short(null)).toBe('–');
	});
	it('formats durations', () => {
		expect(duration(45 * 60_000)).toBe('45m');
		expect(duration(90 * 60_000)).toBe('1h 30m');
	});
});

describe('date ranges', () => {
	it('last 7 days starts six local days before today', () => {
		const now = new Date(2026, 10, 15, 14, 0).getTime();
		expect(resolveRange('7d', now).from).toBe(new Date(2026, 10, 9).getTime());
		expect(resolveRange('today', now).from).toBe(new Date(2026, 10, 15).getTime());
		expect(resolveRange('all', now).from).toBeUndefined();
	});
});

describe('top two plus Misc', () => {
	it('names the two biggest and folds the rest into Misc', () => {
		const s = topTwoAndMisc([
			{ key: 'MITHRIL', label: 'Mithril', value: 5 },
			{ key: 'COAL', label: 'Coal', value: 100 },
			{ key: 'HARD_STONE', label: 'Hard Stone', value: 50 },
			{ key: 'RUBY', label: 'Ruby', value: 3 },
			{ key: 'IRON', label: 'Iron', value: 0 },
		]);
		expect(s.map((x) => x.key)).toEqual(['COAL', 'HARD_STONE', 'MISC']);
		expect(s[2].value).toBe(8);
		expect(s[2].members).toHaveLength(2);
		expect(s[2].color).toBe(MISC_COLOR);
	});
	it('keeps a material on its own colour whatever its rank', () => {
		const a = topTwoAndMisc([{ key: 'COAL', label: 'Coal', value: 1 }, { key: 'HARD_STONE', label: 'Hard Stone', value: 9 }]);
		expect(a.find((x) => x.key === 'COAL')!.color).toBe(materialColor('COAL'));
	});
	it('never gives two named slices the same colour', () => {
		const s = topTwoAndMisc([{ key: 'RUBY', label: 'Ruby', value: 2 }, { key: 'JADE', label: 'Jade', value: 1 }]);
		expect(s[0].color).not.toBe(s[1].color);
	});
});
