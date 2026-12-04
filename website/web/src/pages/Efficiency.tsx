import { useState } from 'react';
import { useApp } from '../App';
import { coins, count, dateTime, duration, pct, SERIES } from '../lib';
import { Badge, Card, ErrorBox, Grid, Loading, Note, Segmented, Select, Stat, Swatch, Table, Td, useApi } from '../components/ui';
import { ShareChart, TimeChart } from '../components/charts';
import { ACTIVITY_COLOR, ACTIVITY_LABEL, allocationSlices, frac, type Activity } from '../efficiency';
import { NoSessions, useRangedPath } from './shared';
import { AbilitySection } from '../components/AbilityViews';

type TrendKey = 'efficiencyPercent' | 'coalSharePercent' | 'activeMiningPercent' | 'blocksPerActiveMinute' | 'coinsPerBlock' | 'profitPerActiveHour' | 'travelPercent' | 'inventoryPercent' | 'avgBurstMs';
const TRENDS: { value: TrendKey; label: string }[] = [
	{ value: 'efficiencyPercent', label: 'Efficiency %' },
	{ value: 'activeMiningPercent', label: 'Uptime %' },
	{ value: 'coalSharePercent', label: 'Coal share %' },
	{ value: 'blocksPerActiveMinute', label: 'Blocks / active min' },
	{ value: 'coinsPerBlock', label: 'Coins / block' },
	{ value: 'profitPerActiveHour', label: 'Profit / active h' },
	{ value: 'travelPercent', label: 'Travel %' },
	{ value: 'inventoryPercent', label: 'Inventory %' },
	{ value: 'avgBurstMs', label: 'Avg burst' },
];
const isPercent = (k: TrendKey) => k.endsWith('Percent');
const fmtFor = (k: TrendKey): ((n: number) => string) =>
	isPercent(k) ? (n) => pct(n / 100) : k === 'profitPerActiveHour' || k === 'coinsPerBlock' ? coins : k === 'avgBurstMs' ? (n) => `${(n / 1000).toFixed(1)}s` : (n) => (Math.round(n * 10) / 10).toLocaleString('en-US');

const secs = (ms: number | null | undefined) => (ms === null || ms === undefined ? '–' : ms < 60_000 ? `${(ms / 1000).toFixed(1)}s` : duration(ms));
const num1 = (n: number | null | undefined) => (n === null || n === undefined ? '–' : (Math.round(n * 10) / 10).toLocaleString('en-US'));

function Trends({ area, method }: { area: string; method: string }) {
	const { dataVersion } = useApp();
	const [bucket, setBucket] = useState<'session' | 'day'>('session');
	const [key, setKey] = useState<TrendKey>('efficiencyPercent');
	const { data, error } = useApi<any>(useRangedPath('/api/efficiency/trend', { bucket, area: area || undefined, method: method || undefined }), dataVersion);
	const points = (data?.points ?? []).map((p: any, i: number) => ({
		...p,
		label: bucket === 'day' ? new Date(p.t).toLocaleDateString('en-US', { month: 'short', day: 'numeric' }) : `#${i + 1} ${new Date(p.t).toLocaleDateString('en-US', { month: 'short', day: 'numeric' })}`,
	}));
	return (
		<Card
			title="Trends"
			subtitle={bucket === 'day' ? 'Each point is one day (time-weighted across its sessions)' : 'Each point is one session, in order'}
			action={
				<div className="flex flex-wrap gap-2">
					<Segmented size="xs" value={bucket} onChange={setBucket} options={[{ value: 'session', label: 'Per session' }, { value: 'day', label: 'Per day' }]} />
				</div>
			}
		>
			<div className="mb-3 overflow-x-auto">
				<Segmented size="xs" value={key} onChange={setKey} options={TRENDS} />
			</div>
			{error ? <ErrorBox message={error} /> : !data ? <Loading /> : <TimeChart data={points} dataKey={key} name={TRENDS.find((t) => t.value === key)!.label} format={fmtFor(key)} kind="line" color={SERIES[2]} height={240} />}
		</Card>
	);
}

