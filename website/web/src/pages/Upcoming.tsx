import { useEffect, useState } from 'react';
import { useApp } from '../App';
import { Badge, Card, ErrorBox, Grid, Loading, Note, Stat, Table, Td, useApi } from '../components/ui';

type Sure = 'YES' | 'MAYOR' | 'MINISTER' | 'MINISTER_PERK' | 'UNKNOWN';
interface Row { key: string; label: string; start: number; end: number; sure: Sure; wholeTerm: boolean; mayor: string | null; crops: string[]; reminder: number | null }
interface Report {
	now: number; date: string; clock: string; files: number;
	office: { mayor: string | null; minister: string | null; readAt: number; known: boolean };
	events: Row[]; jacob: Row[];
}

function span(ms: number): string {
	const s = Math.max(0, Math.floor(ms / 1000));
	const d = Math.floor(s / 86400), h = Math.floor(s / 3600) % 24, m = Math.floor(s / 60) % 60;
	if (d > 0) return `${d}d ${h}h`;
	if (h > 0) return `${h}h ${m}m`;
	if (m > 0) return `${m}m ${s % 60}s`;
	return `${s % 60}s`;
}

function local(ms: number, now: number): string {
	const a = new Date(ms), b = new Date(now);
	const time = a.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
	return a.toDateString() === b.toDateString() ? time : `${a.toLocaleDateString([], { weekday: 'short', month: 'short', day: 'numeric' })} ${time}`;
}

function leadText(m: number | null): string {
	if (m === null) return '';
	if (m === 0) return 'when it starts';
	return m < 60 ? `${m} min before` : `${m / 60} h before`;
}

function When({ r, now }: { r: Row; now: number }) {
	if (r.wholeTerm) return <span className="text-ink-3">{r.sure === 'UNKNOWN' ? `if ${r.mayor} is mayor` : `all term, ends in ${span(r.end - now)}`}</span>;
	if (r.start <= now && now < r.end) return <span><Badge tone="good">now</Badge> <span className="text-ink-3">ends in {span(r.end - now)}</span></span>;
	return <span>in {span(r.start - now)}</span>;
}

function SureBadge({ r }: { r: Row }) {
	if (r.sure === 'UNKNOWN') return <Badge>if {r.mayor} is in office</Badge>;
	if (r.sure === 'MINISTER') return <Badge tone="warn">{r.mayor} is minister</Badge>;
	if (r.sure === 'MINISTER_PERK') return <Badge tone="accent">minister {r.mayor} kept it</Badge>;
	if (r.sure === 'MAYOR') return <Badge tone="accent">{r.mayor} is mayor</Badge>;
	return null;
}

export default function Upcoming() {
	const { dataVersion } = useApp();
	const [refresh, setRefresh] = useState(0);
	const [now, setNow] = useState(Date.now());
	useEffect(() => {
		const tick = setInterval(() => setNow(Date.now()), 1000);
		const reread = setInterval(() => setRefresh((n) => n + 1), 60_000);
		return () => {
			clearInterval(tick);
			clearInterval(reread);
		};
	}, []);
	const { data, error, reload } = useApi<Report>('/api/calendar', `${dataVersion}-${refresh}`);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	// Rows that ended since the last read drop out until the next one.
	const events = data.events.filter((r) => r.end > now);
	const fireAt = (r: Row) => r.start - (r.reminder ?? 0) * 60_000;
	const next = events.filter((r) => r.reminder !== null && fireAt(r) > now).sort((a, b) => fireAt(a) - fireAt(b))[0];
	const o = data.office;
	return (
		<div className="space-y-4">
			{data.files === 0 && <Note tone="warn">No event-calendar.json from the mod yet (mod 3.10.0 or newer writes it). Times still work; Jacob's crops, the mayor and your reminders show once the mod has run.</Note>}
			<Grid cols={4}>
				<Stat label="SkyBlock date" value={data.date.replace(/, Year .*/, '')} sub={data.date.replace(/.*, /, '')} />
				<Stat label="SkyBlock time" value={data.clock} sub="at the last refresh" />
				<Stat label="Mayor" value={o.known ? o.mayor ?? '?' : 'not read'} sub={o.known ? (o.minister ? `minister ${o.minister}` : undefined) : 'join SkyBlock with the mod to read it'} tone={o.known ? undefined : 'muted'} />
				<Stat label="Next reminder" value={next ? next.label : '–'} sub={next ? `in ${span(fireAt(next) - now)}` : 'set them on the mod dashboard, Calendar page'} tone={next ? undefined : 'muted'} />
			</Grid>
			<Card title="Coming up" subtitle="The next time of every event, from the SkyBlock clock. Times are in this computer's time zone.">
				<Table head={['Event', 'When', 'Starts', 'Reminder']}>
					{events.map((r) => (
						<tr key={r.key} className="border-t border-line">
							<Td right={false}>
								<div className="font-medium">{r.label} <SureBadge r={r} /></div>
								{r.key === 'JACOB' && <div className="text-xs text-ink-3">{r.crops.length ? r.crops.join(', ') : 'crops not known yet'}</div>}
							</Td>
							<Td><When r={r} now={now} /></Td>
							<Td className="text-ink-3">{r.wholeTerm ? '–' : local(r.start, now)}</Td>
							<Td>{r.reminder !== null ? <Badge tone="accent">{leadText(r.reminder)}</Badge> : <span className="text-ink-3">–</span>}</Td>
						</tr>
					))}
				</Table>
			</Card>
			<Card title="Next Jacob's contests" subtitle="Crops come from what the mod read in game: the Garden tab list, the Calendar or Jacob's menu.">
				<Table head={['Crops', 'When', 'Starts']}>
					{data.jacob.filter((r) => r.end > now).map((r) => (
						<tr key={r.start} className="border-t border-line">
							<Td right={false}>{r.crops.length ? r.crops.join(', ') : <span className="text-ink-3">not known yet</span>}</Td>
							<Td><When r={r} now={now} /></Td>
							<Td className="text-ink-3">{local(r.start, now)}</Td>
						</tr>
					))}
				</Table>
			</Card>
			<Note>Reminders are chat lines in game; set or change them on the mod dashboard's Calendar page. Mayor events only count once the mod has seen that mayor or minister in the tab list this term.</Note>
		</div>
	);
}
