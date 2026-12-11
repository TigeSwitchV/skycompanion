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
	/** AP until every family is at its best tier, recombobulated when recombs are on (app 1.38.0, mod 3.75.0). */
	mpToMax: number;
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
		if (!o?.id || String(o.id).includes('PLEASE_IGNORE')) continue; // Hypixel's TEST_BUCKET_PLEASE_IGNORE test item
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
	const links = new Map<string, Set<string>>();
	for (const [k, v] of Object.entries(raw?.upgrades ?? {})) links.set(k, new Set(v as string[]));
	const higher = completeUpgrades(items, links);
	const ignored = new Set<string>((raw?.ignored ?? []) as string[]);
	return { items, higher, ignored, family: families([...items.keys()], higher), fetchedAt: raw?.fetchedAt ?? 0, hypixelLastUpdated: raw?.hypixelLastUpdated ?? 0 };
}

const LADDER = /^(.+)_(TALISMAN|RING|ARTIFACT|RELIC|HEIRLOOM)$/;
const LADDER_STEPS = ['TALISMAN', 'RING', 'ARTIFACT', 'RELIC', 'HEIRLOOM'];

/**
 * Mirror of the mod's AccessoryCatalog.complete (mod 4.0.0-beta.13, app 1.40.0): NEU's talisman_upgrades misses newer families and
 * some indirect tiers. Adds links between ids sharing a stem along TALISMAN, RING, ARTIFACT, RELIC, HEIRLOOM when the rarity rises
 * at every step, then every tier reachable through the links.
 */
export function completeUpgrades(items: Map<string, Accessory>, upgrades: Map<string, Set<string>>): Map<string, Set<string>> {
	const out = new Map<string, Set<string>>();
	for (const [k, v] of upgrades) out.set(k, new Set(v));
	const stems = new Map<string, (string | undefined)[]>();
	for (const id of items.keys()) {
		const m = LADDER.exec(id);
		if (!m) continue;
		if (!stems.has(m[1])) stems.set(m[1], new Array(LADDER_STEPS.length).fill(undefined));
		stems.get(m[1])![LADDER_STEPS.indexOf(m[2])] = id;
	}
	for (const row of stems.values()) {
		const ids = row.filter((x): x is string => x !== undefined);
		if (ids.length < 2) continue;
		let rising = true;
		for (let i = 1; i < ids.length; i++) if (items.get(ids[i])!.mp <= items.get(ids[i - 1])!.mp) rising = false;
		if (!rising) continue;
		for (let i = 0; i < ids.length - 1; i++) {
			if (!out.has(ids[i])) out.set(ids[i], new Set());
			for (const h of ids.slice(i + 1)) out.get(ids[i])!.add(h);
		}
	}
	const closed = new Map<string, Set<string>>();
	for (const [id, ups] of out) {
		const seen = new Set<string>();
		const todo = [...ups];
		while (todo.length) {
			const x = todo.pop()!;
			if (seen.has(x)) continue;
			seen.add(x);
			for (const y of out.get(x) ?? []) todo.push(y);
		}
		seen.delete(id);
		if (seen.size) closed.set(id, seen);
	}
	return closed;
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
	let active = 0, ownedCount = 0, missing = 0, recombs = 0, toMax = 0;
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
		let famMax = have;
		for (const a of fam) {
			if (!owned.has(a.id) && !opt.showDiscontinued && cat.ignored.has(a.id)) continue;
			if (opt.hideRift && a.rift) continue;
			if (opt.hideSoulbound && a.soulbound) continue;
			const to = opt.showRecombs ? recombTier(a) : null;
			famMax = Math.max(famMax, to ? magicalPower(a.id, to) : a.mp);
		}
		toMax += famMax - have;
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
	return { entries: out, ownedCount, activeCount: active, missingCount: missing, recombCount: recombs, mpToGain: mp, pricedCost: cost, pricedCount, mpToMax: toMax };
}

// ---- Magical Power target (app 1.29.0, mod 3.30.0; mirrors the mod's MpPlan) ------------------------

export interface PlanStep {
	id: string;
	name: string;
	tier: string | null;
	/** Rarity after the step (the new tier's, or the recombobulated one). */
	toTier: string | null;
	recomb: boolean;
	/** Coins spent at this step: itemPrice - resale (not below 0) + slotCoins (app 1.37.0). */
	price: number;
	mpGain: number;
	mpAfter: number;
	coinsAfter: number;
	upgradeFrom: string | null;
	itemPrice: number;
	resale: number;
	slotCoins: number;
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
	/** +2 slot purchases at Jacobus in the plan, their coins, and coins back from selling replaced tiers (app 1.37.0). */
	slotsBought: number;
	slotCoins: number;
	resale: number;
	/** -1 when bag slots are not counted. */
	freeSlotsLeft: number;
	/** Steps removed as double buys. */
	dropped: number;
}

