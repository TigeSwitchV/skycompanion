import { useState } from 'react';
import { useApp } from '../App';
import { coins, count, duration, pct, SERIES } from '../lib';
import { Badge, Card, ErrorBox, Grid, Loading, Note, Segmented, Stat, useApi } from './ui';
import { TimeChart } from './charts';
import { useRangedPath } from '../pages/shared';

/** Pickaxe ability usage (app 1.13.0, mod 2.18.0+). */

const wait = (ms: number | null | undefined) => (ms === null || ms === undefined ? '–' : ms < 60_000 ? `${Math.round(ms / 1000)}s` : duration(ms));
const est = (n: number | null | undefined, f: (n: number) => string) => (n === null || n === undefined ? '–' : `~${f(Math.round(n))}`);
const perMin = (n: number | null | undefined) => (n === null || n === undefined ? '–' : (Math.round(n * 10) / 10).toLocaleString('en-US'));

type TrendKey = 'unusedPerMiningHourMs' | 'castSharePercent' | 'coinsLostPerMiningHour';
const TRENDS: { value: TrendKey; label: string }[] = [
	{ value: 'unusedPerMiningHourMs', label: 'Ready unused / mining h' },
	{ value: 'castSharePercent', label: 'Casts of max %' },
	{ value: 'coinsLostPerMiningHour', label: 'Est. coins lost / mining h' },
];
const fmtFor = (k: TrendKey): ((n: number) => string) => (k === 'castSharePercent' ? (n) => pct(n / 100) : k === 'coinsLostPerMiningHour' ? coins : wait);

const EstimateBadge = () => <Badge tone="warn">Estimate</Badge>;

/** The Efficiency page's "Pickaxe ability" section, for the same range and area. */
export function AbilitySection({ area }: { area: string }) {
	const { dataVersion } = useApp();
	const [key, setKey] = useState<TrendKey>('unusedPerMiningHourMs');
	const { data, error } = useApi<any>(useRangedPath('/api/ability', { area: area || undefined }), dataVersion);
	if (error) return <ErrorBox message={error} />;
	if (!data) return <Loading />;
	const title = `Pickaxe ability${data.abilityName ? ` (${data.abilityName})` : ''}`;
	if (data.sessions === 0)
		return (
			<Card title={title}>
				<div className="text-xs text-ink-3">No session in this range has ability data yet. It is saved by mod 2.18.0 and newer once the mod has seen your pickaxe ability.</div>
			</Card>
		);
	const t = data.totals;
	const points = data.points.map((p: any, i: number) => ({ ...p, label: `#${i + 1} ${new Date(p.t).toLocaleDateString('en-US', { month: 'short', day: 'numeric' })}` }));
	return (
		<Card title={title} subtitle={`${data.sessions} session${data.sessions === 1 ? '' : 's'}, ${duration(t.miningMs)} of mining with the ability tracked`}>
			<Grid cols={4}>
				<Stat label="Casts" value={t.maxCasts > 0 ? `${count(t.castsOfKnownMax)} / ${count(t.maxCasts)}` : count(t.casts)} sub={t.castShare === null ? 'max needs a measured cooldown' : `${pct(t.castShare)} of the most possible`} />
				<Stat label="Ready unused" value={wait(t.readyUnusedMs)} sub={`${wait(t.unusedPerMiningHourMs)} per mining hour · longest ${wait(t.longestWaitMs)}`} tone={t.readyUnusedMs >= 60_000 ? 'warn' : undefined} />
				<Stat label="Est. blocks lost" value={est(t.blocksLost, count)} sub={`${perMin(t.abilityBlocksPerMinute)} blocks/min with it on, ${perMin(t.otherBlocksPerMinute)} without`} tone={t.blocksLost === null ? 'muted' : undefined} />
				<Stat label="Est. coins lost" value={est(t.coinsLost, coins)} sub={`${est(t.coinsLostPerMiningHour, coins)} per mining hour`} tone={t.coinsLost === null ? 'muted' : undefined} />
			</Grid>
			{t.notEnoughMana > 0 && (
				<div className="mt-3 text-xs text-ink-3">
					"Not enough mana" showed {count(t.notEnoughMana)} time{t.notEnoughMana === 1 ? '' : 's'} while the ability was ready, so part of the waiting was mana, not a late cast.
				</div>
			)}
			<div className="mt-4 mb-3 flex flex-wrap items-center gap-2">
				<Segmented size="xs" value={key} onChange={setKey} options={TRENDS} />
				{key === 'coinsLostPerMiningHour' && <EstimateBadge />}
			</div>
			<TimeChart data={points} dataKey={key} name={TRENDS.find((x) => x.value === key)!.label} format={fmtFor(key)} kind="line" color={SERIES[3]} height={200} />
			<div className="mt-3 space-y-2">
				{data.notes.map((n: string) => (
					<Note key={n} tone={n.includes('no ability data') ? 'warn' : 'info'}>
						{n}
					</Note>
				))}
			</div>
		</Card>
	);
}

/** One session's ability card on the session page. Hidden for sessions without ability data. */
export function AbilityCard({ uuid }: { uuid: string }) {
	const { dataVersion } = useApp();
	const { data: a, error } = useApi<any>(`/api/ability/sessions/${encodeURIComponent(uuid)}`, dataVersion);
	if (error || !a || !a.available) return null;
	return (
		<Card
			title={
				<span className="flex items-center gap-2">
					Pickaxe ability{a.name ? ` (${a.name})` : ''}
				</span>
			}
			subtitle={`${duration(a.miningMs)} of mining with the ability tracked · ${a.graceSeconds}s reaction time not counted`}
			action={<a href="#/efficiency" className="text-xs text-accent hover:underline">All sessions →</a>}
		>
			<div className="grid grid-cols-2 gap-x-4 gap-y-3 text-sm sm:grid-cols-4">
				{[
					['Casts', a.maxCasts === null ? count(a.casts) : `${count(a.casts)} / ${count(a.maxCasts)}`],
					['Ready unused', wait(a.readyUnusedMs)],
					['Longest wait', wait(a.longestWaitMs)],
					['Not enough mana', count(a.notEnoughMana)],
					['Est. blocks lost', est(a.blocksLost, count)],
					['Est. coins lost', est(a.coinsLost, coins)],
					['Blocks/min, ability on', perMin(a.abilityBlocksPerMinute)],
					['Blocks/min, off', perMin(a.otherBlocksPerMinute)],
				].map(([k, v]) => (
					<div key={k}>
						<div className="text-xs text-ink-3">{k}</div>
						<div className="tabular font-medium">{v}</div>
					</div>
				))}
			</div>
			<div className="mt-3 text-[11px] text-ink-3">Blocks and coins lost are estimates from this session's block rate with the ability on vs off.</div>
		</Card>
	);
}
