import { useState } from 'react';
import { useApp } from '../App';
import { ago, coins, count, qs } from '../lib';
import { Badge, Button, Card, ErrorBox, Grid, Loading, Note, Segmented, Stat, Table, Td, useApi } from '../components/ui';
import { api } from '../lib';

const input = 'w-full rounded-lg border border-line bg-panel-2 px-2 py-1.5 font-mono text-xs outline-none focus:border-accent';
type Method = 'Coal' | 'Gemstones';
const signed = (n: number) => `${n >= 0 ? '+' : '−'}${coins(Math.abs(n))}`;
const hours = (h: number | null) => (h === null ? 'never at this gain' : h < 1 ? `${Math.max(1, Math.round(h * 60))} min` : `${h < 100 ? h.toFixed(1) : count(Math.round(h))} h of mining`);
const stat = (v: number | null, digits = 0) => (v === null ? '?' : v.toLocaleString(undefined, { maximumFractionDigits: digits }));

function Field({ label, value, onChange, placeholder, hint }: { label: string; value: string; onChange: (v: string) => void; placeholder?: string; hint?: string }) {
	return (
		<label className="block text-xs text-ink-3">
			{label}
			<input value={value} placeholder={placeholder} onChange={(e) => onChange(e.target.value)} className={`${input} mt-1`} />
			{hint && <span className="mt-0.5 block text-[11px]">{hint}</span>}
		</label>
	);
}

