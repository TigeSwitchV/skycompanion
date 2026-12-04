/**
 * Forge profit ledger (app 1.26.0, mod 3.25.0+; Tige's pick of idea E3 on 2026-11-28).
 *
 * Reads only the mod's own forge-ledger.json next to its sessions folder (one per PC when Syncthing brings in
 * both). Costs and values were priced by the mod at the time (start and collect), so nothing is revalued here.
 * The same forge seen by both PCs (same profile, slot and item, ready within 30 minutes) counts once.
 */
import fs from 'node:fs';
import path from 'node:path';

export interface Entry {
	slot: number; item: string; id: string | null;
	startedAt: number; startSeen: boolean; readyAt: number; collectedAt: number;
	cost: number | null; costComplete: boolean; value: number | null;
	profit: number | null; durationMs: number; perHour: number | null;
}
export interface Live { n: number; item: string; startedAt: number; startSeen: boolean; endAt: number; readyAt: number; cost: number | null; costComplete: boolean }
export interface Rank { id: string; name: string; cost: number; costComplete: boolean; value: number; source: string; durationMs: number; profit: number; perHour: number | null }
export interface Totals { forges: number; priced: number; profit: number; slotHours: number; perHour: number | null }

const num = (v: unknown): number | null => (typeof v === 'number' && Number.isFinite(v) ? v : null);
const int = (v: unknown) => num(v) ?? 0;
const DEDUPE_MS = 30 * 60_000;

function entry(o: any): Entry | null {
	if (!o || typeof o.item !== 'string') return null;
	const cost = num(o.cost), value = num(o.value);
	const startedAt = int(o.startedAt), readyAt = int(o.readyAt);
	const profit = cost !== null && value !== null ? value - cost : null;
	const durationMs = startedAt > 0 && readyAt > startedAt ? readyAt - startedAt : 0;
	return {
		slot: int(o.slot), item: o.item, id: typeof o.id === 'string' ? o.id : null,
		startedAt, startSeen: o.startSeen === true, readyAt, collectedAt: int(o.collectedAt),
		cost, costComplete: o.costComplete === true, value, profit, durationMs,
		perHour: profit !== null && durationMs > 0 ? profit / (durationMs / 3_600_000) : null,
	};
}

export function totals(list: Entry[]): Totals {
	let priced = 0, profit = 0, hours = 0, timed = 0;
	for (const e of list) {
		if (e.profit === null) continue;
		priced++;
		profit += e.profit;
		if (e.durationMs > 0) {
			hours += e.durationMs / 3_600_000;
			timed += e.profit;
		}
	}
	return { forges: list.length, priced, profit, slotHours: hours, perHour: hours > 0 ? timed / hours : null };
}

/** Same forge read on two PCs: same slot and item, ready within 30 minutes. Keeps the one whose start was seen. */
export function dedupe(list: Entry[]): Entry[] {
	const out: Entry[] = [];
	for (const e of [...list].sort((a, b) => Number(b.startSeen) - Number(a.startSeen) || a.collectedAt - b.collectedAt)) {
		if (out.some((o) => o.slot === e.slot && o.item === e.item && Math.abs(o.readyAt - e.readyAt) < DEDUPE_MS)) continue;
		out.push(e);
	}
	return out.sort((a, b) => b.collectedAt - a.collectedAt);
}

/** Monday 00:00 local time of the week a moment is in. */
export function weekStart(t: number): number {
	const d = new Date(t);
	d.setHours(0, 0, 0, 0);
	d.setDate(d.getDate() - ((d.getDay() + 6) % 7));
	return d.getTime();
}

interface FileData { profiles: Record<string, { readAt: number; empty: number[]; slots: Live[]; history: Entry[] }>; ranking: any }