/**
 * Profit per tracked hour split into its three parts, so it is clear whether to mine longer, faster
 * or on a better route. Only exact when every session counted blocks.
 */
function Breakdown({ t }: { t: any }) {
	if (t.coinsPerBlock === null || t.blocksPerActiveMinute === null || t.activeMiningPercent === null) return null;
	const parts: [string, string, string][] = [
		['Uptime', pct(frac(t.activeMiningPercent)), 'time actually mining'],
		['Speed', `${num1(t.blocksPerActiveMinute)} blocks/min`, 'while mining'],
		['Route quality', `${coins(t.coinsPerBlock)} per block`, 'coins per block broken'],
	];
	return (
		<Card title="What makes up your profit" subtitle="Each part can be improved on its own: mine more of the time, mine faster, or pick a route with more coal">
			<div className="flex flex-wrap items-stretch gap-2 text-sm">
				{parts.map(([k, v, sub], i) => (
					<div key={k} className="flex items-center gap-2">
						{i > 0 && <span className="text-lg text-ink-3">×</span>}
						<div className="rounded-lg border border-line bg-panel-2 px-3 py-2">
							<div className="text-xs text-ink-3">{k}</div>
							<div className="tabular font-semibold">{v}</div>
							<div className="text-[11px] text-ink-3">{sub}</div>
						</div>
					</div>
				))}
				<div className="flex items-center gap-2">
					<span className="text-lg text-ink-3">=</span>
					<div className="rounded-lg border border-good/40 bg-good/10 px-3 py-2">
						<div className="text-xs text-ink-3">Profit per tracked hour</div>
						<div className="tabular font-semibold">{coins(t.profitPerTotalHour)}</div>
						<div className="text-[11px] text-ink-3">coins before expenses</div>
					</div>
				</div>
			</div>
			{t.coinsWithoutBlocks > 0 && (
				<div className="mt-2 text-[11px] text-ink-3">{coins(t.coinsWithoutBlocks)} coins came from sessions that counted no blocks, so the three parts multiply to a little less than the total.</div>
			)}
		</Card>
	);
}

