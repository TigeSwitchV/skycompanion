import { Fragment, useState } from 'react';
import { useApp } from '../App';
import { ago, qs, short } from '../lib';
import { Badge, Card, ErrorBox, Grid, Loading, Note, Segmented, Stat, Table, Td, useApi } from '../components/ui';

type Sort = 'CHEAPEST' | 'EXPENSIVE' | 'COINS_PER_MP';
type Kind = 'PRICED' | 'FREE_SOULBOUND' | 'NO_LISTING' | 'SOULBOUND';
interface Entry {
	id: string; name: string; tier: string | null; how: string; rift: boolean; soulbound: string | null;
	price: number | null; kind: Kind; mpGain: number; coinsPerMp: number | null; upgradeFrom: string | null; recomb: boolean; toTier: string | null;
}
interface PlanStep { id: string; name: string; tier: string | null; toTier: string | null; recomb: boolean; price: number; mpGain: number; mpAfter: number; coinsAfter: number; upgradeFrom: string | null }
interface Plan { startMp: number; target: number; steps: PlanStep[]; reached: boolean; endMp: number; cost: number; notCountedMp: number; notCountedCount: number }
interface MpInfo { bagMp: number; typedMp: number; target: number; savedTarget: number; savedTypedMp: number; plan: Plan | null }
interface Report {
	mp?: MpInfo;
	catalog: { size: number; fetchedAt: number } | null;
	bag: { profile: string; totalPages: number; pagesRead: number; oldestRead: number } | null;
	bags: number;
	ahAt: number | null;
	result: { entries: Entry[]; ownedCount: number; activeCount: number; missingCount: number; recombCount: number; mpToGain: number; pricedCost: number; pricedCount: number } | null;
}

/** Rarity colours as in game (Hypixel's colour codes). */
const TIER: Record<string, string> = {
	COMMON: '#d8d8d8', UNCOMMON: '#55ff55', RARE: '#5c7cff', EPIC: '#c04cff', LEGENDARY: '#ffaa00', MYTHIC: '#ff55ff',
	DIVINE: '#55ffff', SUPREME: '#55ffff', SPECIAL: '#ff5555', VERY_SPECIAL: '#ff5555',
};

const tierName = (t: string | null) => (t ? t.charAt(0) + t.slice(1).toLowerCase().replace('_', ' ') : '?');

function Toggle({ label, value, onChange }: { label: string; value: boolean; onChange: (v: boolean) => void }) {
	return (
		<label className="flex cursor-pointer items-center gap-2 text-xs text-ink-2">
			<input type="checkbox" checked={value} onChange={(e) => onChange(e.target.checked)} className="accent-[var(--color-accent)]" />
			{label}
		</label>
	);
}

/** "1500", "1,500", "1.5k" -> 1500; blank -> 0; anything else -> null (same as the mod's number form). */
export function parseMp(v: string): number | null {
	let t = v.trim().replace(/[,_]/g, '').toLowerCase();
	if (!t) return 0;
	let mult = 1;
	if (t.endsWith('k')) { mult = 1000; t = t.slice(0, -1); }
	const n = Number(t) * mult;
	return Number.isFinite(n) && n >= 0 && n <= 1e9 ? Math.round(n) : null;
}

function NumberBox({ label, value, placeholder, onCommit }: { label: string; value: string; placeholder: string; onCommit: (v: string) => void }) {
	const [draft, setDraft] = useState(value);
	const [bad, setBad] = useState(false);
	const commit = () => {
		if (parseMp(draft) === null) { setBad(true); return; }
		setBad(false);
		if (draft !== value) onCommit(draft);
	};
	return (
		<label className="flex items-center gap-2 text-xs text-ink-2">
			{label}
			<input
				value={draft}
				placeholder={placeholder}
				inputMode="numeric"
				onChange={(e) => { setDraft(e.target.value); setBad(false); }}
				onBlur={commit}
				onKeyDown={(e) => { if (e.key === 'Enter') commit(); }}
				className={`w-24 rounded border bg-panel-2 px-2 py-1 text-sm text-ink ${bad ? 'border-bad' : 'border-line'}`}
			/>
		</label>
	);
}

