import { useState } from 'react';
import { useApp } from '../App';
import { coins, count, date, dateTime, duration, pct, qs, SERIES } from '../lib';
import { Card, ErrorBox, Grid, Loading, Note, Progress, Select, Stat, Table, Td, useApi } from '../components/ui';
import { TimeChart } from '../components/charts';
import { ShareCard } from './shared';

/** "+12% vs last week", "-5% vs last week" or nothing when there is nothing to compare with. */
export function changeText(c: number | null | undefined, unit: 'pct' | 'points' = 'pct'): string | undefined {
	if (c === null || c === undefined || !Number.isFinite(c)) return undefined;
	const v = unit === 'pct' ? Math.round(c * 100) : Math.round(c);
	return `${v >= 0 ? '+' : ''}${v}${unit === 'pct' ? '%' : ' pts'} vs last week`;
}

function weekLabel(start: number) {
	const end = new Date(start);
	end.setDate(end.getDate() + 6);
	return `${date(start)} to ${date(end.getTime())}`;
}

export default function Weekly() {
	const { dataVersion, method, pc, profile, activity } = useApp();
	const [week, setWeek] = useState<number | null>(null);
	const { data: w, error, reload } = useApi<any>('/api/weekly' + qs({ week: week ?? undefined, method: method || undefined, source: pc || undefined, profile: profile || undefined, activity: activity || undefined }), dataVersion);
	if (error && !w) return <ErrorBox message={error} onRetry={reload} />;
	if (!w) return <Loading />;
	const t = w.totals;
	const tone = (c: number | null) => (c === null ? undefined : c >= 0 ? ('good' as const) : ('warn' as const));
	return (
		<div className="space-y-4">
			<div className="flex flex-wrap items-center gap-3">
				<h2 className="text-base font-semibold">
					Week of {weekLabel(w.weekStart)} {w.isCurrentWeek && <span className="text-xs font-normal text-ink-3">(this week so far)</span>}
				</h2>
				<div className="ml-auto">
					<Select label="Week" value={String(w.weekStart)} onChange={(v) => setWeek(Number(v))}>
						{w.weeks.map((x: any) => (
							<option key={x.weekStart} value={x.weekStart}>
								{weekLabel(x.weekStart)} ({x.sessions} {x.sessions === 1 ? 'session' : 'sessions'})
							</option>
						))}
					</Select>
				</div>
			</div>
			{t.sessions === 0 ? (
				<Note>No sessions this week{method ? ` for ${method}` : ''}. Pick another week above.</Note>
			) : (
				<>
					<Grid cols={4}>
						<Stat label="Profit" value={coins(t.profit)} sub={changeText(w.change.profit)} tone={tone(w.change.profit)} />
						<Stat label="Mining time" value={duration(t.activeMs)} sub={changeText(w.change.activeMs) ?? `${t.sessions} sessions`} />
						<Stat label="Profit per hour" value={coins(t.profitPerHour)} sub={changeText(w.change.profitPerHour)} tone={tone(w.change.profitPerHour)} />
						<Stat label="Coal" value={count(t.coal)} sub={changeText(w.change.coal) ?? (t.hardStone ? `${count(t.hardStone)} Hard Stone` : undefined)} />
						<Stat label="Coleweight" value={t.coleweight ? `+${t.coleweight.toFixed(2)}` : '–'} sub={changeText(w.change.coleweight)} tone={t.coleweight ? undefined : 'muted'} />
						<Stat label="Efficiency" value={t.efficiencyPercent === null ? '–' : pct(t.efficiencyPercent / 100)} sub={changeText(w.change.efficiencyPoints, 'points') ?? 'average, weighted by time'} />
						<Stat label="Sessions" value={t.sessions} sub={`last week: ${w.previous.sessions}`} />
						<Stat label="Hard Stone" value={count(t.hardStone)} />
					</Grid>
					<div className="grid gap-4 lg:grid-cols-3">
						<Card title="Profit per day" subtitle="By the day a session started" className="lg:col-span-2">
							<TimeChart data={w.days} dataKey="profit" name="Profit" format={coins} kind="bar" color={SERIES[0]} height={220} />
						</Card>
						<Card title="Highlights">
							<dl className="space-y-3 text-sm">
								{w.bestDay && (
									<div>
										<dt className="text-xs text-ink-3">Best day</dt>
										<dd className="tabular font-medium">
											{new Date(w.bestDay.t).toLocaleDateString('en-US', { weekday: 'long' })}: {coins(w.bestDay.profit)}
											<span className="block text-xs font-normal text-ink-3">
												{duration(w.bestDay.activeHours * 3_600_000)} mining · {coins(w.bestDay.profitPerHour)}/h
											</span>
										</dd>
									</div>
								)}
								{w.bestSessionByRate && (
									<div>
										<dt className="text-xs text-ink-3">Best session (per hour)</dt>
										<dd>
											<a href={`#/sessions/${w.bestSessionByRate.uuid}`} className="tabular font-medium hover:text-accent">
												{coins(w.bestSessionByRate.profitPerHour)}/h
											</a>
											<span className="block text-xs text-ink-3">
												{dateTime(w.bestSessionByRate.startedAt)} · {duration(w.bestSessionByRate.activeMs)} · {w.bestSessionByRate.method}
											</span>
										</dd>
									</div>
								)}
								{w.bestSessionByProfit && (
									<div>
										<dt className="text-xs text-ink-3">Biggest session</dt>
										<dd>
											<a href={`#/sessions/${w.bestSessionByProfit.uuid}`} className="tabular font-medium hover:text-accent">
												{coins(w.bestSessionByProfit.profit)}
											</a>
											<span className="block text-xs text-ink-3">
												{dateTime(w.bestSessionByProfit.startedAt)} · {duration(w.bestSessionByProfit.activeMs)}
											</span>
										</dd>
									</div>
								)}
								{!w.bestSessionByRate && <div className="text-xs text-ink-3">No session this week reached {w.minRateMinutes} minutes of mining, so none is ranked per hour.</div>}
							</dl>
						</Card>
					</div>
					<div className="grid gap-4 lg:grid-cols-2">
						<Card title="Goals moved this week">
							{w.goals.length === 0 ? (
								<div className="text-xs text-ink-3">No goal moved this week. Goals come from Records &amp; Goals and from the mod.</div>
							) : (
								<ul className="space-y-3">
									{w.goals.map((g: any) => (
										<li key={g.id}>
											<div className="flex justify-between text-sm">
												<span>
													{g.label} <span className="text-ink-3">to {g.kind === 'profit' || g.kind === 'coins' ? coins(g.target) : count(g.target)}</span>
												</span>
												<span className="tabular text-good">+{g.kind === 'profit' || g.kind === 'coins' ? coins(g.gained) : g.kind === 'coleweight' ? g.gained.toFixed(2) : count(g.gained)}</span>
											</div>
											{g.progress !== null && (
												<div className="mt-1 flex items-center gap-2">
													<Progress value={g.progress} />
													<span className="tabular text-xs text-ink-3">{pct(g.progress)}</span>
												</div>
											)}
										</li>
									))}
								</ul>
							)}
						</Card>
						<ShareCard title="Profit by drop" items={t.byMaterial.map((m: any) => ({ key: m.material, label: m.label, value: m.coins }))} valueName="profit" />
					</div>
					{w.byMethod.length > 1 && (
						<Card title="By mining method">
							<Table head={['Method', 'Sessions', 'Mining time', 'Profit', 'Profit / h']}>
								{w.byMethod.map((m: any) => (
									<tr key={m.name}>
										<Td right={false}>{m.name}</Td>
										<Td>{m.sessions}</Td>
										<Td>{duration(m.activeMs)}</Td>
										<Td>{coins(m.profit)}</Td>
										<Td>{coins(m.profitPerHour)}</Td>
									</tr>
								))}
							</Table>
						</Card>
					)}
					<Note>Weeks run Monday to Sunday. Last week's numbers use the same method and PC filters. Coins are what the mod recorded when the items were collected.</Note>
				</>
			)}
		</div>
	);
}