/** The most Jacobus charges per +2 bag slots (wiki, 2026-12-05). Same as the mod's MpPlan.DEFAULT_SLOT_PRICE. */
export const DEFAULT_SLOT_PRICE = 10_000_000;

/** Plan settings beyond the list's filters (mod 3.72.0 / app 1.37.0, same as the mod's MpPlan.Extras). */
export interface Extras {
	topTierOnly: boolean;
	sellOldTier: boolean;
	/** The bag's total slots; 0 = unknown, slots ignored. */
	bagSlots: number;
	/** Coins for +2 slots at Jacobus. */
	slotPrice: number;
}

export const NO_EXTRAS: Extras = { topTierOnly: false, sellOldTier: false, bagSlots: 0, slotPrice: DEFAULT_SLOT_PRICE };

const slotsOn = (ex: Extras) => ex.bagSlots > 0 && ex.slotPrice > 0;

/** Stat multiplier from Accessory Power: 29.97 x ln(0.0019 x AP + 1)^1.2 (wiki, 2026-12-05). */
export function statMultiplier(ap: number): number {
	return ap <= 0 ? 0 : 29.97 * Math.pow(Math.log(0.0019 * ap + 1), 1.2);
}

/** Tuning Points: one per 10 AP. */
export const tuningPoints = (ap: number) => Math.floor(Math.max(0, ap) / 10);

