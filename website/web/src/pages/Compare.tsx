import { useEffect, useState } from 'react';
import { useApp } from '../App';
import { coins, count, dateTime, duration, pct, qs, resolveRange } from '../lib';
import { frac } from '../efficiency';
import { Card, ErrorBox, Loading, Segmented, Select, Table, Td, useApi } from '../components/ui';

type Mode = 'ranges' | 'sessions' | 'area' | 'method' | 'material';

function Delta({ a, b, money = false, lowerIsBetter = false }: { a: number | null; b: number | null; money?: boolean; lowerIsBetter?: boolean }) {
	if (a === null || b === null || a === 0) return <span className="text-ink-3">–</span>;
	const d = (b - a) / Math.abs(a);
	const up = d >= 0;
	const good = lowerIsBetter ? !up : up;
	return (
		<span className={`tabular text-xs ${good ? 'text-good' : 'text-bad'}`} title={money ? coins(b - a) : count(b - a)}>
			{up ? '▲' : '▼'} {Math.abs(d * 100).toFixed(0)}%
		</span>
	);
}

const EFF_ROWS: [string, string, (m: any) => number | null, (n: number | null) => string, boolean, boolean?][] = [
	['Tracked time', 'totalMs', (m) => m.totalMs, duration, false],
	['Efficiency', 'eff', (m) => m.efficiencyPercent, (n) => pct(frac(n)), false],
	['Uptime', 'active', (m) => m.activeMiningPercent, (n) => pct(frac(n)), false],
	['Coal share', 'coal', (m) => m.coalSharePercent, (n) => pct(frac(n)), false],
	['Travel', 'travel', (m) => m.travelPercent, (n) => pct(frac(n)), false, true],
	['Inventory', 'inv', (m) => m.inventoryPercent, (n) => pct(frac(n)), false, true],
	['Blocks / active minute', 'bpm', (m) => m.blocksPerActiveMinute, (n) => (n === null ? '–' : (Math.round(n * 10) / 10).toString()), false],
	['Coins / block (route)', 'cpb', (m) => m.coinsPerBlock, coins, true],
	['Profit / active hour', 'ppah', (m) => m.profitPerActiveHour, coins, true],
	['Profit / tracked hour', 'ppth', (m) => m.profitPerTotalHour, coins, true],
	['Average burst', 'burst', (m) => m.avgBurstMs, (n) => (n === null ? '–' : `${(n / 1000).toFixed(1)}s`), false],
];

/** Efficiency rows for two sides. A side without efficiency data shows a dash, never zero. */
function EfficiencyCompare({ a, b, note }: { a: any | null; b: any | null; note?: string }) {
	const usable = (m: any | null) => (m && m.totalMs > 0 ? m : null);
	const ma = usable(a), mb = usable(b);
	return (
		<>
			<h3 className="mt-5 mb-2 text-xs font-semibold text-ink-2">Efficiency</h3>
			{!ma && !mb ? (
				<div className="text-xs text-ink-3">No efficiency data on either side (only sessions saved by mod 2.9.0 or newer have it).</div>
			) : (
				<Table head={['', 'A', 'B', 'B vs A']}>
					{EFF_ROWS.map(([label, key, get, f, money, lower]) => {
						const va = ma ? get(ma) : null, vb = mb ? get(mb) : null;
						return (
							<tr key={key}>
								<Td right={false} className="text-ink-2">
									{label}
								</Td>
								<Td>{ma ? f(va) : '–'}</Td>
								<Td>{mb ? f(vb) : '–'}</Td>
								<Td>
									<Delta a={va} b={vb} money={money} lowerIsBetter={lower} />
								</Td>
							</tr>
						);
					})}
				</Table>
			)}
			{note && <div className="mt-2 text-[11px] text-ink-3">{note}</div>}
		</>
	);
}

function weekBounds(offsetWeeks: number) {
	const now = new Date();
	now.setHours(0, 0, 0, 0);
	const dow = (now.getDay() + 6) % 7;
	const start = new Date(now);
	start.setDate(now.getDate() - dow - offsetWeeks * 7);
	const end = new Date(start);
	end.setDate(start.getDate() + 7);
	return { from: start.getTime(), to: end.getTime() };
}

const PRESETS: Record<string, { label: string; a: () => { from?: number; to?: number }; b: () => { from?: number; to?: number } }> = {
	week: { label: 'This week vs last week', a: () => weekBounds(1), b: () => weekBounds(0) },
	last7: {
		label: 'Last 7 days vs the 7 before',
		a: () => {
			const r = resolveRange('7d');
			return { from: r.from! - 7 * 86_400_000, to: r.from };
		},
		b: () => ({ from: resolveRange('7d').from }),
	},
	last30: {
		label: 'Last 30 days vs the 30 before',
		a: () => {
			const r = resolveRange('30d');
			return { from: r.from! - 30 * 86_400_000, to: r.from };
		},
		b: () => ({ from: resolveRange('30d').from }),
	},
};

