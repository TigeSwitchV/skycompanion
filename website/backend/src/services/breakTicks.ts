/**
 * Break ticks of the common mining blocks (app 1.20.0, mod 3.2.0+; Tige's request of 2026-11-22).
 * Mirrors the mod's ticks/BreakTicks (both are checked against test/fixtures/ticks-golden.json).
 *
 * Reads only the mod's own break-ticks.json next to its sessions folder: the tab list Mining Speed, the
 * Heart of the Mountain perks (Professional, Strong Arm) and the Flow State level, per SkyBlock profile.
 * A typed speed replaces the read one (the speed box on the page). Nothing is fetched from outside.
 */
import fs from 'node:fs';
import path from 'node:path';

export const VERSION = 1;
export const SOURCE = 'Block strengths: SkyHanni-REPO constants/Mining.json (matches the Hypixel SkyBlock Wiki and SkyBlock 0.27.3), read 2026-12-05';
export const FLOW_MAX_STREAK = 200;

export type Category = 'BLOCK' | 'ORE' | 'METAL' | 'GEM';
export interface Block { key: string; name: string; group: string; strength: number; category: Category }

const G = 'Gemstones', M = 'Dwarven Metals', O = 'Ores', P = 'Pure ores', S = 'Stone and others';
/** Same list and order as the mod's BreakTicks.BLOCKS. */
export const BLOCKS: Block[] = [
	{ key: 'RUBY', name: 'Ruby', group: G, strength: 2500, category: 'GEM' },
	{ key: 'AMBER', name: 'Amber', group: G, strength: 3000, category: 'GEM' },
	{ key: 'AMETHYST', name: 'Amethyst', group: G, strength: 3000, category: 'GEM' },
	{ key: 'JADE', name: 'Jade', group: G, strength: 3000, category: 'GEM' },
	{ key: 'SAPPHIRE', name: 'Sapphire', group: G, strength: 3000, category: 'GEM' },
	{ key: 'OPAL', name: 'Opal', group: G, strength: 3000, category: 'GEM' },
	{ key: 'TOPAZ', name: 'Topaz', group: G, strength: 3500, category: 'GEM' },
	{ key: 'JASPER', name: 'Jasper', group: G, strength: 4000, category: 'GEM' },
	{ key: 'AQUAMARINE', name: 'Aquamarine', group: G, strength: 4000, category: 'GEM' },
	{ key: 'CITRINE', name: 'Citrine', group: G, strength: 4000, category: 'GEM' },
	{ key: 'ONYX', name: 'Onyx', group: G, strength: 4000, category: 'GEM' },
	{ key: 'PERIDOT', name: 'Peridot', group: G, strength: 4000, category: 'GEM' },
	{ key: 'MITHRIL_LOW', name: 'Mithril (gray)', group: M, strength: 500, category: 'METAL' },
	{ key: 'MITHRIL_MID', name: 'Mithril (prismarine)', group: M, strength: 800, category: 'METAL' },
	{ key: 'MITHRIL_HIGH', name: 'Mithril (light blue)', group: M, strength: 1500, category: 'METAL' },
	{ key: 'TITANIUM', name: 'Titanium', group: M, strength: 2000, category: 'METAL' },
	{ key: 'UMBER', name: 'Umber', group: M, strength: 5600, category: 'METAL' },
	{ key: 'TUNGSTEN', name: 'Tungsten', group: M, strength: 5600, category: 'METAL' },
	{ key: 'GLACITE', name: 'Glacite', group: M, strength: 6000, category: 'METAL' },
	{ key: 'COAL_ORE', name: 'Coal Ore', group: O, strength: 30, category: 'ORE' },
	{ key: 'COPPER_ORE', name: 'Copper Ore', group: O, strength: 30, category: 'ORE' },
	{ key: 'IRON_ORE', name: 'Iron Ore', group: O, strength: 30, category: 'ORE' },
	{ key: 'GOLD_ORE', name: 'Gold Ore', group: O, strength: 30, category: 'ORE' },
	{ key: 'LAPIS_ORE', name: 'Lapis Ore', group: O, strength: 30, category: 'ORE' },
	{ key: 'REDSTONE_ORE', name: 'Redstone Ore', group: O, strength: 30, category: 'ORE' },
	{ key: 'EMERALD_ORE', name: 'Emerald Ore', group: O, strength: 30, category: 'ORE' },
	{ key: 'DIAMOND_ORE', name: 'Diamond Ore', group: O, strength: 30, category: 'ORE' },
	{ key: 'QUARTZ_ORE', name: 'Quartz Ore', group: O, strength: 30, category: 'ORE' },
	{ key: 'PURE_COAL', name: 'Pure Coal', group: P, strength: 600, category: 'ORE' },
	{ key: 'PURE_COPPER', name: 'Pure Copper', group: P, strength: 300, category: 'ORE' },
	{ key: 'PURE_IRON', name: 'Pure Iron', group: P, strength: 600, category: 'ORE' },
	{ key: 'PURE_GOLD', name: 'Pure Gold', group: P, strength: 600, category: 'ORE' },
	{ key: 'PURE_LAPIS', name: 'Pure Lapis', group: P, strength: 600, category: 'ORE' },
	{ key: 'PURE_REDSTONE', name: 'Pure Redstone', group: P, strength: 600, category: 'ORE' },
	{ key: 'PURE_EMERALD', name: 'Pure Emerald', group: P, strength: 600, category: 'ORE' },
	{ key: 'PURE_DIAMOND', name: 'Pure Diamond', group: P, strength: 600, category: 'ORE' },
	{ key: 'HARD_STONE', name: 'Hard Stone', group: S, strength: 50, category: 'BLOCK' },
	{ key: 'STONE', name: 'Stone (Dwarven Mines)', group: S, strength: 15, category: 'BLOCK' },
	{ key: 'COBBLESTONE', name: 'Cobblestone', group: S, strength: 20, category: 'BLOCK' },
	{ key: 'END_STONE', name: 'End Stone', group: S, strength: 30, category: 'BLOCK' },
	{ key: 'NETHERRACK', name: 'Netherrack', group: S, strength: 8, category: 'BLOCK' },
	{ key: 'OBSIDIAN', name: 'Obsidian', group: S, strength: 500, category: 'ORE' },
	{ key: 'SULPHUR', name: 'Sulphur', group: S, strength: 500, category: 'ORE' },
];
export const GROUPS = [G, M, O, P, S];