export default function Efficiency() {
	const { dataVersion, meta, chartStyle, setChartStyle, method } = useApp();
	const [area, setArea] = useState('');
	const { data, error, reload } = useApi<any>(useRangedPath('/api/efficiency', { area: area || undefined }), dataVersion);

	const filters = (
		<div className="flex flex-wrap items-center gap-3">
			<Select label="Area" value={area} onChange={setArea}>
				<option value="">All areas</option>
				{(meta?.areas ?? []).map((a: string) => (
					<option key={a} value={a}>
						{a}
					</option>
				))}
			</Select>
		</div>
	);

	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	const t = data.totals;
	if (data.sessions === 0)
		return (
			<div className="space-y-4">
				{filters}
				{data.sessionsWithoutData > 0 ? (
					<Note tone="warn">
						The {data.sessionsWithoutData} session(s) in this range were saved before mod 2.9.0, so they have no efficiency data. Mine a session with 2.9.0 or newer and it shows up here.
					</Note>
				) : (
					<NoSessions />
				)}
			</div>
		);

	const oc = data.opportunityCost;
	const ocRows = Object.entries(oc.byActivity as Record<string, number>).filter(([, v]) => v > 0);
	const coverage = frac(t.coveragePercent);

	return (
		<div className="space-y-4">
			{filters}
			<Grid cols={4}>
				<Stat
					label="Efficiency"
					value={pct(frac(t.efficiencyPercent))}
					sub={t.efficiencyPercent === null ? 'needs sessions from mod 2.16.0 (or Coal sessions from 2.13.0)' : "time spent breaking each session's method blocks"}
					tone={t.efficiencyPercent === null ? 'muted' : 'good'}
				/>
				<Stat label="Uptime" value={pct(frac(t.activeMiningPercent))} sub={`${duration(t.ms.ACTIVE_MINING)} of ${duration(t.totalMs)} tracked spent breaking blocks`} />
				<Stat label="Coal share" value={pct(frac(t.coalSharePercent))} sub="of counted blocks were coal ore" tone={t.coalSharePercent === null ? 'muted' : undefined} />
				<Stat label="Blocks per active minute" value={num1(t.blocksPerActiveMinute)} sub={`${num1(t.blocksPerTotalMinute)} per tracked minute`} />
				<Stat label="Profit per active hour" value={coins(t.profitPerActiveHour)} sub="only counting time spent mining" />
				<Stat label="Profit per tracked hour" value={coins(t.profitPerTotalHour)} sub="all tracked time, coins before expenses" />
				<Stat label="Tracked time" value={duration(t.totalMs)} sub={`${data.sessions} session${data.sessions === 1 ? '' : 's'}, ${pct(coverage)} classified`} />
				<Stat label="Coins per block" value={coins(t.coinsPerBlock)} sub="route quality, Hard Stone included" />
			</Grid>

			{t.efficiencyPercent !== null && t.efficiencyTrackedMs < t.totalMs && (
				<Note>
					Efficiency % covers {duration(t.efficiencyTrackedMs)} of the {duration(t.totalMs)} tracked. Mod 2.16.0 and newer time every block type. Older Coal sessions use an estimate (uptime × coal share), and other older sessions are left out.
				</Note>
			)}
			<Breakdown t={t} />

			<div className="grid gap-4 lg:grid-cols-2 [&>*]:min-w-0">
				<Card title="Where the time went" subtitle={`${duration(t.totalMs)} tracked in ${data.sessions} session${data.sessions === 1 ? '' : 's'}${t.awayMs > 0 ? `, ${duration(t.awayMs)} paused left out` : ''} · ${pct(coverage)} classified`}>
					<ShareChart slices={allocationSlices(data.allocation)} style={chartStyle} onStyle={setChartStyle} format={duration} valueName="time" />
				</Card>

				<Card
					title={
						<span className="flex items-center gap-2">
							Cost of not mining <Badge tone="warn">Estimate</Badge>
						</span>
					}
					subtitle="What the non-mining time might have earned"
				>
					{oc.sessionsUsed === 0 ? (
						<div className="py-6 text-center text-xs text-ink-3">No session has 5+ minutes of active mining with coins yet, so there is nothing to base this on.</div>
					) : (
						<>
							<div className="mb-3 text-2xl font-semibold tabular">≈ {coins(oc.total)}</div>
							<table className="tabular w-full text-sm">
								<thead>
									<tr className="text-left text-xs text-ink-3">
										<th className="py-1.5 font-medium">Activity</th>
										<th className="py-1.5 text-right font-medium">Time</th>
										<th className="py-1.5 text-right font-medium">Estimate</th>
									</tr>
								</thead>
								<tbody className="divide-y divide-line">
									{ocRows.map(([a, v]) => (
										<tr key={a}>
											<td className="py-1.5">
												<span className="flex items-center gap-2">
													<Swatch color={ACTIVITY_COLOR[a as Activity]} />
													{ACTIVITY_LABEL[a as Activity]}
												</span>
											</td>
											<td className="py-1.5 text-right">{duration(t.ms[a])}</td>
											<td className="py-1.5 text-right">≈ {coins(v)}</td>
										</tr>
									))}
								</tbody>
							</table>
						</>
					)}
					<div className="mt-3">
						<Note>
							{oc.assumption} Based on {oc.sessionsUsed} session(s){oc.sessionsSkipped ? `, ${oc.sessionsSkipped} left out` : ''}. Some of this time can never be mined (traveling to a vein, emptying the inventory), so treat it as an upper bound.
						</Note>
					</div>
				</Card>
			</div>

			<Trends area={area} method={method} />

			<AbilitySection area={area} />

			<div className="grid gap-4 lg:grid-cols-2 [&>*]:min-w-0">
				<Card title="Mining bursts" subtitle="Unbroken runs of 2+ blocks with under 5 seconds between breaks">
					<dl className="grid grid-cols-2 gap-x-4 gap-y-3 text-sm sm:grid-cols-3">
						{[
							['Bursts', count(t.burstCount)],
							['Average length', secs(t.avgBurstMs)],
							['Longest', secs(t.longestBurstMs)],
							['Gap between bursts', secs(t.avgGapBetweenBurstsMs)],
							['Blocks / min in a burst', num1(t.avgBurstBlocksPerMinute)],
							['Time between breaks', secs(t.avgBreakIntervalMs)],
						].map(([k, v]) => (
							<div key={k}>
								<dt className="text-xs text-ink-3">{k}</dt>
								<dd className="tabular font-medium">{v}</dd>
							</div>
						))}
					</dl>
				</Card>
				<Card title="Moving and menus">
					<dl className="grid grid-cols-2 gap-x-4 gap-y-3 text-sm sm:grid-cols-3">
						{[
							['Travel', pct(frac(t.travelPercent))],
							['Distance', t.travelDistance ? `${count(Math.round(t.travelDistance))} blocks` : '–'],
							['Travel speed', t.travelSpeed === null || t.travelSpeed === undefined ? '–' : `${num1(t.travelSpeed)} blocks/s`],
							['Inventory', pct(frac(t.inventoryPercent))],
							['Inventory opens', count(t.inventoryOpens)],
							['Per open', t.inventoryOpens ? secs(t.ms.INVENTORY_MANAGEMENT / t.inventoryOpens) : '–'],
						].map(([k, v]) => (
							<div key={k}>
								<dt className="text-xs text-ink-3">{k}</dt>
								<dd className="tabular font-medium">{v}</dd>
							</div>
						))}
					</dl>
				</Card>
			</div>

			<Card title="Sessions" subtitle="Newest first. Click one to see its timeline.">
				<Table head={['Started', 'Tracked', 'Efficiency %', 'Uptime %', 'Coal %', 'Travel %', 'Inventory %', 'Not mining %', 'Blocks / active min', 'Coins / block', 'Profit / active h', 'Profit / tracked h', 'Area']}>
					{data.perSession.map((s: any) => (
						<tr key={s.uuid} className="cursor-pointer hover:bg-panel-2" onClick={() => (window.location.hash = `#/sessions/${s.uuid}`)}>
							<Td right={false}>
								<a href={`#/sessions/${s.uuid}`} className="text-ink hover:text-accent">
									{dateTime(s.startedAt)}
								</a>
							</Td>
							<Td>{duration(s.totalMs)}</Td>
							<Td>{pct(frac(s.efficiencyPercent))}</Td>
							<Td>{pct(frac(s.activeMiningPercent))}</Td>
							<Td>{pct(frac(s.coalSharePercent))}</Td>
							<Td>{pct(frac(s.travelPercent))}</Td>
							<Td>{pct(frac(s.inventoryPercent))}</Td>
							<Td>{pct(frac(s.downtimePercent))}</Td>
							<Td>{num1(s.blocksPerActiveMinute)}</Td>
							<Td>{coins(s.coinsPerBlock)}</Td>
							<Td>{coins(s.profitPerActiveHour)}</Td>
							<Td>{coins(s.profitPerTotalHour)}</Td>
							<Td className="text-ink-2">{s.area ?? '–'}</Td>
						</tr>
					))}
				</Table>
			</Card>

			{data.notes.map((n: string) => (
				<Note key={n} tone={n.includes('no efficiency data') ? 'warn' : 'info'}>
					{n}
				</Note>
			))}
		</div>
	);
}
