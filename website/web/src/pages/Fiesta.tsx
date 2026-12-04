import { useState, type ReactNode } from 'react';
import { useApp } from '../App';
import { coins, count, dateTime, duration, pct, SERIES } from '../lib';
import { Badge, Card, ErrorBox, Grid, Loading, Note, Select, Stat, Table, Td, useApi } from '../components/ui';
import { RankBars, ShareChart } from '../components/charts';
import { useRangedPath } from './shared';

const COLORS = { baseline: '#6b6a64', fiesta: SERIES[3], flask: SERIES[4] };
const CONF_TONE: Record<string, 'good' | 'accent' | 'warn' | 'bad'> = { HIGH: 'good', MEDIUM: 'accent', LOW: 'warn', INSUFFICIENT: 'bad' };
const STATUS_LABEL: Record<string, string> = { CONFIRMED_FIESTA: 'Whole session', PARTIAL_FIESTA: 'Partly', NOT_FIESTA: 'No Fiesta', UNKNOWN: 'Unknown' };
const est = (n: number | null | undefined) => (n === null || n === undefined ? '–' : `~${coins(n)}`);
const dur = (ms: number | null | undefined) => (ms === null || ms === undefined ? '–' : duration(ms));
const perHour = (n: number | null | undefined) => (n === null || n === undefined ? '–' : `~${coins(n)}/h`);

function useSort<T>(rows: T[], initial: keyof T) {
	const [key, setKey] = useState<keyof T>(initial);
	const [desc, setDesc] = useState(true);
	const sorted = [...rows].sort((a, b) => {
		const x = (a[key] as unknown as number) ?? -Infinity, y = (b[key] as unknown as number) ?? -Infinity;
		return desc ? (y > x ? 1 : y < x ? -1 : 0) : x > y ? 1 : x < y ? -1 : 0;
	});
	const head = (label: string, k: keyof T): ReactNode => (
		<button
			className="hover:text-ink"
			onClick={() => {
				if (k === key) setDesc(!desc);
				else {
					setKey(k);
					setDesc(true);
				}
			}}
		>
			{label}
			{k === key ? (desc ? ' ↓' : ' ↑') : ''}
		</button>
	);
	return { sorted, head };
}

function SessionBreakdown({ uuid }: { uuid: string }) {
	const { data, error } = useApi<any>(`/api/fiesta/sessions/${uuid}`, uuid);
	if (error) return <ErrorBox message={error} />;
	if (!data) return <Loading />;
	if (!data.available) return <Note>{data.reason}</Note>;
	return (
		<div className="space-y-3 py-2">
			<Grid cols={4}>
				<Stat label="Actual profit in Fiesta" value={coins(data.actualCoins)} sub="recorded" />
				<Stat label="Normal (no bonuses)" value={est(data.baselineCoins)} sub="estimate" tone="muted" />
				<Stat label="Fiesta bonus" value={est(data.fiestaBonusCoins)} sub="estimate" />
				<Stat label="Flask bonus" value={data.flaskMs > 0 ? est(data.flaskBonusCoins) : 'No flask'} sub={data.flaskMs <= 0 ? undefined : data.flaskNetCoins === null ? 'estimate, net unavailable' : `net ~${coins(data.flaskNetCoins)} after cost`} tone={data.flaskMs > 0 ? undefined : 'muted'} />
			</Grid>
			{data.notes.length > 0 && (
				<Note tone="warn">
					{data.notes.map((n: string) => (
						<div key={n}>{n}</div>
					))}
				</Note>
			)}
			<Table head={['Stretch', 'Fiesta', 'Flask', 'Mayor / Minister', 'Mining Fortune', 'Items', 'Coins']}>
				{data.intervals.map((iv: any) => (
					<tr key={iv.start}>
						<Td right={false}>
							{dateTime(iv.start)} · {duration(iv.end - iv.start)}
						</Td>
						<Td>{iv.state === 'FIESTA' ? <Badge tone="good">Fiesta{iv.confirmedBy === 'user' ? ' (by hand)' : ''}</Badge> : iv.state === 'UNKNOWN' ? <Badge tone="warn">Unknown</Badge> : <Badge>No</Badge>}</Td>
						<Td>{iv.flask ? `On (${iv.flaskSource})` : 'Off'}</Td>
						<Td>
							{iv.mayor ?? '?'} / {iv.minister ?? '?'}
						</Td>
						<Td>{iv.fortuneMax === null ? '–' : iv.fortuneMin === iv.fortuneMax ? count(iv.fortuneMax) : `${count(iv.fortuneMin)}–${count(iv.fortuneMax)}`}</Td>
						<Td>{count(iv.units)}</Td>
						<Td>{coins(iv.coins)}</Td>
					</tr>
				))}
			</Table>
		</div>
	);
}