/** Java's Math.round (half up), so results match the mod exactly. */
const jround = (x: number) => Math.floor(x + 0.5);
export const softCap = (strength: number) => Math.ceil((20 / 3) * strength);

export function ticks(strength: number, sixtyTimes: boolean, speed: number): number {
	if (!(speed > 0) || !(strength > 0)) return -1;
	if (speed >= strength * (sixtyTimes ? 60 : 30)) return 1;
	if (speed >= softCap(strength)) return 4;
	return Math.max(4, jround((strength * 30) / speed));
}

export function nextBreakpoint(strength: number, sixtyTimes: boolean, speed: number): number {
	const t = ticks(strength, sixtyTimes, speed);
	if (t <= 1) return -1;
	const instant = strength * (sixtyTimes ? 60 : 30);
	if (t <= 4) return instant;
	let need = Math.floor((strength * 30) / (t - 0.5)) + 1;
	if (t === 5) need = Math.min(need, softCap(strength));
	return Math.min(need, instant);
}

export const professionalSpeed = (level: number) => (level > 0 ? 50 + 5 * level : 0);
export const strongArmSpeed = (level: number) => (level > 0 ? 5 * level : 0);
export const flowStateMax = (level: number) => (level > 0 ? FLOW_MAX_STREAK * level : 0);

export interface Bonus { gems: number; metals: number; flow: number }
const ok = (v: number) => (Number.isFinite(v) && v > 0 ? v : 0);
export function bonusOn(b: Bonus, c: Category): number {
	return ok(b.flow) + (c === 'GEM' ? ok(b.gems) : 0) + (c === 'METAL' ? ok(b.metals) : 0);
}

