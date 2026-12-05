/**
 * Missing accessories (app 1.19.0, mod 3.1.0+; Tige's request of 2026-11-22). Mirrors the mod's
 * MissingList / AccessoryCatalog (both are checked against test/fixtures/accessories-golden.json).
 *
 * Reads only the mod's own files next to its sessions folder: accessory-catalog.json (the accessory list the mod
 * keeps, with rendered how-to-get text), accessories.json (what the Accessory Bag held, per SkyBlock profile) and
 * ah-prices.json (lowest Auction House BIN). Nothing is fetched from outside.
 */
import fs from 'node:fs';
import path from 'node:path';

export type Sort = 'CHEAPEST' | 'EXPENSIVE' | 'COINS_PER_MP';
export type Kind = 'PRICED' | 'FREE_SOULBOUND' | 'NO_LISTING' | 'SOULBOUND';

export interface Options {
	sort: Sort;
	maxTierOnly: boolean;
	soulboundFree: boolean;
	hideSoulbound: boolean;
	hideRift: boolean;
	showDiscontinued: boolean;
	/** List Recombobulator 3000 upgrades of owned accessories (app 1.19.1). */
	showRecombs: boolean;
}

export const DEFAULT_OPTIONS: Options = { sort: 'CHEAPEST', maxTierOnly: false, soulboundFree: false, hideSoulbound: false, hideRift: false, showDiscontinued: false, showRecombs: true };

export interface Accessory {
	id: string;
	name: string;
	tier: string | null;
	soulbound: string | null;
	how: string;
	rift: boolean;
	mp: number;
	canRecomb: boolean;
}

export interface Catalog {
	items: Map<string, Accessory>;
	higher: Map<string, Set<string>>;
	ignored: Set<string>;
	family: Map<string, string>;
	fetchedAt: number;
	hypixelLastUpdated: number;
}

export interface Entry {
	id: string;
	name: string;
	tier: string | null;
	how: string;
	rift: boolean;
	soulbound: string | null;
	price: number | null;
	kind: Kind;
	mpGain: number;
	coinsPerMp: number | null;
	upgradeFrom: string | null;
	/** Recombobulate the owned accessory (to {@code toTier}) instead of getting a new one. */
	recomb: boolean;
	toTier: string | null;
}

export interface Result {
	entries: Entry[];
	/** Counts are families: all tiers of an accessory count once. */
	ownedCount: number;
	activeCount: number;
	missingCount: number;
	recombCount: number;
	mpToGain: number;
	pricedCost: number;
	pricedCount: number;
}

/** Accessory Power (Magical Power before SkyBlock 0.27.3) of one accessory of this rarity; same table as the mod. */
export function magicalPower(id: string, tier: string | null | undefined): number {
	if (id === 'HEGEMONY_ARTIFACT') return 2 * magicalPower('', tier);
	switch (tier) {
		case 'COMMON': case 'SPECIAL': return 3;
		case 'UNCOMMON': case 'VERY_SPECIAL': return 5;
		case 'RARE': return 8;
		case 'EPIC': return 12;
		case 'LEGENDARY': return 16;
		case 'MYTHIC': case 'SUPREME': return 22;
		case 'DIVINE': return 28;
		default: return 0;
	}
}

const stripColors = (s: string) => s.replace(/%%[a-z_]+%%/g, '').replace(/§./g, '');

// eslint-disable-next-line @typescript-eslint/no-explicit-any
export function parseCatalog(raw: any): Catalog {
	const items = new Map<string, Accessory>();
	for (const o of raw?.items ?? []) {
		if (!o?.id) continue;
		items.set(o.id, {
			id: o.id,
			name: stripColors(String(o.name ?? o.id)),
			tier: o.tier ?? 'COMMON', // Hypixel leaves the field out for Common items
			soulbound: o.soulbound ?? null,
			how: typeof o.how === 'string' ? o.how : '',
			rift: o.origin === 'RIFT',
			mp: typeof o.mp === 'number' ? o.mp : magicalPower(o.id, o.tier ?? 'COMMON'),
			canRecomb: o.can_recombobulate !== false,
		});
	}
	const higher = new Map<string, Set<string>>();
	for (const [k, v] of Object.entries(raw?.upgrades ?? {})) higher.set(k, new Set(v as string[]));
	const ignored = new Set<string>((raw?.ignored ?? []) as string[]);
	return { items, higher, ignored, family: families([...items.keys()], higher), fetchedAt: raw?.fetchedAt ?? 0, hypixelLastUpdated: raw?.hypixelLastUpdated ?? 0 };
}