function TargetCard({ mp, onTarget, onTyped, targetText, typedText }: { mp: MpInfo; onTarget: (v: string) => void; onTyped: (v: string) => void; targetText: string; typedText: string }) {
	const [all, setAll] = useState(false);
	const p = mp.plan;
	const start = mp.typedMp > 0 ? mp.typedMp : mp.bagMp;
	const shown = p ? (all ? p.steps : p.steps.slice(0, 40)) : [];
	return (
		<Card title="Magical Power target" subtitle="Cheapest coins to reach a Magical Power: each step is the lowest coins per MP, counting recombs and tier upgrades.">
			<div className="mb-3 flex flex-wrap items-center gap-x-5 gap-y-2">
				<NumberBox label="Target MP" value={targetText} placeholder={mp.savedTarget ? String(mp.savedTarget) : 'e.g. 1500'} onCommit={onTarget} />
				<NumberBox label="Your MP" value={typedText} placeholder={String(mp.savedTypedMp || mp.bagMp)} onCommit={onTyped} />
				<span className="text-xs text-ink-3">
					{mp.typedMp > 0 ? `Typed (bag adds up to ${mp.bagMp}).` : 'Added up from your bag. Abicase contacts and the Rift Prism are not in it: type your real MP if it differs.'}
				</span>
			</div>
			{!p ? (
				<p className="text-sm text-ink-2">Set a target, like 1500, to see the cheapest way to reach it. A target set on the mod's Accessories page shows here too.</p>
			) : (
				<>
					<Grid cols={4}>
						<Stat label={mp.typedMp > 0 ? 'Your MP (typed)' : 'Your MP'} value={start} />
						<Stat label="Target" value={p.target} />
						<Stat label="Still needed" value={start >= p.target ? 0 : `+${p.target - start}`} />
						<Stat label={p.reached ? 'Cost to reach' : "Cost (can't reach)"} value={p.steps.length ? short(p.cost) : p.reached ? '0' : '–'} sub={p.steps.length ? `${p.steps.length} ${p.steps.length === 1 ? 'buy' : 'buys'}, ends at ${p.endMp} MP` : undefined} />
					</Grid>
					{start >= p.target ? (
						<Note>You already have {start} MP, at or above the target.</Note>
					) : !p.reached ? (
						<Note tone="warn">Everything with a price only gets you to {p.endMp} MP ({p.target - p.endMp} short).</Note>
					) : null}
					{p.notCountedCount > 0 && start < p.target && (
						<p className="mt-2 text-xs text-ink-3">Not counted: +{p.notCountedMp} MP from {p.notCountedCount} {p.notCountedCount === 1 ? 'accessory' : 'accessories'} with no price (soulbound or no Auction House listing). They are in the list below.</p>
					)}
					{p.steps.length > 0 && (
						<div className="mt-3">
							<Table head={['#', 'Step', 'MP', 'Price', 'Coins so far', 'MP after']}>
								{shown.map((st, i) => (
									<tr key={i}>
										<Td>{i + 1}</Td>
										<Td right={false}>
											{st.recomb && <Badge tone="accent">Recombobulate</Badge>}{st.recomb && ' '}
											<span style={{ color: TIER[st.toTier ?? ''] ?? undefined }} className="font-medium">{st.name}</span>
											{st.upgradeFrom && <span className="text-xs text-ink-3"> (upgrades your {st.upgradeFrom})</span>}
										</Td>
										<Td>+{st.mpGain}</Td>
										<Td>{st.price === 0 ? <span className="text-good">free</span> : short(st.price)}</Td>
										<Td>{short(st.coinsAfter)}</Td>
										<Td>{st.mpAfter}</Td>
									</tr>
								))}
							</Table>
							{p.steps.length > 40 && (
								<button className="mt-2 text-xs text-accent hover:underline" onClick={() => setAll(!all)}>{all ? 'Show first 40' : `Show all ${p.steps.length} steps`}</button>
							)}
							<p className="mt-2 text-xs text-ink-3">An estimate from lowest BINs and the Recombobulator's Bazaar price; prices move. Follows the switches on the list below (soulbound free, Rift, recombs, discontinued).</p>
						</div>
					)}
				</>
			)}
		</Card>
	);
}

