import fs from 'node:fs';
import path from 'node:path';

/**
 * Bazaar price history saved by the mod (app 1.15.0, Tige's E2 request of 2026-11-22).
 * The mod writes config/coaltracker/price-history.json: one reading per half hour, kept 90 days,
 * with raw instasell ("sell") and sell offer ("buy") prices under "quotes" since mod 2.20.0.
 * Read-only, and nothing is fetched from outside: prices come from the mod's own file.
 */

export interface Quote { sell: number; buy: number }
export interface PricePoint { at: number; quotes: Record<string, Quote> }

export const TIMING_ITEMS = [
	{ id: 'ENCHANTED_COAL', name: 'Enchanted Coal' },
	{ id: 'CONCENTRATED_STONE', name: 'Concentrated Stone' },
	{ id: 'SIL_EX', name: 'Silex' },
];

/** Two PCs can both be on SkyBlock; readings closer together than this count as one. */
export const MERGE_WINDOW_MS = 10 * 60_000;

export function parseHistory(json: unknown): PricePoint[] {
	const out: PricePoint[] = [];
	const samples = (json as any)?.samples;
	if (!Array.isArray(samples)) return out;
	for (const s of samples) {
		if (typeof s?.at !== 'number' || !s.quotes || typeof s.quotes !== 'object') continue;
		const quotes: Record<string, Quote> = {};
		for (const [id, q] of Object.entries<any>(s.quotes)) {
			const sell = Number(q?.sell), buy = Number(q?.buy);
			if (Number.isFinite(sell) && Number.isFinite(buy)) quotes[id] = { sell, buy };
		}
		if (Object.keys(quotes).length) out.push({ at: s.at, quotes });
	}
	return out;
}

/** Joins the histories of several PCs, oldest first, dropping near-duplicate readings. */
export function mergeHistories(lists: PricePoint[][]): PricePoint[] {
	const all = lists.flat().sort((a, b) => a.at - b.at);
	const out: PricePoint[] = [];
	for (const p of all) {
		const last = out[out.length - 1];
		if (last && p.at - last.at < MERGE_WINDOW_MS) continue;
		out.push(p);
	}
	return out;
}

export function loadPriceHistory(dirs: string[]) {
	const lists: PricePoint[][] = [];
	const files: { folder: string; readings: number }[] = [];
	for (const dir of [...new Set(dirs)]) {
		let json: unknown;
		try { json = JSON.parse(fs.readFileSync(path.join(dir, 'price-history.json'), 'utf8')); } catch { continue; }
		const points = parseHistory(json);
		lists.push(points);
		files.push({ folder: dir, readings: points.length });
	}
	return { items: TIMING_ITEMS, points: mergeHistories(lists), files };
}