function families(ids: string[], higher: Map<string, Set<string>>): Map<string, string> {
	const parent = new Map<string, string>();
	const find = (x: string): string => {
		let p = parent.get(x)!;
		while (p !== x) {
			const gp = parent.get(p)!;
			parent.set(x, gp);
			x = p;
			p = gp;
		}
		return x;
	};
	for (const id of ids) parent.set(id, id);
	for (const [lo, ups] of higher) {
		if (!parent.has(lo)) parent.set(lo, lo);
		for (const u of ups) {
			if (!parent.has(u)) parent.set(u, u);
			const a = find(lo), b = find(u);
			if (a !== b) {
				if (a < b) parent.set(b, a);
				else parent.set(a, b);
			}
		}
	}
	const out = new Map<string, string>();
	for (const id of parent.keys()) out.set(id, find(id));
	return out;
}

const higherOf = (cat: Catalog, id: string) => cat.higher.get(id) ?? new Set<string>();

export function covered(cat: Catalog, id: string, owned: Set<string>): boolean {
	if (owned.has(id)) return true;
	for (const h of higherOf(cat, id)) if (owned.has(h)) return true;
	return false;
}

/** Java's String.compareTo for the ASCII ids and names used here. */
const cmp = (a: string, b: string) => (a < b ? -1 : a > b ? 1 : 0);

export const RECOMBOBULATOR = 'RECOMBOBULATOR_3000';

const NEXT_TIER: Record<string, string> = { COMMON: 'UNCOMMON', UNCOMMON: 'RARE', RARE: 'EPIC', EPIC: 'LEGENDARY', LEGENDARY: 'MYTHIC', MYTHIC: 'DIVINE', SPECIAL: 'VERY_SPECIAL' };
export const nextTier = (tier: string | null) => (tier ? NEXT_TIER[tier] ?? null : null);
const recombTier = (a: Accessory) => (a.canRecomb ? nextTier(a.tier) : null);
const ownedMp = (a: Accessory, recombed: Set<string>) => {
	const up = recombed.has(a.id) ? nextTier(a.tier) : null;
	return up ? magicalPower(a.id, up) : a.mp;
};

