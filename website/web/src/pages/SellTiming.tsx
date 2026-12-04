import { useMemo, useState } from 'react';
import { Bar, BarChart, CartesianGrid, Cell as BarCell, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { useApp } from '../App';
import { ago, dateTime, short } from '../lib';
import { Card, ErrorBox, Grid, Loading, Note, Segmented, Select, Stat, Table, Td, useApi } from '../components/ui';
import { TimeChart } from '../components/charts';
import { DAY_NAMES, hourLabel, sellTiming, type PricePoint, type PriceSide } from '../sellTiming';

// Diverging pair: blue = pays more than the weekly average, red = pays less, gray = no difference.
const ABOVE = [57, 135, 229], BELOW = [230, 103, 103], MID = [56, 56, 53];
const mix = (a: number[], b: number[], f: number) => `rgb(${a.map((v, i) => Math.round(v + (b[i] - v) * f)).join(',')})`;
const signed = (d: number | null, digits = 1) => (d === null ? '–' : `${d >= 0 ? '+' : ''}${(d * 100).toFixed(digits)}%`);
const price = (v: number) => (v >= 10_000 ? short(v) : v.toLocaleString('en-US', { maximumFractionDigits: 1 }));

export default function SellTiming() {
	const { dataVersion } = useApp();
	const { data, error, reload } = useApi<{ items: { id: string; name: string }[]; points: PricePoint[]; files: { folder: string; readings: number }[] }>('/api/prices/history', dataVersion);
	const [item, setItem] = useState('ENCHANTED_COAL');
	const [side, setSide] = useState<PriceSide>('sell');
	const [view, setView] = useState<'grid' | 'table'>('grid');
	const [hover, setHover] = useState<{ day: number; hour: number } | null>(null);
	const r = useMemo(() => (data ? sellTiming(data.points, item, side) : null), [data, item, side]);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data || !r) return <Loading />;
	const name = data.items.find((i) => i.id === item)?.name ?? item;
	const sideName = side === 'sell' ? 'instasell' : 'sell offer';
	// Colour scale: the largest slot deviation (at least 1%) is full colour.
	let scale = 0.01;
	for (const row of r.grid) for (const c of row) if (c.mean !== null) scale = Math.max(scale, Math.abs(c.mean));
	const color = (m: number | null) => (m === null ? 'transparent' : mix(MID, m >= 0 ? ABOVE : BELOW, Math.min(1, Math.abs(m) / scale)));
	const hovered = hover ? r.grid[hover.day][hover.hour] : null;
	const hourData = r.hours.map((c, h) => ({ label: hourLabel(h), value: c.mean === null ? null : c.mean * 100, count: c.count }));
	const series = r.series.map((p) => ({ t: p.at, label: dateTime(p.at), price: p.price }));

	return (
		<div className="space-y-4">
			<div className="flex flex-wrap items-center gap-3">
				<Select label="Item" value={item} onChange={setItem}>
					{data.items.map((i) => (
						<option key={i.id} value={i.id}>{i.name}</option>
					))}
				</Select>
				<Segmented value={side} onChange={setSide} options={[{ value: 'sell', label: 'Instasell' }, { value: 'buy', label: 'Sell offer' }]} />
			</div>
			{data.files.length === 0 ? (
				<Note tone="warn">No price history file found. It appears once mod 2.20.0 or newer has run on SkyBlock for half an hour.</Note>
			) : r.readings === 0 ? (
				<Note tone="warn">No {name} readings yet. Mod 2.20.0 starts saving raw Bazaar prices every half hour while you are on SkyBlock; older readings had no raw prices.</Note>
			) : null}
			{r.readings > 0 && (
				<>
					<Grid cols={4}>
						<Stat label={`${name} ${sideName} now`} value={r.current ? price(r.current.price) : '–'} sub={r.current ? `read ${ago(r.current.at)}` : undefined} />
						<Stat label="Now vs last 7 days" value={signed(r.current?.vsWeek ?? null)} tone={r.current?.vsWeek == null ? 'muted' : r.current.vsWeek >= 0 ? 'good' : 'warn'} sub="above or below the 7-day average" />
						<Stat label="Best time so far" value={r.best ? `${DAY_NAMES[r.best.day]} ${hourLabel(r.best.hour)}` : '–'} sub={r.best ? `${signed(r.best.mean)} vs weekly average, ${r.best.count} readings` : 'needs 3 readings in a slot'} tone={r.best ? undefined : 'muted'} />
						<Stat label="Best hour, any day" value={r.bestHour ? hourLabel(r.bestHour.hour) : '–'} sub={r.bestHour ? `${signed(r.bestHour.mean)}, ${r.bestHour.count} readings` : undefined} tone={r.bestHour ? undefined : 'muted'} />
					</Grid>
					{r.confidence !== 'ok' && (
						<Note>
							Too little data to trust yet: {r.readings} readings over {r.spanDays.toFixed(1)} days, {r.filledSlots} of 168 weekly slots seen. It gets reliable after about two weeks with readings in at least half the slots. The mod only records while the game is on SkyBlock, so hours you never play stay empty.
						</Note>
					)}
					<Card
						title="When it pays more"
						subtitle={`${name} ${sideName} by weekday and hour (your local time), compared with the average of the 7 days around each reading`}
						action={<Segmented size="xs" value={view} onChange={setView} options={[{ value: 'grid', label: 'Grid' }, { value: 'table', label: 'Table' }]} />}
					>
						{view === 'grid' ? (
							<div className="space-y-2">
								<div className="h-4 text-xs text-ink-2">
									{hover && hovered
										? hovered.count
											? `${DAY_NAMES[hover.day]} ${hourLabel(hover.hour)}: ${signed(hovered.mean, 2)} vs weekly average (${hovered.count} readings)`
											: `${DAY_NAMES[hover.day]} ${hourLabel(hover.hour)}: no readings yet`
										: 'Hover a slot for its numbers.'}
								</div>
								<div className="overflow-x-auto">
									<div className="grid min-w-[640px] gap-[2px]" style={{ gridTemplateColumns: '36px repeat(24, minmax(0, 1fr))' }} onMouseLeave={() => setHover(null)}>
										<div />
										{Array.from({ length: 24 }, (_, h) => (
											<div key={h} className="text-center text-[10px] text-ink-3">{h % 3 === 0 ? hourLabel(h).replace(' ', '') : ''}</div>
										))}
										{r.grid.map((row, day) => [
											<div key={`d${day}`} className="flex items-center text-[11px] text-ink-3">{DAY_NAMES[day]}</div>,
											...row.map((c, hour) => (
												<div
													key={`${day}-${hour}`}
													onMouseEnter={() => setHover({ day, hour })}
													title={`${DAY_NAMES[day]} ${hourLabel(hour)}: ${c.count ? signed(c.mean, 2) + ` (${c.count} readings)` : 'no readings'}`}
													className={`h-6 rounded-[4px] ${c.count ? '' : 'border border-dashed border-line'} ${hover?.day === day && hover?.hour === hour ? 'ring-2 ring-ink' : ''}`}
													style={{ background: color(c.mean) }}
												/>
											)),
										])}
									</div>
								</div>
								<div className="flex flex-wrap items-center gap-3 text-[11px] text-ink-3">
									<span className="inline-flex items-center gap-1.5"><span className="h-3 w-3 rounded-[3px]" style={{ background: mix(MID, BELOW, 1) }} /> pays less ({signed(-scale)})</span>
									<span className="inline-flex items-center gap-1.5"><span className="h-3 w-3 rounded-[3px]" style={{ background: mix(MID, MID, 0) }} /> average</span>
									<span className="inline-flex items-center gap-1.5"><span className="h-3 w-3 rounded-[3px]" style={{ background: mix(MID, ABOVE, 1) }} /> pays more ({signed(scale)})</span>
									<span className="inline-flex items-center gap-1.5"><span className="h-3 w-3 rounded-[3px] border border-dashed border-line" /> no readings</span>
								</div>
							</div>
						) : (
							<Table head={['Day', 'Readings', 'vs weekly average', 'Best hour that day']}>
								{r.days.map((d, day) => {
									let bh = -1;
									r.grid[day].forEach((c, h) => {
										if (c.mean !== null && c.count >= 3 && (bh < 0 || c.mean > r.grid[day][bh].mean!)) bh = h;
									});
									return (
										<tr key={day}>
											<Td right={false}>{DAY_NAMES[day]}</Td>
											<Td>{d.count}</Td>
											<Td>{signed(d.mean, 2)}</Td>
											<Td>{bh < 0 ? '–' : `${hourLabel(bh)} (${signed(r.grid[day][bh].mean, 2)})`}</Td>
										</tr>
									);
								})}
							</Table>
						)}
					</Card>
					<div className="grid gap-4 lg:grid-cols-2">
						<Card title="By hour of day" subtitle="All weekdays together; fills in faster than the grid">
							<ResponsiveContainer width="100%" height={220}>
								<BarChart data={hourData} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
									<CartesianGrid vertical={false} />
									<XAxis dataKey="label" tickLine={false} axisLine={false} interval={2} />
									<YAxis tickLine={false} axisLine={false} width={44} tickFormatter={(v) => `${v.toFixed(1)}%`} />
									<ReferenceLine y={0} stroke="#8b8a83" />
									<Tooltip
										contentStyle={{ background: '#1e2024', border: '1px solid #2a2c31', borderRadius: 8, fontSize: 12, color: '#f0efec' }}
										formatter={(v: number, _n, p: any) => [v === null ? 'no readings' : `${v >= 0 ? '+' : ''}${v.toFixed(2)}% (${p.payload.count} readings)`, 'vs weekly average']}
									/>
									<Bar dataKey="value" radius={[4, 4, 4, 4]} maxBarSize={18}>
										{hourData.map((d, i) => (
											<BarCell key={i} fill={d.value !== null && d.value >= 0 ? mix(MID, ABOVE, 1) : mix(MID, BELOW, 1)} />
										))}
									</Bar>
								</BarChart>
							</ResponsiveContainer>
						</Card>
						<Card title="Price history" subtitle={`${name} ${sideName}, every half hour while on SkyBlock (kept 90 days)`}>
							<TimeChart data={series} dataKey="price" name={`${name} ${sideName}`} format={price} zoom />
						</Card>
					</div>
					<Note>
						Prices are per item as the Bazaar shows them, before tax. In-game alerts: /coaltracker alert above 520 enchanted coal, or the Price alerts section on the Utilities page of the mod dashboard. Readings come from {data.files.length === 1 ? 'one PC' : `${data.files.length} PCs`}.
					</Note>
				</>
			)}
		</div>
	);
}
