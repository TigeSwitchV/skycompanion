import { useState } from 'react';
import { useApp } from '../App';
import { coins, count, duration, SERIES } from '../lib';
import { Card, ErrorBox, Grid, Loading, Note, Segmented, Stat, useApi } from '../components/ui';
import { TimeChart } from '../components/charts';
import { NoSessions, SessionTable, ShareCard, useLabels, useRangedPath } from './shared';

type Metric = 'profit' | 'activeHours' | 'units' | 'profitPerHour';
const METRICS: { value: Metric; label: string }[] = [
	{ value: 'profit', label: 'Profit' },
	{ value: 'profitPerHour', label: 'Profit / h' },
	{ value: 'activeHours', label: 'Mining time' },
	{ value: 'units', label: 'Items' },
];

export default function Overview() {
	const { dataVersion } = useApp();
	const labels = useLabels();
	const { data, error, loading, reload } = useApi<any>(useRangedPath('/api/overview'), dataVersion);
	const [metric, setMetric] = useState<Metric>('profit');
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	const t = data.totals;
	if (t.sessions === 0) return <NoSessions />;
	const fmt = metric === 'activeHours' ? (n: number) => n.toFixed(1) + 'h' : metric === 'units' ? count : coins;
	const color = { profit: SERIES[0], profitPerHour: SERIES[2], activeHours: SERIES[6], units: SERIES[1] }[metric];
	return (
		<div className={`space-y-4 ${loading ? 'opacity-80' : ''}`}>
			<Grid cols={4}>
				<Stat label="Total profit" value={coins(t.profit)} sub={t.expenses > 0 ? `${coins(t.coins)} earned, ${coins(t.expenses)} spent` : 'market value at collection'} />
				<Stat label="Profit per hour" value={coins(t.profitPerHour)} sub="over all mining time" />
				<Stat label="Mining time" value={duration(t.activeMs)} sub={`${t.sessions} session${t.sessions === 1 ? '' : 's'}`} />
				<Stat label="Items collected" value={count(t.units)} sub={t.unresolvedStash > 0 ? `+${count(t.unresolvedStash)} unresolved stash items` : 'base-item equivalent'} tone={t.unresolvedStash > 0 ? 'warn' : undefined} />
				<Stat label="Best profit / h" value={coins(data.bestProfitPerHour?.profitPerHour)} sub={data.bestProfitPerHour ? <a className="hover:text-accent" href={`#/sessions/${data.bestProfitPerHour.uuid}`}>{new Date(data.bestProfitPerHour.startedAt).toLocaleDateString()} →</a> : 'needs a 5+ minute session'} />
				<Stat label="Blocks mined" value={t.blocksMined > 0 ? count(t.blocksMined) : '–'} sub={t.sessionsWithoutBlocks > 0 ? `${t.sessionsWithoutBlocks} session(s) without a count` : `${count(t.blocksPerHour)} per hour`} tone={t.blocksMined > 0 ? undefined : 'muted'} />
				<Stat label="Mining XP" value="Not tracked" sub="Mining 60 shows no XP" tone="muted" />
				<Stat label="Sessions" value={t.sessions} sub={t.incompleteSessions > 0 ? `${t.incompleteSessions} interrupted or running` : 'all completed'} tone={t.incompleteSessions > 0 ? 'warn' : undefined} />
			</Grid>

			<Card title="Over time" subtitle={`Per ${data.series.bucket}`} action={<Segmented value={metric} onChange={setMetric} options={METRICS} />}>
				<TimeChart data={data.series.points} dataKey={metric} name={METRICS.find((m) => m.value === metric)!.label} format={fmt} color={color} kind={metric === 'profitPerHour' ? 'line' : metric === 'activeHours' ? 'bar' : 'area'} height={260} />
			</Card>

			<div className="grid gap-4 lg:grid-cols-2">
				<ShareCard title="Profit by drop" items={data.topMaterials.map((m: any) => ({ key: m.material, label: m.label, value: m.coins }))} valueName="profit" />
				<ShareCard title="Most collected" subtitle="Base-item equivalent (compacted items converted)" items={data.topMaterials.map((m: any) => ({ key: m.material, label: m.label, value: m.units }))} format={count} valueName="items" />
			</div>

			<Card title="Recent sessions" action={<a href="#/sessions" className="text-xs text-accent hover:underline">All sessions →</a>}>
				<SessionTable sessions={data.recent} labels={labels} />
			</Card>
			{t.oddSessions > 0 && <Note>{count(t.oddSessions)} odd session{t.oddSessions === 1 ? ' is' : 's are'} counted in the totals but left out of the per-hour rates and records. They are marked ! in Sessions.</Note>}
			{t.unresolvedStash > 0 && <Note tone="warn">{count(t.unresolvedStash)} Material Stash items in this range were never read from the View Stash menu, so they have no material and are not in the totals above. Opening /viewstash material during a session resolves them.</Note>}
		</div>
	);
}