export function compute(cat: Catalog, owned: Set<string>, recombed: Set<string>, lowestBin: (id: string) => number | undefined, recombPrice: number | null, opt: Options): Result {
	const fams = new Map<string, Accessory[]>();
	for (const a of cat.items.values()) {
		const key = cat.family.get(a.id) ?? a.id;
		if (!fams.has(key)) fams.set(key, []);
		fams.get(key)!.push(a);
	}
	let active = 0, ownedCount = 0, missing = 0, recombs = 0;
	const out: Entry[] = [];
	const rp = recombPrice !== null && recombPrice > 0 ? recombPrice : null;
	for (const fam of fams.values()) {
		let bestOwned: Accessory | null = null;
		let anyActive = false;
		for (const a of fam) {
			if (!cat.ignored.has(a.id)) anyActive = true;
			if (owned.has(a.id) && (bestOwned === null || ownedMp(a, recombed) > ownedMp(bestOwned, recombed))) bestOwned = a;
		}
		if (anyActive || bestOwned) active++;
		if (bestOwned) ownedCount++;
		const have = bestOwned ? ownedMp(bestOwned, recombed) : 0;
		if (opt.showRecombs && bestOwned && !recombed.has(bestOwned.id) && recombTier(bestOwned) && !(opt.hideRift && bestOwned.rift)) {
			const to = recombTier(bestOwned)!;
			const gain = magicalPower(bestOwned.id, to) - have;
			if (gain > 0) {
				out.push({
					id: bestOwned.id, name: bestOwned.name, tier: bestOwned.tier, how: bestOwned.how, rift: bestOwned.rift, soulbound: bestOwned.soulbound,
					price: rp, kind: rp === null ? 'NO_LISTING' : 'PRICED', mpGain: gain, coinsPerMp: rp === null ? null : rp / gain,
					upgradeFrom: null, recomb: true, toTier: to,
				});
				recombs++;
			}
		}
		const uncovered = fam.filter((a) => !covered(cat, a.id, owned) && (opt.showDiscontinued || !cat.ignored.has(a.id)));
		if (uncovered.length === 0) continue;
		let picks: Accessory[];
		if (opt.maxTierOnly) picks = uncovered.filter((a) => higherOf(cat, a.id).size === 0);
		else {
			let low: Accessory | null = null;
			for (const a of uncovered) {
				if (low === null) { low = a; continue; }
				const c = higherOf(cat, a.id).size - higherOf(cat, low.id).size;
				if (c > 0 || (c === 0 && cmp(a.id, low.id) < 0)) low = a;
			}
			picks = low ? [low] : [];
		}
		let counted = false;
		for (const a of picks) {
			if (opt.hideSoulbound && a.soulbound) continue;
			if (opt.hideRift && a.rift) continue;
			let price: number | null;
			let kind: Kind;
			if (a.soulbound) {
				price = opt.soulboundFree ? 0 : null;
				kind = opt.soulboundFree ? 'FREE_SOULBOUND' : 'SOULBOUND';
			} else {
				const bin = lowestBin(a.id);
				price = typeof bin === 'number' && bin > 0 ? bin : null;
				kind = price === null ? 'NO_LISTING' : 'PRICED';
			}
			const mpGain = Math.max(0, a.mp - have);
			out.push({
				id: a.id, name: a.name, tier: a.tier, how: a.how, rift: a.rift, soulbound: a.soulbound,
				price, kind, mpGain, coinsPerMp: price === null || mpGain <= 0 ? null : price / mpGain,
				upgradeFrom: bestOwned ? bestOwned.name : null, recomb: false, toTier: null,
			});
			if (!counted) missing++;
			counted = true;
		}
	}
	const group = (e: Entry) => (e.kind === 'PRICED' || e.kind === 'FREE_SOULBOUND' ? (opt.sort === 'COINS_PER_MP' && e.mpGain <= 0 ? 1 : 0) : e.kind === 'NO_LISTING' ? 2 : 3);
	const within = (e: Entry) =>
		opt.sort === 'CHEAPEST' ? e.price ?? 0 : opt.sort === 'EXPENSIVE' ? -(e.price ?? 0) : e.coinsPerMp ?? e.price ?? 0;
	out.sort((a, b) => group(a) - group(b) || within(a) - within(b) || cmp(a.name, b.name) || Number(a.recomb) - Number(b.recomb) || cmp(a.id, b.id));
	let mp = 0, cost = 0, pricedCount = 0;
	for (const e of out) {
		mp += e.mpGain;
		if (e.price !== null) {
			cost += e.price;
			pricedCount++;
		}
	}
	return { entries: out, ownedCount, activeCount: active, missingCount: missing, recombCount: recombs, mpToGain: mp, pricedCost: cost, pricedCount };
}

// ---- Magical Power target (app 1.29.0, mod 3.30.0; mirrors the mod's MpPlan) ------------------------

export interface PlanStep {
	id: string;
	name: string;
	tier: string | null;
	/** Rarity after the step (the new tier's, or the recombobulated one). */
	toTier: string | null;
	recomb: boolean;
	price: number;
	mpGain: number;
	mpAfter: number;
	coinsAfter: number;
	upgradeFrom: string | null;
}

export interface Plan {
	startMp: number;
	target: number;
	steps: PlanStep[];
	reached: boolean;
	endMp: number;
	cost: number;
	notCountedMp: number;
	notCountedCount: number;
}

