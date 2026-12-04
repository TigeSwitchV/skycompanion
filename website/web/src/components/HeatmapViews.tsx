import { useMemo, useState } from 'react';
import { useApp } from '../App';
import { coins, count, SERIES } from '../lib';
import { Badge, Card, Note, Segmented, Select, Table, Td, useApi } from './ui';

/**
 * Mining heatmap of one session (app 1.18.0, mod 2.24.0+): the squares where you broke blocks, seen from
 * above, north up. Sequential single-hue ramp (blue), validated dark-mode steps: low values sit near the
 * surface, high values are brightest.
 */
export const HEAT_RAMP = ['#104281', '#184f95', '#1c5cab', '#256abf', '#2a78d6', '#3987e5', '#5598e7', '#6da7ec', '#86b6ef', '#9ec5f4', '#cde2fb'];
const EMPTY_FILL = '#2c2c2a';
const ROUTE = SERIES[1];

export function heatColor(v: number, max: number): string {
	if (v <= 0 || max <= 0) return EMPTY_FILL;
	const t = Math.log1p(v) / Math.log1p(max);
	return HEAT_RAMP[Math.min(HEAT_RAMP.length - 1, Math.max(0, Math.round(t * (HEAT_RAMP.length - 1))))];
}

type Metric = 'blocks' | 'coins';
interface Cell { x: number; z: number; y: number; zone: string; blocks: Record<string, number>; total: number; coins: number }

