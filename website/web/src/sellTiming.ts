/**
 * Best time to sell (app 1.15.0, Tige's E2 request of 2026-11-22). Pure maths on the mod's
 * half-hourly Bazaar readings, bucketed in the viewer's local time.
 *
 * Each reading is compared with the average of that item's readings in the 7 days around it,
 * so a price that drifts up or down over weeks does not make one weekday look better.
 */

export interface Quote { sell: number; buy: number }
export interface PricePoint { at: number; quotes: Record<string, Quote> }
export type PriceSide = 'sell' | 'buy';

export interface Cell { mean: number | null; count: number }
export interface Slot { day: number; hour: number; mean: number; count: number }

export interface SellTiming {
	series: { at: number; price: number }[];
	/** [day][hour], day 0 = Monday. Mean is the average deviation from the weekly average (0.02 = 2% above). */
	grid: Cell[][];
	hours: Cell[];
	days: Cell[];
	best: Slot | null;
	worst: Slot | null;
	bestHour: { hour: number; mean: number; count: number } | null;
	readings: number;
	spanDays: number;
	filledSlots: number;
	/** Low until there are two weeks of readings and at least half the 168 weekly slots have readings. */
	confidence: 'none' | 'low' | 'ok';
	current: { price: number; at: number; vsWeek: number | null } | null;
}

const DAY = 86_400_000;
export const WINDOW_MS = 7 * DAY;
/** A slot needs this many readings before it can be called best or worst. */
export const MIN_SLOT_READINGS = 3;
const MIN_WINDOW_READINGS = 4;

export const DAY_NAMES = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

export function hourLabel(h: number): string {
	const hh = h % 12 === 0 ? 12 : h % 12;
	return `${hh} ${h < 12 ? 'AM' : 'PM'}`;
}

const cellOf = (sum: number, count: number): Cell => ({ mean: count ? sum / count : null, count });

export function sellTiming(points: PricePoint[], item: string, side: PriceSide, local = (t: number) => new Date(t)): SellTiming {
	const series = points
		.map((p) => ({ at: p.at, price: p.quotes[item]?.[side] ?? 0 }))
		.filter((p) => p.price > 0)
		.sort((a, b) => a.at - b.at);
	const n = series.length;
	// Centred 7-day average with a sliding window (prefix sums).
	const prefix = [0];
	for (const p of series) prefix.push(prefix[prefix.length - 1] + p.price);
	const dev: (number | null)[] = new Array(n).fill(null);
	let lo = 0, hi = 0;
	for (let i = 0; i < n; i++) {
		while (series[lo].at < series[i].at - WINDOW_MS / 2) lo++;
		while (hi < n && series[hi].at <= series[i].at + WINDOW_MS / 2) hi++;
		const count = hi - lo;
		if (count >= MIN_WINDOW_READINGS) dev[i] = series[i].price / ((prefix[hi] - prefix[lo]) / count) - 1;
	}
	const gs = Array.from({ length: 7 }, () => new Array(24).fill(0));
	const gc = Array.from({ length: 7 }, () => new Array(24).fill(0));
	const hs = new Array(24).fill(0), hc = new Array(24).fill(0), ds = new Array(7).fill(0), dc = new Array(7).fill(0);
	for (let i = 0; i < n; i++) {
		const d = dev[i];
		if (d === null) continue;
		const t = local(series[i].at);
		const day = (t.getDay() + 6) % 7, hour = t.getHours();
		gs[day][hour] += d; gc[day][hour]++;
		hs[hour] += d; hc[hour]++;
		ds[day] += d; dc[day]++;
	}
	const grid = gs.map((row, d) => row.map((s, h) => cellOf(s, gc[d][h])));
	const hours = hs.map((s, h) => cellOf(s, hc[h]));
	const days = ds.map((s, d) => cellOf(s, dc[d]));
	let best: Slot | null = null, worst: Slot | null = null, filled = 0;
	grid.forEach((row, day) => row.forEach((c, hour) => {
		if (c.count > 0) filled++;
		if (c.mean === null || c.count < MIN_SLOT_READINGS) return;
		if (!best || c.mean > best.mean) best = { day, hour, mean: c.mean, count: c.count };
		if (!worst || c.mean < worst.mean) worst = { day, hour, mean: c.mean, count: c.count };
	}));
	let bestHour: SellTiming['bestHour'] = null;
	hours.forEach((c, hour) => {
		if (c.mean !== null && c.count >= MIN_SLOT_READINGS && (!bestHour || c.mean > bestHour.mean)) bestHour = { hour, mean: c.mean, count: c.count };
	});
	const spanDays = n > 1 ? (series[n - 1].at - series[0].at) / DAY : 0;
	const last = n ? series[n - 1] : null;
	let vsWeek: number | null = null;
	if (last) {
		const week = series.filter((p) => p.at > last.at - WINDOW_MS);
		if (week.length >= MIN_WINDOW_READINGS) vsWeek = last.price / (week.reduce((a, p) => a + p.price, 0) / week.length) - 1;
	}
	const used = dev.filter((d) => d !== null).length;
	return {
		series, grid, hours, days, best, worst, bestHour,
		readings: n, spanDays, filledSlots: filled,
		confidence: used === 0 ? 'none' : spanDays >= 14 && filled >= 84 ? 'ok' : 'low',
		current: last ? { price: last.price, at: last.at, vsWeek } : null,
	};
}
