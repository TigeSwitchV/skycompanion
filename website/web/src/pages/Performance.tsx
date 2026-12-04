import { useState } from 'react';
import { useApp } from '../App';
import { coins, count, duration, pct, SERIES } from '../lib';
import { Card, ErrorBox, Grid, Loading, Note, Segmented, Stat, Table, Td, useApi } from '../components/ui';
import { TimeChart } from '../components/charts';
import { NoSessions, SessionTable, useLabels, useRangedPath } from './shared';

type M = 'profitPerHour' | 'unitsPerHour' | 'blocksPerHour' | 'uptime';
const OPTS: { value: M; label: string }[] = [
	{ value: 'profitPerHour', label: 'Profit / h' },
	{ value: 'unitsPerHour', label: 'Items / h' },
	{ value: 'blocksPerHour', label: 'Blocks / h' },
	{ value: 'uptime', label: 'Uptime' },
];

function Groups({ groups }: { groups: any[] }) {
	return (
		<Table head={['Name', 'Sessions', 'Mining time', 'Profit / h', 'Items / h', 'Blocks / h']}>
			{groups.map((g) => (
				<tr key={g.name}>
					<Td right={false}>{g.name}</Td>
					<Td>{g.sessions}</Td>
					<Td>{duration(g.activeMs)}</Td>
					<Td>{coins(g.profitPerHour)}</Td>
					<Td>{count(g.unitsPerHour)}</Td>
					<Td>{g.blocksPerHour === null ? '–' : count(g.blocksPerHour)}</Td>
				</tr>
			))}
		</Table>
	);
}

export default function Performance() {
	const { dataVersion } = useApp();
	const labels = useLabels();
	const { data, error, reload } = useApi<any>(useRangedPath('/api/performance'), dataVersion);
	const [m, setM] = useState<M>('profitPerHour');
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	const t = data.totals;
	if (t.sessions === 0) return <NoSessions />;
	const points = data.trend.map((p: any, i: number) => ({ ...p, label: `#${i + 1} ${new Date(p.t).toLocaleDateString('en-US', { month: 'short', day: 'numeric' })}` }));
	const fmt = m === 'profitPerHour' ? coins : m === 'uptime' ? pct : count;
	return (
		<div className="space-y-4">
			<Grid cols={4}>
				<Stat label="Profit per hour" value={coins(t.profitPerHour)} />
				<Stat label="Items per hour" value={count(t.unitsPerHour)} />
				<Stat label="Blocks per hour" value={t.blocksPerHour === null ? '–' : count(t.blocksPerHour)} sub={t.sessionsWithoutBlocks ? `from ${t.sessions - t.sessionsWithoutBlocks} of ${t.sessions} sessions` : undefined} tone={t.blocksPerHour === null ? 'muted' : undefined} />
				<Stat label="Average session" value={duration(data.averageActiveMs)} sub={`${pct(data.uptime)} of session time spent mining`} />
			</Grid>
			<Card title="Session by session" subtitle={`Each point is one session of ${data.minRateMinutes}+ minutes, in order`} action={<Segmented value={m} onChange={setM} options={OPTS} />}>
				{points.length ? <TimeChart data={points} dataKey={m} name={OPTS.find((o) => o.value === m)!.label} format={fmt} kind="line" color={SERIES[2]} height={260} /> : <div className="py-10 text-center text-xs text-ink-3">No session is long enough yet</div>}
			</Card>
			<Card title="Best sessions" subtitle="Highest profit per hour">
				<SessionTable sessions={data.best} labels={labels} />
			</Card>
			<div className="grid gap-4 lg:grid-cols-2">
				<Card title="By area">
					<Groups groups={data.byArea} />
				</Card>
				<Card title="By mining method">
					<Groups groups={data.byMethod} />
				</Card>
			</div>
			{data.excludedShortSessions > 0 && <Note>{data.excludedShortSessions} session(s) shorter than {data.minRateMinutes} minutes of mining are left out of per-session rates and rankings, so a very short session cannot distort them. They still count in every total.</Note>}
			{data.notes.map((n: string) => (
				<Note key={n}>{n}</Note>
			))}
		</div>
	);
}
