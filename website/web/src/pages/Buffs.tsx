import { coins, dateTime, duration } from '../lib';
import { Badge, Card, ErrorBox, Grid, Loading, Note, Stat, Swatch, Table, Td, useApi } from '../components/ui';
import { BuffLanes, stretchColor } from '../components/EventViews';
import { NoSessions, useRangedPath } from './shared';

function diff(p: number | null) {
	if (p === null) return <span className="text-ink-3">not enough data</span>;
	const r = Math.round(p);
	if (r === 0) return <span className="text-ink-2">about the same</span>;
	return <span className={r > 0 ? 'text-good' : 'text-bad'}>{(r > 0 ? '+' : '') + r}%</span>;
}

/** Sky Mall buffs and mining events over time (app 1.21.0, mod 3.6.0+). Log and compare only. */
export default function Buffs() {
	const { data, error, reload } = useApi<any>(useRangedPath('/api/events'));
	if (error) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	if (data.sessions === 0 && data.sessionsWithoutData === 0) return <NoSessions />;
	const mall = data.groups.filter((g: any) => g.kind === 'SKY_MALL');
	const events = data.groups.filter((g: any) => g.kind === 'EVENT');
	const known = mall.filter((g: any) => g.key !== 'UNKNOWN').reduce((s: number, g: any) => s + g.wallMs, 0);
	const all = mall.reduce((s: number, g: any) => s + g.wallMs, 0);
	return (
		<div className="space-y-4">
			<Grid cols={4}>
				<Stat label="Sessions with data" value={data.sessions} sub={data.sessionsWithoutData > 0 ? `${data.sessionsWithoutData} without` : undefined} />
				<Stat label="Sky Mall known" value={all > 0 ? `${Math.round((known / all) * 100)}%` : '–'} sub="of session time" />
				<Stat label="Events seen" value={events.reduce((s: number, g: any) => s + g.stretches, 0)} />
				<Stat label="Your coins/hr" value={data.overallCoinsPerHour === null ? '–' : `${coins(data.overallCoinsPerHour)}/h`} sub="sessions with timed samples" tone="muted" />
			</Grid>

			<Card title="Sky Mall buffs" subtitle="Compared with your other known Sky Mall days">
				{mall.length === 0 ? (
					<Note>No Sky Mall days yet. They are logged from mod 3.6.0.</Note>
				) : (
					<Table head={['Buff', 'Time', 'Mining', 'Coins/hr', 'vs other buffs']}>
						{mall.map((g: any) => (
							<tr key={g.key}>
								<Td right={false}>
									<span className="flex items-center gap-1.5">
										<Swatch color={stretchColor(g)} />
										{g.label}
										{g.affectsCoins === false && <Badge>powder/goblins only</Badge>}
									</span>
								</Td>
								<Td>{duration(g.wallMs)}</Td>
								<Td>{duration(g.activeMs)}</Td>
								<Td>{g.coinsPerHour === null ? '–' : `${coins(g.coinsPerHour)}/h`}</Td>
								<Td>{g.key === 'UNKNOWN' ? <span className="text-ink-3">–</span> : diff(g.differencePercent)}</Td>
							</tr>
						))}
					</Table>
				)}
			</Card>

			<Card title="Mining events" subtitle="Compared with the rest of the same sessions">
				{events.length === 0 ? (
					<Note>No mining events seen yet.</Note>
				) : (
					<Table head={['Event', 'Times', 'Time', 'Mining', 'Coins/hr', 'Without', 'Difference']}>
						{events.map((g: any) => (
							<tr key={g.key}>
								<Td right={false}>
									<span className="flex items-center gap-1.5">
										<Swatch color={stretchColor(g)} />
										{g.label}
									</span>
								</Td>
								<Td>{g.stretches}</Td>
								<Td>{duration(g.wallMs)}</Td>
								<Td>{duration(g.activeMs)}</Td>
								<Td>{g.coinsPerHour === null ? '–' : `${coins(g.coinsPerHour)}/h`}</Td>
								<Td>{g.baselineCoinsPerHour === null ? '–' : `${coins(g.baselineCoinsPerHour)}/h`}</Td>
								<Td>{diff(g.differencePercent)}</Td>
							</tr>
						))}
					</Table>
				)}
			</Card>

			<Card title="Recent sessions" subtitle="What you had during each one">
				<div className="space-y-4">
					{data.recent.map((s: any) => (
						<div key={s.uuid}>
							<div className="mb-1 flex items-center justify-between text-xs">
								<a className="font-medium text-accent hover:underline" href={`#/sessions/${s.uuid}`}>
									{dateTime(s.startedAt)}
								</a>
								<span className="text-ink-3">{duration(s.activeMs)} mining</span>
							</div>
							<BuffLanes stretches={s.stretches} compact />
						</div>
					))}
					{data.recent.length === 0 && <div className="text-xs text-ink-3">No sessions with buff or event data in this range.</div>}
				</div>
			</Card>

			<Note>
				{data.notes.map((n: string) => (
					<div key={n}>{n}</div>
				))}
			</Note>
		</div>
	);
}
