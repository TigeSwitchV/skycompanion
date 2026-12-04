/**
 * Upcoming SkyBlock events (app 1.22.0, mod 3.10.0; Tige's pick of idea G2 on 2026-11-25).
 * Mirrors the mod's calendar package (SkyblockClock, SbEvent, Schedule); both are checked with the
 * same dates in tests. Times come from the SkyBlock clock; the mod's event-calendar.json adds the
 * Jacob's contest crops it read, the mayor last seen in the tab list and the reminders set in game.
 * Nothing is fetched from outside.
 */
import fs from 'node:fs';
import path from 'node:path';

export const EPOCH_MS = 1_560_275_700_000;
export const DAY_MS = 1_200_000;
export const HOUR_MS = DAY_MS / 24;
export const DAYS_PER_YEAR = 372;
export const YEAR_MS = DAY_MS * DAYS_PER_YEAR;
export const MONTHS = ['Early Spring', 'Spring', 'Late Spring', 'Early Summer', 'Summer', 'Late Summer',
	'Early Autumn', 'Autumn', 'Late Autumn', 'Early Winter', 'Winter', 'Late Winter'];

export const day = (ms: number) => Math.floor((ms - EPOCH_MS) / DAY_MS);
export const dayStart = (d: number) => EPOCH_MS + d * DAY_MS;
const mod = (a: number, b: number) => ((a % b) + b) % b;
export const year = (d: number) => Math.floor(d / DAYS_PER_YEAR) + 1;
export const month = (d: number) => Math.floor(mod(d, DAYS_PER_YEAR) / 31) + 1;
export const dayOfMonth = (d: number) => mod(d, 31) + 1;
export const dayOf = (y: number, m: number, dom: number) => (y - 1) * DAYS_PER_YEAR + (m - 1) * 31 + (dom - 1);
export const date = (d: number) => `${MONTHS[month(d) - 1]} ${dayOfMonth(d)}, Year ${year(d)}`;
export function clock(ms: number): string {
	const inDay = mod(ms - EPOCH_MS, DAY_MS);
	const h = Math.floor(inDay / HOUR_MS), m = Math.floor(((inDay % HOUR_MS) * 60) / HOUR_MS);
	return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}
export function termStartDay(d: number): number {
	const t = dayOf(year(d), 3, 27);
	return t <= d ? t : t - DAYS_PER_YEAR;
}

type Rule = 'EVERY_3' | 'EVERY_DAY' | 'CULT' | 'MONTHLY' | 'YEARLY' | 'ZOO' | 'TERM';
export interface SbEvent { key: string; label: string; rule: Rule; offset: number; monthFrom: number; monthTo: number; dayFrom: number; dayTo: number; hours: number; mayor: string | null }
const ev = (key: string, label: string, rule: Rule, offset: number, monthFrom: number, monthTo: number, dayFrom: number, dayTo: number, hours: number, mayor: string | null = null): SbEvent =>
	({ key, label, rule, offset, monthFrom, monthTo, dayFrom, dayTo, hours, mayor });
