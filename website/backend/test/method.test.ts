import { describe, expect, it } from 'vitest';
import { DatabaseSync } from 'node:sqlite';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { classifyMethod } from '../src/import/miningMethod.js';
import { parseSessionFile } from '../src/import/schema.js';
import { parseEfficiency } from '../src/import/efficiency.js';
import { computeMetrics } from '../src/services/efficiency.js';
import { MIGRATIONS, migrate } from '../src/db/database.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const GOLDEN = JSON.parse(fs.readFileSync(path.join(__dirname, 'fixtures', 'efficiency-golden.json'), 'utf8'));
const m = (material: string, units: number, coins: number) => ({ material, units, coins });

function file(materials: Record<string, { units: number; coins: number }>, extra: Record<string, unknown> = {}) {
	return JSON.stringify({ formatVersion: 2, id: '20261120-100000', uuid: '44444444-4444-4444-8444-444444444444', startedAt: '2026-11-20T10:00:00Z',
		endedAt: '2026-11-20T11:00:00Z', activeMs: 3_000_000, coins: 1, materials, ...extra });
}

describe('mining method labels (same rule as the mod)', () => {
	it('coal + Hard Stone is Coal; Hard Stone alone is Coal', () => {
		expect(classifyMethod([m('COAL', 50_000, 120_000), m('HARD_STONE', 400_000, 300_000)])).toBe('Coal');
		expect(classifyMethod([m('HARD_STONE', 10, 5)])).toBe('Coal');
	});
	it('Hard Stone does not vote when gems dropped', () => {
		expect(classifyMethod([m('HARD_STONE', 900_000, 2_000_000), m('RUBY', 2000, 1_000_000), m('AMBER', 1000, 500_000)])).toBe('Gemstones');
	});
	it('under 60% is Mixed; nothing is Unlabeled; units decide without prices', () => {
		expect(classifyMethod([m('COAL', 1, 500_000), m('MITHRIL', 1, 450_000)])).toBe('Mixed');
		expect(classifyMethod([m('COAL', 1, 500_000), m('MITHRIL', 1, 300_000)])).toBe('Coal');
		expect(classifyMethod([])).toBe('Unlabeled');
		expect(classifyMethod([m('TUNGSTEN', 500, 0), m('UMBER', 400, 0)])).toBe('Glacite');
	});
	it('old files get a label from their drops; a saved or manual label wins; the route moves aside', () => {
		const old = parseSessionFile(file({ RUBY: { units: 10, coins: 900 }, HARD_STONE: { units: 9999, coins: 2000 } }, { method: 'untagged' }));
		expect(old.ok && old.session.method).toBe('Gemstones');
		expect(old.ok && old.session.methodSource).toBe('drops');
		expect(old.ok && old.session.route).toBeNull();
		const manual = parseSessionFile(file({ COAL: { units: 10, coins: 900 } }, { miningMethod: 'Mithril', miningMethodSource: 'manual', method: 'North loop' }));
		expect(manual.ok && manual.session.method).toBe('Mithril');
		expect(manual.ok && manual.session.methodSource).toBe('manual');
		expect(manual.ok && manual.session.route).toBe('North loop');
	});
});

describe('efficiency % = time breaking the method blocks', () => {
	it('matches the mod for the gemstone example', () => {
		const c = GOLDEN.cases.find((x: any) => x.name === 'gemstone session').efficiency;
		const e = parseEfficiency(c, 'Gemstones').efficiency!;
		expect(computeMetrics(e).efficiencyPercent).toBeCloseTo(c.metrics.efficiencyPercent, 2);
	});
	it('old Coal sessions use the coal-share estimate; old other sessions are left out', () => {
		const coalOld = { ...GOLDEN.cases.find((x: any) => x.name === 'mixed session').efficiency };
		delete coalOld.methodMs;
		const e = parseEfficiency(coalOld, 'Coal').efficiency!;
		expect(computeMetrics(e).efficiencyPercent).toBeCloseTo(coalOld.metrics.coalEfficiencyPercentOld, 2);
		expect(computeMetrics(parseEfficiency(coalOld, 'Gemstones').efficiency!).efficiencyPercent).toBeNull();
	});
	it('migration 4 labels sessions already in the database', () => {
		const db = new DatabaseSync(':memory:');
		const upTo3 = MIGRATIONS.filter((x) => x.version <= 3);
		db.exec('CREATE TABLE schema_migrations (version INTEGER PRIMARY KEY, name TEXT NOT NULL, applied_at INTEGER NOT NULL)');
		for (const x of upTo3) {
			db.exec(x.sql);
			db.prepare('INSERT INTO schema_migrations VALUES (?, ?, ?)').run(x.version, x.name, 0);
		}
		const raw = file({ RUBY: { units: 10, coins: 900 } }, { method: 'untagged' });
		db.prepare(`INSERT INTO sessions (uuid, file_id, file_name, format_version, uuid_source, status, started_at, ended_at, duration_ms, active_ms,
			coins, expenses, method, has_price_snapshot, imported_at, raw_json) VALUES ('44444444-4444-4444-8444-444444444444', 'x', 'x.json', 2, 'file', 'completed', 0, 1, 1, 1, 1, 0, 'untagged', 0, 0, ?)`).run(raw);
		migrate(db);
		expect(db.prepare('SELECT method, route, method_source FROM sessions').get()).toEqual({ method: 'Gemstones', route: null, method_source: 'drops' });
	});
});
