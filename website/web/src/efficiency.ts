import { MISC_COLOR, SERIES, type Slice } from './lib';

/** Activity categories, in the order the mod and the API use. */
export const ACTIVITIES = ['ACTIVE_MINING', 'TRAVELING', 'INVENTORY_MANAGEMENT', 'WAITING', 'IDLE', 'OTHER', 'UNKNOWN'] as const;
export type Activity = (typeof ACTIVITIES)[number];

export const ACTIVITY_LABEL: Record<Activity, string> = {
	ACTIVE_MINING: 'Active mining',
	TRAVELING: 'Traveling',
	INVENTORY_MANAGEMENT: 'Inventory',
	WAITING: 'Waiting (loading)',
	IDLE: 'Idle',
	OTHER: 'Other menus',
	UNKNOWN: 'Unknown',
};

export const ACTIVITY_COLOR: Record<Activity, string> = {
	ACTIVE_MINING: SERIES[2],
	TRAVELING: SERIES[0],
	INVENTORY_MANAGEMENT: SERIES[3],
	WAITING: SERIES[6],
	IDLE: SERIES[7],
	OTHER: SERIES[4],
	UNKNOWN: MISC_COLOR,
};

export const CONFIDENCE_LABEL: Record<string, string> = { confirmed: 'Confirmed', estimated: 'Estimated', unknown: 'Unknown' };

/** The API sends percentages as 0-100; the site's pct() wants a fraction. */
export const frac = (p: number | null | undefined): number | null => (p === null || p === undefined ? null : p / 100);

/** Time split as chart slices. Every category with time is shown (it is not a drop list, so no Misc). */
export function allocationSlices(allocation: { activity: string; ms: number }[]): Slice[] {
	return allocation
		.filter((a) => a.ms > 0 && (ACTIVITIES as readonly string[]).includes(a.activity))
		.map((a) => ({ key: a.activity, label: ACTIVITY_LABEL[a.activity as Activity], value: a.ms, color: ACTIVITY_COLOR[a.activity as Activity] }));
}

export interface TimelineRow {
	activity: string;
	start: number;
	end: number;
	durationMs: number;
	confidence: string;
	label: string | null;
}

export interface Segment extends TimelineRow {
	/** Left edge and width as a fraction of the strip (0-1). */
	left: number;
	width: number;
}

/**
 * Lays timeline rows out on one strip. Pauses between running stretches are squeezed out so the strip
 * shows tracked time only; `breaks` are the strip positions where a pause was removed.
 */
export function layoutTimeline(rows: TimelineRow[]): { segments: Segment[]; breaks: number[]; totalMs: number } {
	const sorted = rows.filter((r) => r.durationMs > 0).sort((a, b) => a.start - b.start);
	const totalMs = sorted.reduce((s, r) => s + r.durationMs, 0);
	const segments: Segment[] = [];
	const breaks: number[] = [];
	if (totalMs <= 0) return { segments, breaks, totalMs: 0 };
	let pos = 0;
	let prevEnd: number | null = null;
	for (const r of sorted) {
		if (prevEnd !== null && r.start - prevEnd > 1000) breaks.push(pos / totalMs);
		segments.push({ ...r, left: pos / totalMs, width: r.durationMs / totalMs });
		pos += r.durationMs;
		prevEnd = r.end;
	}
	return { segments, breaks, totalMs };
}