/** Same list and order as the mod's SbEvent. */
export const EVENTS: SbEvent[] = [
	ev('DARK_AUCTION', 'Dark Auction', 'EVERY_3', 0, 0, 0, 0, 0, 6),
	ev('JACOB', "Jacob's Farming Contest", 'EVERY_3', 1, 0, 0, 0, 0, 24),
	ev('CULT', 'Cult of the Fallen Star', 'CULT', 0, 0, 0, 0, 0, 6),
	ev('STARLYN', 'Starlyn Contest', 'EVERY_DAY', 0, 0, 0, 0, 0, 24),
	ev('HOPPITY', "Hoppity's Hunt", 'YEARLY', 0, 1, 3, 1, 31, 24),
	ev('ELECTION_OVER', 'Election over (new mayor)', 'YEARLY', 0, 3, 3, 27, 27, 24),
	ev('ZOO', 'Traveling Zoo', 'ZOO', 0, 0, 0, 1, 3, 24),
	ev('ELECTION_BOOTH', 'Election booth opens', 'YEARLY', 0, 6, 6, 27, 27, 24),
	ev('HARVEST_FEAST', 'Harvest Feast', 'YEARLY', 0, 7, 9, 1, 31, 24),
	ev('SPOOKY', 'Spooky Festival', 'YEARLY', 0, 8, 8, 29, 31, 24),
	ev('WINTER_ISLAND', "Jerry's Workshop open", 'YEARLY', 0, 12, 12, 1, 31, 24),
	ev('SEASON_OF_JERRY', 'Season of Jerry', 'YEARLY', 0, 12, 12, 24, 26, 24),
	ev('NEW_YEAR', 'New Year Celebration', 'YEARLY', 0, 12, 12, 29, 31, 24),
	ev('FISHING_FESTIVAL', 'Fishing Festival', 'MONTHLY', 0, 0, 0, 1, 3, 24, 'Marina'),
	ev('STOCK_EXCHANGE', 'Stock Exchange', 'MONTHLY', 0, 0, 0, 27, 31, 24, 'Diaz'),
	ev('FOXY_FIESTA', 'Extra Mining Fiesta', 'YEARLY', 0, 6, 6, 22, 28, 24, 'Foxy'),
	ev('FOXY_FISHING', 'Extra Fishing Festival', 'YEARLY', 0, 6, 6, 22, 24, 24, 'Foxy'),
	ev('MINING_FIESTA', 'Mining Fiesta', 'TERM', 0, 0, 0, 0, 0, 24, 'Cole'),
	ev('MYTHOLOGICAL', 'Mythological Ritual', 'TERM', 0, 0, 0, 0, 0, 24, 'Diana'),
	ev('CARNIVAL', 'Carnival', 'TERM', 0, 0, 0, 0, 0, 24, 'Foxy'),
];
const single = (e: SbEvent) => e.rule === 'EVERY_3' || e.rule === 'EVERY_DAY' || e.rule === 'CULT';
export function matches(e: SbEvent, d: number): boolean {
	const m = month(d), dom = dayOfMonth(d);
	switch (e.rule) {
		case 'EVERY_3': return mod(d, 3) === e.offset;
		case 'EVERY_DAY': return true;
		case 'CULT': return dom % 7 === 0;
		case 'MONTHLY': return dom >= e.dayFrom && dom <= e.dayTo;
		case 'YEARLY': return m >= e.monthFrom && m <= e.monthTo && dom >= e.dayFrom && dom <= e.dayTo;
		case 'ZOO': return (m === 4 || m === 10) && dom >= e.dayFrom && dom <= e.dayTo;
		default: return false;
	}
}
export const fullLabel = (e: SbEvent) => (e.mayor ? `${e.label} (${e.mayor})` : e.label);

export type Sure = 'YES' | 'MAYOR' | 'MINISTER' | 'MINISTER_PERK' | 'UNKNOWN';
/** mayorPerks / ministerPerk (app 1.32.0): perk keys from the mod's election.json when it is for this term; undefined = not known. */
export interface Office { mayor: string | null; minister: string | null; readAt: number; mayorPerks?: string[]; ministerPerk?: string | null }
const perkKey = (s: string) => s.replace(/§./g, '').replace(/[^A-Za-z0-9]/g, '').toLowerCase();
/** Same as the mod's Schedule.perkOf. */
export const PERK_OF: Record<string, string> = { FISHING_FESTIVAL: 'fishingfestival', STOCK_EXCHANGE: 'stockexchange', FOXY_FIESTA: 'extraevent:mining',
	FOXY_FISHING: 'extraevent:fishing', MINING_FIESTA: 'miningfiesta', MYTHOLOGICAL: 'mythologicalritual', CARNIVAL: 'chivalrouscarnival' };
