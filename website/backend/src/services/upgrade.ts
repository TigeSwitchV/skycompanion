/**
 * Upgrade what-if calculator (app 1.14.0, mod 2.19.0+; Tige's request of 2026-11-21, option A of
 * docs/NEXT_UPGRADE_PLAN.md). Predicts coins per hour after a stat change from the player's own last
 * 10 sessions of a mining method, scaled by:
 *  - fortune: drops scale with (100 + fortune) / 100;
 *  - speed: time per block = break time from the block-strength formula + the player's own overhead per block
 *    (measured time per block minus break time); speed only helps when it lowers the ticks of blocks they mine;
 *  - pristine: gem value scales with 1 + 0.79 x Pristine (each point is a 1% chance of a Flawed gem = 80 rough),
 *    applied to the gemstone share of coins only.
 * Must match the mod's UpgradeMath / UpgradeBaseline (both are checked against test/fixtures/upgrade-golden.json).
 *
 * Prices for named items are never fetched here (the website makes no outside requests): they come from the price
 * files the mod saves next to its sessions folder (prices.json for the Bazaar, ah-prices.json for the Auction House).
 */
import fs from 'node:fs';
import path from 'node:path';
import type { DatabaseSync } from 'node:sqlite';
import { methodOfMaterial } from '../import/miningMethod.js';

export const METHOD_VERSION = 1;
export const SESSIONS = 10;
export const MIN_SESSION_MS = 60_000;
export const STRENGTH_SOURCE = 'Hypixel SkyBlock Wiki (Fandom), Block Strength, CC BY-SA, read 2026-11-21';

export interface BlockInfo { name: string; strength: number; ore: boolean; confirmed: boolean }

/** Same table as the mod's BlockStrength (`ore` = instant at 60x; gems 60x since app 1.20.0). Gem values are marked "needs confirmation" on the wiki. */
const TABLE: Record<string, BlockInfo> = {
	coal_ore: { name: 'Coal Ore', strength: 30, ore: true, confirmed: true },
	deepslate_coal_ore: { name: 'Coal Ore', strength: 30, ore: true, confirmed: true },
	coal_block: { name: 'Pure Coal', strength: 600, ore: true, confirmed: true },
	copper_ore: { name: 'Copper Ore', strength: 30, ore: true, confirmed: true },
	raw_copper_block: { name: 'Pure Copper', strength: 300, ore: true, confirmed: true },
	raw_iron_block: { name: 'Pure Iron', strength: 600, ore: true, confirmed: true },
	raw_gold_block: { name: 'Pure Gold', strength: 600, ore: true, confirmed: true },
	iron_ore: { name: 'Iron Ore', strength: 30, ore: true, confirmed: true },
	gold_ore: { name: 'Gold Ore', strength: 30, ore: true, confirmed: true },
	redstone_ore: { name: 'Redstone Ore', strength: 30, ore: true, confirmed: true },
	lapis_ore: { name: 'Lapis Ore', strength: 30, ore: true, confirmed: true },
	diamond_ore: { name: 'Diamond Ore', strength: 30, ore: true, confirmed: true },
	emerald_ore: { name: 'Emerald Ore', strength: 30, ore: true, confirmed: true },
	stone: { name: 'Hard Stone', strength: 50, ore: false, confirmed: true },
	cobblestone: { name: 'Cobblestone', strength: 20, ore: false, confirmed: true },
	red_stained_glass: { name: 'Ruby', strength: 2500, ore: true, confirmed: false },
	orange_stained_glass: { name: 'Amber', strength: 3000, ore: true, confirmed: false },
	light_blue_stained_glass: { name: 'Sapphire', strength: 3000, ore: true, confirmed: false },
	lime_stained_glass: { name: 'Jade', strength: 3000, ore: true, confirmed: false },
	purple_stained_glass: { name: 'Amethyst', strength: 3000, ore: true, confirmed: false },
	white_stained_glass: { name: 'Opal', strength: 3000, ore: true, confirmed: false },
	yellow_stained_glass: { name: 'Topaz', strength: 3500, ore: true, confirmed: false },
	magenta_stained_glass: { name: 'Jasper', strength: 4000, ore: true, confirmed: false },
	black_stained_glass: { name: 'Onyx', strength: 4000, ore: true, confirmed: false },
	blue_stained_glass: { name: 'Aquamarine', strength: 4000, ore: true, confirmed: false },
	brown_stained_glass: { name: 'Citrine', strength: 4000, ore: true, confirmed: false },
	green_stained_glass: { name: 'Peridot', strength: 4000, ore: true, confirmed: false },
};

