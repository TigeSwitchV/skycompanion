import { useState } from 'react';
import { useApp } from '../App';
import { coins, count, dateTime, duration, qs, rangeParams, topTwoAndMisc, type Slice } from '../lib';
import { Card, Empty, StatusBadge, Table, Td } from '../components/ui';
import { ShareChart } from '../components/charts';

/** API path with the global date range applied. */
export function useRangedPath(path: string, extra: Record<string, string | number | undefined> = {}) {
	const { range, method, pc, profile, activity } = useApp();
	return path + qs({ ...rangeParams(range), method: method || undefined, source: pc || undefined, profile: profile || undefined, activity: activity || undefined, ...extra });
}

export function NoSessions() {
	return (
		<Empty title="No sessions in this range">
			Sessions appear here after the mod saves them (when a session ends, and once a minute while it runs). Pick a longer range, or check the import status in Settings & Data.
		</Empty>
	);
}

export function SessionTable({ sessions, labels }: { sessions: any[]; labels: Record<string, string> }) {
	const { meta } = useApp();
	// The PC column only appears once sessions come from more than one PC.
	const showPc = (meta?.sources?.length ?? 0) > 1;
	return (
		<Table head={['Started', 'Mining time', 'Area', 'Method', ...(showPc ? ['PC'] : []), 'Profit', 'Profit / h', 'Items', 'Blocks', 'Status']}>
			{sessions.map((s) => (
				<tr key={s.uuid} className="cursor-pointer hover:bg-panel-2" onClick={() => (window.location.hash = `#/sessions/${s.uuid}`)}>
					<Td right={false}>
						<a href={`#/sessions/${s.uuid}`} className="text-ink hover:text-accent">
							{dateTime(s.startedAt)}
						</a>
						{s.oddLeft && (
							<span className="ml-1 text-warn" title={`Odd session: ${s.odd} Left out of rates, averages and records.`}>
								!
							</span>
						)}
					</Td>
					<Td>{duration(s.activeMs)}</Td>
					<Td className="text-ink-2">{s.area ?? '–'}</Td>
					<Td className="text-ink-2">{s.method}</Td>
					{showPc && <Td className="text-ink-2">{s.source ?? '–'}</Td>}
					<Td>{coins(s.profit)}</Td>
					<Td>{coins(s.profitPerHour)}</Td>
					<Td>
						{count(s.units)}
						{s.topMaterial && <span className="block text-[11px] text-ink-3">{labels[s.topMaterial] ?? s.topMaterial}</span>}
					</Td>
					<Td>{s.blocksMined === null ? <span className="text-ink-3">–</span> : count(s.blocksMined)}</Td>
					<Td>
						<StatusBadge status={s.status} />
					</Td>
				</tr>
			))}
		</Table>
	);
}

export function useLabels(): Record<string, string> {
	const { meta } = useApp();
	const out: Record<string, string> = {};
	for (const m of meta?.allMaterials ?? []) out[m.key] = m.label;
	return out;
}

/**
 * Share card following Tige's rule: the two biggest by value named, the rest as "Misc",
 * with a switch that lists what is inside Misc.
 */
export function ShareCard({ title, subtitle, items, format = coins, valueName }: { title: string; subtitle?: string; items: { key: string; label: string; value: number }[]; format?: (n: number) => string; valueName: string }) {
	const { chartStyle, setChartStyle } = useApp();
	const [showMisc, setShowMisc] = useState(false);
	const slices: Slice[] = topTwoAndMisc(items);
	const misc = slices.find((s) => s.key === 'MISC');
	return (
		<Card title={title} subtitle={subtitle}>
			<ShareChart slices={slices} style={chartStyle} onStyle={setChartStyle} format={format} valueName={valueName} />
			{misc && (
				<div className="mt-3 border-t border-line pt-3">
					<label className="flex cursor-pointer items-center gap-2 text-xs text-ink-3">
						<input type="checkbox" checked={showMisc} onChange={(e) => setShowMisc(e.target.checked)} className="accent-accent" />
						List the drops inside Misc
					</label>
					{showMisc && (
						<ul className="mt-2 grid grid-cols-1 gap-x-6 gap-y-1 text-xs sm:grid-cols-2">
							{misc.members!.map((m) => (
								<li key={m.key} className="flex justify-between text-ink-2">
									<span>{m.label}</span>
									<span className="tabular text-ink">{format(m.value)}</span>
								</li>
							))}
						</ul>
					)}
				</div>
			)}
		</Card>
	);
}
