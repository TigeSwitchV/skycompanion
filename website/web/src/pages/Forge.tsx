import { Fragment, useState } from 'react';
import { useApp } from '../App';
import { ago, coins, date, dateTime, duration, qs } from '../lib';
import { Badge, Card, Empty, ErrorBox, Grid, Loading, Note, Segmented, Stat, Table, Td, useApi } from '../components/ui';

interface Entry {
	slot: number; item: string; startedAt: number; startSeen: boolean; readyAt: number; collectedAt: number;
	cost: number | null; costComplete: boolean; value: number | null; profit: number | null; durationMs: number; perHour: number | null;
}
interface Live { n: number; item: string; startedAt: number; startSeen: boolean; endAt: number; readyAt: number; cost: number | null; costComplete: boolean }
interface Totals { forges: number; priced: number; profit: number; slotHours: number; perHour: number | null }
interface Rank { id: string; name: string; cost: number; costComplete: boolean; value: number; source: string; durationMs: number; profit: number; perHour: number | null }
interface Report {
	profile: string | null; readAt: number; files: number;
	slots: { n: number; empty: boolean; live: Live | null }[];
	history: Entry[]; historyCount: number; week: Totals; all: Totals;
	weeks: { from: number; totals: Totals }[];
	items: { item: string; totals: Totals }[];
	ranking: { at: number; buy: string; sell: string; quickForge: number | null; rows: Rank[] } | null;
}

const money = (v: number | null | undefined) => (v === null || v === undefined ? '–' : coins(v));
function Profit({ v }: { v: number | null | undefined }) {
	if (v === null || v === undefined) return <span className="text-ink-3">–</span>;
	return <span className={v >= 0 ? 'text-good' : 'text-bad'}>{coins(v)}</span>;
}
const BUY: Record<string, string> = { BUY_ORDER: 'Bazaar buy order', INSTABUY: 'Bazaar instabuy' };
const SELL: Record<string, string> = { INSTASELL: 'Bazaar instasell', SELL_OFFER: 'Bazaar sell offer', NPC: 'NPC' };

