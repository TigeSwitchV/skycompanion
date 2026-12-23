/**
 * Mining heatmap of your routes (app 1.18.0, mod 2.24.0+; Tige's request of 2026-11-22, idea M17).
 *
 * Raw data is the `heatmap` object in session files (kept in sessions.raw_json): the player's own broken
 * blocks in 4×4 squares per lobby, and a lobby-independent tally by zone and height band. Every Crystal
 * Hollows lobby is generated differently, so maps are shown per session only; zone and height are
 * compared across sessions.
 *
 * Coins per square are estimates: drops arrive through sacks and pickups, not per block, so each
 * material's coins in that session are spread evenly over the blocks of the kinds that drop it. Coins of
 * materials whose blocks were never seen stay "not placed" and are reported as such.
 */
import type { DatabaseSync } from 'node:sqlite';
import type { Analytics, Filter } from './analytics.js';
import { MATERIAL_INFO } from './analytics.js';

/** Vanilla block -> the SkyBlock material it drops. Blocks not listed are counted but carry no coins. */
const GLASS: Record<string, string> = {
	red: 'RUBY', orange: 'AMBER', light_blue: 'SAPPHIRE', lime: 'JADE', purple: 'AMETHYST', yellow: 'TOPAZ', magenta: 'JASPER',
	white: 'OPAL', blue: 'AQUAMARINE', brown: 'CITRINE', black: 'ONYX', green: 'PERIDOT',
};
const BLOCKS: Record<string, string> = {
	coal_ore: 'COAL', deepslate_coal_ore: 'COAL', coal_block: 'COAL',
	stone: 'HARD_STONE',
	gray_wool: 'MITHRIL', light_blue_wool: 'MITHRIL', cyan_terracotta: 'MITHRIL', prismarine: 'MITHRIL', prismarine_bricks: 'MITHRIL', dark_prismarine: 'MITHRIL',
	polished_diorite: 'TITANIUM',
	packed_ice: 'GLACITE', clay: 'TUNGSTEN', terracotta: 'UMBER', brown_terracotta: 'UMBER', smooth_red_sandstone: 'UMBER',
	copper_ore: 'COPPER', deepslate_copper_ore: 'COPPER', raw_copper_block: 'COPPER', raw_iron_block: 'IRON', raw_gold_block: 'GOLD',
	iron_ore: 'IRON', deepslate_iron_ore: 'IRON', gold_ore: 'GOLD', deepslate_gold_ore: 'GOLD', redstone_ore: 'REDSTONE', deepslate_redstone_ore: 'REDSTONE',
	lapis_ore: 'LAPIS', deepslate_lapis_ore: 'LAPIS', diamond_ore: 'DIAMOND', deepslate_diamond_ore: 'DIAMOND', emerald_ore: 'EMERALD', deepslate_emerald_ore: 'EMERALD',
	nether_quartz_ore: 'QUARTZ', obsidian: 'OBSIDIAN', cobblestone: 'COBBLESTONE',
};

export function materialOfBlock(block: string): string | null {
	if (BLOCKS[block]) return BLOCKS[block];
	const m = /^(.+)_stained_glass(_pane)?$/.exec(block);
	return m && GLASS[m[1]] ? GLASS[m[1]] : null;
}

export function blockLabel(block: string): string {
	return block.split('_').map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(' ');
}

export interface HeatCell { x: number; z: number; y: number; zone: string; blocks: Record<string, number>; total: number; coins: number }
export interface HeatLobby { lobby: string; area: string; cells: HeatCell[] }
export interface HeatBand { zone: string; y: number; block: string; n: number }
export interface HeatData {
	cellSize: number;
	bandSize: number;
	blocks: number;
	blocksNotMapped: number;
	blockTotals: Record<string, number>;
	lobbies: { lobby: string; area: string; cells: Omit<HeatCell, 'coins'>[] }[];
	bands: HeatBand[];
	route: { name: string; points: [number, number, number][] } | null;
}

const num = (v: unknown, f = 0) => (typeof v === 'number' && Number.isFinite(v) ? v : f);
const str = (v: unknown) => (typeof v === 'string' ? v : '');