/** What a lowest BIN brings in after the BIN listing fee (1% / 2% from 10M / 2.5% from 100M) and the 1% collection fee above 1M. */
export function resale(bin: number): number {
	if (!(bin > 0)) return 0;
	let fee = bin * (bin < 10_000_000 ? 0.01 : bin < 100_000_000 ? 0.02 : 0.025);
	if (bin > 1_000_000) fee += bin * 0.01;
	return bin - fee;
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

interface Fam { tiers: Accessory[]; have: Accessory | null; haveRecombed: boolean; startHave: Accessory | null; startRecombed: boolean }
interface Move { fam: Fam; acc: Accessory; recomb: boolean; tier: string | null; price: number | null; gain: number; rank: number; thenRecomb: boolean }

const famMp = (f: Fam) => {
	if (!f.have) return 0;
	const up = f.haveRecombed ? nextTier(f.have.tier) : null;
	return up ? magicalPower(f.have.id, up) : f.have.mp;
};

/** Lower coins per MP first; then more MP, then name, new before recomb, then id (same as the mod). */
function better(a: Move, b: Move): boolean {
	const ra = a.rank / a.gain, rb = b.rank / b.gain;
	if (ra !== rb) return ra < rb;
	if (a.gain !== b.gain) return a.gain > b.gain;
	const c = cmp(a.acc.name, b.acc.name);
	if (c !== 0) return c < 0;
	if (a.recomb !== b.recomb) return !a.recomb;
	return cmp(a.acc.id, b.acc.id) < 0;
}

const resaleOf = (a: Accessory, bin: (id: string) => number) => (a.soulbound ? 0 : resale(bin(a.id)));

function bestMove(cat: Catalog, f: Fam, bin: (id: string) => number, rp: number | null, opt: Options, ex: Extras, free: number, priced: boolean): Move | null {
	const have = famMp(f);
	const mine = new Set<string>(f.have ? [f.have.id] : []);
	const back = f.have && ex.sellOldTier ? resaleOf(f.have, bin) : 0;
	const slotRank = !f.have && slotsOn(ex) && free <= 0 ? ex.slotPrice / 2 : 0;
	let out: Move | null = null;
	for (const a of f.tiers) {
		if (f.have && (a === f.have || covered(cat, a.id, mine))) continue;
		if (!opt.showDiscontinued && cat.ignored.has(a.id)) continue;
		if (opt.hideRift && a.rift) continue;
		if (opt.hideSoulbound && a.soulbound) continue;
		if (ex.topTierOnly && higherOf(cat, a.id).size > 0) continue;
		let gain = a.mp - have;
		// app 1.38.0: a tier that only beats the owned recombobulated one once recombobulated too: buy + recomb as one move
		let thenRecomb = false;
		const rt = recombTier(a);
		if (gain <= 0 && priced && opt.showRecombs && rp !== null && rt) {
			gain = magicalPower(a.id, rt) - have;
			thenRecomb = true;
		}
		if (gain <= 0) continue;
		let price: number | null;
		if (a.soulbound) price = opt.soulboundFree ? 0 : null;
		else {
			const b = bin(a.id);
			price = b > 0 ? b : null;
		}
		if (priced !== (price !== null)) continue;
		const rank = price === null ? 0 : Math.max(0, price - back) + slotRank + (thenRecomb ? rp! : 0);
		if (thenRecomb && price !== null) price += rp!;
		const m: Move = { fam: f, acc: a, recomb: false, tier: a.tier, price, gain, rank, thenRecomb };
		if (!out || (priced ? better(m, out) : gain > out.gain || (gain === out.gain && cmp(a.id, out.acc.id) < 0))) out = m;
	}
	if (priced && opt.showRecombs && rp !== null && f.have && !f.haveRecombed && recombTier(f.have) && !(opt.hideRift && f.have.rift)) {
		const to = recombTier(f.have)!;
		const gain = magicalPower(f.have.id, to) - have;
		if (gain > 0) {
			const m: Move = { fam: f, acc: f.have, recomb: true, tier: to, price: rp, gain, rank: rp, thenRecomb: false };
			if (!out || better(m, out)) out = m;
		}
	}
	return out;
}

/**
 * Cheapest coins to reach {@code target} MP from {@code startMp}: greedy by coins per MP over every family's moves (any higher
 * tier, or recombobulating the owned one when recombs are on). Soulbound ones are free only with soulboundFree; unpriced ones
 * are reported as not counted. Same rules and tie-breaks as the mod's MpPlan (accessories-golden.json "plans").
 * App 1.37.0 (mod 3.72.0): double buys of one family are dropped (every step before its last new tier), and the extras
 * top tier only, sell the old tier and bag slots with Jacobus +2 slot purchases.
 */
export function planToTarget(cat: Catalog, owned: Set<string>, recombed: Set<string>, lowestBin: (id: string) => number | undefined,
	recombPrice: number | null, opt: Options, startMp: number, target: number, ex: Extras = NO_EXTRAS): Plan {
	const rp = recombPrice !== null && recombPrice > 0 ? recombPrice : null;
	const fams = new Map<string, Fam>();
	for (const a of cat.items.values()) {
		const k = cat.family.get(a.id) ?? a.id;
		if (!fams.has(k)) fams.set(k, { tiers: [], have: null, haveRecombed: false, startHave: null, startRecombed: false });
		fams.get(k)!.tiers.push(a);
	}
	for (const f of fams.values()) {
		for (const a of f.tiers) if (owned.has(a.id) && (!f.have || ownedMp(a, recombed) > ownedMp(f.have, recombed))) f.have = a;
		f.haveRecombed = !!f.have && recombed.has(f.have.id);
		f.startHave = f.have;
		f.startRecombed = f.haveRecombed;
	}
	const bin = (id: string) => {
		const v = lowestBin(id);
		return typeof v === 'number' && v > 0 ? v : -1;
	};
	let used = 0;
	for (const id of owned) if (cat.items.has(id)) used++;
	const freeStart = slotsOn(ex) ? Math.max(0, ex.bagSlots - used) : -1;

	// 1. greedy picks
	const picks: { fam: Fam; acc: Accessory; recomb: boolean; tier: string | null }[] = [];
	let mp = startMp, free = freeStart;
	const best = new Map<Fam, Move | null>();
	for (const f of fams.values()) best.set(f, bestMove(cat, f, bin, rp, opt, ex, free, true));
	while (mp < target) {
		let pick: Move | null = null;
		for (const m of best.values()) if (m && (!pick || better(m, pick))) pick = m;
		if (!pick) break;
		const f = pick.fam;
		const newFamily = !pick.recomb && !f.have;
		if (pick.recomb) f.haveRecombed = true;
		else {
			f.have = pick.acc;
			f.haveRecombed = pick.thenRecomb;
		}
		mp += pick.gain;
		picks.push({ fam: f, acc: pick.acc, recomb: pick.recomb, tier: pick.tier });
		if (pick.thenRecomb) picks.push({ fam: f, acc: pick.acc, recomb: true, tier: recombTier(pick.acc) });
		const freeBefore = free > 0;
		if (newFamily && slotsOn(ex)) free = free > 0 ? free - 1 : free + 1;
		if (slotsOn(ex) && freeBefore !== free > 0) for (const g of fams.values()) best.set(g, bestMove(cat, g, bin, rp, opt, ex, free, true));
		else best.set(f, bestMove(cat, f, bin, rp, opt, ex, free, true));
	}

	// 2. drop double buys
	const lastNew = new Map<Fam, number>();
	picks.forEach((p, i) => { if (!p.recomb) lastNew.set(p.fam, i); });
	const kept = picks.filter((p, i) => { const last = lastNew.get(p.fam); return last === undefined || i >= last; });

	// 3. prices, slots and MP in the kept order
	for (const f of fams.values()) {
		f.have = f.startHave;
		f.haveRecombed = f.startRecombed;
	}
	const steps: PlanStep[] = [];
	mp = startMp;
	free = freeStart;
	let coins = 0, slotTotal = 0, resaleTotal = 0, slotsBought = 0;
	for (const p of kept) {
		const f = p.fam;
		const before = famMp(f);
		let from: string | null = null, item: number, back = 0, slot = 0;
		if (p.recomb) {
			item = rp ?? 0;
			f.haveRecombed = true;
		} else {
			item = p.acc.soulbound ? 0 : Math.max(0, bin(p.acc.id));
			if (f.have) {
				from = f.have.name;
				if (ex.sellOldTier) back = resaleOf(f.have, bin);
			} else if (slotsOn(ex)) {
				if (free > 0) free--;
				else {
					slot = ex.slotPrice;
					slotsBought++;
					free++;
				}
			}
			f.have = p.acc;
			f.haveRecombed = false;
		}
		const gain = famMp(f) - before;
		back = Math.min(back, item);
		const price = item - back + slot;
		mp += gain;
		coins += price;
		slotTotal += slot;
		resaleTotal += back;
		steps.push({ id: p.acc.id, name: p.acc.name, tier: p.acc.tier, toTier: p.tier, recomb: p.recomb, price, mpGain: gain, mpAfter: mp, coinsAfter: coins, upgradeFrom: from,
			itemPrice: item, resale: back, slotCoins: slot });
	}
	let ncMp = 0, ncCount = 0;
	for (const f of fams.values()) {
		const m = bestMove(cat, f, bin, rp, opt, ex, 1, false);
		if (m) {
			ncMp += m.gain;
			ncCount++;
		}
	}
	return { startMp, target, steps, reached: mp >= target, endMp: mp, cost: coins, notCountedMp: ncMp, notCountedCount: ncCount,
		slotsBought, slotCoins: slotTotal, resale: resaleTotal, freeSlotsLeft: slotsOn(ex) ? free : -1, dropped: picks.length - kept.length };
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
	/** Bag slots and Jacobus +2 price typed on the mod's Accessories page (mod 3.72.0); 0 = not set. */
	bagSlots: number;
	slotPrice: number;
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
	return { profile, totalPages: total, pagesRead: read, oldestRead: oldest === Infinity ? 0 : oldest, newestRead: newest, owned, recombed, folder, mpTarget: num(b?.mpTarget), mpOverride: num(b?.mpOverride),
		bagSlots: num(b?.bagSlots), slotPrice: num(b?.slotPrice) };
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
export interface PlanQuery { sellOldTier: boolean; bagSlots: number | null; slotPrice: number | null }

export function planQueryFrom(q: Record<string, unknown>): PlanQuery {
	const n = (v: unknown) => (typeof v === 'string' && /^\d{1,10}$/.test(v) ? Number(v) : null);
	return { sellOldTier: bool(q.sellOldTier), bagSlots: n(q.bagSlots), slotPrice: n(q.slotPrice) };
}

/** {@code pq}: app 1.37.0 plan switches; bagSlots/slotPrice null = what the mod saved for the profile. */
export function report(dirs: string[], profile: string, opt: Options, target: number | null = null, typedMp: number | null = null,
	pq: PlanQuery = { sellOldTier: false, bagSlots: null, slotPrice: null }) {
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
	const bagSlots = pq.bagSlots ?? bag?.bagSlots ?? 0;
	const slotPrice = (pq.slotPrice ?? bag?.slotPrice ?? 0) || DEFAULT_SLOT_PRICE;
	// mod 4.0.0-beta.14 / app 1.41.0 (Tige, 2026-12-11): the Tiers choice drives the plan too
	const ex: Extras = { topTierOnly: opt.maxTierOnly, sellOldTier: pq.sellOldTier, bagSlots, slotPrice };
	const plan = tgt > 0 ? planToTarget(catalog, owned, recombed, (id) => ah.prices[id], rp, opt, start, tgt, ex) : null;
	const endAp = Math.max(start, plan?.endMp ?? start);
	const mp = { bagMp, typedMp: typed, target: tgt, savedTarget: bag?.mpTarget ?? 0, savedTypedMp: bag?.mpOverride ?? 0,
		bagSlots, slotPrice, savedBagSlots: bag?.bagSlots ?? 0, savedSlotPrice: bag?.slotPrice ?? 0,
		statNow: statMultiplier(start), statEnd: statMultiplier(endAp), tuningGain: tuningPoints(endAp) - tuningPoints(start), plan };
	return {
		mp,
		catalog: { size: catalog.items.size, fetchedAt: catalog.fetchedAt },
		bag: bag ? { profile: bag.profile, totalPages: bag.totalPages, pagesRead: bag.pagesRead, oldestRead: bag.oldestRead } : null,
		bags: bags.length,
		ahAt: ah.at,
		result,
	};
}