export default function Upgrades() {
	const { dataVersion, pc, profile } = useApp();
	const [method, setMethod] = useState<Method>('Coal');
	const [form, setForm] = useState({ fortune: '', speed: '', pristine: '', cost: '', item: '', count: '1', baseFortune: '', baseSpeed: '', basePristine: '' });
	const [result, setResult] = useState<any>(null);
	const [checkError, setCheckError] = useState<string | null>(null);
	const [busy, setBusy] = useState(false);
	const set = (k: keyof typeof form, v: string) => setForm({ ...form, [k]: v });
	const typed = { baseFortune: form.baseFortune || undefined, baseSpeed: form.baseSpeed || undefined, basePristine: form.basePristine || undefined };
	const { data, error, reload } = useApi<any>('/api/upgrade/baseline' + qs({ method, source: pc || undefined, profile: profile || undefined, ...typed }), dataVersion);

	const check = async () => {
		setBusy(true);
		setCheckError(null);
		try {
			const cost = form.cost.trim().toLowerCase();
			const scale = cost.endsWith('b') ? 1e9 : cost.endsWith('m') ? 1e6 : cost.endsWith('k') ? 1e3 : 1;
			const costNum = cost ? Number(cost.replace(/[kmb,]/g, '')) * scale : undefined;
			setResult(
				await api<any>(
					'/api/upgrade/check' +
						qs({ method, source: pc || undefined, profile: profile || undefined, fortune: form.fortune || undefined, speed: form.speed || undefined, pristine: form.pristine || undefined,
							cost: Number.isFinite(costNum) ? costNum : undefined, item: form.item.trim() || undefined, count: form.count || undefined, ...typed }),
				),
			);
		} catch (e) {
			setResult(null);
			setCheckError((e as Error).message);
		} finally {
			setBusy(false);
		}
	};

	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	const b = data.baseline;
	const r = result?.result;
	return (
		<div className="space-y-4">
			<div className="flex flex-wrap items-center gap-3">
				<h2 className="text-base font-semibold">Upgrade calculator</h2>
				<Segmented value={method} options={[{ value: 'Coal', label: 'Coal' }, { value: 'Gemstones', label: 'Gemstones' }]} onChange={(m) => { setMethod(m); setResult(null); }} />
			</div>
			<Note>Predicts your coins per hour after a stat change, scaled from your own last {10} {method} sessions. These are estimates, not promises.</Note>

			{b.sessions === 0 ? (
				<Note tone="warn">No {method} sessions of a minute or more yet, so there is nothing to scale from.</Note>
			) : (
				<>
					<Grid cols={4}>
						<Stat label="Coins / hour now" value={coins(b.coinsPerHour)} sub={`${b.sessions} sessions, ${b.activeHours.toFixed(1)} h`} />
						<Stat label="Mining Fortune" value={stat(b.fortune)} sub={b.fortuneSource} tone={b.fortune === null ? 'muted' : undefined} />
						<Stat label="Mining Speed" value={stat(b.speed)} sub={b.speedSource} tone={b.speed === null ? 'muted' : undefined} />
						{method === 'Gemstones' ? (
							<Stat label="Pristine" value={stat(b.pristine, 1)} sub={b.pristineSource} tone={b.pristine === null ? 'muted' : undefined} />
						) : (
							<Stat label="Each +10 Fortune" value={data.perTenFortune === null ? '?' : signed(data.perTenFortune)} sub="coins / hour" />
						)}
					</Grid>
					{(b.fortune === null || b.speed === null) && (
						<Note tone="warn">Some stats have not been seen in your sessions yet (mod 2.19.0 starts saving them). Type them under "Your stats" below to use the calculator now.</Note>
					)}

					<div className="grid grid-cols-1 gap-3 xl:grid-cols-[minmax(0,1fr)_minmax(0,1.2fr)]">
						<Card title="Try an upgrade" subtitle="Enter what the upgrade adds. Leave a box empty for no change.">
							<div className="grid grid-cols-3 gap-2">
								<Field label="Fortune" value={form.fortune} onChange={(v) => set('fortune', v)} placeholder="+60" />
								<Field label="Speed" value={form.speed} onChange={(v) => set('speed', v)} placeholder="+400" />
								<Field label="Pristine" value={form.pristine} onChange={(v) => set('pristine', v)} placeholder="+1" />
							</div>
							<div className="mt-3 grid grid-cols-3 gap-2">
								<Field label="Cost (coins)" value={form.cost} onChange={(v) => set('cost', v)} placeholder="12m" />
								<Field label="or item id" value={form.item} onChange={(v) => set('item', v)} placeholder="TOPAZ_DRILL" />
								<Field label="How many" value={form.count} onChange={(v) => set('count', v)} />
							</div>
							<details className="mt-3 text-xs text-ink-3">
								<summary className="cursor-pointer">Your stats (only if the measured ones are wrong)</summary>
								<div className="mt-2 grid grid-cols-3 gap-2">
									<Field label="Fortune" value={form.baseFortune} onChange={(v) => set('baseFortune', v)} placeholder={stat(b.fortune)} />
									<Field label="Speed" value={form.baseSpeed} onChange={(v) => set('baseSpeed', v)} placeholder={stat(b.speed)} />
									<Field label="Pristine" value={form.basePristine} onChange={(v) => set('basePristine', v)} placeholder={stat(b.pristine, 1)} />
								</div>
								<p className="mt-1">The tab list may leave out Gemstone Fortune and Ore Fortune from your drill. Type your full fortune here if so.</p>
							</details>
							<div className="mt-3">
								<Button tone="primary" onClick={check} disabled={busy}>
									{busy ? 'Working…' : 'Estimate'}
								</Button>
							</div>
							{checkError && <p className="mt-2 text-sm text-warn">{checkError}</p>}
							{r && (
								<div className="mt-4 space-y-2 border-t border-line pt-3 text-sm">
									<div>
										Coins / hour: <b>{coins(r.coinsPerHourNow)}</b> → <b className="text-good">{coins(r.coinsPerHourNew)}</b> ({signed(r.gainPerHour)}, {r.gainPercent >= 0 ? '+' : ''}
										{r.gainPercent.toFixed(1)}%)
									</div>
									<div className="text-xs text-ink-3">
										Fortune ×{r.fortuneFactor.toFixed(3)} · Speed ×{r.speedFactor.toFixed(3)} · Pristine ×{r.pristineFactor.toFixed(3)}
										{method === 'Gemstones' ? ` on ${Math.round(b.gemCoinShare * 100)}% gem coins` : ''}
									</div>
									{result.candidate.cost > 0 && (
										<div>
											Cost {coins(result.candidate.cost)} <span className="text-ink-3">({result.costSource})</span>. Pays for itself in <b>{hours(r.paybackHours)}</b>.
										</div>
									)}
									{r.notes.map((n: string) => (
										<div key={n} className="text-xs text-warn">
											{n}
										</div>
									))}
								</div>
							)}
						</Card>
						<Card title="Speed breakpoints" subtitle="Blocks break in whole ticks: more speed only helps when it reaches the next step.">
							{data.blockLines.length === 0 ? (
								<p className="text-sm text-ink-3">{b.speed === null ? 'No Mining Speed reading yet.' : 'No block counts in these sessions.'}</p>
							) : (
								<Table head={['Block', 'Share', 'Ticks', 'Next step']}>
									{data.blockLines.map((l: any) => (
										<tr key={l.blockId}>
											<Td right={false}>
												{l.name}
												{!l.confirmed && <span className="text-ink-3">*</span>}
											</Td>
											<Td>{b.blockMixGuessed ? 'guess' : `${Math.round(l.share * 100)}%`}</Td>
											<Td>{l.ticks === 1 ? <Badge tone="good">instant</Badge> : l.ticks}</Td>
											<Td>{l.nextSpeed === null ? '–' : <span title={`+${count(l.nextSpeed - (b.speed ?? 0))} speed from now`}>{count(l.nextSpeed)}</span>}</Td>
										</tr>
									))}
								</Table>
							)}
							{data.blockLines.some((l: any) => !l.confirmed) && <p className="mt-2 text-xs text-ink-3">* Strength marked "needs confirmation" on the wiki.</p>}
							{data.blockLines[0]?.ticks === 1 && <p className="mt-2 text-sm text-good">You already break {data.blockLines[0].name} instantly: more speed adds nothing for it.</p>}
							{data.nextStep && <p className="mt-2 text-sm">Reaching the next {data.nextStep.block} step ({count(data.nextStep.speed)} speed, +{count(data.nextStep.speed - (b.speed ?? 0))}): <b>{signed(data.nextStep.gain)}</b> coins / hour.</p>}
							{method === 'Gemstones' && data.perPristine !== null && <p className="mt-1 text-sm">Each +1 Pristine: <b>{signed(data.perPristine)}</b> coins / hour.</p>}
							{method === 'Gemstones' && data.perTenFortune !== null && <p className="mt-1 text-sm">Each +10 Fortune: <b>{signed(data.perTenFortune)}</b> coins / hour.</p>}
						</Card>

					</div>
				</>
			)}

			<Card title="How this works">
				<ul className="list-disc space-y-1 pl-5 text-sm text-ink-2">
					<li>Fortune: drops scale with (100 + fortune) ÷ 100.</li>
					<li>Speed: ticks per block = Block Strength × 30 ÷ Mining Speed, at least 4, or instant at 30× strength (60× for ores). Your own walking and aiming time per block is kept as it is.</li>
					<li>Pristine: each point is a 1% chance a gem drops Flawed (worth 80 rough), so only your gemstone coins change.</li>
					<li>Item prices come from the files the mod saves (Bazaar {data.prices.bazaarAt ? ago(data.prices.bazaarAt) : 'not found'}, Auction House {data.prices.auctionsAt ? ago(data.prices.auctionsAt) : 'never read; price an item in game once'}). The website itself never goes online.</li>
					<li>Block strengths: {data.strengthSource}.</li>
				</ul>
			</Card>
		</div>
	);
}