/** Magical Power the bag gives now: the best owned tier of each family, at its raised rarity when recombobulated. */
export function currentMp(cat: Catalog, owned: Set<string>, recombed: Set<string>): number {
	const best = new Map<string, number>();
	for (const id of owned) {
		const a = cat.items.get(id);
		if (!a) continue;
		const k = cat.family.get(id) ?? id;
		best.set(k, Math.max(best.get(k) ?? 0, ownedMp(a, recombed)));
	}
	let sum = 0;
	for (const v of best.values()) sum += v;
	return sum;
}

interface Fam { tiers: Accessory[]; have: Accessory | null; haveRecombed: boolean }
interface Move { fam: Fam; acc: Accessory; recomb: boolean; tier: string | null; price: number | null; gain: number }

const famMp = (f: Fam) => {
	if (!f.have) return 0;
	const up = f.haveRecombed ? nextTier(f.have.tier) : null;
	return up ? magicalPower(f.have.id, up) : f.have.mp;
};

/** Lower coins per MP first; then more MP, then name, new before recomb, then id (same as the mod). */
function better(a: Move, b: Move): boolean {
	const ra = a.price! / a.gain, rb = b.price! / b.gain;
	if (ra !== rb) return ra < rb;
	if (a.gain !== b.gain) return a.gain > b.gain;
	const c = cmp(a.acc.name, b.acc.name);
	if (c !== 0) return c < 0;
	if (a.recomb !== b.recomb) return !a.recomb;
	return cmp(a.acc.id, b.acc.id) < 0;
}

function bestMove(cat: Catalog, f: Fam, bin: (id: string) => number, rp: number | null, opt: Options, priced: boolean): Move | null {
	const have = famMp(f);
	const mine = new Set<string>(f.have ? [f.have.id] : []);
	let out: Move | null = null;
	for (const a of f.tiers) {
		if (f.have && (a === f.have || covered(cat, a.id, mine))) continue;
		if (!opt.showDiscontinued && cat.ignored.has(a.id)) continue;
		if (opt.hideRift && a.rift) continue;
		if (opt.hideSoulbound && a.soulbound) continue;
		const gain = a.mp - have;
		if (gain <= 0) continue;
		let price: number | null;
		if (a.soulbound) price = opt.soulboundFree ? 0 : null;
		else {
			const b = bin(a.id);
			price = b > 0 ? b : null;
		}
		if (priced !== (price !== null)) continue;
		const m: Move = { fam: f, acc: a, recomb: false, tier: a.tier, price, gain };
		if (!out || (priced ? better(m, out) : gain > out.gain || (gain === out.gain && cmp(a.id, out.acc.id) < 0))) out = m;
	}
	if (priced && opt.showRecombs && rp !== null && f.have && !f.haveRecombed && recombTier(f.have) && !(opt.hideRift && f.have.rift)) {
		const to = recombTier(f.have)!;
		const gain = magicalPower(f.have.id, to) - have;
		if (gain > 0) {
			const m: Move = { fam: f, acc: f.have, recomb: true, tier: to, price: rp, gain };
			if (!out || better(m, out)) out = m;
		}
	}
	return out;
}

/**
 * Cheapest coins to reach {@code target} MP from {@code startMp}: greedy by coins per MP over every family's moves (any higher
 * tier, or recombobulating the owned one when recombs are on). Soulbound ones are free only with soulboundFree; unpriced ones
 * are reported as not counted. Same rules and tie-breaks as the mod's MpPlan (accessories-golden.json "plans").
 */
