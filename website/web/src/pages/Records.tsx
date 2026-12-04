import { useState } from 'react';
import { useApp } from '../App';
import { ago, api, coins, count, date, duration, qs } from '../lib';
import { Button, Card, ErrorBox, Loading, Note, Progress, Select, Table, Td, useApi } from '../components/ui';

function RecordTile({ label, rec, format }: { label: string; rec: any; format: (n: number) => string }) {
	return (
		<div className="rounded-xl border border-line bg-panel px-4 py-3.5">
			<div className="text-xs font-medium tracking-wide text-ink-3 uppercase">{label}</div>
			{rec ? (
				<a href={`#/sessions/${rec.session.uuid}`} className="group block">
					<div className="tabular mt-1 text-2xl font-semibold group-hover:text-accent">{format(rec.value)}</div>
					<div className="text-xs text-ink-3">{date(rec.session.startedAt)} →</div>
				</a>
			) : (
				<div className="mt-1 text-sm text-ink-3">No record yet</div>
			)}
		</div>
	);
}

/** "· about 41h 12m of mining to go, around Dec 3" plus what the estimate is based on. */
function Eta({ g }: { g: any }) {
	if (g.reached) return null;
	const when = g.etaDate ? new Date(g.etaDate) : null;
	const far = when && g.etaDate - Date.now() > 365 * 86_400_000;
	const day = when && (when.getFullYear() === new Date().getFullYear()
		? when.toLocaleDateString('en-US', { month: 'short', day: 'numeric' })
		: when.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' }));
	if (g.rate?.days > 0) {
		// Mod 3.16.0: a collection the mod's pickup counter counts (crops, mob drops...).
		return (
			<>
				{' · '}
				<span className="text-ink-2">
					{g.hoursToGo !== null && g.hoursToGo !== undefined ? `about ${duration(g.hoursToGo * 3_600_000)} of collecting to go` : 'no hourly rate yet'}
					{when ? (far ? ', over a year away' : `, around ${day}`) : ''}
				</span>
				<span title={`Per hour: time spent collecting it over your last ${g.rate.days} days that collected it. Per day: the last 14 days.`}>
					{' '}({g.rate.perHour > 0 ? `${count(g.rate.perHour)}/h, ` : ''}{count(g.rate.perDay)}/day over {g.rate.days} {g.rate.days === 1 ? 'day' : 'days'})
				</span>
			</>
		);
	}
	if (g.hoursToGo === null || g.hoursToGo === undefined) return <> · no average yet: {g.collection?.counted ? 'pick some up in game and it starts counting' : 'mine some of it for at least a minute'}</>;
	const unit = g.kind === 'profit' || g.kind === 'coins' ? coins(g.rate?.perHour ?? 0) : count(g.rate?.perHour ?? 0);
	return (
		<>
			{' · '}
			<span className="text-ink-2">
				about {duration(g.hoursToGo * 3_600_000)} of mining to go{when ? (far ? ', over a year away' : `, around ${day}`) : ''}
			</span>
			{g.kind !== 'hours' && g.rate && (
				<span title={`Average per active hour over your last ${g.rate.sessions} ${g.rate.method ? g.rate.method + ' ' : ''}sessions that mined it. The date assumes your usual ${g.hoursPerDay?.toFixed(1)}h of mining a day over the last 14 days.`}>
					{' '}({unit}/h over {g.rate.sessions} {g.rate.method ? `${g.rate.method} ` : ''}{g.rate.sessions === 1 ? 'session' : 'sessions'}{g.hoursPerDay > 0 ? `, ${g.hoursPerDay.toFixed(1)}h a day` : ''})
				</span>
			)}
			{g.kind === 'hours' && g.hoursPerDay > 0 && <> ({g.hoursPerDay.toFixed(1)}h a day)</>}
		</>
	);
}

/** "Dec 3" or "Dec 3, 2027". */
function shortDate(ms: number) {
	const when = new Date(ms);
	if (ms - Date.now() > 365 * 86_400_000) return 'over a year away';
	return when.getFullYear() === new Date().getFullYear()
		? when.toLocaleDateString('en-US', { month: 'short', day: 'numeric' })
		: when.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
}

/** The heading of a goal card, for website goals and goals set in game (app 1.28.0). */
function goalTitle(g: any) {
	if (g.source === 'game') {
		if (g.kind === 'skill') return g.title ?? `Reach ${count(g.target)} ${g.skill.label} XP`;
		if (g.kind === 'collection') return `Reach ${count(g.target)} ${g.materialLabel} collection`;
		if (g.kind === 'coleweight') return `Reach ${count(g.target)} Coleweight`;
		if (g.kind === 'coins') return `Earn ${coins(g.target)}`;
		if (g.kind === 'session') return `${g.material === 'COINS' ? coins(g.target) : count(g.target) + ' ' + g.materialLabel} in one session`;
		return `Collect ${count(g.target)} ${g.materialLabel}`;
	}
	return g.label || (g.kind === 'collection' ? `Reach ${count(g.target)} ${g.materialLabel} collection` : g.kind === 'units' ? `Collect ${count(g.target)} ${g.materialLabel}` : g.kind === 'profit' ? `Earn ${coins(g.target)}` : `Mine for ${g.target} hours`);
}

function Goals() {
	const { dataVersion, meta, profile } = useApp();
	const pq = qs({ profile: profile || undefined });
	const { data, error, reload } = useApi<any>('/api/goals' + pq, dataVersion + pq);
	const [kind, setKind] = useState('collection');
	const [collection, setCollection] = useState('COAL');
	const [material, setMaterial] = useState('COAL');
	const [target, setTarget] = useState('');
	const [since, setSince] = useState('all');
	const [label, setLabel] = useState('');
	const [msg, setMsg] = useState<string | null>(null);

	const add = async () => {
		setMsg(null);
		const sinceMs = since === 'all' ? null : since === 'today' ? new Date().setHours(0, 0, 0, 0) : Date.now();
		try {
			await api('/api/goals' + pq, { method: 'POST', body: { kind, material: kind === 'units' ? material : kind === 'collection' ? collection : null, target: Number(target.replace(/[, _]/g, '')), since: sinceMs, label: label || null } });
			setTarget('');
			setLabel('');
			reload();
		} catch (e) {
			setMsg((e as Error).message);
		}
	};
	const remove = async (id: number) => {
		if (!window.confirm('Remove this goal? Your sessions are not affected.')) return;
		await api(`/api/goals/${id}` + pq, { method: 'DELETE' });
		reload();
	};
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	const fmt = (k: string, n: number) => (k === 'profit' || k === 'coins' ? coins(n) : k === 'hours' ? n.toFixed(1) + 'h' : count(n));
	return (
		<Card title="Goals" subtitle="Every goal, from here and from the game, soonest first. Collection and skill goals start from your totals read in game; time left uses your last 10 sessions that mined it">
			{!data ? (
				<Loading />
			) : (
				<div className="space-y-4">
					{(data.all ?? data.goals).length === 0 && <div className="text-xs text-ink-3">No goals yet. Add one below, or in game on the mod's Goals page.</div>}
					{(data.all ?? data.goals).length > 1 && <div className="text-[11px] text-ink-3">Soonest first: goals with a date, then ones with only hours left, then ones with no time yet, then reached.</div>}
					{(data.all ?? data.goals).map((g: any) => (
						<div key={g.source === 'game' ? `game-${g.modIndex}` : g.id} className="rounded-lg border border-line bg-panel-2 p-3">
							<div className="mb-2 flex flex-wrap items-baseline justify-between gap-2">
								<div className="text-sm font-medium">
									{goalTitle(g)}
									{g.source === 'game' && <span className="ml-2 rounded bg-panel px-1.5 py-0.5 text-[10px] font-normal text-ink-3" title="Set in game. Change or remove it on the mod's Goals page.">in game{g.pinned ? ' · on HUD' : ''}</span>}
									{g.reached && <span className="ml-2 text-xs text-good">✓ reached</span>}
								</div>
								<div className="flex items-center gap-3 text-xs text-ink-3">
									{g.current !== null && g.current !== undefined && (
										<span className="tabular">
											{fmt(g.kind, g.current)} / {fmt(g.kind, g.target)}
										</span>
									)}
									{g.source !== 'game' && (
										<button onClick={() => remove(g.id)} className="hover:text-bad" aria-label="Remove goal">
											✕
										</button>
									)}
								</div>
							</div>
							{g.current !== null && g.current !== undefined && <Progress value={g.progress} />}
							{g.kind === 'collection' ? (
								<div className="mt-1.5 text-[11px] text-ink-3">
									{g.collection?.read ? (
										<>
											{(g.progress * 100).toFixed(1)}% · your collection {g.collection.approx ? '~' : ''}{count(g.collection.yourShare)} read in game {ago(g.collection.readAt)}
											{g.collection.sinceReading > 0 && <span className="text-warn"> + ~{count(g.collection.sinceReading)} {g.collection.counted ? 'collected' : 'mined'} since, counted by the mod</span>}
											{g.collection.tier !== undefined && <> · tier {g.collection.tier}{g.collection.nextTier ? `, next at ${count(g.collection.nextTier)}` : ' (maxed)'}</>}
											<Eta g={g} />
											{g.collection.approx && <div className="text-warn">Rounded total from a skill's collection overview: open /collection → {g.materialLabel} in game for the exact number.</div>}
										</>
									) : (
										<span className="text-warn">Not read yet: open /collection → {g.materialLabel} in game once and progress appears here.</span>
									)}
								</div>
							) : g.kind === 'skill' ? (
								<div className="mt-1.5 text-[11px] text-ink-3">
									{g.current === null ? (
										<span className="text-warn">Not read yet: open /skills in game once and progress appears here.</span>
									) : (
										<>
											{(g.progress * 100).toFixed(1)}% · level {g.skill.level}, read from /skills {ago(g.skill.readAt)}
											{!g.reached && (g.skill.perDay > 0 ? (
												<>
													{' · '}
													<span className="text-ink-2">{g.etaDate ? `around ${shortDate(g.etaDate)}` : ''}</span>
													<span title="XP gained between your visits to /skills, per calendar day, over the last 14 days."> ({count(g.skill.perDay)} XP/day over {g.skill.days} {g.skill.days === 1 ? 'day' : 'days'})</span>
												</>
											) : <> · no average yet: open /skills again after you play</>)}
											{!g.skill.exact && <div className="text-warn">The XP needed shown in game did not match the XP table, so the total may be a little off.</div>}
										</>
									)}
								</div>
							) : g.gameOnly ? (
								<div className="mt-1.5 text-[11px] text-ink-3">
									{g.kind === 'coleweight' ? 'Coleweight progress is shown in game (after /coaltracker cw sync).' : 'Counted per session in game: progress shows on the HUD and the mod\'s Goals page.'}
								</div>
							) : (
							<div className="mt-1.5 text-[11px] text-ink-3">
								{(g.progress * 100).toFixed(1)}% · {g.lifetimeCounter ? 'lifetime counter' : g.since ? `since ${date(g.since)}` : 'all time'}
								<Eta g={g} />
							</div>
							)}
						</div>
					))}
					<div className="flex flex-wrap items-end gap-2 border-t border-line pt-4">
						<Select label="Type" value={kind} onChange={setKind}>
							<option value="collection">Reach a collection total</option>
							<option value="units">Mine an amount (tracked sessions)</option>
							<option value="profit">Earn profit</option>
							<option value="hours">Mining hours</option>
						</Select>
						{kind === 'collection' && (
							<Select value={collection} onChange={setCollection}>
								{Array.from(new Set(Object.values(data.collections ?? {}).map((c: any) => c.category))).map((cat: any) => (
									<optgroup key={cat} label={cat}>
										{Object.entries(data.collections ?? {})
											.filter(([, c]: [string, any]) => c.category === cat)
											.sort((a: any, b: any) => a[1].name.localeCompare(b[1].name))
											.map(([id, c]: [string, any]) => (
												<option key={id} value={id}>
													{c.name}
												</option>
											))}
									</optgroup>
								))}
							</Select>
						)}
						{kind === 'units' && (
							<Select value={material} onChange={setMaterial}>
								{(meta?.allMaterials ?? []).map((m: any) => (
									<option key={m.key} value={m.key}>
										{m.label}
									</option>
								))}
							</Select>
						)}
						<input value={target} onChange={(e) => setTarget(e.target.value)} placeholder={kind === 'hours' ? 'Hours' : 'Target amount'} inputMode="decimal" className="w-32 rounded-lg border border-line bg-panel-2 px-2 py-1.5 text-xs outline-none focus:border-accent" />
						{kind !== 'collection' && <Select label="Count" value={since} onChange={setSince}>
							<option value="all">all time</option>
							<option value="today">from today</option>
							<option value="now">from now</option>
						</Select>}
						<input value={label} onChange={(e) => setLabel(e.target.value)} placeholder="Name (optional)" className="w-40 rounded-lg border border-line bg-panel-2 px-2 py-1.5 text-xs outline-none focus:border-accent" />
						<Button tone="primary" onClick={add} disabled={!target}>
							Add goal
						</Button>
					</div>
					{msg && <div className="text-xs text-bad">{msg}</div>}
				</div>
			)}
		</Card>
	);
}

export default function Records() {
	const { dataVersion } = useApp();
	const { data, error, reload } = useApi<any>('/api/records', dataVersion);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	return (
		<div className="space-y-4">
			<div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
				<RecordTile label="Highest profit per hour" rec={data.highestProfitPerHour} format={coins} />
				<RecordTile label="Highest session profit" rec={data.highestProfit} format={coins} />
				<RecordTile label="Longest session" rec={data.longestSession} format={duration} />
				<RecordTile label="Most coal in a session" rec={data.mostCoal} format={count} />
				<RecordTile label="Most Hard Stone in a session" rec={data.mostHardStone} format={count} />
				<RecordTile label="Most blocks in a session" rec={data.mostBlocks} format={count} />
			</div>
			{data.perMaterial.length > 0 && (
				<Card title="Best session for each material">
					<Table head={['Material', 'Most in one session', 'When']}>
						{data.perMaterial.map((r: any) => (
							<tr key={r.material}>
								<Td right={false}>{r.label}</Td>
								<Td>{count(r.record.value)}</Td>
								<Td>
									<a className="text-ink-2 hover:text-accent" href={`#/sessions/${r.record.session.uuid}`}>
										{date(r.record.session.startedAt)}
									</a>
								</Td>
							</tr>
						))}
					</Table>
				</Card>
			)}
			<Goals />
			<Note>Profit per hour records only count sessions with at least {data.minRateMinutes} minutes of mining.</Note>
		</div>
	);
}
