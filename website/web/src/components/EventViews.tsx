import { useState } from 'react';
import { coins, duration } from '../lib';
import { Card, ErrorBox, Loading, Note, Swatch, Table, Td, useApi } from './ui';

/** Sky Mall buff and mining event colours (app 1.21.0). */
export const BUFF_COLOR: Record<string, string> = {
	SPEED: '#3987e5',
	FORTUNE: '#199e70',
	COOLDOWN: '#c98500',
	POWDER: '#9085e9',
	GOBLINS: '#d55181',
	TITANIUM: '#6b8fa3',
	OTHER: '#8a8a8a',
	UNKNOWN: '#6b6a64',
};
/** Events get colours the Sky Mall lane never uses, so the two lanes cannot be confused. */
const KNOWN_EVENT_COLOR: Record<string, string> = {
	'2x Powder': '#d95926',
	'Better Together': '#2bb5c8',
	'Gone with the Wind': '#0ca30c',
	'Goblin Raid': '#e66767',
	Raffle: '#c25bd6',
	'Mithril Gourmand': '#b07c4f',
};
const EVENT_COLORS = ['#d95926', '#2bb5c8', '#0ca30c', '#e66767', '#c25bd6', '#b07c4f'];

export function eventColor(name: string): string {
	if (KNOWN_EVENT_COLOR[name]) return KNOWN_EVENT_COLOR[name];
	let h = 0;
	for (const c of name) h = (h * 31 + c.charCodeAt(0)) >>> 0;
	return EVENT_COLORS[h % EVENT_COLORS.length];
}

export function stretchColor(x: { kind: string; key: string; label: string }) {
	return x.kind === 'SKY_MALL' ? BUFF_COLOR[x.key] ?? BUFF_COLOR.OTHER : eventColor(x.label);
}

function clock(t: number) {
	return new Date(t).toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit' });
}

export interface StretchRow {
	kind: 'SKY_MALL' | 'EVENT';
	key: string;
	label: string;
	start: number;
	end: number;
	startSeen: boolean;
	endSeen: boolean;
	nearbyAvg: number | null;
	activeMs: number | null;
	coins: number | null;
	coinsPerHour?: number | null;
}

/** Two lanes over the session's wall time: Sky Mall on top, events below. */
export function BuffLanes({ stretches, compact = false }: { stretches: StretchRow[]; compact?: boolean }) {
	const [hover, setHover] = useState<StretchRow | null>(null);
	if (!stretches.length) return null;
	const t0 = Math.min(...stretches.map((s) => s.start)), t1 = Math.max(...stretches.map((s) => s.end));
	const span = Math.max(1, t1 - t0);
	const lanes: { title: string; rows: StretchRow[] }[] = [
		{ title: 'Sky Mall', rows: stretches.filter((s) => s.kind === 'SKY_MALL') },
		{ title: 'Events', rows: stretches.filter((s) => s.kind === 'EVENT') },
	];
	return (
		<div onMouseLeave={() => setHover(null)}>
			{lanes.map((lane) => (
				<div key={lane.title} className="mb-1.5 flex items-center gap-2">
					<div className="w-16 shrink-0 text-[11px] text-ink-3">{lane.title}</div>
					<div className="relative h-6 flex-1 overflow-hidden rounded bg-panel-2">
						{lane.rows.map((s, i) => (
							<div
								key={i}
								className="absolute top-0 h-full"
								style={{
									left: `${((s.start - t0) / span) * 100}%`,
									width: `max(${((s.end - s.start) / span) * 100}%, 2px)`,
									background: stretchColor(s),
									opacity: s.key === 'UNKNOWN' ? 0.4 : hover && hover !== s ? 0.7 : 1,
								}}
								onMouseEnter={() => setHover(s)}
								title={compact ? `${s.kind === 'SKY_MALL' ? 'Sky Mall: ' : ''}${s.label}, ${clock(s.start)} to ${clock(s.end)} (${duration(s.end - s.start)})` : undefined}
								aria-label={`${s.label}, ${duration(s.end - s.start)}`}
							/>
						))}
						{lane.rows.length === 0 && <div className="px-2 text-[11px] leading-6 text-ink-3">none seen</div>}
					</div>
				</div>
			))}
			<div className="ml-[4.5rem] flex justify-between text-[11px] text-ink-3">
				<span>{clock(t0)}</span>
				<span>{clock(t1)}</span>
			</div>
			{!compact && <div className="mt-2 min-h-[2.25rem] rounded-md border border-line bg-panel-2 px-3 py-2 text-xs">
				{hover ? (
					<span className="flex flex-wrap items-center gap-x-3 gap-y-1">
						<span className="flex items-center gap-1.5 font-medium text-ink">
							<Swatch color={stretchColor(hover)} />
							{hover.kind === 'SKY_MALL' ? `Sky Mall: ${hover.label}` : hover.label}
						</span>
						<span className="tabular text-ink-2">
							{hover.startSeen ? '' : 'before '}
							{clock(hover.start)} to {clock(hover.end)}
							{hover.endSeen ? '' : '?'} · {duration(hover.end - hover.start)}
						</span>
						{hover.activeMs !== null && <span className="text-ink-3">{duration(hover.activeMs)} mining · {coins(hover.coins)} coins</span>}
					</span>
				) : (
					<span className="text-ink-3">Hover a band to see each buff or event.</span>
				)}
			</div>}
		</div>
	);
}

/** Session page card: what buffs and events you had and when. */
export function EventsCard({ uuid }: { uuid: string }) {
	const { data, error } = useApi<any>(`/api/events/sessions/${uuid}`, uuid);
	if (error) return <ErrorBox message={error} />;
	if (!data) return <Loading />;
	if (!data.available) return null;
	const rows: StretchRow[] = data.stretches;
	const anyUnknown = rows.some((r) => r.kind === 'SKY_MALL' && r.key === 'UNKNOWN');
	return (
		<Card title="Buffs and events" subtitle="Sky Mall buff of each SkyBlock day and the mining events in your lobby" action={<a href="#/buffs" className="text-xs text-accent hover:underline">Compare all →</a>}>
			<BuffLanes stretches={rows} />
			<Table head={['When', 'What', 'Length', 'Mining', 'Coins/hr']} className="mt-3">
				{rows.map((r, i) => (
					<tr key={i}>
						<Td right={false}>
							{r.startSeen ? '' : 'before '}
							{clock(r.start)} – {clock(r.end)}
							{r.endSeen ? '' : '?'}
						</Td>
						<Td right={false}>
							<span className="flex items-center gap-1.5">
								<Swatch color={stretchColor(r)} />
								{r.kind === 'SKY_MALL' ? `Sky Mall: ${r.label}` : r.label}
								{r.nearbyAvg !== null && <span className="text-ink-3">({r.nearbyAvg.toFixed(1)} nearby)</span>}
							</span>
						</Td>
						<Td>{duration(r.end - r.start)}</Td>
						<Td>{r.activeMs === null ? '–' : duration(r.activeMs)}</Td>
						<Td>{r.coinsPerHour === null || r.coinsPerHour === undefined || (r.activeMs ?? 0) < 60_000 ? '–' : `${coins(r.coinsPerHour)}/h`}</Td>
					</tr>
				))}
			</Table>
			{anyUnknown && <Note>Unknown Sky Mall: the buff was not read that SkyBlock day. Open /hotm once in a day (20 minutes) to label it.</Note>}
		</Card>
	);
}