export function planToTarget(cat: Catalog, owned: Set<string>, recombed: Set<string>, lowestBin: (id: string) => number | undefined,
	recombPrice: number | null, opt: Options, startMp: number, target: number): Plan {
	const rp = recombPrice !== null && recombPrice > 0 ? recombPrice : null;
	const fams = new Map<string, Fam>();
	for (const a of cat.items.values()) {
		const k = cat.family.get(a.id) ?? a.id;
		if (!fams.has(k)) fams.set(k, { tiers: [], have: null, haveRecombed: false });
		fams.get(k)!.tiers.push(a);
	}
	for (const f of fams.values()) {
		for (const a of f.tiers) if (owned.has(a.id) && (!f.have || ownedMp(a, recombed) > ownedMp(f.have, recombed))) f.have = a;
		f.haveRecombed = !!f.have && recombed.has(f.have.id);
	}
	const bin = (id: string) => {
		const v = lowestBin(id);
		return typeof v === 'number' && v > 0 ? v : -1;
	};
	const steps: PlanStep[] = [];
	let mp = startMp, coins = 0;
	const best = new Map<Fam, Move | null>();
	for (const f of fams.values()) best.set(f, bestMove(cat, f, bin, rp, opt, true));
	while (mp < target) {
		let pick: Move | null = null;
		for (const m of best.values()) if (m && (!pick || better(m, pick))) pick = m;
		if (!pick) break;
		const f = pick.fam;
		let from: string | null = null;
		if (pick.recomb) f.haveRecombed = true;
		else {
			from = f.have ? f.have.name : null;
			f.have = pick.acc;
			f.haveRecombed = false;
		}
		mp += pick.gain;
		coins += pick.price!;
		steps.push({ id: pick.acc.id, name: pick.acc.name, tier: pick.acc.tier, toTier: pick.tier, recomb: pick.recomb, price: pick.price!, mpGain: pick.gain, mpAfter: mp, coinsAfter: coins, upgradeFrom: from });
		best.set(f, bestMove(cat, f, bin, rp, opt, true));
	}
	let ncMp = 0, ncCount = 0;
	for (const f of fams.values()) {
		const m = bestMove(cat, f, bin, rp, opt, false);
		if (m) {
			ncMp += m.gain;
			ncCount++;
		}
	}
	return { startMp, target, steps, reached: mp >= target, endMp: mp, cost: coins, notCountedMp: ncMp, notCountedCount: ncCount };
}

// ---- the mod's files -----------------------------------------------------------------------------

function readJson(file: string) {
	try {
		return JSON.parse(fs.readFileSync(file, 'utf8'));
	} catch {
		return null;
	}
}

export interface Bag {
	profile: string;
	totalPages: number;
	pagesRead: number;
	oldestRead: number;
	newestRead: number;
	owned: Set<string>;
	recombed: Set<string>;
	folder: string;
	/** Magical Power target / typed MP set on the mod's Accessories page (mod 3.30.0); 0 = none. */
	mpTarget: number;
	mpOverride: number;
}

// eslint-disable-next-line @typescript-eslint/no-explicit-any
function bagOf(profile: string, b: any, folder: string): Bag {
	const total = Number(b?.totalPages ?? 0);
	const owned = new Set<string>();
	const recombed = new Set<string>();
	let read = 0, oldest = Infinity, newest = 0;
	for (const [k, p] of Object.entries(b?.pages ?? {})) {
		const n = Number(k);
		// eslint-disable-next-line @typescript-eslint/no-explicit-any
		const page = p as any;
		newest = Math.max(newest, page?.readAt ?? 0);
		if (!(n >= 1 && n <= total)) continue;
		read++;
		oldest = Math.min(oldest, page?.readAt ?? 0);
		for (const id of page?.ids ?? []) owned.add(String(id));
		for (const id of page?.recombed ?? []) recombed.add(String(id));
	}
	const num = (v: unknown) => (typeof v === 'number' && v > 0 ? Math.round(v) : 0);
	return { profile, totalPages: total, pagesRead: read, oldestRead: oldest === Infinity ? 0 : oldest, newestRead: newest, owned, recombed, folder, mpTarget: num(b?.mpTarget), mpOverride: num(b?.mpOverride) };
}

/** Every profile's bag found in the mod folders, newest read first (a profile seen on two PCs keeps the newer read). */
export function loadBags(dirs: string[]): Bag[] {
	const best = new Map<string, Bag>();
	for (const dir of dirs) {
		const f = readJson(path.join(dir, 'accessories.json'));
		for (const [profile, b] of Object.entries(f?.profiles ?? {})) {
			const bag = bagOf(profile, b, dir);
			const old = best.get(profile);
			if (!old || bag.newestRead > old.newestRead) best.set(profile, bag);
		}
	}
	return [...best.values()].sort((a, b) => b.newestRead - a.newestRead);
}