function Ranges() {
	const { meta, dataVersion } = useApp();
	const [preset, setPreset] = useState('week');
	const [material, setMaterial] = useState('');
	const p = PRESETS[preset];
	const a = p.a(), b = p.b();
	const path = '/api/compare/ranges' + qs({ 'a.from': a.from, 'a.to': a.to, 'b.from': b.from, 'b.to': b.to, material });
	const { data, error } = useApi<any>(path, dataVersion);
	if (error) return <ErrorBox message={error} />;
	const rows: [string, string, (n: number | null) => string, boolean][] = [
		['Sessions', 'sessions', (n) => String(n ?? 0), false],
		['Mining time', 'activeMs', duration, false],
		[material ? 'Value' : 'Profit', 'profit', coins, true],
		[material ? 'Value per hour' : 'Profit per hour', 'profitPerHour', coins, true],
		['Items', 'units', count, false],
		['Items per hour', 'unitsPerHour', count, false],
	];
	return (
		<Card
			title={p.label}
			subtitle={material ? `${meta?.materials.find((m: any) => m.key === material)?.label} only` : 'All drops'}
			action={
				<div className="flex flex-wrap gap-2">
					<Select value={preset} onChange={setPreset}>
						{Object.entries(PRESETS).map(([k, v]) => (
							<option key={k} value={k}>
								{v.label}
							</option>
						))}
					</Select>
					<Select value={material} onChange={setMaterial} label="Material">
						<option value="">All</option>
						{(meta?.materials ?? []).map((m: any) => (
							<option key={m.key} value={m.key}>
								{m.label}
							</option>
						))}
					</Select>
				</div>
			}
		>
			{!data ? (
				<Loading />
			) : (
				<Table head={['', 'Earlier', 'Later', 'Change']}>
					{rows.map(([label, key, f, money]) => (
						<tr key={key}>
							<Td right={false} className="text-ink-2">
								{label}
							</Td>
							<Td>{f(material && key === 'profit' ? data.a.coins : data.a[key])}</Td>
							<Td>{f(material && key === 'profit' ? data.b.coins : data.b[key])}</Td>
							<Td>
								<Delta a={data.a[key]} b={data.b[key]} money={money} />
							</Td>
						</tr>
					))}
				</Table>
			)}
			{data?.efficiency && (
				<EfficiencyCompare
					a={data.efficiency.a.metrics}
					b={data.efficiency.b.metrics}
					note={data.efficiency.a.sessionsWithoutData + data.efficiency.b.sessionsWithoutData > 0 ? `${data.efficiency.a.sessionsWithoutData + data.efficiency.b.sessionsWithoutData} older session(s) have no efficiency data and are left out of these rows. Efficiency profit is coins before expenses.` : 'Efficiency profit is coins before expenses.'}
				/>
			)}
		</Card>
	);
}

function SessionsCompare() {
	const { dataVersion } = useApp();
	const init = new URLSearchParams(window.location.hash.split('?')[1] ?? '');
	const [a, setA] = useState(init.get('a') ?? '');
	const [b, setB] = useState('');
	const list = useApi<any>('/api/sessions?limit=500&sort=date&order=desc', dataVersion);
	useEffect(() => {
		const s = list.data?.sessions ?? [];
		if (!a && s[1]) setA(s[1].uuid);
		if (!b && s[0]) setB(s[0].uuid === a ? s[1]?.uuid ?? '' : s[0].uuid);
	}, [list.data]);
	const cmp = useApi<any>(a && b ? `/api/compare/sessions?a=${a}&b=${b}` : null, dataVersion);
	const opts = (list.data?.sessions ?? []).map((s: any) => (
		<option key={s.uuid} value={s.uuid}>
			{dateTime(s.startedAt)} · {duration(s.activeMs)} · {coins(s.profit)}
		</option>
	));
	const rows: [string, string, (n: number | null) => string, boolean][] = [
		['Mining time', 'activeMs', duration, false],
		['Profit', 'profit', coins, true],
		['Profit per hour', 'profitPerHour', coins, true],
		['Items', 'units', count, false],
		['Items per hour', 'unitsPerHour', count, false],
		['Blocks mined', 'blocksMined', count, false],
	];
	const d = cmp.data;
	return (
		<Card title="Two sessions side by side">
			<div className="mb-4 grid gap-2 sm:grid-cols-2">
				<Select label="A" value={a} onChange={setA}>
					{opts}
				</Select>
				<Select label="B" value={b} onChange={setB}>
					{opts}
				</Select>
			</div>
			{!d ? (
				cmp.error ? <ErrorBox message={cmp.error} /> : <Loading />
			) : (
				<>
					<Table head={['', 'A', 'B', 'B vs A']}>
						{rows.map(([label, key, f, money]) => (
							<tr key={key}>
								<Td right={false} className="text-ink-2">
									{label}
								</Td>
								<Td>{f(d.a[key])}</Td>
								<Td>{f(d.b[key])}</Td>
								<Td>
									<Delta a={d.a[key]} b={d.b[key]} money={money} />
								</Td>
							</tr>
						))}
					</Table>
					<h3 className="mt-5 mb-2 text-xs font-semibold text-ink-2">Per drop (items per hour)</h3>
					<Table head={['Material', 'A', 'B', 'B vs A']}>
						{d.materials.map((m: any) => (
							<tr key={m.material}>
								<Td right={false}>{m.label}</Td>
								<Td>{m.a ? count(m.a.perHour) : '–'}</Td>
								<Td>{m.b ? count(m.b.perHour) : '–'}</Td>
								<Td>
									<Delta a={m.a?.perHour ?? null} b={m.b?.perHour ?? null} />
								</Td>
							</tr>
						))}
					</Table>
					{d.efficiency && <EfficiencyCompare a={d.efficiency.a} b={d.efficiency.b} />}
				</>
			)}
		</Card>
	);
}

