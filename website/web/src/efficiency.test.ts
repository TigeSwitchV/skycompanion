import { describe, expect, it } from 'vitest';
import { allocationSlices, frac, layoutTimeline } from './efficiency';

describe('efficiency helpers', () => {
	it('turns API percentages into fractions and keeps nulls', () => {
		expect(frac(42)).toBeCloseTo(0.42);
		expect(frac(null)).toBeNull();
	});
	it('shows every category with time and drops empty ones', () => {
		const s = allocationSlices([
			{ activity: 'ACTIVE_MINING', ms: 600 },
			{ activity: 'TRAVELING', ms: 0 },
			{ activity: 'IDLE', ms: 300 },
			{ activity: 'UNKNOWN', ms: 100 },
			{ activity: 'BOGUS', ms: 50 },
		]);
		expect(s.map((x) => x.key)).toEqual(['ACTIVE_MINING', 'IDLE', 'UNKNOWN']);
		expect(s.every((x) => x.color)).toBe(true);
	});
	it('lays out the strip by tracked time and squeezes out pauses', () => {
		const row = (start: number, end: number, activity = 'ACTIVE_MINING') => ({ activity, start, end, durationMs: end - start, confidence: 'confirmed', label: null });
		const { segments, breaks, totalMs } = layoutTimeline([row(60_000, 90_000, 'IDLE'), row(0, 30_000), row(30_000, 60_000, 'TRAVELING'), row(600_000, 630_000)]);
		expect(totalMs).toBe(120_000);
		expect(segments.map((s) => s.left)).toEqual([0, 0.25, 0.5, 0.75]);
		expect(segments.reduce((s, x) => s + x.width, 0)).toBeCloseTo(1);
		expect(breaks).toEqual([0.75]);
	});
	it('handles an empty timeline', () => {
		expect(layoutTimeline([]).segments).toEqual([]);
	});
});