export function HeatmapCard({ uuid }: { uuid: string }) {
	const { dataVersion } = useApp();
	const { data: h } = useApi<any>(`/api/heatmap/sessions/${encodeURIComponent(uuid)}`, dataVersion);
	const [metric, setMetric] = useState<Metric>('blocks');
	const [block, setBlock] = useState('');
	const [lobbyIdx, setLobbyIdx] = useState(0);
	const [hover, setHover] = useState<{ c: Cell; px: number; py: number } | null>(null);

	const lobby = h?.available ? h.lobbies[Math.min(lobbyIdx, h.lobbies.length - 1)] : null;
	const perBlock: Record<string, number> = useMemo(() => Object.fromEntries((h?.blockKinds ?? []).map((k: any) => [k.block, k.coinsPerBlock])), [h]);
	const valueOf = (c: Cell) => {
		if (!block) return metric === 'blocks' ? c.total : c.coins;
		const n = c.blocks[block] ?? 0;
		return metric === 'blocks' ? n : n * (perBlock[block] ?? 0);
	};
	const view = useMemo(() => {
		if (!lobby || !lobby.cells.length) return null;
		const cs: Cell[] = lobby.cells;
		const size = h.cellSize || 4;
		const route: [number, number][] = (h.route?.points ?? []).map((p: number[]) => [p[0] / size, p[2] / size]);
		let minX = Infinity, maxX = -Infinity, minZ = Infinity, maxZ = -Infinity;
		for (const c of cs) {
			minX = Math.min(minX, c.x); maxX = Math.max(maxX, c.x + 1);
			minZ = Math.min(minZ, c.z); maxZ = Math.max(maxZ, c.z + 1);
		}
		// The route is only drawn when it passes near this lobby's squares (routes are lobby-specific too).
		const near = route.filter(([x, z]) => x >= minX - 40 && x <= maxX + 40 && z >= minZ - 40 && z <= maxZ + 40);
		const showRoute = near.length >= 2;
		if (showRoute) for (const [x, z] of route) { minX = Math.min(minX, x); maxX = Math.max(maxX, x + 1); minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z + 1); }
		const pad = 2;
		return { cs, size, route: showRoute ? route : [], minX: minX - pad, minZ: minZ - pad, w: maxX - minX + 2 * pad, h: maxZ - minZ + 2 * pad };
	}, [lobby, h]);

	if (!h) return null;
	if (!h.available)
		return (
			<Card title="Mining heatmap">
				<div className="text-xs text-ink-3">{h.reason}</div>
			</Card>
		);

	const max = view ? Math.max(0, ...view.cs.map(valueOf)) : 0;
	const fmt = (v: number) => (metric === 'coins' ? `~${coins(v)}` : count(v));
	const top = view ? [...view.cs].sort((a, b) => valueOf(b) - valueOf(a)).filter((c) => valueOf(c) > 0).slice(0, 8) : [];
	const label = (b: string) => h.blockKinds.find((k: any) => k.block === b)?.label ?? b;
	const span = (c: Cell) => `x ${c.x * view!.size} to ${c.x * view!.size + view!.size - 1}, z ${c.z * view!.size} to ${c.z * view!.size + view!.size - 1}`;
	const gap = 0.12;

	return (
		<Card
			title="Mining heatmap"
			subtitle={`${count(h.blocks)} blocks you broke, in ${h.cellSize}×${h.cellSize} squares seen from above (north up)`}
			action={<a href="#/zones" className="text-xs text-accent hover:underline">Zones & heights →</a>}
		>
			<div className="mb-3 flex flex-wrap items-center gap-2">
				<Segmented<Metric> value={metric} onChange={setMetric} options={[{ value: 'blocks', label: 'Blocks' }, { value: 'coins', label: 'Coins (est.)' }]} />
				<Select value={block} onChange={setBlock} label="Block">
					<option value="">All blocks</option>
					{h.blockKinds.map((k: any) => (
						<option key={k.block} value={k.block}>
							{k.label} ({count(k.blocks)})
						</option>
					))}
				</Select>
				{h.lobbies.length > 1 && (
					<Select value={String(lobbyIdx)} onChange={(v) => setLobbyIdx(Number(v))} label="Lobby">
						{h.lobbies.map((l: any, i: number) => (
							<option key={i} value={i}>
								{l.lobby || 'Unknown lobby'} ({count(l.cells.reduce((s: number, c: Cell) => s + c.total, 0))})
							</option>
						))}
					</Select>
				)}
			</div>
			{view ? (
				<div className="relative" onMouseLeave={() => setHover(null)}>
					<svg
						viewBox={`${view.minX} ${view.minZ} ${view.w} ${view.h}`}
						preserveAspectRatio="xMidYMid meet"
						className="block w-full rounded-lg bg-panel-2"
						style={{ maxHeight: 520, aspectRatio: `${view.w} / ${view.h}` }}
						role="img"
						aria-label="Top-down heatmap of the blocks you broke"
					>
						{view.cs.map((c, i) => {
							const v = valueOf(c);
							const on = hover?.c === c;
							return (
								<rect
									key={i}
									x={c.x + gap / 2}
									y={c.z + gap / 2}
									width={1 - gap}
									height={1 - gap}
									rx={0.15}
									fill={heatColor(v, max)}
									stroke={on ? '#ffffff' : 'none'}
									strokeWidth={on ? 2 : 0}
									vectorEffect="non-scaling-stroke"
									onMouseMove={(e) => {
										const box = (e.currentTarget.ownerSVGElement!.parentElement as HTMLElement).getBoundingClientRect();
										setHover({ c, px: e.clientX - box.left, py: e.clientY - box.top });
									}}
								/>
							);
						})}
						{view.route.length >= 2 && (
							<>
								<polyline
									points={view.route.map(([x, z]) => `${x + 0.5},${z + 0.5}`).join(' ')}
									fill="none"
									stroke={ROUTE}
									strokeWidth={2}
									strokeLinejoin="round"
									vectorEffect="non-scaling-stroke"
									pointerEvents="none"
								/>
								<circle cx={view.route[0][0] + 0.5} cy={view.route[0][1] + 0.5} r={0.35} fill={ROUTE} stroke="#1a1a19" strokeWidth={2} vectorEffect="non-scaling-stroke" pointerEvents="none" />
							</>
						)}
					</svg>
					{hover && (
						<div
							className="pointer-events-none absolute z-10 w-56 rounded-lg border border-line bg-panel px-3 py-2 text-xs shadow-lg"
							style={{ left: Math.min(hover.px + 14, 9999), top: hover.py + 14, transform: hover.px > 260 ? 'translateX(calc(-100% - 28px))' : undefined }}
						>
							<div className="font-medium text-ink">{hover.c.zone || 'Unknown zone'}</div>
							<div className="text-ink-3">{span(hover.c)} · y ≈ {hover.c.y}</div>
							<div className="mt-1 space-y-0.5">
								{Object.entries(hover.c.blocks)
									.sort((a, b) => b[1] - a[1])
									.map(([b, n]) => (
										<div key={b} className="flex justify-between gap-3 text-ink-2">
											<span>{label(b)}</span>
											<span className="tabular text-ink">{count(n)}</span>
										</div>
									))}
							</div>
							<div className="mt-1 flex justify-between border-t border-line pt-1 text-ink-2">
								<span>Coins (est.)</span>
								<span className="tabular text-ink">~{coins(hover.c.coins)}</span>
							</div>
						</div>
					)}
					<div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-[11px] text-ink-3">
						<span className="inline-flex items-center gap-2">
							<span>{metric === 'coins' ? 'Coins (est.)' : 'Blocks'} per square: low</span>
							<span className="inline-flex h-2 w-24 overflow-hidden rounded-full">
								{HEAT_RAMP.map((c) => (
									<span key={c} className="h-full flex-1" style={{ background: c }} />
								))}
							</span>
							<span>high ({fmt(max)})</span>
						</span>
						{block && (
							<span className="inline-flex items-center gap-1.5">
								<span className="inline-block size-2.5 rounded-sm" style={{ background: EMPTY_FILL }} /> no {label(block).toLowerCase()}
							</span>
						)}
						{view.route.length >= 2 && (
							<span className="inline-flex items-center gap-1.5">
								<span className="inline-block h-0.5 w-4 rounded" style={{ background: ROUTE }} /> route “{h.route.name}”
							</span>
						)}
						{lobby.lobby && <span>Lobby {lobby.lobby}</span>}
					</div>
				</div>
			) : (
				<div className="text-xs text-ink-3">No squares were saved for this lobby.</div>
			)}
			{top.length > 0 && (
				<div className="mt-4">
					<div className="mb-1 text-xs font-medium text-ink-2">Best squares ({metric === 'coins' ? 'estimated coins' : 'blocks'}{block ? `, ${label(block).toLowerCase()}` : ''})</div>
					<Table head={['Where', 'Zone', 'Height', 'Blocks', 'Coins (est.)']}>
						{top.map((c, i) => (
							<tr key={i}>
								<Td right={false}>{span(c)}</Td>
								<Td>{c.zone || 'Unknown'}</Td>
								<Td>y ≈ {c.y}</Td>
								<Td>{count(block ? c.blocks[block] ?? 0 : c.total)}</Td>
								<Td>~{coins(block ? (c.blocks[block] ?? 0) * (perBlock[block] ?? 0) : c.coins)}</Td>
							</tr>
						))}
					</Table>
				</div>
			)}
			<div className="mt-3 space-y-2">
				<Note>
					<Badge tone="warn">Estimate</Badge> Coins per square: {coins(h.coinsPlaced)} of this session's coins spread over the blocks that drop them.
					{h.coinsNotPlaced > 0 && ` ${coins(h.coinsNotPlaced)} came from drops whose blocks were never seen, so they are not on the map.`}
					{h.blocksNotMapped > 0 && ` ${count(h.blocksNotMapped)} blocks fell outside the square limit and only count in Zones & heights.`}
				</Note>
			</div>
		</Card>
	);
}
