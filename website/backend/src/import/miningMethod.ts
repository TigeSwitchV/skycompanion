/**
 * Mining method labels (Tige, 2026-11-20). Same rule as the mod's data/MiningMethod.java; keep them
 * in step. The group that earned the most coins names the session if it earned at least 60% of
 * them, otherwise "Mixed". Hard Stone drops while mining gems and mithril too, so it only votes when
 * nothing else dropped. Units decide only when nothing has a price.
 */
export const METHODS = ['Coal', 'Gemstones', 'Mithril', 'Glacite', 'Other', 'Mixed', 'Unlabeled'] as const;
export type MiningMethod = (typeof METHODS)[number];
export const GROUPS: MiningMethod[] = ['Coal', 'Gemstones', 'Mithril', 'Glacite', 'Other'];
export const SHARE_NEEDED = 0.6;

const GEMS = ['RUBY', 'AMBER', 'SAPPHIRE', 'JADE', 'AMETHYST', 'TOPAZ', 'JASPER', 'OPAL', 'AQUAMARINE', 'CITRINE', 'ONYX', 'PERIDOT'];
const BY_MATERIAL: Record<string, MiningMethod> = {
	COAL: 'Coal', HARD_STONE: 'Coal', MITHRIL: 'Mithril', TITANIUM: 'Mithril', GLACITE: 'Glacite', TUNGSTEN: 'Glacite', UMBER: 'Glacite',
	...Object.fromEntries(GEMS.map((g) => [g, 'Gemstones' as MiningMethod])),
};

export function methodOfMaterial(key: string): MiningMethod {
	return BY_MATERIAL[key] ?? 'Other';
}

/** "gems", "COAL", "Gemstones" -> the method; null when not one. */
export function parseMethod(s: unknown): MiningMethod | null {
	if (typeof s !== 'string') return null;
	const k = s.trim().toLowerCase();
	for (const m of METHODS) if (m.toLowerCase() === k) return m;
	if (k === 'gemstones' || k.startsWith('gem')) return 'Gemstones';
	return null;
}

function pick(totals: Map<MiningMethod, number>): MiningMethod | null {
	let sum = 0, best = -1;
	let top: MiningMethod | null = null;
	for (const m of GROUPS) {
		const v = totals.get(m) ?? 0;
		sum += v;
		if (v > best) {
			best = v;
			top = m;
		}
	}
	if (sum <= 0) return null;
	return best / sum >= SHARE_NEEDED ? top : 'Mixed';
}

export function classifyMethod(materials: { material: string; units: number; coins: number }[]): MiningMethod {
	const byCoins = new Map<MiningMethod, number>(), byUnits = new Map<MiningMethod, number>();
	let hard = 0;
	for (const m of materials) {
		const c = Math.max(0, m.coins || 0), u = Math.max(0, m.units || 0);
		if (c <= 0 && u <= 0) continue;
		if (m.material === 'HARD_STONE') {
			hard += c + u;
			continue;
		}
		const g = methodOfMaterial(m.material);
		byCoins.set(g, (byCoins.get(g) ?? 0) + c);
		byUnits.set(g, (byUnits.get(g) ?? 0) + u);
	}
	return pick(byCoins) ?? pick(byUnits) ?? (hard > 0 ? 'Coal' : 'Unlabeled');
}