export interface Line { key: string; name: string; group: string; strength: number; category: Category; speed: number | null; ticks: number; seconds: number | null; nextSpeed: number | null; speedToNext: number | null }

export function line(b: Block, baseSpeed: number, bonus: Bonus): Line {
	const speed = baseSpeed > 0 ? baseSpeed + bonusOn(bonus, b.category) : NaN;
	const six = b.category !== 'BLOCK';
	const t = ticks(b.strength, six, speed);
	const next = nextBreakpoint(b.strength, six, speed);
	return {
		...b,
		speed: Number.isFinite(speed) ? speed : null,
		ticks: t,
		seconds: t > 0 ? t / 20 : null,
		nextSpeed: next > 0 ? next : null,
		speedToNext: next > 0 ? Math.max(0, next - speed) : null,
	};
}

// ---- the mod's file ------------------------------------------------------------------------------

export interface Reading {
	profile: string;
	speed: number; speedAt: number; speedTool: string;
	professionalLevel: number; professionalSpeed: number;
	strongArmLevel: number; strongArmSpeed: number; hotmAt: number;
	flowStateLevel: number; flowStateAt: number;
}

const num = (v: unknown, d = -1) => (typeof v === 'number' && Number.isFinite(v) ? v : d);

export function loadReadings(dirs: string[]): Reading[] {
	const out: Reading[] = [];
	for (const dir of dirs) {
		let raw: any = null;
		try {
			raw = JSON.parse(fs.readFileSync(path.join(dir, 'break-ticks.json'), 'utf8'));
		} catch {
			continue;
		}
		for (const [profile, p] of Object.entries<any>(raw?.profiles ?? {})) {
			if (!p || typeof p !== 'object') continue;
			out.push({
				profile,
				speed: num(p.speed), speedAt: num(p.speedAt, 0), speedTool: typeof p.speedTool === 'string' ? p.speedTool : '',
				professionalLevel: num(p.professionalLevel), professionalSpeed: num(p.professionalSpeed),
				strongArmLevel: num(p.strongArmLevel), strongArmSpeed: num(p.strongArmSpeed), hotmAt: num(p.hotmAt, 0),
				flowStateLevel: num(p.flowStateLevel), flowStateAt: num(p.flowStateAt, 0),
			});
		}
	}
	const latest = (r: Reading) => Math.max(r.speedAt, r.hotmAt, r.flowStateAt);
	return out.sort((a, b) => latest(b) - latest(a));
}

export interface Typed { speed?: number; professional?: number; strongArm?: number; flow?: number }

export function report(dirs: string[], profile: string, typed: Typed) {
	const readings = loadReadings(dirs);
	const r = (profile ? readings.find((x) => x.profile === profile) : undefined) ?? readings[0] ?? null;
	const speed = typed.speed ?? (r && r.speed > 0 ? r.speed : -1);
	const bonus: Bonus = {
		gems: typed.professional ?? (r ? r.professionalSpeed : -1),
		metals: typed.strongArm ?? (r ? r.strongArmSpeed : -1),
		flow: typed.flow !== undefined ? flowStateMax(typed.flow) : r ? flowStateMax(r.flowStateLevel) : 0,
	};
	const groups = GROUPS.map((g) => ({ name: g, lines: BLOCKS.filter((b) => b.group === g).map((b) => line(b, speed, bonus)) }));
	return { reading: r, readings: readings.length, speed: speed > 0 ? speed : null, speedTyped: typed.speed !== undefined, bonus, groups, source: SOURCE };
}

export function typedFrom(q: Record<string, unknown>): Typed {
	const n = (v: unknown) => {
		if (v === undefined || v === null || v === '') return undefined;
		const x = Number(v);
		return Number.isFinite(x) && x >= 0 && x < 1e7 ? x : undefined;
	};
	return { speed: n(q.speed), professional: n(q.professional), strongArm: n(q.strongArm), flow: n(q.flow) };
}