/** The `heatmap` object of a parsed session file, or null when there is none. */
export function parseHeatmap(raw: any): HeatData | null {
	const h = raw?.heatmap;
	if (!h || typeof h !== 'object' || Array.isArray(h)) return null;
	const zones: string[] = Array.isArray(h.zones) ? h.zones.map(str) : [];
	const zoneName = (i: unknown) => zones[num(i, -1)] ?? '';
	const counts = (o: any): Record<string, number> => {
		const out: Record<string, number> = {};
		if (o && typeof o === 'object' && !Array.isArray(o)) for (const [k, v] of Object.entries(o)) if (num(v) > 0) out[k] = num(v);
		return out;
	};
	const lobbies = (Array.isArray(h.lobbies) ? h.lobbies : []).map((l: any) => ({
		lobby: str(l?.lobby),
		area: str(l?.area),
		cells: (Array.isArray(l?.cells) ? l.cells : [])
			.filter((c: any) => Array.isArray(c) && c.length >= 5)
			.map((c: any[]) => {
				const blocks = counts(c[4]);
				return { x: num(c[0]), z: num(c[1]), y: num(c[2]), zone: zoneName(c[3]), blocks, total: Object.values(blocks).reduce((a, b) => a + b, 0) };
			}),
	}));
	const bands: HeatBand[] = (Array.isArray(h.bands) ? h.bands : [])
		.filter((b: any) => Array.isArray(b) && b.length >= 4)
		.map((b: any[]) => ({ zone: zoneName(b[0]), y: num(b[1]), block: str(b[2]), n: num(b[3]) }))
		.filter((b: HeatBand) => b.n > 0 && b.block);
	const route = h.route && Array.isArray(h.route.points)
		? { name: str(h.route.name), points: h.route.points.filter((p: any) => Array.isArray(p) && p.length === 3).map((p: any[]) => [num(p[0]), num(p[1]), num(p[2])] as [number, number, number]) }
		: null;
	return {
		cellSize: num(h.cellSize, 4),
		bandSize: num(h.bandSize, 10),
		blocks: num(h.blocks),
		blocksNotMapped: num(h.blocksNotMapped),
		blockTotals: counts(h.blockTotals),
		lobbies,
		bands,
		route,
	};
}

/**
 * Estimated coins per broken block of each kind for one session: each material's coins divided over the
 * blocks that drop it. Also the coins that could not be placed (material earned, none of its blocks seen).
 */
export function coinsPerBlock(raw: any, blockTotals: Record<string, number>): { perBlock: Record<string, number>; placed: number; unplaced: number } {
	const blocksOf: Record<string, number> = {};
	for (const [b, n] of Object.entries(blockTotals)) {
		const m = materialOfBlock(b);
		if (m) blocksOf[m] = (blocksOf[m] ?? 0) + n;
	}
	const perMaterial: Record<string, number> = {};
	let placed = 0, unplaced = 0;
	const mats = raw?.materials && typeof raw.materials === 'object' ? raw.materials : {};
	for (const [m, v] of Object.entries<any>(mats)) {
		const c = num(v?.coins);
		if (c <= 0) continue;
		if (blocksOf[m] > 0) {
			perMaterial[m] = c / blocksOf[m];
			placed += c;
		} else unplaced += c;
	}
	const perBlock: Record<string, number> = {};
	for (const b of Object.keys(blockTotals)) {
		const m = materialOfBlock(b);
		perBlock[b] = m && perMaterial[m] ? perMaterial[m] : 0;
	}
	return { perBlock, placed, unplaced };
}

export const NOTES = [
	'Only blocks you broke yourself are on the map, as the mod saw them (within reach, while you were mining).',
	'Coins are estimates: each drop’s coins in the session are spread evenly over the blocks of the kind that drops it. Coins from drops whose blocks were never seen are counted as not placed.',
	'Every Crystal Hollows lobby is generated differently, so squares are only compared within one session. Zone and height are compared across sessions.',
];

export class Heatmap {
	constructor(private db: DatabaseSync, private analytics: Analytics) {}

	private raw(): Map<string, { h: HeatData; perBlock: Record<string, number>; placed: number; unplaced: number } | null> {
		return this.analytics.cached('heatmap:raw', () => {
			const rows = this.db.prepare('SELECT uuid, raw_json FROM sessions').all() as { uuid: string; raw_json: string }[];
			const m = new Map<string, { h: HeatData; perBlock: Record<string, number>; placed: number; unplaced: number } | null>();
			for (const r of rows) {
				try {
					const raw = JSON.parse(r.raw_json);
					const h = parseHeatmap(raw);
					m.set(r.uuid, h ? { h, ...coinsPerBlock(raw, h.blockTotals) } : null);
				} catch {
					m.set(r.uuid, null);
				}
			}
			return m;
		});
	}

