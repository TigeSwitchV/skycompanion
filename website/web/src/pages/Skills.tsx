import { useState } from 'react';
import { useApp } from '../App';
import { coins, count, dateTime, duration, qs } from '../lib';
import { Card, ErrorBox, Grid, Loading, Note, Segmented, Stat, Table, Td, useApi } from '../components/ui';

/** Compare skills (idea A10, app 1.24.0): every activity side by side, each from its own sessions only. */

type Win = 'week' | 'month' | 'year' | 'all';
const WINDOWS: { value: Win; label: string; prev: string | null }[] = [
	{ value: 'week', label: 'This week', prev: 'last week' },
	{ value: 'month', label: 'This month', prev: 'last month' },
	{ value: 'year', label: 'This year', prev: 'last year' },
	{ value: 'all', label: 'All time', prev: null },
];

const label = (a: string) => a.charAt(0).toUpperCase() + a.slice(1);

function Change({ c }: { c: number | null }) {
	if (c === null || !Number.isFinite(c)) return <span className="text-ink-3">–</span>;
	const p = Math.round(c * 100);
	return <span className={p > 0 ? 'text-good' : p < 0 ? 'text-bad' : 'text-ink-3'}>{p > 0 ? '+' : ''}{p}%</span>;
}

export default function Skills() {
	const { dataVersion, pc, profile } = useApp();
	const [win, setWin] = useState<Win>('week');
	const { data: r, error, reload } = useApi<any>('/api/skills' + qs({ window: win, source: pc || undefined, profile: profile || undefined }), dataVersion);
	const w = WINDOWS.find((x) => x.value === win)!;
	const head = (
		<div className="flex flex-wrap items-center gap-3">
			<h2 className="text-base font-semibold">Which skill pays best {w.label.toLowerCase()}</h2>
			<div className="ml-auto">
				<Segmented value={win} options={WINDOWS.map(({ value, label }) => ({ value, label }))} onChange={setWin} />
			</div>
		</div>
	);
	if (error && !r) return <ErrorBox message={error} onRetry={reload} />;
	if (!r) return <Loading />;
	const lines: any[] = r.lines;
	const active = lines.filter((l) => l.now.sessions > 0);
	const best = lines.find((l) => l.activity === r.best);
	const max = Math.max(1, ...active.map((l) => l.now.coinsPerHour));
	return (
		<div className="space-y-4">
			{head}
			{active.length === 0 ? (
				<Note>Nothing tracked {w.label.toLowerCase()} yet{w.prev ? `. Pick another period to see ${w.prev}` : ''}.</Note>
			) : (
				<>
					<Grid cols={3}>
						<Stat label="Paid best" value={best ? label(best.activity) : '–'} sub={best ? undefined : 'No skill has 30 minutes yet'} tone={best ? undefined : 'muted'} />
						<Stat label="Its coins per hour" value={best ? coins(best.now.coinsPerHour) : '–'} sub={best && w.prev && best.change !== null ? `${best.change >= 0 ? '+' : ''}${Math.round(best.change * 100)}% vs ${w.prev}` : undefined} />
						<Stat label="Over" value={best ? duration(best.now.activeMs) : '–'} sub={best ? `${best.now.sessions} sessions` : undefined} />
					</Grid>
					<Card title="Coins per hour" subtitle="Each bar only uses that skill's own sessions. Grey = under 30 minutes, never called best.">
						<div className="space-y-3">
							{active.map((l) => (
								<div key={l.activity}>
									<div className="mb-1 flex justify-between text-sm">
										<span className={l.enough ? '' : 'text-ink-3'}>{label(l.activity)}</span>
										<span className="tabular">{coins(l.now.coinsPerHour)}/h</span>
									</div>
									<div className="h-2.5 w-full overflow-hidden rounded-full bg-panel-2">
										<div className={`h-full rounded-full ${l.enough ? 'bg-accent' : 'bg-ink-3/40'}`} style={{ width: `${(l.now.coinsPerHour / max) * 100}%` }} />
									</div>
								</div>
							))}
						</div>
					</Card>
					<Card title="Side by side">
						<Table head={['Skill', 'Time', 'Sessions', 'Coins', 'Coins/hr', ...(w.prev ? [`vs ${w.prev}`] : []), 'Last 10/hr', 'Own rate', 'Best session (15 min+)']}>
							{lines.map((l) => (
								<tr key={l.activity} className={`border-b border-line/60 ${l.enough ? '' : 'text-ink-3'}`}>
									<Td right={false}>{label(l.activity)}</Td>
									<Td>{duration(l.now.activeMs)}</Td>
									<Td>{l.now.sessions}</Td>
									<Td>{coins(l.now.coins)}</Td>
									<Td className={l.enough ? 'font-medium' : ''}>{coins(l.now.coinsPerHour)}</Td>
									{w.prev && (
										<Td>
											<Change c={l.change} />
										</Td>
									)}
									<Td>{l.recent.sessions ? coins(l.recent.coinsPerHour) : '–'}</Td>
									<Td>
										{count(Math.round(l.now.mainPerHour))} <span className="text-xs text-ink-3">{l.mainLabel}</span>
									</Td>
									<Td>
										{l.best ? (
											<a href={`#/sessions/${l.best.uuid}`} className="hover:text-accent">
												{coins(l.best.coinsPerHour)}/h <span className="text-xs text-ink-3">{dateTime(l.best.startedAt)}</span>
											</a>
										) : (
											'–'
										)}
									</Td>
								</tr>
							))}
						</Table>
					</Card>
				</>
			)}
			<Note>
				Weeks start on Monday and a session counts in the period it started in. This page shows every skill whatever the Activity switch says, and never adds skills together. Coins per hour uses active time only; each skill pauses a bit differently (mining after 30 s, fishing and foraging after 3 min, slayer 5 min after the last boss), so rates are close but not exactly like for like.
			</Note>
		</div>
	);
}