function hasPerk(held: string[], perk: string): boolean {
	if (perk.startsWith('extraevent:')) return held.some((k) => k.startsWith('extraevent:')) ? held.includes(perk) : held.includes('extraevent');
	return held.includes(perk);
}
export const NO_OFFICE: Office = { mayor: null, minister: null, readAt: 0 };
export const officeKnown = (o: Office, now: number) => o.readAt > 0 && day(o.readAt) >= termStartDay(day(now));
const eq = (a: string | null, b: string | null) => !!a && !!b && a.toLowerCase() === b.toLowerCase();
function sureFor(e: SbEvent, now: number, o: Office): Sure | null {
	if (!e.mayor) return 'YES';
	if (!officeKnown(o, now)) return 'UNKNOWN';
	const perk = PERK_OF[e.key];
	if (eq(e.mayor, o.mayor)) return o.mayorPerks && perk && !hasPerk(o.mayorPerks, perk) ? null : 'MAYOR';
	if (eq(e.mayor, o.minister)) {
		if (!o.ministerPerk || !perk) return 'MINISTER';
		return hasPerk([o.ministerPerk], perk) ? 'MINISTER_PERK' : null;
	}
	return null;
}
export interface Occurrence { event: SbEvent; start: number; end: number; sure: Sure }
const SCAN = 2 * DAYS_PER_YEAR + 2;

export function next(e: SbEvent, now: number, o: Office): Occurrence | null {
	const sure = sureFor(e, now, o);
	if (sure === null) return null;
	const today = day(now), termStart = termStartDay(today), termEnd = termStart + DAYS_PER_YEAR;
	if (e.rule === 'TERM') return { event: e, start: dayStart(termStart), end: dayStart(termEnd), sure };
	let found: Occurrence | null = null;
	if (single(e)) {
		for (let d = today; d < today + SCAN && !found; d++) {
			if (!matches(e, d)) continue;
			const s = dayStart(d), end = s + e.hours * HOUR_MS;
			if (end > now) found = { event: e, start: s, end, sure };
		}
	} else {
		let d = today;
		if (!matches(e, d)) {
			while (d < today + SCAN && !matches(e, d)) d++;
			if (d >= today + SCAN) return null;
		} else {
			for (let back = 0; back < DAYS_PER_YEAR && matches(e, d - 1); back++) d--;
		}
		let last = d;
		while (last - d < DAYS_PER_YEAR && matches(e, last + 1)) last++;
		found = { event: e, start: dayStart(d), end: dayStart(last + 1), sure };
	}
	if (!found) return null;
	if (e.mayor && found.start >= dayStart(termEnd)) return null;
	return found;
}

export function upcoming(now: number, o: Office): Occurrence[] {
	const out = EVENTS.map((e) => next(e, now, o)).filter((x): x is Occurrence => x !== null);
	const on = (x: Occurrence) => x.start <= now && now < x.end;
	return out.sort((a, b) => (on(a) === on(b) ? a.start - b.start : on(a) ? -1 : 1));
}

export function nextN(e: SbEvent, now: number, o: Office, n: number): Occurrence[] {
	const out: Occurrence[] = [];
	let t = now;
	for (let i = 0; i < n; i++) {
		const x = next(e, t, o);
		if (!x || (e.rule === 'TERM' && out.length)) break;
		out.push(x);
		t = x.end;
	}
	return out;
}

export interface ModFile { jacob: Map<number, string[]>; office: Office; reminders: Record<string, number>; writtenAt: number; files: number }

