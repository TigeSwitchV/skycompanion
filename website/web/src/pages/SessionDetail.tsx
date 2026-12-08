import { useApp } from '../App';
import { coins, count, dateTime, duration, pct, SERIES } from '../lib';
import { Badge, Card, ErrorBox, Grid, Loading, Note, Stat, StatusBadge, Table, Td, useApi } from '../components/ui';
import { TimeChart } from '../components/charts';
import { ShareCard } from './shared';
import { ActivityTimeline } from '../components/ActivityTimeline';
import { frac } from '../efficiency';
import { AbilityCard } from '../components/AbilityViews';
import { HeatmapCard } from '../components/HeatmapViews';
import { EventsCard } from '../components/EventViews';
import { CoachCard } from '../components/CoachViews';

function EfficiencyCard({ uuid }: { uuid: string }) {
	const { dataVersion } = useApp();
	const { data: e, error } = useApi<any>(`/api/efficiency/sessions/${encodeURIComponent(uuid)}`, dataVersion);
	if (error) return null;
	if (!e) return null;
	if (!e.available)
		return (
			<Card title="Efficiency">
				<div className="text-xs text-ink-3">{e.reason}</div>
			</Card>
		);
	const m = e.metrics;
	const secs = (ms: number | null) => (ms === null ? '–' : ms < 60_000 ? `${(ms / 1000).toFixed(1)}s` : duration(ms));
	return (
		<Card title="Efficiency" subtitle={`${duration(m.totalMs)} tracked in a mining area`} action={<a href="#/efficiency" className="text-xs text-accent hover:underline">All sessions →</a>}>
			<div className="mb-4 grid grid-cols-2 gap-x-4 gap-y-3 text-sm sm:grid-cols-4">
				{[
					['Efficiency', pct(frac(m.efficiencyPercent))],
					['Uptime', pct(frac(m.activeMiningPercent))],
					['Coal share', pct(frac(m.coalSharePercent))],
					['Blocks / active min', m.blocksPerActiveMinute === null ? '–' : (Math.round(m.blocksPerActiveMinute * 10) / 10).toString()],
					['Coins / block', coins(m.coinsPerBlock)],
					['Profit / active h', coins(m.profitPerActiveHour)],
					['Profit / tracked h', coins(m.profitPerTotalHour)],
					['Travel / inventory', `${pct(frac(m.travelPercent))} / ${pct(frac(m.inventoryPercent))}`],
				].map(([k, v]) => (
					<div key={k}>
						<div className="text-xs text-ink-3">{k}</div>
						<div className="tabular font-medium">{v}</div>
					</div>
				))}
			</div>
			{e.timelineStored ? <ActivityTimeline rows={e.timeline} /> : <div className="text-xs text-ink-3">The timeline was not saved for this session (turned off in the mod's settings). The totals above are still exact.</div>}
			{e.opportunityCost.sessionsUsed > 0 && (
				<div className="mt-3">
					<Note>
						<Badge tone="warn">Estimate</Badge> Non-mining time at this session's own rate would be about {coins(e.opportunityCost.total)}. Not actual lost profit.
					</Note>
				</div>
			)}
		</Card>
	);
}

/** Recap card (app 1.12.0): the same short summary the mod posts in chat when a session ends. */
function RecapCard({ uuid, activity }: { uuid: string; activity: string }) {
	const { dataVersion } = useApp();
	const { data: r } = useApi<any>(`/api/sessions/${encodeURIComponent(uuid)}/recap`, dataVersion);
	if (!r) return null;
	const vs = r.vsAverage;
	const goalAmount = (g: any, v: number) => (g.kind === 'profit' || g.kind === 'coins' ? coins(v) : g.kind === 'coleweight' ? v.toFixed(2) : count(v));
	return (
		<Card title="Recap" subtitle={r.average.sessions > 0 ? `Compared with your ${r.average.sessions} other ${r.method} sessions` : `First ${r.method} session, nothing to compare with yet`}>
			<ul className="space-y-1.5 text-sm">
				<li>
					<span className="tabular font-medium">{coins(r.profit)}</span> in {duration(r.activeMs)} of {activity}, <span className="tabular">{coins(r.profitPerHour)}/h</span>
					{vs !== null && (
						<span className={vs >= 0 ? 'text-good' : 'text-warn'}>
							{' '}({vs >= 0 ? '+' : ''}{Math.round(vs * 100)}% vs your {r.method} average of {coins(r.average.profitPerHour)}/h)
						</span>
					)}
				</li>
				<li className="text-ink-2">
					{[
						r.efficiencyPercent !== null ? `Efficiency ${Math.round(r.efficiencyPercent)}%` : null,
						r.uptime !== null ? `Uptime ${Math.round(r.uptime * 100)}%` : null,
						r.coleweight ? `Coleweight +${r.coleweight.toFixed(2)}` : null,
						r.bestStretchPerHour ? `Best 2 minutes ${coins(r.bestStretchPerHour)}/h` : null,
					]
						.filter(Boolean)
						.join(' · ')}
				</li>
				{r.topDrops.length > 0 && <li className="text-ink-2">Top drops: {r.topDrops.map((d: any) => `${d.label} ${count(d.units)} (${coins(d.coins)})`).join(', ')}</li>}
				{r.goals.map((g: any) => (
					<li key={g.id} className="text-ink-2">
						Goal {g.label} to {goalAmount(g, g.target)}: <span className="text-good">+{goalAmount(g, g.gained)}</span>
						{g.progress !== null && ` · now ${pct(g.progress)}`}
					</li>
				))}
			</ul>
		</Card>
	);
}

/** The foraging part of a session (app 1.23.0, mod 3.14.0): trees felled, tree gift rewards, bonus drops. */
function ForagingCard({ d, activeMs }: { d: any; activeMs: number }) {
	const hours = activeMs / 3_600_000;
	const sorted = (o: any) => Object.entries((o ?? {}) as Record<string, number>).sort((a, b) => b[1] - a[1]);
	const trees = sorted(d.byTree);
	const rewards = sorted(d.giftRewards);
	const extras = [...sorted(d.bonusDrops).map(([n, c]) => [n, c, 'bonus drop'] as const), ...sorted(d.creatures).map(([n, c]) => [n, c, 'appeared'] as const)];
	const perHour = (n: number) => (hours > 0.01 ? `${count(n / hours)} per hour` : undefined);
	return (
		<Card title="Foraging" subtitle="Read from the tree blocks you broke and the Tree Gift messages">
			<Grid cols={4}>
				<Stat label="Trees felled" value={count(d.trees ?? 0)} sub={perHour(d.trees ?? 0)} />
				<Stat label="Your share per tree" value={`${Math.round(d.averagePercent ?? 0)}%`} sub="average of the gifts" />
				<Stat label="Whispers" value={count(d.whispers ?? 0)} sub={perHour(d.whispers ?? 0)} />
				<Stat label="Tree blocks broken" value={count(d.blocks ?? 0)} sub={perHour(d.blocks ?? 0)} />
			</Grid>
			<div className="mt-4 space-y-4">
				{trees.length > 0 && (
					<Table head={['Tree', 'Felled']}>
						{trees.map(([name, n]) => (
							<tr key={name}>
								<Td right={false}>{name}</Td>
								<Td>{count(n)}{hours > 0.01 ? <span className="text-ink-3"> · {count(n / hours)}/h</span> : null}</Td>
							</tr>
						))}
					</Table>
				)}
				{rewards.length > 0 && (
					<Table head={['Tree gift reward', 'Total']}>
						{rewards.map(([name, n]) => (
							<tr key={name}>
								<Td right={false}>{name}</Td>
								<Td>{count(n)}</Td>
							</tr>
						))}
					</Table>
				)}
				{extras.length > 0 && (
					<Table head={['After a tree', 'Count']}>
						{extras.map(([name, n, kind]) => (
							<tr key={kind + name}>
								<Td right={false}>{name} <span className="text-ink-3">{kind}</span></Td>
								<Td>{count(n)}</Td>
							</tr>
						))}
					</Table>
				)}
			</div>
		</Card>
	);
}

/** The dungeons part of a session (app 1.31.0, mod 3.37.0): runs, floors, chests bought and costs. */
function DungeonsCard({ d, activeMs, profit }: { d: any; activeMs: number; profit: number }) {
	const hours = activeMs / 3_600_000;
	const runs = Number(d.finished) || 0;
	const floors = Object.entries((d.byFloor ?? {}) as Record<string, any>);
	const list = ((d.runList ?? []) as any[]).slice().reverse();
	const later = (d.croesusLater ?? []) as any[];
	const secs = (ms: number) => (ms > 0 ? duration(ms) : '–');
	const costs = (Number(d.chestCost) || 0) + (Number(d.kismetCost) || 0) + (Number(d.consumedCost) || 0);
	return (
		<Card title="Dungeons" subtitle={`Read from the end-of-run summary and the reward chests you opened${d.mainFloor ? ` · mostly ${d.mainFloor}` : ''}`}>
			<Grid cols={4}>
				<Stat label="Runs finished" value={count(runs)} sub={hours > 0.01 ? `${count(runs / hours)} per hour` : undefined} />
				<Stat label="Profit per run" value={runs > 0 ? coins(profit / runs) : '–'} sub="chest loot minus costs" />
				<Stat label="Average run" value={secs(d.avgRunMs ?? 0)} sub={`${count(d.sPlus ?? 0)} S+`} />
				<Stat label="Costs" value={coins(costs)} sub={`chests ${coins(d.chestCost ?? 0)}, Kismet ${coins(d.kismetCost ?? 0)}, used up ${coins(d.consumedCost ?? 0)}`} />
			</Grid>
			<div className="mt-4 space-y-4">
				{floors.length > 0 && (
					<Table head={['Floor', 'Runs', 'S+', 'Average', 'Best', 'Profit']}>
						{floors.map(([k, f]) => (
							<tr key={k}>
								<Td right={false}>{f.label ?? k}</Td>
								<Td>{count(f.finished ?? 0)}</Td>
								<Td>{count(f.sPlus ?? 0)}</Td>
								<Td>{secs(f.avgMs ?? 0)}</Td>
								<Td>{secs(f.bestMs ?? 0)}</Td>
								<Td>{coins(f.profit ?? 0)}</Td>
							</tr>
						))}
					</Table>
				)}
				{list.length > 0 && (
					<Table head={['Run', 'Floor', 'Score', 'Time', 'Chests', 'Profit']}>
						{list.map((r) => (
							<tr key={r.id}>
								<Td right={false}>{dateTime(r.id)}</Td>
								<Td right={false}>{r.floor ?? '?'}</Td>
								<Td>{r.finished ? `${r.grade ?? ''} ${r.score ?? ''}` : <span className="text-ink-3">left early</span>}</Td>
								<Td>{secs(r.runMs ?? 0)}</Td>
								<Td right={false}>
									{(r.chests ?? []).length === 0 ? (
										<span className="text-ink-3">none</span>
									) : (
										(r.chests as any[]).map((c, i) => (
											<span key={i} title={(c.items ?? []).map((x: any) => `${x.name}${x.count > 1 ? ' x' + x.count : ''}: ${coins(x.value ?? 0)}`).join('\n')}>
												{i > 0 ? ', ' : ''}
												{c.chest}
												{c.croesus ? ' (Croesus)' : ''}
											</span>
										))
									)}
								</Td>
								<Td>{coins(r.profit ?? 0)}</Td>
							</tr>
						))}
					</Table>
				)}
				{later.length > 0 && <Note>{later.length} Croesus chest(s) bought in this session were for runs of earlier sessions; their loot counts in this session.</Note>}
			</div>
		</Card>
	);
}

const DIANA_MOBS: [string, string, boolean][] = [
	['hunter', 'Minos Hunter', false], ['lynx', 'Siamese Lynxes', false], ['nymph', 'Stranded Nymph', false], ['bull', 'Cretan Bull', false],
	['harpy', 'Harpy', false], ['gaia', 'Gaia Construct', false], ['minotaur', 'Minotaur', false], ['champion', 'Minos Champion', false],
	['sphinx', 'Sphinx', true], ['inquisitor', 'Minos Inquisitor', true], ['manticore', 'Manticore', true], ['kingminos', 'King Minos', true],
];

/** The Diana part of a session (app 1.33.0, mod 3.50.0): burrows, coins dug, mythological creatures, treasure and drop lines. */
function DianaCard({ d, activeMs, profit }: { d: any; activeMs: number; profit: number }) {
	const hours = activeMs / 3_600_000;
	const burrows = Number(d.burrows) || 0;
	const mobs = (d.mobs ?? {}) as Record<string, number>;
	const mobTotal = Object.values(mobs).reduce((a, b) => a + (Number(b) || 0), 0);
	const drops = Object.entries((d.drops ?? {}) as Record<string, number>).sort((a, b) => b[1] - a[1]);
	const value = (d.dropValue ?? {}) as Record<string, number>;
	const shardValue = (d.shardValue ?? {}) as Record<string, number>;
	const shards = Object.entries((d.shards ?? {}) as Record<string, number>).sort((a, b) => (shardValue[b[0]] ?? 0) - (shardValue[a[0]] ?? 0));
	return (
		<Card title="Diana" subtitle="Read from the Griffin burrow, treasure and creature messages">
			<Grid cols={4}>
				<Stat label="Burrows dug" value={count(burrows)} sub={hours > 0.01 ? `${count(burrows / hours)} per hour` : undefined} />
				<Stat label="Profit per burrow" value={burrows > 0 ? coins(profit / burrows) : '–'} sub={`${count(d.chains ?? 0)} chains finished`} />
				<Stat label="Coins dug" value={coins(d.coinsDug ?? 0)} sub={`${count(d.treasures ?? 0)} treasure burrows`} />
				<Stat label="Creatures" value={count(mobTotal)} sub={`${count(d.inquisitors ?? 0)} Inquisitors`} />
			</Grid>
			<div className="mt-4 space-y-4">
				{mobTotal > 0 && (
					<Table head={['Creature', 'Dug out', 'Per hour', 'Share']}>
						{DIANA_MOBS.filter(([k]) => (mobs[k] ?? 0) > 0).map(([k, label, rare]) => (
							<tr key={k}>
								<Td right={false}>{rare ? <span className="font-semibold">{label}</span> : label}</Td>
								<Td>{count(mobs[k])}</Td>
								<Td>{hours > 0.01 ? count(mobs[k] / hours) : '–'}</Td>
								<Td>{pct(mobs[k] / mobTotal)}</Td>
							</tr>
						))}
					</Table>
				)}
				{drops.length > 0 && (
					<Table head={['Treasure / drop line', 'Count', 'Value']}>
						{drops.map(([name, n]) => (
							<tr key={name}>
								<Td right={false}>{name}</Td>
								<Td>{count(n)}</Td>
								<Td>{value[name] ? coins(value[name]) : <span className="text-ink-3">in the drops table</span>}</Td>
							</tr>
						))}
					</Table>
				)}
				{shards.length > 0 && (
					<Table head={['Shard', 'Got', 'Per hour', 'Value']}>
						{shards.map(([name, n]) => (
							<tr key={name}>
								<Td right={false}>{name}</Td>
								<Td>{count(n)}</Td>
								<Td>{hours > 0.01 ? count(n / hours) : '–'}</Td>
								<Td>{shardValue[name] ? coins(shardValue[name]) : <span className="text-ink-3">no price</span>}</Td>
							</tr>
						))}
					</Table>
				)}
			</div>
		</Card>
	);
}

/** The slayer part of a session (app 1.30.0, mod 3.36.0): bosses, quest cost, kill times, drop lines, RNG meter. */
function SlayerCard({ d, activeMs, profit }: { d: any; activeMs: number; profit: number }) {
	const hours = activeMs / 3_600_000;
	const bosses = Number(d.bosses) || 0;
	const quests = Object.values((d.byQuest ?? {}) as Record<string, any>).sort((a, b) => (b.slain ?? 0) - (a.slain ?? 0));
	const drops = Object.entries((d.drops ?? {}) as Record<string, number>).sort((a, b) => b[1] - a[1]);
	const value = (d.dropValue ?? {}) as Record<string, number>;
	const meters = Object.entries((d.rngMeter ?? {}) as Record<string, any>);
	const secs = (ms: number) => (ms > 0 ? duration(ms) : '–');
	return (
		<Card title="Slayer" subtitle={`Read from the slayer quest messages and the quest sidebar${d.mainQuest ? ` · mostly ${d.mainQuest}` : ''}`}>
			<Grid cols={4}>
				<Stat label="Bosses killed" value={count(bosses)} sub={hours > 0.01 ? `${count(bosses / hours)} per hour` : undefined} />
				<Stat label="Profit per boss" value={bosses > 0 ? coins(profit / bosses) : '–'} sub="drops minus quest cost" />
				<Stat label="Quest cost" value={coins(d.questCost ?? 0)} sub={`${count(d.questsStarted ?? 0)} quests, ${count(d.questsFailed ?? 0)} failed`} />
				<Stat label="Average kill" value={secs(d.avgKillMs ?? 0)} sub={d.avgSpawnMs ? `spawning took ${duration(d.avgSpawnMs)}` : undefined} />
			</Grid>
			<div className="mt-4 space-y-4">
				{quests.length > 0 && (
					<Table head={['Boss', 'Killed', 'Failed', 'Spawn', 'Kill']}>
						{quests.map((q) => (
							<tr key={q.label}>
								<Td right={false}>{q.label}</Td>
								<Td>{count(q.slain ?? 0)}{hours > 0.01 ? <span className="text-ink-3"> · {count((q.slain ?? 0) / hours)}/h</span> : null}</Td>
								<Td>{count(q.failed ?? 0)}</Td>
								<Td>{secs(q.avgSpawnMs ?? 0)}</Td>
								<Td>{secs(q.avgKillMs ?? 0)}</Td>
							</tr>
						))}
					</Table>
				)}
				{drops.length > 0 && (
					<Table head={['Drop line', 'Count', 'Value']}>
						{drops.map(([name, n]) => (
							<tr key={name}>
								<Td right={false}>{name}</Td>
								<Td>{count(n)}</Td>
								<Td>{value[name] ? coins(value[name]) : <span className="text-ink-3">in the drops table</span>}</Td>
							</tr>
						))}
					</Table>
				)}
				{meters.length > 0 && (
					<Table head={['RNG meter', 'Drop', 'Stored XP', 'Progress']}>
						{meters.map(([type, m]) => (
							<tr key={type}>
								<Td right={false}>{type[0].toUpperCase() + type.slice(1)}</Td>
								<Td right={false}>{m.drop ?? <span className="text-ink-3">not read</span>}</Td>
								<Td>{m.stored != null ? count(m.stored) : '–'}</Td>
								<Td>{m.goal ? pct(Math.min(1, (m.stored ?? 0) / m.goal)) : '–'}</Td>
							</tr>
						))}
					</Table>
				)}
			</div>
		</Card>
	);
}

/** The fishing part of a session (app 1.17.0, mod 2.23.0): sea creatures, trophy fish, treasure, rare drops. */
function FishingCard({ d, activeMs }: { d: any; activeMs: number }) {
	const hours = activeMs / 3_600_000;
	const creatures = Object.entries((d.byCreature ?? {}) as Record<string, number>).sort((a, b) => b[1] - a[1]);
	const trophies: [string, string, number][] = [];
	for (const [fish, tiers] of Object.entries((d.trophyFish ?? {}) as Record<string, Record<string, number>>)) for (const [tier, n] of Object.entries(tiers)) trophies.push([fish, tier, n]);
	const treasure = Object.entries((d.treasure ?? {}) as Record<string, number>);
	return (
		<Card title="Fishing" subtitle="Read from the catch messages while your bobber was out">
			<Grid cols={4}>
				<Stat label="Sea creatures" value={count(d.seaCreatures ?? 0)} sub={hours > 0.01 ? `${count((d.seaCreatures ?? 0) / hours)} per hour` : undefined} />
				<Stat label="Double hooks" value={count(d.doubleHooks ?? 0)} />
				<Stat label="Casts" value={count(d.casts ?? 0)} />
				<Stat label="Rare drops" value={count((d.rareDrops ?? []).length)} sub={(d.rareDrops ?? []).slice(0, 3).join(', ') || undefined} />
			</Grid>
			<div className="mt-4 space-y-4">
				{creatures.length > 0 && (
					<Table head={['Sea creature', 'Caught']}>
						{creatures.map(([name, n]) => (
							<tr key={name}>
								<Td right={false}>{name}</Td>
								<Td>{count(n)}{hours > 0.01 ? <span className="text-ink-3"> · {count(n / hours)}/h</span> : null}</Td>
							</tr>
						))}
					</Table>
				)}
				{(trophies.length > 0 || treasure.length > 0) && (
					<Table head={['Trophy fish / treasure', 'Count']}>
						{trophies.map(([fish, tier, n]) => (
							<tr key={fish + tier}>
								<Td right={false}>{fish} <span className="text-ink-3">{tier.charAt(0) + tier.slice(1).toLowerCase()}</span></Td>
								<Td>{count(n)}</Td>
							</tr>
						))}
						{treasure.map(([grade, n]) => (
							<tr key={grade}>
								<Td right={false}>{grade.charAt(0).toUpperCase() + grade.slice(1)} catch</Td>
								<Td>{count(n)}</Td>
							</tr>
						))}
					</Table>
				)}
			</div>
		</Card>
	);
}

export default function SessionDetail({ uuid }: { uuid: string }) {
	const { dataVersion } = useApp();
	const { data: s, error, reload } = useApi<any>(`/api/sessions/${encodeURIComponent(uuid)}`, dataVersion);
	if (error && !s) return <ErrorBox message={error} onRetry={reload} />;
	if (!s) return <Loading />;
	const mining = (s.activity ?? 'mining') === 'mining';
	const activityLabel = mining ? 'Mining' : s.method;
	const samples = s.samples.map((p: any) => ({ t: p.activeMinutes, label: `${Math.round(p.activeMinutes)} min`, coins: p.coins }));
	return (
		<div className="space-y-4">
			<div className="flex flex-wrap items-center gap-3">
				<a href="#/sessions" className="text-xs text-ink-3 hover:text-ink">
					← Sessions
				</a>
				<h2 className="text-base font-semibold">{dateTime(s.startedAt)}</h2>
				<StatusBadge status={s.status} />
				<a href={`#/compare?a=${s.uuid}`} className="ml-auto text-xs text-accent hover:underline">
					Compare with another session →
				</a>
			</div>
			<Grid cols={4}>
				<Stat label="Profit" value={coins(s.profit)} sub={s.expenses > 0 ? `${coins(s.coins)} earned, ${coins(s.expenses)} spent` : undefined} />
				<Stat label="Profit per hour" value={coins(s.profitPerHour)} />
				<Stat label={`${activityLabel} time`} value={duration(s.activeMs)} sub={`${duration(s.durationMs)} start to end · ${pct(s.durationMs ? s.activeMs / s.durationMs : null)} uptime`} />
				<Stat label="Items" value={count(s.units)} sub={`${count(s.unitsPerHour)} per hour`} />
				{mining && <Stat label="Blocks mined" value={s.blocksMined === null ? '–' : count(s.blocksMined)} sub={s.blocksMined === null ? 'not counted in this session' : `${count(s.blocksPerHour)} per hour`} tone={s.blocksMined === null ? 'muted' : undefined} />}
				<Stat label="Area" value={<span className="text-lg">{s.area ?? '–'}</span>} sub={s.areas.length > 1 ? `visited: ${s.areas.join(', ')}` : undefined} />
				{mining && <Stat
					label="Mining method"
					value={<span className="text-lg">{s.method}</span>}
					sub={[s.methodSource === 'manual' ? 'set in game' : 'from the drops', s.route ? `route: ${s.route}` : null].filter(Boolean).join(' · ')}
				/>}
				{mining ? <Stat label="Mining XP" value="Not tracked" sub="Mining 60 shows no XP" tone="muted" /> : <Stat label="Activity" value={<span className="text-lg">{activityLabel}</span>} />}
			</Grid>
			<RecapCard uuid={s.uuid} activity={activityLabel.toLowerCase()} />
			{mining && <CoachCard uuid={s.uuid} />}
			{samples.length > 1 && (
				<Card title="Coins during the session" subtitle={`By minutes of ${activityLabel.toLowerCase()} (pauses removed)`}>
					<TimeChart data={samples} dataKey="coins" name="Coins" format={coins} color={SERIES[0]} />
				</Card>
			)}
			{s.activity === 'fishing' && s.activityData && <FishingCard d={s.activityData} activeMs={s.activeMs} />}
			{s.activity === 'foraging' && s.activityData && <ForagingCard d={s.activityData} activeMs={s.activeMs} />}
			{s.activity === 'slayer' && s.activityData && <SlayerCard d={s.activityData} activeMs={s.activeMs} profit={s.profit} />}
			{s.activity === 'dungeons' && s.activityData && <DungeonsCard d={s.activityData} activeMs={s.activeMs} profit={s.profit} />}
			{s.activity === 'diana' && s.activityData && <DianaCard d={s.activityData} activeMs={s.activeMs} profit={s.profit} />}
			{mining && <EfficiencyCard uuid={s.uuid} />}
			{mining && <EventsCard uuid={s.uuid} />}
			{mining && <AbilityCard uuid={s.uuid} />}
			{mining && <HeatmapCard uuid={s.uuid} />}
			<div className="grid gap-4 lg:grid-cols-2">
				<ShareCard title="Profit by drop" items={s.materialDetail.map((m: any) => ({ key: m.material, label: m.label, value: m.coins }))} valueName="profit" />
				<Card title="Session record" subtitle="Where this data came from">
					<dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1.5 text-xs">
						{s.profile && (
							<>
								<dt className="text-ink-3">Profile</dt>
								<dd className="text-ink-2">{s.profile}{s.profileTagged ? '' : ' (saved before profile tracking)'}</dd>
							</>
						)}
						{s.source && (
							<>
								<dt className="text-ink-3">PC</dt>
								<dd className="text-ink-2">{s.source}</dd>
							</>
						)}
						<dt className="text-ink-3">File</dt>
						<dd className="font-mono break-all text-ink-2">{s.fileName}</dd>
						<dt className="text-ink-3">Format</dt>
						<dd className="text-ink-2">version {s.formatVersion}{s.modVersion ? `, mod ${s.modVersion}` : ''}</dd>
						<dt className="text-ink-3">Prices</dt>
						<dd className="text-ink-2">{s.priceMode ?? '–'}, valued when collected {s.hasPriceSnapshot ? <Badge tone="good">price snapshot</Badge> : <Badge>no price snapshot</Badge>}</dd>
						<dt className="text-ink-3">Session id</dt>
						<dd className="font-mono break-all text-ink-3">{s.uuid}</dd>
					</dl>
				</Card>
			</div>
			<Card title="Every drop">
				<Table head={['Material', 'Items', 'Per hour', 'Stored value', 'Per item', 'NPC value', 'Inventory', 'Sacks', 'Stash']}>
					{s.materialDetail.map((m: any) => (
						<tr key={m.material}>
							<Td right={false}>{m.label}</Td>
							<Td>{count(m.units)}</Td>
							<Td>{count(m.perHour)}</Td>
							<Td>{coins(m.coins)}</Td>
							<Td>{m.units ? (m.coins / m.units).toFixed(2) : '–'}</Td>
							<Td className="text-ink-2">{m.npcValue === null ? '–' : coins(m.npcValue)}</Td>
							<Td className="text-ink-2">{count(m.inventory)}</Td>
							<Td className="text-ink-2">{count(m.sacks)}</Td>
							<Td className="text-ink-2">{count(m.stash)}</Td>
						</tr>
					))}
				</Table>
			</Card>
			{s.odd && (
				<Note tone={s.oddLeft ? 'warn' : undefined}>
					{s.oddLeft
						? `Odd session: ${s.odd} It is left out of rates, averages, records, goal times, the Coach and Compare Skills; its coins still count in totals. If it's right, open it in the mod's History and press "It's fine, count it".`
						: `Odd session, marked fine in the mod, so it counts. ${s.odd}`}
				</Note>
			)}
			{s.status === 'interrupted' && <Note tone="warn">This session was cut off (the game closed or crashed before it ended). The numbers are what was saved at its last autosave, at most a minute before.</Note>}
			{s.unresolvedStash > 0 && <Note tone="warn">{count(s.unresolvedStash)} Material Stash items were never read from the View Stash menu in this session and are not included above.</Note>}
			{s.confidence?.notes?.map((n: string) => <Note key={n}>{n}</Note>)}
		</div>
	);
}