const GEM_BLOCK: Record<string, string> = {
	RUBY: 'red_stained_glass', AMBER: 'orange_stained_glass', SAPPHIRE: 'light_blue_stained_glass', JADE: 'lime_stained_glass',
	AMETHYST: 'purple_stained_glass', OPAL: 'white_stained_glass', TOPAZ: 'yellow_stained_glass', JASPER: 'magenta_stained_glass',
	ONYX: 'black_stained_glass', AQUAMARINE: 'blue_stained_glass', CITRINE: 'brown_stained_glass', PERIDOT: 'green_stained_glass',
};

export function blockInfo(id: string): BlockInfo | null {
	let k = id.startsWith('minecraft:') ? id.slice(10) : id;
	if (k.endsWith('_stained_glass_pane')) k = k.slice(0, -5);
	return TABLE[k] ?? null;
}

/** Java's Math.round: half up. */
const jround = (x: number) => Math.floor(x + 0.5);

export function ticks(strength: number, ore: boolean, speed: number): number {
	if (!(speed > 0) || !(strength > 0)) return -1;
	if (speed >= (ore ? 60 : 30) * strength) return 1;
	if (speed >= Math.ceil((20 / 3) * strength)) return 4; // soft cap, as the Break Ticks page (app 1.20.0)
	return Math.max(4, jround((strength * 30) / speed));
}

export function nextBreakpoint(strength: number, ore: boolean, speed: number): number {
	const t = ticks(strength, ore, speed);
	if (t === 1) return -1;
	const instant = (ore ? 60 : 30) * strength;
	if (t <= 4) return instant;
	let need = Math.floor((strength * 30) / (t - 0.5)) + 1;
	if (t === 5) need = Math.min(need, Math.ceil((20 / 3) * strength));
	return Math.min(need, instant);
}

function breakSeconds(mix: Record<string, number>, speed: number): number {
	let total = 0, sum = 0;
	for (const n of Object.values(mix)) total += n;
	if (total <= 0 || !(speed > 0)) return NaN;
	for (const [k, n] of Object.entries(mix)) {
		const b = blockInfo(k);
		if (b) sum += (n * ticks(b.strength, b.ore, speed)) / 20;
	}
	return sum / total;
}

export const pristineValue = (p: number) => 1 + 0.79 * Math.max(0, p);

export interface Baseline {
	method: string;
	sessions: number;
	activeHours: number;
	coinsPerHour: number;
	gemCoinShare: number;
	fortune: number | null;
	fortuneSource: string;
	speed: number | null;
	speedSource: string;
	pristine: number | null;
	pristineSource: string;
	blockMix: Record<string, number>;
	blockMixGuessed: boolean;
	blocks: number;
	blockSeconds: number;
}

export interface Candidate { fortune: number; speed: number; pristine: number; cost: number }

export interface Result {
	fortuneFactor: number;
	speedFactor: number;
	pristineFactor: number;
	coinsPerHourNow: number;
	coinsPerHourNew: number;
	gainPerHour: number;
	gainPercent: number;
	paybackHours: number | null;
	secondsPerBlockNow: number | null;
	secondsPerBlockNew: number | null;
	overheadSeconds: number | null;
	notes: string[];
}

export function evaluate(b: Baseline, c: Candidate): Result {
	const notes: string[] = [];
	let ff = 1, sf = 1, pf = 1;
	let now: number | null = null, next: number | null = null, overhead: number | null = null;
	if (c.fortune !== 0) {
		if (b.fortune === null) notes.push('Fortune not estimated: no Mining Fortune reading yet (Stats widget in /tablist).');
		else ff = Math.max(0, 100 + b.fortune + c.fortune) / (100 + b.fortune);
	}
	if (c.speed !== 0) {
		if (b.speed === null) notes.push('Speed not estimated: no Mining Speed reading yet (Stats widget in /tablist).');
		else if (b.blocks <= 0 || !(b.blockSeconds > 0) || Object.keys(b.blockMix).length === 0) notes.push('Speed not estimated: these sessions have no block counts.');
		else {
			now = breakSeconds(b.blockMix, b.speed);
			next = breakSeconds(b.blockMix, Math.max(1, b.speed + c.speed));
			overhead = Math.max(0, b.blockSeconds / b.blocks - now);
			sf = (now + overhead) / (next + overhead);
			if (Math.abs(now - next) < 1e-9) notes.push('This speed change crosses no breakpoint for the blocks you mine, so it adds nothing.');
			if (b.blockMixGuessed) notes.push('Block mix guessed from your drops (older sessions did not save block types).');
		}
	}
	if (c.pristine !== 0) {
		if (b.gemCoinShare <= 0) notes.push('Pristine only changes gemstone drops, and these sessions earned nothing from gems.');
		else if (b.pristine === null) notes.push('Pristine not estimated: no Pristine reading yet.');
		else pf = pristineValue(b.pristine + c.pristine) / pristineValue(b.pristine);
	}
	const share = Math.max(0, Math.min(1, b.gemCoinShare));
	const cphNew = b.coinsPerHour * sf * ff * (1 - share + share * pf);
	const gain = cphNew - b.coinsPerHour;
	if (b.sessions < 3) notes.push(`Only ${b.sessions} session(s) of this method: treat the result as rough.`);
	return {
		fortuneFactor: ff, speedFactor: sf, pristineFactor: pf, coinsPerHourNow: b.coinsPerHour, coinsPerHourNew: cphNew, gainPerHour: gain,
		gainPercent: b.coinsPerHour > 0 ? (gain / b.coinsPerHour) * 100 : 0, paybackHours: c.cost > 0 && gain > 0 ? c.cost / gain : null,
		secondsPerBlockNow: now, secondsPerBlockNew: next, overheadSeconds: overhead, notes,
	};
}

