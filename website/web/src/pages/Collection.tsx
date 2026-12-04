import { useState } from 'react';
import { useApp } from '../App';
import { count, duration, qs, SERIES } from '../lib';
import { Badge, Card, ErrorBox, Loading, Note, Segmented, Select, Table, Td, useApi } from '../components/ui';
import { TimeChart } from '../components/charts';
import { NoSessions, ShareCard, useRangedPath } from './shared';
import { ShareChart } from '../components/charts';
import { SERIES as S, ago, full } from '../lib';

function HypixelTotals() {
	const { dataVersion, profile } = useApp();
	const pq = qs({ profile: profile || undefined });
	const { data } = useApi<any>('/api/collections' + pq, dataVersion + pq);
	const read = (data?.collections ?? []).filter((c: any) => c.read);
	return (
		<Card title="Your Hypixel collections" subtitle="Your own number: read once from the collection menu in game, then kept up to date by the tracker. Opening the menu again corrects it.">
			{read.length === 0 ? (
				<div className="text-xs text-ink-3">Nothing read yet. Open /collection → a skill → an item (for example Coal or Wheat) in game, and its total shows here. Opening a skill's overview fills in all of its collections roughly.</div>
			) : (
				<>
				<Table head={['Collection', 'Skill', 'Yours now', 'Tier', 'Read in game', 'Read', 'Counted since', 'Co-op total']}>
					{read.map((c: any) => (
						<tr key={c.id}>
							<Td right={false}>{c.name}</Td>
							<Td right={false} className="text-ink-3">{c.category ?? ''}</Td>
							<Td className="font-semibold">{c.current === null ? '–' : (c.approx ? '~' : '') + full(c.current)}</Td>
							<Td className="text-ink-2">{c.tier === undefined ? '–' : c.tier + (c.nextTier ? ` (next ${count(c.nextTier)})` : ' max')}</Td>
							<Td className="text-ink-2">{c.yourShare === null ? '–' : full(c.yourShare)}</Td>
							<Td className="text-ink-2">{ago(c.readAt)}</Td>
							<Td className="text-ink-2">{c.sinceReading ? `+${count(c.sinceReading)}` : '0'}</Td>
							<Td className="text-ink-3">{c.coopTotal === null ? '–' : full(c.coopTotal)}</Td>
						</tr>
					))}
				</Table>
				{read.some((c: any) => c.approx) && <div className="mt-2 text-xs text-warn">~ = rounded total from a skill's collection overview (for example Farming Collections). Open that item's own collection menu in game for the exact number.</div>}
				</>
			)}
		</Card>
	);
}

function SourcesCard({ materials }: { materials: any[] }) {
	const { chartStyle, setChartStyle } = useApp();
	const sum = (k: string) => materials.reduce((s: number, m: any) => s + m.bySource[k], 0);
	const slices = [
		{ key: 'INV', label: 'Inventory', value: sum('inventory'), color: S[0] },
		{ key: 'SACKS', label: 'Sacks', value: sum('sacks'), color: S[1] },
		{ key: 'STASH', label: 'Material Stash', value: sum('stash'), color: S[2] },
	].filter((x) => x.value > 0);
	return (
		<Card title="Where items went" subtitle="De-duplicated by the mod: moves between inventory, sacks and stash count once">
			<ShareChart slices={slices} style={chartStyle} onStyle={setChartStyle} format={count} valueName="items" />
		</Card>
	);
}

