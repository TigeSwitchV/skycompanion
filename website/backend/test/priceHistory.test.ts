import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { loadPriceHistory, mergeHistories, parseHistory } from '../src/services/priceHistory.js';

describe('price history files', () => {
	it('skips old readings without quotes and merges two PCs', () => {
		const a = parseHistory({ samples: [{ at: 1, prices: { COAL: 3 } }, { at: 0, quotes: { ENCHANTED_COAL: { sell: 480, buy: 640 } } }, { at: 3_600_000, quotes: { ENCHANTED_COAL: { sell: 490, buy: 650 } } }] });
		expect(a.length).toBe(2);
		const b = parseHistory({ samples: [{ at: 60_000, quotes: { ENCHANTED_COAL: { sell: 1, buy: 1 } } }, { at: 1_800_000, quotes: { SIL_EX: { sell: 2.9e6, buy: 3e6 } } }] });
		const m = mergeHistories([a, b]);
		expect(m.map((p) => p.at)).toEqual([0, 1_800_000, 3_600_000]);
		expect(parseHistory(null)).toEqual([]);
	});

	it('reads price-history.json from each mod folder', () => {
		const d1 = fs.mkdtempSync(path.join(os.tmpdir(), 'ph1-'));
		const d2 = fs.mkdtempSync(path.join(os.tmpdir(), 'ph2-'));
		fs.writeFileSync(path.join(d1, 'price-history.json'), JSON.stringify({ samples: [{ at: 5, quotes: { SIL_EX: { sell: 1, buy: 2 } } }] }));
		fs.writeFileSync(path.join(d2, 'price-history.json'), 'not json');
		const r = loadPriceHistory([d1, d2, d1]);
		expect(r.points.length).toBe(1);
		expect(r.files).toEqual([{ folder: d1, readings: 1 }]);
		expect(r.items.map((i) => i.id)).toEqual(['ENCHANTED_COAL', 'CONCENTRATED_STONE', 'SIL_EX']);
	});
});