	/** One session's map, or a reason it has none. Null when the session does not exist. */
	session(uuid: string) {
		const row = this.db.prepare('SELECT uuid FROM sessions WHERE uuid = ?').get(uuid.toLowerCase()) as { uuid: string } | undefined;
		if (!row) return null;
		const d = this.raw().get(row.uuid) ?? null;
		if (!d) return { uuid: row.uuid, available: false as const, reason: 'No map for this session: it was saved before mod 2.24.0, or no blocks you broke were seen.' };
		const { h, perBlock } = d;
		const lobbies: HeatLobby[] = h.lobbies.map((l) => ({
			...l,
			cells: l.cells.map((c) => ({ ...c, coins: Object.entries(c.blocks).reduce((s, [b, n]) => s + n * (perBlock[b] ?? 0), 0) })),
		}));
		const blockKinds = Object.entries(h.blockTotals)
			.sort((a, b) => b[1] - a[1])
			.map(([block, n]) => {
				const m = materialOfBlock(block);
				return { block, label: blockLabel(block), blocks: n, material: m, materialLabel: m ? MATERIAL_INFO[m]?.label ?? m : null, coinsPerBlock: perBlock[block] ?? 0 };
			});
		return {
			uuid: row.uuid,
			available: true as const,
			cellSize: h.cellSize,
			blocks: h.blocks,
			blocksNotMapped: h.blocksNotMapped,
			coinsPlaced: d.placed,
			coinsNotPlaced: d.unplaced,
			blockKinds,
			lobbies,
			route: h.route,
			notes: NOTES,
		};
	}

	/** Blocks and estimated coins by zone and height band across the filtered sessions. */
	zones(f: Filter) {
		return this.analytics.cached('heatmap:zones:' + JSON.stringify(f), () => {
			const raw = this.raw();
			type Acc = { blocks: number; coins: number; byBlock: Record<string, number> };
			const zones = new Map<string, Acc & { bands: Map<number, Acc> }>();
			let sessions = 0, without = 0, unplaced = 0, bandSize = 10;
			const add = (a: Acc, block: string, n: number, c: number) => {
				a.blocks += n;
				a.coins += c;
				a.byBlock[block] = (a.byBlock[block] ?? 0) + n;
			};
			for (const s of this.analytics.sessions(f)) {
				if (s.activity && s.activity !== 'mining') continue;
				const d = raw.get(s.uuid);
				if (!d) {
					without++;
					continue;
				}
				sessions++;
				unplaced += d.unplaced;
				bandSize = d.h.bandSize;
				for (const b of d.h.bands) {
					const zoneName = b.zone || 'Unknown zone';
					let z = zones.get(zoneName);
					if (!z) zones.set(zoneName, (z = { blocks: 0, coins: 0, byBlock: {}, bands: new Map() }));
					let band = z.bands.get(b.y);
					if (!band) z.bands.set(b.y, (band = { blocks: 0, coins: 0, byBlock: {} }));
					const c = b.n * (d.perBlock[b.block] ?? 0);
					add(z, b.block, b.n, c);
					add(band, b.block, b.n, c);
				}
			}
			const top = (by: Record<string, number>) => {
				const e = Object.entries(by).sort((a, b) => b[1] - a[1])[0];
				return e ? { block: e[0], label: blockLabel(e[0]), blocks: e[1] } : null;
			};
			const out = [...zones.entries()]
				.map(([zone, z]) => ({
					zone,
					blocks: z.blocks,
					coins: z.coins,
					coinsPerBlock: z.blocks > 0 ? z.coins / z.blocks : null,
					topBlock: top(z.byBlock),
					bands: [...z.bands.entries()]
						.sort((a, b) => a[0] - b[0])
						.map(([y, b]) => ({ y, yTo: y + bandSize - 1, blocks: b.blocks, coins: b.coins, coinsPerBlock: b.blocks > 0 ? b.coins / b.blocks : null, topBlock: top(b.byBlock) })),
				}))
				.sort((a, b) => b.coins - a.coins || b.blocks - a.blocks);
			return {
				sessions,
				sessionsWithoutData: without,
				bandSize,
				coinsNotPlaced: unplaced,
				zones: out,
				notes: [
					...NOTES.slice(1),
					...(without > 0 ? [`${without} mining session(s) in this range have no map data (saved before mod 2.24.0).`] : []),
				],
			};
		});
	}
}