/** The newest accessory catalog in the mod folders, or null. */
export function loadCatalog(dirs: string[]): Catalog | null {
	let best: Catalog | null = null;
	for (const dir of dirs) {
		const raw = readJson(path.join(dir, 'accessory-catalog.json'));
		if (!raw) continue;
		const c = parseCatalog(raw);
		if (!best || c.fetchedAt > best.fetchedAt) best = c;
	}
	return best;
}

export function loadLowestBin(dirs: string[]): { prices: Record<string, number>; at: number | null } {
	let best: { prices: Record<string, number>; at: number | null } = { prices: {}, at: null };
	for (const dir of dirs) {
		const ah = readJson(path.join(dir, 'ah-prices.json'));
		if (ah?.lowestBin && (best.at === null || (ah.fetchedAt ?? 0) > best.at)) best = { prices: ah.lowestBin, at: ah.fetchedAt ?? 0 };
	}
	return best;
}

const bool = (v: unknown) => v === '1' || v === 'true';

export function optionsFrom(q: Record<string, unknown>): Options {
	const sort = q.sort === 'EXPENSIVE' || q.sort === 'COINS_PER_MP' ? q.sort : 'CHEAPEST';
	return {
		sort,
		maxTierOnly: bool(q.maxTierOnly),
		soulboundFree: bool(q.soulboundFree),
		hideSoulbound: bool(q.hideSoulbound),
		hideRift: bool(q.hideRift),
		showDiscontinued: bool(q.showDiscontinued),
		showRecombs: q.showRecombs === undefined ? true : bool(q.showRecombs),
	};
}

/** Bazaar instant-buy price of a Recombobulator 3000 from the mod's prices.json (newest file), or null. */
export function recombPrice(dirs: string[]): number | null {
	let best: { at: number; buy: number } | null = null;
	for (const dir of dirs) {
		const bz = readJson(path.join(dir, 'prices.json'));
		const q = bz?.items?.[RECOMBOBULATOR];
		if (q && typeof q.buy === 'number' && q.buy > 0 && (!best || (bz.fetchedAt ?? 0) > best.at)) best = { at: bz.fetchedAt ?? 0, buy: q.buy };
	}
	return best ? best.buy : null;
}

/** Everything the Accessories page shows. {@code profile}: the app's profile filter ('' = the newest bag read).
 * {@code target}/{@code typedMp}: from the page; null = use what the mod saved for that profile (0 = none). */
export function report(dirs: string[], profile: string, opt: Options, target: number | null = null, typedMp: number | null = null) {
	const catalog = loadCatalog(dirs);
	const bags = loadBags(dirs);
	const ah = loadLowestBin(dirs);
	const bag = (profile ? bags.find((b) => b.profile === profile) : bags[0]) ?? null;
	if (!catalog) return { catalog: null, bag: null, bags: bags.length, ahAt: ah.at, result: null };
	const owned = bag?.owned ?? new Set<string>(), recombed = bag?.recombed ?? new Set<string>();
	const rp = recombPrice(dirs);
	const result = compute(catalog, owned, recombed, (id) => ah.prices[id], rp, opt);
	const bagMp = currentMp(catalog, owned, recombed);
	const tgt = target ?? bag?.mpTarget ?? 0;
	const typed = typedMp ?? bag?.mpOverride ?? 0;
	const start = typed > 0 ? typed : bagMp;
	const mp = { bagMp, typedMp: typed, target: tgt, savedTarget: bag?.mpTarget ?? 0, savedTypedMp: bag?.mpOverride ?? 0,
		plan: tgt > 0 ? planToTarget(catalog, owned, recombed, (id) => ah.prices[id], rp, opt, start, tgt) : null };
	return {
		mp,
		catalog: { size: catalog.items.size, fetchedAt: catalog.fetchedAt },
		bag: bag ? { profile: bag.profile, totalPages: bag.totalPages, pagesRead: bag.pagesRead, oldestRead: bag.oldestRead } : null,
		bags: bags.length,
		ahAt: ah.at,
		result,
	};
}