export interface BlockLine { blockId: string; name: string; count: number; share: number; ticks: number; nextSpeed: number | null; confirmed: boolean }

export function blockLines(mix: Record<string, number>, speed: number, max = 5): BlockLine[] {
	let total = 0;
	const merged: Record<string, number> = {};
	for (const [k, n] of Object.entries(mix)) {
		total += n;
		if (!blockInfo(k)) continue;
		const key = k.endsWith('_pane') ? k.slice(0, -5) : k;
		merged[key] = (merged[key] ?? 0) + n;
	}
	return Object.entries(merged)
		.sort((a, b) => b[1] - a[1])
		.slice(0, max)
		.map(([k, n]) => {
			const b = blockInfo(k)!;
			const nb = nextBreakpoint(b.strength, b.ore, speed);
			return { blockId: k, name: b.name, count: n, share: total > 0 ? n / total : 0, ticks: ticks(b.strength, b.ore, speed), nextSpeed: nb < 0 ? null : nb, confirmed: b.confirmed };
		});
}

// ---- Baseline from sessions -------------------------------------------------------------------------

export interface SessionInput {
	activeMs: number;
	coins: number;
	blocksMined: number | null;
	materials: { material: string; units: number; coins: number }[];
	raw: any;
}

const num = (v: unknown): number | null => (typeof v === 'number' && Number.isFinite(v) ? v : null);

export function buildBaseline(method: string, newestFirst: SessionInput[]): Baseline {
	let n = 0, ms = 0, blocks = 0, blockMs = 0, coins = 0, gemCoins = 0;
	let fSum = 0, fW = 0, sSum = 0, sW = 0, pSum = 0, pW = 0, fiSum = 0, fiW = 0;
	let mix: Record<string, number> = {};
	let anyMix = false;
	const unitsByMat: Record<string, number> = {};
	for (const s of newestFirst) {
		if (n >= SESSIONS) break;
		if (s.activeMs < MIN_SESSION_MS) continue;
		n++;
		ms += s.activeMs;
		coins += s.coins;
		for (const m of s.materials) {
			if (methodOfMaterial(m.material) === 'Gemstones') gemCoins += m.coins;
			if (m.units > 0) unitsByMat[m.material] = (unitsByMat[m.material] ?? 0) + m.units;
		}
		const gear = s.raw?.gear;
		if (gear && typeof gear === 'object') {
			const w = num(gear.sampledMs) ?? 0;
			if (w > 0) {
				const f = num(gear.avgMiningFortune), sp = num(gear.avgMiningSpeed), p = num(gear.avgPristine);
				if (f !== null) { fSum += f * w; fW += w; }
				if (sp !== null) { sSum += sp * w; sW += w; }
				if (p !== null) { pSum += p * w; pW += w; }
			}
			if (gear.blockTypes && typeof gear.blockTypes === 'object') {
				for (const [k, v] of Object.entries(gear.blockTypes)) if (typeof v === 'number') mix[k] = (mix[k] ?? 0) + v;
				anyMix = true;
			}
		}
		if (s.blocksMined && s.blocksMined > 0) {
			blocks += s.blocksMined;
			blockMs += s.activeMs;
		}
		for (const iv of Array.isArray(s.raw?.fiesta?.intervals) ? s.raw.fiesta.intervals : []) {
			for (const mo of Object.values(iv?.materials ?? {}) as any[]) {
				const u = num(mo?.unitsWithFortune), sum = num(mo?.fortuneSum);
				if (u && u > 0 && sum !== null) { fiSum += sum; fiW += u; }
			}
		}
	}
	let guessed = false;
	if (!anyMix && blocks > 0) {
		mix = {};
		if (method === 'Coal') mix.coal_ore = 1;
		else if (method === 'Gemstones') {
			let best: string | null = null, most = 0;
			for (const [k, u] of Object.entries(unitsByMat)) if (GEM_BLOCK[k] && u > most) { most = u; best = k; }
			if (best) mix[GEM_BLOCK[best]] = 1;
		}
		guessed = Object.keys(mix).length > 0;
	}
	const fortune = fW > 0 ? fSum / fW : fiW > 0 ? fiSum / fiW : null;
	return {
		method, sessions: n, activeHours: ms / 3_600_000, coinsPerHour: ms > 0 ? coins / (ms / 3_600_000) : 0, gemCoinShare: coins > 0 ? gemCoins / coins : 0,
		fortune, fortuneSource: fW > 0 ? 'average while mining' : fiW > 0 ? 'average at each drop' : 'not seen',
		speed: sW > 0 ? sSum / sW : null, speedSource: sW > 0 ? 'average while mining' : 'not seen',
		pristine: pW > 0 ? pSum / pW : null, pristineSource: pW > 0 ? 'average while mining' : 'not seen',
		blockMix: mix, blockMixGuessed: guessed, blocks, blockSeconds: blockMs / 1000,
	};
}