/** event-calendar.json from every mod folder (two PCs through Syncthing): crops merged, newest office and reminders win. */
export function loadModFiles(dirs: string[]): ModFile {
	const out: ModFile = { jacob: new Map(), office: NO_OFFICE, reminders: {}, writtenAt: 0, files: 0 };
	for (const dir of dirs) {
		let raw: any;
		try {
			raw = JSON.parse(fs.readFileSync(path.join(dir, 'event-calendar.json'), 'utf8'));
		} catch {
			continue;
		}
		if (!raw || typeof raw !== 'object') continue;
		out.files++;
		for (const j of Array.isArray(raw.jacob) ? raw.jacob : []) {
			if (typeof j?.day !== 'number' || !Array.isArray(j.crops)) continue;
			const crops = j.crops.filter((c: unknown) => typeof c === 'string');
			const old = out.jacob.get(j.day);
			if (!old || crops.length > old.length) out.jacob.set(j.day, crops);
		}
		const f = raw.office;
		if (f && typeof f.readAt === 'number' && f.readAt > out.office.readAt)
			out.office = { mayor: typeof f.mayor === 'string' ? f.mayor : null, minister: typeof f.minister === 'string' ? f.minister : null, readAt: f.readAt };
		const written = typeof raw.writtenAt === 'number' ? raw.writtenAt : 0;
		if (written >= out.writtenAt && raw.reminders && typeof raw.reminders === 'object') {
			out.writtenAt = written;
			out.reminders = {};
			for (const [k, v] of Object.entries(raw.reminders)) if (typeof v === 'number' && v >= 0) out.reminders[k] = v;
		}
	}
	return out;
}

const row = (x: Occurrence, f: ModFile) => ({
	key: x.event.key,
	label: fullLabel(x.event),
	start: x.start,
	end: x.end,
	sure: x.sure,
	wholeTerm: x.event.rule === 'TERM',
	mayor: x.event.mayor,
	crops: x.event.key === 'JACOB' ? f.jacob.get(day(x.start)) ?? [] : [],
	reminder: x.event.rule === 'TERM' ? null : f.reminders[x.event.key] ?? null,
});

/** Adds the perks in office from the mod's election.json (same rule as the mod's Mayors.enrich). */
export function withElection(o: Office, dirs: string[], now: number): Office {
	let best: any = null;
	for (const dir of dirs) {
		try {
			const raw = JSON.parse(fs.readFileSync(path.join(dir, 'election.json'), 'utf8'));
			if (typeof raw?.fetchedAt === 'number' && (!best || raw.fetchedAt > best.fetchedAt)) best = raw;
		} catch {
			/* no file */
		}
	}
	const m = best?.response?.mayor;
	const year = Number(m?.election?.year);
	if (!m?.name || !year || year !== year0(now)) return o;
	if (o.mayor && o.mayor.toLowerCase() !== String(m.name).toLowerCase()) return o;
	const keys: string[] = [];
	for (const p of Array.isArray(m.perks) ? m.perks : []) {
		const k = perkKey(String(p?.name ?? ''));
		keys.push(k);
		if (k === 'extraevent') {
			const d = String(p?.description ?? '').toLowerCase();
			if (d.includes('fiesta')) keys.push('extraevent:mining');
			else if (d.includes('fishing')) keys.push('extraevent:fishing');
		}
	}
	let mk: string | null = m.minister?.perk?.name ? perkKey(String(m.minister.perk.name)) : null;
	const minister = o.minister ?? m.minister?.name ?? null;
	if (m.minister?.name && minister && String(m.minister.name).toLowerCase() !== minister.toLowerCase()) mk = null;
	return { mayor: o.mayor ?? m.name, minister, readAt: o.readAt || best.fetchedAt, mayorPerks: keys, ministerPerk: mk };
}
/** Election year of the mayor in office at `now` (term = Late Spring 27 of year+1 to the next). */
function year0(now: number): number {
	return year(termStartDay(day(now))) - 1;
}

export function report(dirs: string[], now = Date.now()) {
	const raw = loadModFiles(dirs);
	const f = { ...raw, office: withElection(raw.office, dirs, now) };
	const d = day(now);
	const jacob = EVENTS.find((e) => e.key === 'JACOB')!;
	return {
		now,
		date: date(d),
		clock: clock(now),
		office: { ...f.office, known: officeKnown(f.office, now) },
		files: f.files,
		events: upcoming(now, f.office).map((x) => row(x, f)),
		jacob: nextN(jacob, now, f.office, 8).map((x) => row(x, f)),
	};
}