export default function Fiesta() {
	const { dataVersion, meta, chartStyle, setChartStyle } = useApp();
	const [flask, setFlask] = useState('');
	const [confidence, setConfidence] = useState('');
	const [material, setMaterial] = useState('');
	const [open, setOpen] = useState<string | null>(null);
	const { data, error, reload } = useApi<any>(
		useRangedPath('/api/fiesta', { flask: flask || undefined, confidence: confidence || undefined, material: material || undefined }),
		dataVersion,
	);
	const sessions = useSort<any>(data?.sessions ?? [], 'startedAt');
	const mats = useSort<any>(data?.materials ?? [], 'bonusCoins');

	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	if (!data.enabled) return <Note>The Mining Fiesta Profit Analyzer is off. Turn it on under Settings &amp; Data.</Note>;

	const filters = (
		<div className="flex flex-wrap items-center gap-3">
			<Select label="Flask" value={flask} onChange={setFlask}>
				<option value="">All sessions</option>
				<option value="with">With a flask</option>
				<option value="without">Without a flask</option>
			</Select>
			<Select label="Confidence" value={confidence} onChange={setConfidence}>
				<option value="">Any</option>
				<option value="HIGH">High</option>
				<option value="MEDIUM">Medium</option>
				<option value="LOW">Low</option>
				<option value="INSUFFICIENT">Insufficient</option>
			</Select>
			<Select label="Material" value={material} onChange={setMaterial}>
				<option value="">All materials</option>
				{(meta?.materials ?? []).map((m: any) => (
					<option key={m.key ?? m} value={m.key ?? m}>
						{m.label ?? m}
					</option>
				))}
			</Select>
		</div>
	);
	const method = (
		<Note>
			All bonus numbers are <b>estimates</b>, not guaranteed profit. {data.method} (method v{data.methodVersion})
		</Note>
	);

	if (data.sessions.length === 0)
		return (
			<div className="space-y-4">
				{filters}
				<Note tone="warn">
					No Mining Fiesta sessions in this range.
					{data.sessionsOutsideFiesta > 0 && ` ${data.sessionsOutsideFiesta} session(s) were outside a Fiesta.`}
					{data.unknownSessions > 0 && ` ${data.unknownSessions} session(s) had an unknown Fiesta status (Cole in office but the Fiesta not confirmed; use /coaltracker fiesta confirm in game).`}
					{data.sessionsWithoutData > 0 && ` ${data.sessionsWithoutData} session(s) were saved before mod 2.10.0 and have no Fiesta data.`}
				</Note>
				{method}
			</div>
		);

	const t = data.totals;
	const f = data.flask;
	return (
		<div className="space-y-4">
			{filters}
			{method}
			<Grid cols={4}>
				<Stat label="Profit during Fiestas" value={coins(t.actualCoins)} sub={`recorded · ${data.sessions.length} session${data.sessions.length === 1 ? '' : 's'}`} />
				<Stat label="Normal profit (no bonuses)" value={est(t.baselineCoins)} sub="estimate" tone="muted" />
				<Stat label="Extra from the Fiesta" value={est(t.fiestaBonusCoins)} sub="estimate" tone="good" />
				<Stat label="Extra from flasks" value={est(t.flaskBonusCoins)} sub="estimate, before flask cost" tone="good" />
				<Stat label="Total extra" value={est(t.combinedBonusCoins)} sub={t.actualCoins > 0 ? `${pct(t.combinedBonusCoins / t.actualCoins)} of Fiesta profit` : undefined} />
				<Stat label="Fiesta time" value={duration(t.fiestaMs)} sub={t.activeFiestaMs === null ? 'active mining time unavailable' : `${duration(t.activeFiestaMs)} actively mining`} />
				<Stat label="Flask time" value={duration(t.flaskMs)} sub={t.activeFlaskMs === null ? undefined : `${duration(t.activeFlaskMs)} actively mining`} />
				<Stat label="Extra per active hour" value={perHour(t.bonusPerActiveHour)} sub={`${perHour(t.bonusPerFiestaHour)} per Fiesta hour`} />
			</Grid>

			<div className="grid gap-4 lg:grid-cols-2 [&>*]:min-w-0">
				<Card title="Where Fiesta profit came from" subtitle={`Actual profit ${coins(t.actualCoins)} (recorded); the split is estimated`}>
					<ShareChart
						slices={[
							{ key: 'baseline', label: 'Normal baseline (est.)', value: Math.max(0, t.baselineCoins), color: COLORS.baseline },
							{ key: 'fiesta', label: 'Mining Fiesta bonus (est.)', value: Math.max(0, t.fiestaBonusCoins), color: COLORS.fiesta },
							{ key: 'flask', label: 'Fiesta Flask bonus (est.)', value: Math.max(0, t.flaskBonusCoins), color: COLORS.flask },
						]}
						style={chartStyle}
						onStyle={setChartStyle}
						format={coins}
						valueName="actual profit"
					/>
				</Card>
				<Card title="Fiesta Flasks" subtitle="Flask cost is only taken from the flask bonus">
					<div className="grid grid-cols-2 gap-3">
						<Stat label="Flask time" value={duration(f.flaskMs)} sub={f.activeFlaskMs === null ? undefined : `${duration(f.activeFlaskMs)} actively mining`} />
						<Stat label="Gross flask bonus" value={est(f.grossBonusCoins)} sub={`${perHour(f.bonusPerHour)} of flask time`} />
						<Stat label="Flask cost" value={f.cost === null ? 'Not set' : coins(f.cost)} sub={f.costPerActiveHour === null ? undefined : `${coins(f.costPerActiveHour)} per active hour`} tone={f.cost === null ? 'muted' : undefined} />
						<Stat
							label="Net flask profit"
							value={f.netCoins === null ? 'Unavailable' : est(f.netCoins)}
							sub={f.roi === null ? undefined : `ROI ${pct(f.roi)}`}
							tone={f.netCoins === null ? 'muted' : f.netCoins >= 0 ? 'good' : 'warn'}
						/>
					</div>
					{(!f.priceSet || !f.hoursSet) && <p className="mt-3 text-xs text-ink-3">Set the flask price and how long a flask lasts under Settings &amp; Data to see cost, net profit and ROI.</p>}
				</Card>
			</div>

			<Card title="Fiesta sessions" subtitle="Click a session for its breakdown">
				<Table
					head={[
						sessions.head('Date', 'startedAt'),
						sessions.head('Session', 'durationMs'),
						sessions.head('In Fiesta', 'fiestaMs'),
						sessions.head('Active mining', 'activeFiestaMs'),
						sessions.head('Actual', 'actualCoins'),
						sessions.head('Baseline', 'baselineCoins'),
						sessions.head('Fiesta bonus', 'fiestaBonusCoins'),
						sessions.head('Flask bonus', 'flaskBonusCoins'),
						sessions.head('Total bonus', 'combinedBonusCoins'),
						'Confidence',
					]}
				>
					{sessions.sorted.map((s: any) => [
						<tr key={s.uuid} className="cursor-pointer hover:bg-panel-2" onClick={() => setOpen(open === s.uuid ? null : s.uuid)}>
							<Td right={false}>
								{open === s.uuid ? '▾ ' : '▸ '}
								{dateTime(s.startedAt)}
							</Td>
							<Td>{duration(s.durationMs)}</Td>
							<Td>
								{duration(s.fiestaMs)} <span className="text-[11px] text-ink-3">{STATUS_LABEL[s.status]}</span>
							</Td>
							<Td>{dur(s.activeFiestaMs)}</Td>
							<Td>{coins(s.actualCoins)}</Td>
							<Td>{est(s.baselineCoins)}</Td>
							<Td>{est(s.fiestaBonusCoins)}</Td>
							<Td>{s.flaskMs > 0 ? est(s.flaskBonusCoins) : '–'}</Td>
							<Td>{est(s.combinedBonusCoins)}</Td>
							<Td>
								<Badge tone={CONF_TONE[s.confidence]}>{s.confidence.toLowerCase()}</Badge>
							</Td>
						</tr>,
						open === s.uuid && (
							<tr key={s.uuid + '-d'}>
								<td colSpan={10} className="px-3">
									<SessionBreakdown uuid={s.uuid} />
								</td>
							</tr>
						),
					])}
				</Table>
				<p className="mt-2 text-xs text-ink-3">
					Confidence is the share of Fiesta drops collected with a fresh Mining Fortune reading on the tab list: high 95%+, medium 70%+, low below that, insufficient none.
				</p>
			</Card>

			<div className="grid gap-4 lg:grid-cols-[1fr_2fr] [&>*]:min-w-0">
				<Card title="Extra profit by material" subtitle="estimate">
					<RankBars items={data.materials.filter((m: any) => m.bonusCoins > 0).map((m: any) => ({ key: m.material, label: m.label, value: m.bonusCoins }))} format={coins} />
				</Card>
				<Card title="Material breakdown">
					<Table
						head={[
							mats.head('Material', 'label'),
							mats.head('Actual', 'actualUnits'),
							mats.head('Baseline (est.)', 'baselineUnits'),
							mats.head('Extra (est.)', 'bonusUnits'),
							mats.head('Extra coins (est.)', 'bonusCoins'),
							mats.head('Increase', 'increase'),
						]}
					>
						{mats.sorted.map((m: any) => (
							<tr key={m.material}>
								<Td right={false}>{m.label}</Td>
								<Td>{count(m.actualUnits)}</Td>
								<Td>~{count(m.baselineUnits)}</Td>
								<Td>~{count(m.bonusUnits)}</Td>
								<Td>{est(m.bonusCoins)}</Td>
								<Td>{m.increase === null ? '–' : `+${pct(m.increase)}`}</Td>
							</tr>
						))}
					</Table>
				</Card>
			</div>
		</div>
	);
}
