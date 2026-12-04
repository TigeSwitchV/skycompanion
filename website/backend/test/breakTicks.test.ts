import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { BLOCKS, line, nextBreakpoint, report, ticks, typedFrom } from '../src/services/breakTicks.js';

const golden = JSON.parse(fs.readFileSync(new URL('./fixtures/ticks-golden.json', import.meta.url), 'utf8'));
const block = (k: string) => BLOCKS.find((b) => b.key === k)!;

describe('break ticks (must match the mod BreakTicks)', () => {
	it('golden cases', () => {
		for (const c of golden.cases) {
			const l = line(block(c.block), c.base, { gems: c.professional, metals: c.strongArm, flow: c.flow });
			expect(l.speed, JSON.stringify(c)).toBe(c.speed);
			expect(l.ticks, JSON.stringify(c)).toBe(c.ticks);
		}
	});

	it('formula edges', () => {
		expect(ticks(50, false, 1500)).toBe(1);
		expect(ticks(50, false, 1499)).toBe(4);
		expect(ticks(2300, true, 15334)).toBe(4);
		expect(ticks(2300, true, 15333)).toBe(5);
		expect(ticks(30, true, 0)).toBe(-1);
	});

	it('next breakpoint lowers ticks by one', () => {
		for (const b of BLOCKS) {
			const six = b.category !== 'BLOCK';
			for (let s = 300; s < 40000; s += 137) {
				const t = ticks(b.strength, six, s);
				const n = nextBreakpoint(b.strength, six, s);
				if (t === 1) { expect(n).toBe(-1); continue; }
				expect(ticks(b.strength, six, n)).toBeLessThan(t);
				expect(ticks(b.strength, six, n - 1)).toBe(t);
			}
		}
	});

	it('reads the mod file and lets a typed speed win', () => {
		const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'bt-'));
		fs.writeFileSync(path.join(dir, 'break-ticks.json'), JSON.stringify({ formatVersion: 1, profiles: {
			old: { speed: 4000, speedAt: 1, professionalSpeed: 0, strongArmSpeed: 0, hotmAt: 1, flowStateLevel: 0, flowStateAt: 1 },
			main: { speed: 8444, speedAt: 100, speedTool: 'Drill', professionalLevel: 140, professionalSpeed: 750, strongArmLevel: 100, strongArmSpeed: 500, hotmAt: 50, flowStateLevel: 3, flowStateAt: 100 },
		} }));
		const r = report([dir], '', {});
		expect(r.reading?.profile).toBe('main');
		const ruby = r.groups[0].lines.find((l) => l.key === 'RUBY')!;
		expect(ruby.speed).toBe(8444 + 750 + 600);
		const typed = report([dir], 'old', typedFrom({ speed: '10000' }));
		expect(typed.reading?.profile).toBe('old');
		expect(typed.groups[0].lines[0].speed).toBe(10000);
		expect(report([path.join(dir, 'none')], '', {}).reading).toBeNull();
	});
});
