import { describe, expect, it } from 'vitest';
import { hourLabel, sellTiming, type PricePoint } from './sellTiming';

const HALF = 30 * 60_000;
// Fixed local clock: UTC used as "local" so the test does not depend on the machine's zone.
const utc = (t: number) => {
	const d = new Date(t);
	return { getDay: () => d.getUTCDay(), getHours: () => d.getUTCHours() } as Date;
};

function build(days: number, price: (t: number) => number): PricePoint[] {
	const start = Date.UTC(2026, 10, 2); // a Monday
	const out: PricePoint[] = [];
	for (let t = start; t < start + days * 86_400_000; t += HALF) out.push({ at: t, quotes: { ENCHANTED_COAL: { sell: price(t), buy: price(t) * 1.3 } } });
	return out;
}

describe('sell timing', () => {
	it('finds the hour that pays more, even with a rising trend', () => {
		const start = Date.UTC(2026, 10, 2);
		const pts = build(21, (t) => 500 + (t - start) / 86_400_000 * 5 + (new Date(t).getUTCHours() === 20 ? 25 : 0));
		const r = sellTiming(pts, 'ENCHANTED_COAL', 'sell', utc);
		expect(r.bestHour?.hour).toBe(20);
		expect(r.best?.hour).toBe(20);
		expect(r.confidence).toBe('ok');
		expect(r.filledSlots).toBe(168);
		expect(r.hours[20].mean!).toBeGreaterThan(0.03);
		expect(Math.abs(r.hours[3].mean!)).toBeLessThan(0.01);
	});

	it('says low confidence with little data and uses the chosen price side', () => {
		const pts = build(3, () => 500);
		const r = sellTiming(pts, 'ENCHANTED_COAL', 'buy', utc);
		expect(r.confidence).toBe('low');
		expect(r.current?.price).toBeCloseTo(650);
		expect(r.current?.vsWeek).toBeCloseTo(0);
		expect(sellTiming([], 'ENCHANTED_COAL', 'sell').confidence).toBe('none');
		expect(sellTiming(pts, 'SIL_EX', 'sell').readings).toBe(0);
	});

	it('Monday is day 0', () => {
		const pts = build(14, (t) => (new Date(t).getUTCDay() === 0 ? 520 : 500));
		const r = sellTiming(pts, 'ENCHANTED_COAL', 'sell', utc);
		expect(r.best?.day).toBe(6);
		expect(r.days[6].mean!).toBeGreaterThan(0.02);
		expect(hourLabel(0)).toBe('12 AM');
		expect(hourLabel(13)).toBe('1 PM');
	});
});