export function loadBaseline(db: DatabaseSync, method: string, source?: string, profile?: { id: string; legacy: boolean }): Baseline {
	const profileSql = profile ? (profile.legacy ? ' AND (profile_id = ? OR profile_id IS NULL)' : ' AND profile_id = ?') : '';
	const rows = db
		.prepare(
			`SELECT uuid, active_ms, coins, blocks_mined, raw_json FROM sessions WHERE method = ? AND active_ms >= ?${source ? ' AND source = ?' : ''}${profileSql}
			 ORDER BY started_at DESC LIMIT ${SESSIONS}`,
		)
		.all(...([method, MIN_SESSION_MS, ...(source ? [source] : []), ...(profile ? [profile.id] : [])] as [string, number])) as { uuid: string; active_ms: number; coins: number; blocks_mined: number | null; raw_json: string }[];
	const mats = db.prepare('SELECT material, units, coins FROM session_materials WHERE session_uuid = ?');
	const input: SessionInput[] = rows.map((r) => {
		let raw: any = null;
		try { raw = JSON.parse(r.raw_json); } catch { raw = null; }
		return { activeMs: r.active_ms, coins: r.coins, blocksMined: r.blocks_mined, materials: mats.all(r.uuid) as SessionInput['materials'], raw };
	});
	return buildBaseline(method, input);
}

// ---- Prices from the mod's files ------------------------------------------------------------------

export interface PriceFiles { bazaarAt: number | null; auctionsAt: number | null; folder: string | null }

function readJson(file: string): any {
	try { return JSON.parse(fs.readFileSync(file, 'utf8')); } catch { return null; }
}

/** The mod's config/coaltracker folder for a sessions folder. */
export const modDataDir = (sessionsDir: string) => path.dirname(sessionsDir);

export function priceItem(dirs: string[], id: string, count = 1): { cost: number; source: string; at: number } | { error: string } {
	const key = id.trim().toUpperCase();
	for (const dir of dirs) {
		const bz = readJson(path.join(dir, 'prices.json'));
		const q = bz?.items?.[key];
		if (q && typeof q.buy === 'number' && q.buy > 0) return { cost: q.buy * count, source: 'Bazaar instant-buy (mod price file)', at: bz.fetchedAt ?? 0 };
	}
	for (const dir of dirs) {
		const ah = readJson(path.join(dir, 'ah-prices.json'));
		const p = ah?.lowestBin?.[key];
		if (typeof p === 'number' && p > 0) return { cost: p * count, source: 'lowest Auction House BIN (mod price file)', at: ah.fetchedAt ?? 0 };
	}
	return { error: `No price for ${key} in the mod's price files. Price it once in game with /coaltracker upgrade ... item ${key}, or type the cost.` };
}

export function priceFiles(dirs: string[]): PriceFiles {
	for (const dir of dirs) {
		const bz = readJson(path.join(dir, 'prices.json'));
		const ah = readJson(path.join(dir, 'ah-prices.json'));
		if (bz || ah) return { bazaarAt: bz?.fetchedAt ?? null, auctionsAt: ah?.fetchedAt ?? null, folder: dir };
	}
	return { bazaarAt: null, auctionsAt: null, folder: null };
}