export default function Collection() {
	const { dataVersion } = useApp();
	const [focus, setFocus] = useState<string>('');
	const [view, setView] = useState<'units' | 'unitsPerHour'>('units');
	const { data, error, reload } = useApi<any>(useRangedPath('/api/collection', { focus: focus || undefined }), dataVersion);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	if (data.materials.length === 0) return <NoSessions />;
	const f = data.materials.find((m: any) => m.material === data.focus);
	return (
		<div className="space-y-4">
			<div className="grid gap-4 lg:grid-cols-2">
				<ShareCard title="Items by drop" subtitle="Base-item equivalent" items={data.materials.map((m: any) => ({ key: m.material, label: m.label, value: m.units }))} format={count} valueName="items" />
				<SourcesCard materials={data.materials} />
			</div>

			<HypixelTotals />
			<Card title="Every material">
				<Table head={['Material', 'Total', 'Confirmed', 'Estimated', 'Per hour', 'Per session', 'Inventory', 'Sacks', 'Stash']}>
					{data.materials.map((m: any) => (
						<tr key={m.material} className={`cursor-pointer hover:bg-panel-2 ${m.material === data.focus ? 'bg-panel-2' : ''}`} onClick={() => setFocus(m.material)}>
							<Td right={false}>
								{m.label} {m.group === 'Gemstone' && <span className="text-[10px] text-ink-3">gem</span>}
							</Td>
							<Td>{count(m.units)}</Td>
							<Td>{count(m.unitsConfirmed)}</Td>
							<Td className="text-ink-3">{m.unitsEstimated ? count(m.unitsEstimated) : '0'}</Td>
							<Td>{count(m.perHour)}</Td>
							<Td>{count(m.perSession)}</Td>
							<Td className="text-ink-2">{count(m.bySource.inventory)}</Td>
							<Td className="text-ink-2">{count(m.bySource.sacks)}</Td>
							<Td className="text-ink-2">{count(m.bySource.stash)}</Td>
						</tr>
					))}
				</Table>
				<p className="mt-2 text-[11px] text-ink-3">Per hour and per session use only the sessions in which that material was collected.</p>
			</Card>

			{f && (
				<Card
					title={`${f.label} over time`}
					subtitle={`Per ${data.focusSeries.bucket}`}
					action={
						<div className="flex flex-wrap items-center gap-2">
							<Select value={data.focus} onChange={setFocus}>
								{data.materials.map((m: any) => (
									<option key={m.material} value={m.material}>
										{m.label}
									</option>
								))}
							</Select>
							<Segmented value={view} onChange={setView} options={[{ value: 'units', label: 'Total' }, { value: 'unitsPerHour', label: 'Per hour' }]} />
						</div>
					}
				>
					<TimeChart data={data.focusSeries.points} dataKey={view} name={view === 'units' ? f.label : `${f.label} / h`} format={count} kind={view === 'units' ? 'area' : 'line'} color={SERIES[view === 'units' ? 0 : 2]} />
					<div className="mt-4 grid gap-4 lg:grid-cols-2">
						<div>
							<h3 className="mb-2 text-xs font-semibold text-ink-2">By area</h3>
							<Table head={['Area', 'Sessions', 'Time', f.label, 'Per hour']}>
								{data.focusByArea.map((g: any) => (
									<tr key={g.name}>
										<Td right={false}>{g.name}</Td>
										<Td>{g.sessions}</Td>
										<Td>{duration(g.activeMs)}</Td>
										<Td>{count(g.units)}</Td>
										<Td>{count(g.unitsPerHour)}</Td>
									</tr>
								))}
							</Table>
						</div>
						<div>
							<h3 className="mb-2 text-xs font-semibold text-ink-2">By mining method</h3>
							<Table head={['Method', 'Sessions', 'Time', f.label, 'Per hour']}>
								{data.focusByMethod.map((g: any) => (
									<tr key={g.name}>
										<Td right={false}>{g.name}</Td>
										<Td>{g.sessions}</Td>
										<Td>{duration(g.activeMs)}</Td>
										<Td>{count(g.units)}</Td>
										<Td>{count(g.unitsPerHour)}</Td>
									</tr>
								))}
							</Table>
						</div>
					</div>
					{data.areaNote && <p className="mt-2 text-[11px] text-ink-3">{data.areaNote}</p>}
				</Card>
			)}
			<Note>
				<Badge tone="good">Confirmed</Badge> {data.confidence}
				{data.unresolvedStash > 0 && <> This range has {count(data.unresolvedStash)} unresolved stash items.</>}
			</Note>
		</div>
	);
}
