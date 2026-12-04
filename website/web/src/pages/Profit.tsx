import { useState } from 'react';
import { useApp } from '../App';
import { coins, count, dateTime, duration, pct, SERIES } from '../lib';
import { Card, ErrorBox, Grid, Loading, Note, Segmented, Stat, Table, Td, useApi } from '../components/ui';
import { RankBars, TimeChart } from '../components/charts';
import { NoSessions, ShareCard, useRangedPath } from './shared';

function GroupTable({ groups }: { groups: any[] }) {
	return (
		<Table head={['Name', 'Sessions', 'Mining time', 'Profit', 'Profit / h']}>
			{groups.map((g) => (
				<tr key={g.name}>
					<Td right={false}>{g.name}</Td>
					<Td>{g.sessions}</Td>
					<Td>{duration(g.activeMs)}</Td>
					<Td>{coins(g.profit)}</Td>
					<Td>{coins(g.profitPerHour)}</Td>
				</tr>
			))}
		</Table>
	);
}

export default function Profit() {
	const { dataVersion } = useApp();
	const { data, error, reload } = useApi<any>(useRangedPath('/api/profit'), dataVersion);
	const [view, setView] = useState<'total' | 'rate'>('total');
	const [focus, setFocus] = useState<string | null>(null);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	const t = data.totals;
	if (t.sessions === 0) return <NoSessions />;
	const focused = data.byMaterial.find((m: any) => m.material === focus) ?? null;
	return (
		<div className="space-y-4">
			<Grid cols={4}>
				<Stat label="Profit" value={coins(t.profit)} sub={t.expenses > 0 ? `after ${coins(t.expenses)} expenses` : 'no expenses entered'} />
				<Stat label="Per hour" value={coins(t.profitPerHour)} />
				<Stat label="Per session" value={coins(data.averagePerSession)} />
				<Stat label="Sessions" value={t.sessions} sub={duration(t.activeMs) + ' mining'} />
			</Grid>
			<div className="grid gap-4 md:grid-cols-2">
				<Card title="Best session" subtitle="Highest total profit">
					{data.best && (
						<a href={`#/sessions/${data.best.uuid}`} className="block hover:text-accent">
							<div className="tabular text-2xl font-semibold">{coins(data.best.profit)}</div>
							<div className="text-xs text-ink-3">
								{dateTime(data.best.startedAt)} · {duration(data.best.activeMs)} · {coins(data.best.profitPerHour)}/h
							</div>
						</a>
					)}
				</Card>
				<Card title="Lowest session" subtitle="Lowest total profit">
					{data.worst ? (
						<a href={`#/sessions/${data.worst.uuid}`} className="block hover:text-accent">
							<div className="tabular text-2xl font-semibold">{coins(data.worst.profit)}</div>
							<div className="text-xs text-ink-3">
								{dateTime(data.worst.startedAt)} · {duration(data.worst.activeMs)} · {coins(data.worst.profitPerHour)}/h
							</div>
						</a>
					) : (
						<div className="text-xs text-ink-3">Needs at least two sessions</div>
					)}
				</Card>
			</div>
			<Card title="Profit over time" subtitle={`Per ${data.series.bucket}`} action={<Segmented value={view} onChange={setView} options={[{ value: 'total', label: 'Total' }, { value: 'rate', label: 'Per hour' }]} />}>
				<TimeChart data={data.series.points} dataKey={view === 'total' ? 'profit' : 'profitPerHour'} name={view === 'total' ? 'Profit' : 'Profit / h'} format={coins} kind={view === 'total' ? 'area' : 'line'} color={view === 'total' ? SERIES[0] : SERIES[2]} height={240} />
			</Card>
			<div className="grid gap-4 lg:grid-cols-2">
				<ShareCard title="Profit by drop" items={data.byMaterial.map((m: any) => ({ key: m.material, label: m.label, value: m.coins }))} valueName="profit" />
				<Card title="Every drop" subtitle="Click a drop for its details">
					<RankBars items={data.byMaterial.map((m: any) => ({ key: m.material, label: m.label, value: m.coins, sub: `${count(m.units)} items` }))} format={coins} />
					<div className="mt-3 flex flex-wrap gap-1.5">
						{data.byMaterial.map((m: any) => (
							<button key={m.material} onClick={() => setFocus(m.material === focus ? null : m.material)} className={`rounded-md border px-2 py-0.5 text-[11px] ${focus === m.material ? 'border-accent text-ink' : 'border-line text-ink-3 hover:text-ink'}`}>
								{m.label}
							</button>
						))}
					</div>
				</Card>
			</div>
			{focused && (
				<Card title={`${focused.label}: value breakdown`} subtitle="Stored value is what the mod recorded at the time of collection">
					<Grid cols={4}>
						<Stat label="Stored market value" value={coins(focused.coins)} sub={`${coins(focused.avgPricePerUnit)} per item on average`} />
						<Stat label="NPC value" value={focused.npcValue === null ? 'Not saved' : coins(focused.npcValue)} sub={focused.npcValue === null ? 'only sessions from mod 2.6.0 save it' : `covers ${pct(focused.npcCoverage)} of these items`} tone={focused.npcValue === null ? 'muted' : undefined} />
						<Stat label="Actual sale value" value="Not recorded" sub="the mod does not see sales" tone="muted" />
						<Stat label="Items" value={count(focused.units)} sub={`${focused.sessions} sessions`} />
					</Grid>
				</Card>
			)}
			<div className="grid gap-4 lg:grid-cols-2">
				<Card title="By mining method">
					<GroupTable groups={data.byMethod} />
				</Card>
				<Card title="By area" subtitle="A session counts toward the area mined longest">
					<GroupTable groups={data.byArea} />
				</Card>
			</div>
			<Note>
				{data.valuation.basis} {data.valuation.sessionsWithoutPriceSnapshot > 0 && `${data.valuation.sessionsWithoutPriceSnapshot} older session(s) saved no per-item price or NPC value, so only their stored total is shown.`} {data.valuation.actualSales}
			</Note>
		</div>
	);
}