export default function Forge() {
	const { dataVersion, profile } = useApp();
	const [tab, setTab] = useState<'ledger' | 'rank'>('ledger');
	const [bazaarOnly, setBazaarOnly] = useState(false);
	const [hideQuick, setHideQuick] = useState(true);
	const [open, setOpen] = useState<string | null>(null);
	const { data, error, reload } = useApi<Report>(`/api/forge${qs({ profile })}`, dataVersion);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	if (data.files === 0)
		return (
			<Empty title="No forge ledger yet">
				The mod (3.25.0 or newer) writes forge-ledger.json once it has seen the Forges widget on your tab list. Start and collect a forge, and it shows here.
			</Empty>
		);
	const now = Date.now();
	return (
		<div className="space-y-4">
			<Grid cols={4}>
				<Stat label="Profit this week" value={data.week.priced ? coins(data.week.profit) : '–'} sub={`${data.week.forges} forges`} />
				<Stat label="Profit all time" value={data.all.priced ? coins(data.all.profit) : '–'} sub={`${data.all.forges} forges`} />
				<Stat label="Per slot-hour" value={data.all.perHour === null ? '–' : coins(data.all.perHour)} sub={data.all.slotHours > 0 ? `${Math.round(data.all.slotHours)} slot-hours` : undefined} />
				<Stat label="Slots read" value={data.readAt ? ago(data.readAt) : 'never'} tone={data.readAt ? undefined : 'muted'} />
			</Grid>
			<Segmented value={tab} onChange={setTab} options={[{ value: 'ledger', label: 'Ledger' }, { value: 'rank', label: 'What to forge' }]} />
			{tab === 'ledger' ? (
				<>
					<Card title="Forge slots" subtitle="As the tab list showed them last. Cost was priced when the forge started.">
						{data.slots.length === 0 ? (
							<p className="text-sm text-ink-3">Not seen yet. Turn on the Forges widget in /tablist.</p>
						) : (
							<Table head={['Slot and item', 'State', 'Cost']}>
								{data.slots.map((s) => {
									const l = s.live;
									const ready = l && (l.readyAt > 0 || (l.endAt > 0 && l.endAt <= now));
									return (
										<tr key={s.n}>
											<Td right={false}>{s.n}) {l ? <>{l.item} {!l.startSeen && <Badge>start not seen</Badge>}</> : <span className="text-ink-3">Empty</span>}</Td>
											<Td>{!l ? '' : ready ? <Badge tone="good">Ready</Badge> : l.endAt > 0 ? `${duration(l.endAt - now)} left` : 'working'}</Td>
											<Td>{l ? <>{money(l.cost)}{!l.costComplete && l.cost !== null && '*'}</> : ''}</Td>
										</tr>
									);
								})}
							</Table>
						)}
					</Card>
					<Card title="History" subtitle={`${data.historyCount} forges collected. Click one for its times.`}>
						{data.history.length === 0 ? (
							<p className="text-sm text-ink-3">Nothing collected yet.</p>
						) : (
							<Table head={['Item', 'Collected', 'Cost', 'Value', 'Profit', 'Per slot-hour']}>
								{data.history.map((e) => {
									const key = `${e.collectedAt}:${e.slot}`;
									return (
										<Fragment key={key}>
											<tr className="cursor-pointer hover:bg-panel-2" onClick={() => setOpen(open === key ? null : key)}>
												<Td right={false}>{e.item}</Td>
												<Td className="text-ink-3">{dateTime(e.collectedAt)}</Td>
												<Td>{money(e.cost)}{!e.costComplete && e.cost !== null && '*'}</Td>
												<Td>{money(e.value)}</Td>
												<Td><Profit v={e.profit} /></Td>
												<Td>{e.perHour === null ? '–' : coins(e.perHour)}</Td>
											</tr>
											{open === key && (
												<tr>
													<td colSpan={6} className="px-3 py-2 text-xs text-ink-3">
														Slot {e.slot}. Started {e.startedAt > 0 ? dateTime(e.startedAt) : 'unknown'}{e.startSeen ? '' : ' (estimated from the recipe time)'}, ready {dateTime(e.readyAt)},
														slot time {e.durationMs > 0 ? duration(e.durationMs) : 'unknown'}.
													</td>
												</tr>
											)}
										</Fragment>
									);
								})}
							</Table>
						)}
					</Card>
					<Grid cols={2}>
						<Card title="By week">
							<Table head={['Week of', 'Forges', 'Profit']}>
								{data.weeks.map((w) => (
									<tr key={w.from}>
										<Td right={false}>{date(w.from)}</Td>
										<Td>{w.totals.forges}</Td>
										<Td><Profit v={w.totals.priced ? w.totals.profit : null} /></Td>
									</tr>
								))}
							</Table>
						</Card>
						<Card title="By item">
							<Table head={['Item', 'Forges', 'Profit']}>
								{data.items.map((i) => (
									<tr key={i.item}>
										<Td right={false}>{i.item}</Td>
										<Td>{i.totals.forges}</Td>
										<Td><Profit v={i.totals.priced ? i.totals.profit : null} /></Td>
									</tr>
								))}
							</Table>
						</Card>
					</Grid>
					<Note>* an input had no price when the forge started and counts as 0. Forges seen by both PCs count once.</Note>
				</>
			) : !data.ranking ? (
				<Empty title="No ranking yet">The mod writes the ranking every 10 minutes while you are on SkyBlock, once its item list and Bazaar prices are loaded.</Empty>
			) : (
				<Card
					title="Best forges at the mod's last prices"
					subtitle={`Worked out ${ago(data.ranking.at)}. Inputs at ${BUY[data.ranking.buy] ?? data.ranking.buy}, output at ${SELL[data.ranking.sell] ?? data.ranking.sell}, Quick Forge ${data.ranking.quickForge ?? '?'}%.`}
					action={
						<div className="flex flex-wrap gap-3">
							<label className="flex items-center gap-2 text-xs text-ink-3">
								<input type="checkbox" checked={bazaarOnly} onChange={(e) => setBazaarOnly(e.target.checked)} /> Bazaar items only
							</label>
							<label className="flex items-center gap-2 text-xs text-ink-3">
								<input type="checkbox" checked={hideQuick} onChange={(e) => setHideQuick(e.target.checked)} /> Hide recipes under 10 min
							</label>
						</div>
					}
				>
					<Table head={['Item', 'Cost', 'Sells for', 'Profit', 'Time', 'Per slot-hour']}>
						{data.ranking.rows
							.filter((r) => (!bazaarOnly || r.source === 'BAZAAR') && (!hideQuick || r.durationMs >= 600_000))
							.map((r) => (
								<tr key={r.id}>
									<Td right={false}>{r.name} {r.source === 'AUCTION' && <Badge>AH</Badge>}</Td>
									<Td>{coins(r.cost)}{!r.costComplete && '*'}</Td>
									<Td>{coins(r.value)}</Td>
									<Td><Profit v={r.profit} /></Td>
									<Td>{r.durationMs <= 0 ? '–' : r.durationMs < 60_000 ? `${Math.max(1, Math.round(r.durationMs / 1000))}s` : duration(r.durationMs)}</Td>
									<Td><Profit v={r.perHour} /></Td>
								</tr>
							))}
					</Table>
					<p className="mt-2 text-xs text-ink-3">AH = Auction House lowest BIN, which can be thin or slow to sell. * = an input had no price. Switch the buying price in the mod (Forge Ledger page).</p>
				</Card>
			)}
		</div>
	);
}