function load(dirs: string[]): FileData[] {
	const out: FileData[] = [];
	for (const dir of dirs) {
		let raw: any;
		try {
			raw = JSON.parse(fs.readFileSync(path.join(dir, 'forge-ledger.json'), 'utf8'));
		} catch {
			continue;
		}
		const profiles: FileData['profiles'] = {};
		for (const [id, p] of Object.entries<any>(raw?.profiles ?? {})) {
			if (!p || typeof p !== 'object') continue;
			profiles[id] = {
				readAt: int(p.readAt),
				empty: Array.isArray(p.empty) ? p.empty.filter((n: unknown) => typeof n === 'number') : [],
				slots: (Array.isArray(p.slots) ? p.slots : []).filter((s: any) => s && typeof s.item === 'string').map((s: any) => ({
					n: int(s.n), item: s.item, startedAt: int(s.startedAt), startSeen: s.startSeen === true, endAt: int(s.endAt), readyAt: int(s.readyAt),
					cost: num(s.cost), costComplete: s.costComplete === true,
				})),
				history: (Array.isArray(p.history) ? p.history : []).map(entry).filter((e: Entry | null): e is Entry => e !== null),
			};
		}
		out.push({ profiles, ranking: raw?.ranking ?? null });
	}
	return out;
}

export function report(dirs: string[], profile: string, now = Date.now()) {
	const files = load(dirs);
	const ids = [...new Set(files.flatMap((f) => Object.keys(f.profiles)))];
	const newest = (id: string) => Math.max(0, ...files.map((f) => f.profiles[id]?.readAt ?? 0));
	const chosen = profile && ids.includes(profile) ? profile : ids.sort((a, b) => newest(b) - newest(a))[0] ?? null;
	const parts = chosen ? files.map((f) => f.profiles[chosen]).filter((p) => p) : [];
	const history = dedupe(parts.flatMap((p) => p.history));
	const latest = [...parts].sort((a, b) => b.readAt - a.readAt)[0] ?? null;
	const slots: { n: number; empty: boolean; live: Live | null }[] = [];
	if (latest) {
		for (const s of latest.slots) slots.push({ n: s.n, empty: false, live: s });
		for (const n of latest.empty) if (!slots.some((s) => s.n === n)) slots.push({ n, empty: true, live: null });
		slots.sort((a, b) => a.n - b.n);
	}
	const ws = weekStart(now);
	const weeks: { from: number; totals: Totals }[] = [];
	let to = Infinity, from = ws;
	for (let w = 0; w < 12; w++) {
		const f = from;
		const inWeek = history.filter((e) => e.collectedAt >= f && e.collectedAt < to);
		if (inWeek.length) weeks.push({ from: f, totals: totals(inWeek) });
		to = from;
		from = weekStart(from - 12 * 3_600_000);
	}
	const byItem = new Map<string, Entry[]>();
	for (const e of history) byItem.set(e.item, [...(byItem.get(e.item) ?? []), e]);
	const items = [...byItem.entries()].map(([item, list]) => ({ item, totals: totals(list) })).sort((a, b) => b.totals.profit - a.totals.profit);
	const rk = files.map((f) => f.ranking).filter((r) => r && Array.isArray(r.rows)).sort((a, b) => int(b.at) - int(a.at))[0] ?? null;
	const ranking = rk
		? {
				at: int(rk.at), buy: String(rk.buy ?? ''), sell: String(rk.sell ?? ''), quickForge: num(rk.quickForge),
				rows: (rk.rows as any[]).filter((r) => r && typeof r.id === 'string').map((r): Rank => ({
					id: r.id, name: typeof r.name === 'string' ? r.name : r.id, cost: int(r.cost), costComplete: r.costComplete === true, value: int(r.value),
					source: typeof r.source === 'string' ? r.source : '', durationMs: int(r.durationMs), profit: int(r.profit), perHour: num(r.perHour),
				})),
			}
		: null;
	return {
		profile: chosen, profiles: ids, readAt: latest?.readAt ?? 0, files: files.length,
		slots, history: history.slice(0, 300), historyCount: history.length,
		week: totals(history.filter((e) => e.collectedAt >= ws)), all: totals(history), weeks, items, ranking,
	};
}
