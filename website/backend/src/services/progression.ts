/**
 * Progression guide and loadout (app 1.34.0, mod 3.58.0+; Tige's request of 2026-12-02).
 *
 * Reads only the mod's own progression.json next to its sessions folder. The mod already matched every guide
 * stage against what the player owns ("views"), so this page shows exactly what the mod's Progression page
 * shows and never repeats the matching rules. With two PCs (Syncthing), the newest file wins.
 */
import fs from 'node:fs';
import path from 'node:path';

export interface Chip { label: string; done: boolean; now: string; price: number | null }
export interface Slot {
	slot: string; item: string; name: string; state: string; stateLabel: string; ownedName: string | null; where: string | null;
	alt: boolean; hint: string; note: string; gain: string; price: number | null; enchants: Chip[]; upgrades: Chip[];
}
export interface Step { text: string; done: boolean | null; now: string; manual: boolean }
export interface Stage {
	id: string; name: string; goal: string; complete: boolean; items: number; itemsOwned: number; enchants: number; enchantsDone: number;
	upgrades: number; upgradesDone: number; cost: number; unpriced: number; cheapest: string; cheapestCost: number | null; slots: Slot[]; steps: Step[];
}
export interface Guide {
	id: string; title: string; activity: string; method: string; suggested: number; stages: Stage[];
	credit: { line: string; guide: string; authors: string[]; source: string; url: string; note: string };
}
export interface Read {
	armorAt: number; equipmentAt: number; petsAt: number; hotmTier: number; hotmAt: number; powder: Record<string, number>;
	attributes: Record<string, number>; attributesAt: number; activePet: string; pets: number; equipment: number;
}
export interface Report { files: number; updatedAt: number; profile: string | null; guides: Guide[]; read: Read | null }

const num = (v: unknown): number | null => (typeof v === 'number' && Number.isFinite(v) ? v : null);
const str = (v: unknown) => (typeof v === 'string' ? v : '');

function chip(o: any): Chip {
	return { label: str(o?.label), done: o?.done === true, now: str(o?.now), price: num(o?.price) };
}

export function parse(raw: any): { updatedAt: number; profile: string | null; guides: Guide[]; read: Read | null } {
	const guides: Guide[] = [];
	for (const g of Array.isArray(raw?.views) ? raw.views : []) {
		const stages: Stage[] = [];
		for (const s of Array.isArray(g?.stages) ? g.stages : []) {
			stages.push({
				id: str(s.id), name: str(s.name), goal: str(s.goal), complete: s.complete === true,
				items: num(s.items) ?? 0, itemsOwned: num(s.itemsOwned) ?? 0, enchants: num(s.enchants) ?? 0, enchantsDone: num(s.enchantsDone) ?? 0,
				upgrades: num(s.upgrades) ?? 0, upgradesDone: num(s.upgradesDone) ?? 0, cost: num(s.cost) ?? 0, unpriced: num(s.unpriced) ?? 0,
				cheapest: str(s.cheapest), cheapestCost: num(s.cheapestCost),
				slots: (Array.isArray(s.slots) ? s.slots : []).map((o: any) => ({
					slot: str(o.slot), item: str(o.item), name: str(o.name), state: str(o.state), stateLabel: str(o.stateLabel),
					ownedName: typeof o.ownedName === 'string' ? o.ownedName : null, where: typeof o.where === 'string' ? o.where : null,
					alt: o.alt === true, hint: str(o.hint), note: str(o.note), gain: str(o.gain), price: num(o.price),
					enchants: (Array.isArray(o.enchants) ? o.enchants : []).map(chip), upgrades: (Array.isArray(o.upgrades) ? o.upgrades : []).map(chip),
				})),
				steps: (Array.isArray(s.steps) ? s.steps : []).map((o: any) => ({ text: str(o.text), done: typeof o.done === 'boolean' ? o.done : null, now: str(o.now), manual: o.manual === true })),
			});
		}
		const c = g?.credit ?? {};
		guides.push({
			id: str(g?.id), title: str(g?.title), activity: str(g?.activity), method: str(g?.method), suggested: num(g?.suggested) ?? -1, stages,
			credit: { line: str(c.line), guide: str(c.guide), authors: Array.isArray(c.authors) ? c.authors.map(str) : [], source: str(c.source), url: str(c.url), note: str(c.note) },
		});
	}
	const profile = typeof raw?.viewProfile === 'string' ? raw.viewProfile : null;
	const p = profile ? raw?.profiles?.[profile] : null;
	const read: Read | null = p
		? {
			armorAt: num(p.armorAt) ?? 0, equipmentAt: num(p.equipmentAt) ?? 0, petsAt: num(p.petsAt) ?? 0,
			hotmTier: num(p.hotmTier) ?? -1, hotmAt: num(p.hotmAt) ?? 0,
			powder: Object.fromEntries(Object.entries<any>(p.powder ?? {}).filter(([, v]) => typeof v === 'number')),
			attributes: Object.fromEntries(Object.entries<any>(p.attributes ?? {}).filter(([, v]) => typeof v === 'number')),
			attributesAt: num(p.attributesAt) ?? 0, activePet: str(p.activePet),
			pets: Array.isArray(p.pets) ? p.pets.length : 0, equipment: p.equipment && typeof p.equipment === 'object' ? Object.keys(p.equipment).length : 0,
		}
		: null;
	return { updatedAt: num(raw?.updatedAt) ?? 0, profile, guides, read };
}

export function report(dirs: string[]): Report {
	let best: ReturnType<typeof parse> | null = null, files = 0;
	for (const dir of dirs) {
		let raw: any;
		try {
			raw = JSON.parse(fs.readFileSync(path.join(dir, 'progression.json'), 'utf8'));
		} catch {
			continue;
		}
		files++;
		const p = parse(raw);
		if (!best || p.updatedAt > best.updatedAt) best = p;
	}
	return { files, updatedAt: best?.updatedAt ?? 0, profile: best?.profile ?? null, guides: best?.guides ?? [], read: best?.read ?? null };
}