function Groups({ by }: { by: 'area' | 'method' | 'material' }) {
	const { dataVersion } = useApp();
	const { data, error } = useApi<any>(`/api/compare/groups?by=${by}`, dataVersion);
	if (error) return <ErrorBox message={error} />;
	if (!data) return <Loading />;
	if (by === 'material')
		return (
			<Card title="Materials compared" subtitle="All time">
				<Table head={['Material', 'Sessions', 'Items', 'Per hour', 'Per session', 'Value', 'Per item']}>
					{data.groups.map((g: any) => (
						<tr key={g.material}>
							<Td right={false}>{g.label}</Td>
							<Td>{g.sessions}</Td>
							<Td>{count(g.units)}</Td>
							<Td>{count(g.perHour)}</Td>
							<Td>{count(g.perSession)}</Td>
							<Td>{coins(g.coins)}</Td>
							<Td>{g.avgPricePerUnit?.toFixed(2) ?? '–'}</Td>
						</tr>
					))}
				</Table>
			</Card>
		);
	return (
		<Card title={by === 'area' ? 'Areas compared' : 'Mining methods compared'} subtitle="All time">
			<Table head={['Name', 'Sessions', 'Mining time', 'Profit', 'Profit / h', 'Items / h']}>
				{data.groups.map((g: any) => (
					<tr key={g.name}>
						<Td right={false}>{g.name}</Td>
						<Td>{g.sessions}</Td>
						<Td>{duration(g.activeMs)}</Td>
						<Td>{coins(g.profit)}</Td>
						<Td>{coins(g.profitPerHour)}</Td>
						<Td>{count(g.unitsPerHour)}</Td>
					</tr>
				))}
			</Table>
			{data.efficiency?.some((g: any) => g.metrics.totalMs > 0) && (
				<>
					<h3 className="mt-5 mb-2 text-xs font-semibold text-ink-2">Efficiency</h3>
					<Table head={['Name', 'Sessions', 'Tracked', 'Efficiency %', 'Uptime %', 'Coal %', 'Blocks / active min', 'Coins / block', 'Profit / active h']}>
						{data.efficiency
							.filter((g: any) => g.metrics.totalMs > 0)
							.map((g: any) => (
								<tr key={g.name}>
									<Td right={false}>{g.name}</Td>
									<Td>{g.sessions}</Td>
									<Td>{duration(g.metrics.totalMs)}</Td>
									<Td>{pct(frac(g.metrics.efficiencyPercent))}</Td>
									<Td>{pct(frac(g.metrics.activeMiningPercent))}</Td>
									<Td>{pct(frac(g.metrics.coalSharePercent))}</Td>
									<Td>{g.metrics.blocksPerActiveMinute === null ? '–' : (Math.round(g.metrics.blocksPerActiveMinute * 10) / 10).toString()}</Td>
									<Td>{coins(g.metrics.coinsPerBlock)}</Td>
									<Td>{coins(g.metrics.profitPerActiveHour)}</Td>
								</tr>
							))}
					</Table>
					<div className="mt-2 text-[11px] text-ink-3">Only sessions saved by mod 2.9.0 or newer. Efficiency profit is coins before expenses.</div>
				</>
			)}
		</Card>
	);
}

export default function Compare() {
	const [mode, setMode] = useState<Mode>(window.location.hash.includes('?a=') ? 'sessions' : 'ranges');
	return (
		<div className="space-y-4">
			<Segmented
				value={mode}
				onChange={setMode}
				options={[
					{ value: 'ranges', label: 'Date ranges' },
					{ value: 'sessions', label: 'Two sessions' },
					{ value: 'area', label: 'Areas' },
					{ value: 'method', label: 'Methods' },
					{ value: 'material', label: 'Materials' },
				]}
			/>
			{mode === 'ranges' ? <Ranges /> : mode === 'sessions' ? <SessionsCompare /> : <Groups by={mode} />}
		</div>
	);
}
