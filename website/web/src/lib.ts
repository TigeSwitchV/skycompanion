// Shared helpers: API access, number and time formatting, date ranges, chart colours.

export async function api<T>(path: string, init?: { method?: string; body?: unknown }): Promise<T> {
	const res = await fetch(path, {
		method: init?.method ?? 'GET',
		headers: init?.method && init.method !== 'GET' ? { 'Content-Type': 'application/json', 'X-Mining-Analytics': '1' } : undefined,
		body: init?.body === undefined ? undefined : JSON.stringify(init.body),
	});
	const text = await res.text();
	const data = text ? JSON.parse(text) : null;
	if (!res.ok) throw new Error(data?.error ?? `Request failed (${res.status})`);
	return data as T;
}

export function qs(params: Record<string, string | number | undefined | null>): string {
	const p = new URLSearchParams();
	for (const [k, v] of Object.entries(params)) if (v !== undefined && v !== null && v !== '') p.set(k, String(v));
	const s = p.toString();
	return s ? '?' + s : '';
}

// ---------- numbers ----------

export type CurrencyStyle = 'short' | 'full';
let currencyStyle: CurrencyStyle = 'short';
export function setCurrencyStyle(s: CurrencyStyle) {
	currencyStyle = s;
}

/** 1234567 -> "1.23M" */
export function short(n: number | null | undefined, digits = 2): string {
	if (n === null || n === undefined || !Number.isFinite(n)) return '–';
	const a = Math.abs(n);
	const units: [number, string][] = [
		[1e12, 'T'],
		[1e9, 'B'],
		[1e6, 'M'],
		[1e3, 'k'],
	];
	for (const [v, s] of units) if (a >= v) return (n / v).toFixed(a / v >= 100 ? 0 : a / v >= 10 ? 1 : digits) + s;
	return a >= 100 || Number.isInteger(n) ? Math.round(n).toString() : n.toFixed(1);
}

export function full(n: number | null | undefined): string {
	if (n === null || n === undefined || !Number.isFinite(n)) return '–';
	return Math.round(n).toLocaleString('en-US');
}

/** Coins in the chosen display style. */
export function coins(n: number | null | undefined): string {
	return currencyStyle === 'full' ? full(n) : short(n);
}

export function count(n: number | null | undefined): string {
	return short(n);
}

export function pct(n: number | null | undefined): string {
	if (n === null || n === undefined || !Number.isFinite(n)) return '–';
	return (n * 100).toFixed(n < 0.1 ? 1 : 0) + '%';
}

/** 5400000 ms -> "1h 30m" */
export function duration(ms: number | null | undefined): string {
	if (ms === null || ms === undefined || !Number.isFinite(ms)) return '–';
	const m = Math.round(ms / 60_000);
	if (m < 60) return `${m}m`;
	const h = Math.floor(m / 60);
	if (h < 100) return `${h}h ${m % 60}m`;
	return `${h.toLocaleString('en-US')}h`;
}

export function dateTime(t: number | null | undefined): string {
	if (!t) return '–';
	return new Date(t).toLocaleString('en-US', { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' });
}

export function date(t: number | null | undefined): string {
	if (!t) return '–';
	return new Date(t).toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
}

export function ago(t: number | null | undefined): string {
	if (!t) return 'never';
	const s = Math.round((Date.now() - t) / 1000);
	if (s < 60) return 'just now';
	if (s < 3600) return `${Math.floor(s / 60)} min ago`;
	if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
	return date(t);
}

// ---------- date ranges ----------

export type RangeKey = 'all' | 'today' | '7d' | '30d' | '90d' | 'custom';
export interface Range {
	key: RangeKey;
	from?: number;
	to?: number;
}

export const RANGE_LABELS: Record<RangeKey, string> = { all: 'All time', today: 'Today', '7d': 'Last 7 days', '30d': 'Last 30 days', '90d': 'Last 90 days', custom: 'Custom' };

function startOfDay(t: number): number {
	const d = new Date(t);
	d.setHours(0, 0, 0, 0);
	return d.getTime();
}

/** Turns a preset into from/to (local days). "Last 7 days" includes today. */
export function resolveRange(key: RangeKey, now = Date.now(), custom?: { from?: number; to?: number }): Range {
	const today = startOfDay(now);
	const day = (n: number) => {
		const d = new Date(today);
		d.setDate(d.getDate() - n);
		return d.getTime();
	};
	switch (key) {
		case 'all':
			return { key };
		case 'today':
			return { key, from: today };
		case '7d':
			return { key, from: day(6) };
		case '30d':
			return { key, from: day(29) };
		case '90d':
			return { key, from: day(89) };
		case 'custom':
			return { key, from: custom?.from, to: custom?.to };
	}
}

export function rangeParams(r: Range) {
	return { from: r.from, to: r.to };
}

// ---------- colours ----------

/** Validated dark-mode categorical palette, fixed order. */
export const SERIES = ['#3987e5', '#d95926', '#199e70', '#c98500', '#d55181', '#0ca30c', '#9085e9', '#e66767'];
export const MISC_COLOR = '#6b6a64';

/** Colour follows the material, never its rank: each common material owns a slot. */
const MATERIAL_SLOT: Record<string, number> = { COAL: 0, HARD_STONE: 1, MITHRIL: 2, TITANIUM: 3, GLACITE: 4, TUNGSTEN: 5, UMBER: 6 };

export function materialColor(key: string, taken: Set<string> = new Set()): string {
	const own = MATERIAL_SLOT[key];
	if (own !== undefined && !taken.has(SERIES[own])) return SERIES[own];
	// Gemstones and the rest share slot 8 unless it is already used in this chart.
	const fallback = [7, 3, 4, 5, 6, 2].map((i) => SERIES[i]).find((c) => !taken.has(c));
	return fallback ?? MISC_COLOR;
}

export interface Slice {
	key: string;
	label: string;
	value: number;
	color: string;
	members?: { key: string; label: string; value: number }[];
}

/**
 * Top two entries plus one "Misc" entry for the rest (Tige's rule for the in-game tracker,
 * used here too). The two named entries keep their own colours; Misc is grey.
 */
export function topTwoAndMisc(items: { key: string; label: string; value: number }[]): Slice[] {
	const sorted = [...items].filter((i) => i.value > 0).sort((a, b) => b.value - a.value);
	const taken = new Set<string>();
	const out: Slice[] = sorted.slice(0, 2).map((i) => {
		const color = materialColor(i.key, taken);
		taken.add(color);
		return { ...i, color };
	});
	const rest = sorted.slice(2);
	if (rest.length) out.push({ key: 'MISC', label: `Misc (${rest.length})`, value: rest.reduce((s, i) => s + i.value, 0), color: MISC_COLOR, members: rest });
	return out;
}
