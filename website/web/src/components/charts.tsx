import { Area, AreaChart, Bar, BarChart, CartesianGrid, Cell, Line, LineChart, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { pct, SERIES, short, type Slice } from '../lib';
import { Segmented, Swatch } from './ui';

const tooltipStyle = {
	contentStyle: { background: '#1e2024', border: '1px solid #2a2c31', borderRadius: 8, fontSize: 12, color: '#f0efec' },
	labelStyle: { color: '#c3c2b7', marginBottom: 4 },
	itemStyle: { color: '#f0efec', padding: 0 },
};

export interface TimePoint {
	t: number;
	label: string;
	[k: string]: number | string | null;
}

/** One measure over time (one series, one axis). Area for totals, line for rates. */
export function TimeChart({ data, dataKey, name, format = short, color = SERIES[0], kind = 'area', height = 220, zoom = false }: {
	data: TimePoint[];
	dataKey: string;
	name: string;
	format?: (n: number) => string;
	color?: string;
	kind?: 'area' | 'line' | 'bar';
	height?: number;
	/** Fit the value axis to the data instead of starting at zero (prices that move a few percent). */
	zoom?: boolean;
}) {
	if (data.length === 0) return <div className="flex h-[180px] items-center justify-center text-xs text-ink-3">No sessions in this range</div>;
	const common = (
		<>
			<CartesianGrid vertical={false} strokeDasharray="0" />
			<XAxis dataKey="label" tickLine={false} axisLine={false} minTickGap={24} />
			<YAxis tickLine={false} axisLine={false} width={48} tickFormatter={(v) => format(v)} domain={zoom ? ['auto', 'auto'] : undefined} />
			<Tooltip {...tooltipStyle} formatter={(v: number) => [v === null ? '–' : format(v), name]} />
		</>
	);
	return (
		<ResponsiveContainer width="100%" height={height}>
			{kind === 'bar' ? (
				<BarChart data={data} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
					{common}
					<Bar dataKey={dataKey} name={name} fill={color} radius={[4, 4, 0, 0]} maxBarSize={28} />
				</BarChart>
			) : kind === 'line' ? (
				<LineChart data={data} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
					{common}
					<Line dataKey={dataKey} name={name} stroke={color} strokeWidth={2} dot={{ r: 3, strokeWidth: 0, fill: color }} activeDot={{ r: 5 }} connectNulls />
				</LineChart>
			) : (
				<AreaChart data={data} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
					<defs>
						<linearGradient id={`g-${dataKey}`} x1="0" y1="0" x2="0" y2="1">
							<stop offset="0%" stopColor={color} stopOpacity={0.35} />
							<stop offset="100%" stopColor={color} stopOpacity={0} />
						</linearGradient>
					</defs>
					{common}
					<Area dataKey={dataKey} name={name} stroke={color} strokeWidth={2} fill={`url(#g-${dataKey})`} />
				</AreaChart>
			)}
		</ResponsiveContainer>
	);
}

/** Share chart: pie (default) or horizontal bars, with a legend that always names every slice. */
export function ShareChart({ slices, style, onStyle, format = short, valueName }: {
	slices: Slice[];
	style: 'pie' | 'bar';
	onStyle?: (s: 'pie' | 'bar') => void;
	format?: (n: number) => string;
	valueName: string;
}) {
	const total = slices.reduce((s, x) => s + x.value, 0);
	if (total <= 0) return <div className="flex h-[180px] items-center justify-center text-xs text-ink-3">Nothing collected in this range</div>;
	return (
		<div>
			{onStyle && (
				<div className="mb-2 flex justify-end">
					<Segmented size="xs" value={style} onChange={onStyle} options={[{ value: 'pie', label: 'Pie' }, { value: 'bar', label: 'Bars' }]} />
				</div>
			)}
			<div className="flex flex-col items-center gap-4 sm:flex-row">
				{style === 'pie' ? (
					<div className="h-[180px] w-[180px] shrink-0">
						<ResponsiveContainer>
							<PieChart>
								<Pie data={slices} dataKey="value" nameKey="label" innerRadius={52} outerRadius={86} stroke="#17181b" strokeWidth={2} isAnimationActive={false}>
									{slices.map((s) => (
										<Cell key={s.key} fill={s.color} />
									))}
								</Pie>
								<Tooltip {...tooltipStyle} formatter={(v: number, n: string) => [`${format(v)} (${pct(v / total)})`, n]} />
							</PieChart>
						</ResponsiveContainer>
					</div>
				) : (
					<div className="w-full space-y-2.5">
						{slices.map((s) => (
							<div key={s.key}>
								<div className="mb-1 flex justify-between text-xs">
									<span className="text-ink-2">{s.label}</span>
									<span className="tabular text-ink">{format(s.value)}</span>
								</div>
								<div className="h-2 rounded-full bg-panel-2">
									<div className="h-full rounded-full" style={{ width: `${(s.value / total) * 100}%`, background: s.color }} />
								</div>
							</div>
						))}
					</div>
				)}
				{style === 'pie' && (
					<ul className="w-full space-y-2 text-sm">
						{slices.map((s) => (
							<li key={s.key} className="flex items-center gap-2">
								<Swatch color={s.color} />
								<span className="flex-1 text-ink-2">{s.label}</span>
								<span className="tabular text-ink">{format(s.value)}</span>
								<span className="tabular w-12 text-right text-xs text-ink-3">{pct(s.value / total)}</span>
							</li>
						))}
						<li className="pt-1 text-xs text-ink-3">
							Total {valueName}: <span className="tabular text-ink-2">{format(total)}</span>
						</li>
					</ul>
				)}
			</div>
		</div>
	);
}

/** Ranked horizontal bars for many items (single hue, so colour is not doing identity work). */
export function RankBars({ items, format = short }: { items: { key: string; label: string; value: number; sub?: string }[]; format?: (n: number) => string }) {
	const max = Math.max(1, ...items.map((i) => i.value));
	return (
		<div className="space-y-2">
			{items.map((i) => (
				<div key={i.key} className="grid grid-cols-[minmax(90px,140px)_1fr_auto] items-center gap-3 text-xs">
					<span className="truncate text-ink-2" title={i.label}>
						{i.label}
					</span>
					<div className="h-2 rounded-full bg-panel-2">
						<div className="h-full rounded-full bg-accent" style={{ width: `${(Math.max(0, i.value) / max) * 100}%` }} />
					</div>
					<span className="tabular w-20 text-right text-ink">
						{format(i.value)}
						{i.sub && <span className="block text-[10px] text-ink-3">{i.sub}</span>}
					</span>
				</div>
			))}
		</div>
	);
}