const store = {
	get: (k: string) => { try { return localStorage.getItem(k) ?? ''; } catch { return ''; } },
	set: (k: string, v: string) => { try { localStorage.setItem(k, v); } catch { /* private window */ } },
};

export default function Accessories() {
	const { dataVersion, profile } = useApp();
	const [sort, setSort] = useState<Sort>('CHEAPEST');
	const [tiers, setTiers] = useState<'next' | 'max'>('next');
	const [soulboundFree, setSoulboundFree] = useState(false);
	const [hideSoulbound, setHideSoulbound] = useState(false);
	const [hideRift, setHideRift] = useState(false);
	const [showDiscontinued, setShowDiscontinued] = useState(false);
	const [showRecombs, setShowRecombs] = useState(true);
	const [open, setOpen] = useState<Set<string>>(new Set());
	const [targetText, setTargetText] = useState(() => store.get('accessories.mpTarget'));
	const [typedText, setTypedText] = useState(() => store.get('accessories.typedMp'));
	const b = (v: boolean) => (v ? 1 : 0);
	const num = (t: string) => { const v = parseMp(t); return t.trim() === '' || v === null ? undefined : v; };
	const { data, error, reload } = useApi<Report>(
		`/api/accessories${qs({ profile, sort, maxTierOnly: b(tiers === 'max'), soulboundFree: b(soulboundFree), hideSoulbound: b(hideSoulbound), hideRift: b(hideRift), showDiscontinued: b(showDiscontinued), showRecombs: b(showRecombs), target: num(targetText), typedMp: num(typedText) })}`,
		dataVersion,
	);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	if (!data.catalog || !data.result) {
		return <Note tone="warn">No accessory list found in the mod folder. It appears once mod 3.1.0 or newer has started once.</Note>;
	}
	const r = data.result;
	const flip = (id: string) =>
		setOpen((s) => {
			const n = new Set(s);
			if (n.has(id)) n.delete(id);
			else n.add(id);
			return n;
		});

	return (
		<div className="space-y-4">
			{!data.bag ? (
				<Note tone="warn">No Accessory Bag read yet{profile ? ' for this profile' : ''}. In game, open the SkyBlock Menu, Your Bags, Accessory Bag and flip through every page. Until then everything shows as missing.</Note>
			) : data.bag.pagesRead < data.bag.totalPages ? (
				<Note tone="warn">Only {data.bag.pagesRead} of {data.bag.totalPages} bag pages have been read. Flip through the rest in game so nothing you own shows as missing.</Note>
			) : null}
			<Grid cols={4}>
				<Stat label="Owned" value={data.bag ? `${r.ownedCount} / ${r.activeCount}` : '–'} sub={data.bag ? `tiers count once, bag read ${ago(data.bag.oldestRead)}` : 'tiers count once'} />
				<Stat label="Missing" value={r.missingCount} sub={r.recombCount ? `+ ${r.recombCount} to recombobulate` : undefined} />
				<Stat label="Magical Power to gain" value={`+${r.mpToGain}`} />
				<Stat label="Cost of priced ones" value={r.pricedCount ? short(r.pricedCost) : '–'} sub={`${r.pricedCount} with an AH price`} />
			</Grid>
			{data.mp && (
				<TargetCard
					mp={data.mp}
					targetText={targetText}
					typedText={typedText}
					onTarget={(v) => { setTargetText(v); store.set('accessories.mpTarget', v); }}
					onTyped={(v) => { setTypedText(v); store.set('accessories.typedMp', v); }}
				/>
			)}
			<Card
				title="Missing accessories"
				subtitle="Click a row for how to get it. Unpriced ones show it straight away."
				action={<Segmented size="xs" value={tiers} onChange={setTiers} options={[{ value: 'next', label: 'Next tier' }, { value: 'max', label: 'Max tier only' }]} />}
			>
				<div className="mb-3 flex flex-wrap items-center gap-x-4 gap-y-2">
					<Segmented value={sort} onChange={setSort} options={[{ value: 'CHEAPEST', label: 'Cheapest' }, { value: 'EXPENSIVE', label: 'Most expensive' }, { value: 'COINS_PER_MP', label: 'Coins per MP' }]} />
					<Toggle label="Soulbound counts as free" value={soulboundFree} onChange={setSoulboundFree} />
					<Toggle label="Hide soulbound" value={hideSoulbound} onChange={setHideSoulbound} />
					<Toggle label="Hide Rift" value={hideRift} onChange={setHideRift} />
					<Toggle label="Recombobulator upgrades" value={showRecombs} onChange={setShowRecombs} />
					<Toggle label="Show discontinued" value={showDiscontinued} onChange={setShowDiscontinued} />
				</div>
				{r.entries.length === 0 ? (
					<p className="text-sm text-ink-2">Nothing missing with these filters.</p>
				) : (
					<Table head={['Accessory', 'MP', 'Price', 'Coins / MP']}>
						{r.entries.map((e) => {
							const key = (e.recomb ? 'R:' : '') + e.id;
							const expanded = (e.price === null) !== open.has(key);
							return (
								<Fragment key={key}>
									<tr className="cursor-pointer hover:bg-panel-2" onClick={() => flip(key)}>
										<Td right={false}>
											{e.recomb && <Badge tone="accent">Recombobulate</Badge>}{e.recomb && ' '}
											<span style={{ color: TIER[(e.recomb ? e.toTier : e.tier) ?? ''] ?? undefined }} className="font-medium">{e.name}</span>{' '}
											{e.recomb && <span className="text-xs text-ink-3">(owned)</span>}
											{!e.recomb && e.soulbound && <Badge>soulbound</Badge>} {e.kind === 'NO_LISTING' && <Badge tone="warn">{e.recomb ? 'no Bazaar price' : 'no AH listing'}</Badge>} {e.rift && <Badge tone="accent">Rift</Badge>}
										</Td>
										<Td>{e.mpGain > 0 ? `+${e.mpGain}` : <span className="text-ink-3">0</span>}</Td>
										<Td>{e.kind === 'PRICED' ? short(e.price) : e.kind === 'FREE_SOULBOUND' ? <span className="text-good">free</span> : <span className="text-ink-3">–</span>}</Td>
										<Td>{e.coinsPerMp === null ? <span className="text-ink-3">–</span> : short(e.coinsPerMp)}</Td>
									</tr>
									{expanded && (
										<tr>
											<td colSpan={4} className="whitespace-normal px-3 pb-2 pt-0 text-xs text-ink-2">
												{e.recomb
													? `Apply a Recombobulator 3000 to the one you own: ${tierName(e.tier)} to ${tierName(e.toTier)}.`
													: `${e.upgradeFrom ? `Upgrades your ${e.upgradeFrom}. ` : ''}${e.how || 'No how-to-get text from Hypixel for this one.'}`}
											</td>
										</tr>
									)}
								</Fragment>
							);
						})}
					</Table>
				)}
			</Card>
			<p className="text-xs text-ink-3">
				Prices: lowest Auction House BIN, and the Recombobulator 3000's Bazaar instant-buy price, from the mod's price files{data.ahAt ? `, read ${ago(data.ahAt)}` : ' (not read yet: open the Accessories page in game)'}. Accessory list: {data.catalog.size} items
				{data.catalog.fetchedAt ? `, updated ${ago(data.catalog.fetchedAt)}` : ' (built-in copy)'}. Magical Power assumes base rarity. Sources: Hypixel's public item list, upgrade families from the NotEnoughUpdates repo (MIT).
			</p>
		</div>
	);
}
