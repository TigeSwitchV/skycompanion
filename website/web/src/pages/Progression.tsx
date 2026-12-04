import { useState } from 'react';
import { useApp } from '../App';
import { ago, coins } from '../lib';
import { Card, Empty, ErrorBox, Loading, Note, Segmented, useApi } from '../components/ui';

interface Chip { label: string; done: boolean; now: string; price: number | null }
interface Slot {
	slot: string; item: string; name: string; state: string; stateLabel: string; ownedName: string | null; where: string | null;
	alt: boolean; hint: string; note: string; gain: string; price: number | null; enchants: Chip[]; upgrades: Chip[];
}
interface Step { text: string; done: boolean | null; now: string; manual: boolean }
interface Stage {
	id: string; name: string; goal: string; complete: boolean; items: number; itemsOwned: number; enchants: number; enchantsDone: number;
	upgrades: number; upgradesDone: number; cost: number; unpriced: number; cheapest: string; cheapestCost: number | null; slots: Slot[]; steps: Step[];
}
interface Guide {
	id: string; title: string; suggested: number; stages: Stage[];
	credit: { line: string; url: string; note: string };
}
interface Read {
	armorAt: number; equipmentAt: number; petsAt: number; hotmTier: number; hotmAt: number; powder: Record<string, number>;
	attributes: Record<string, number>; attributesAt: number; activePet: string; pets: number; equipment: number;
}
interface Report { files: number; updatedAt: number; guides: Guide[]; read: Read | null }

const ARMOR = ['helmet', 'chestplate', 'leggings', 'boots'];
const EQUIPMENT = ['necklace', 'cloak', 'belt', 'gloves'];

/** Border and badge colour per state, as on the mod page. */
const TONE: Record<string, { border: string; badge: string; mark: string }> = {
	HAVE: { border: 'border-good', badge: 'bg-good', mark: '✓' },
	PARTIAL: { border: 'border-warn', badge: 'bg-warn', mark: '!' },
	STORAGE: { border: 'border-accent', badge: 'bg-accent', mark: 's' },
	MISSING: { border: 'border-bad', badge: 'bg-bad', mark: '+' },
	UNKNOWN: { border: 'border-line', badge: 'bg-ink-3', mark: '?' },
};

const initials = (name: string) => name.replace(/[^A-Za-z ]/g, '').split(' ').filter((w) => w).slice(0, 2).map((w) => w[0]).join('').toUpperCase() || '?';
const cap = (s: string) => s.charAt(0).toUpperCase() + s.slice(1);

function SlotBox({ s, selected, onPick }: { s: Slot | null; selected: boolean; onPick: () => void }) {
	if (!s) return <div className="h-12 w-12 rounded-md border-2 border-dashed border-line" title="No pick for this slot" />;
	const t = TONE[s.state] ?? TONE.UNKNOWN;
	return (
		<button
			onClick={onPick}
			title={`${s.name}: ${s.stateLabel}`}
			className={`relative grid h-12 w-12 place-items-center rounded-md border-2 bg-panel-2 text-xs font-semibold ${t.border} ${selected ? 'ring-2 ring-ink ring-offset-2 ring-offset-panel' : ''}`}
		>
			<span className={s.state === 'MISSING' || s.state === 'UNKNOWN' ? 'opacity-40' : ''}>{initials(s.name)}</span>
			<span className={`absolute -bottom-1.5 -right-1.5 grid h-4 w-4 place-items-center rounded-full text-[10px] font-bold text-black ${t.badge}`}>{t.mark}</span>
		</button>
	);
}

function Chips({ label, chips }: { label: string; chips: Chip[] }) {
	if (!chips.length) return null;
	return (
		<div className="flex flex-wrap items-center gap-1.5 text-sm">
			<span className="mr-1 font-semibold">{label}</span>
			{chips.map((c, i) => (
				<span key={i} className={`rounded px-2 py-0.5 ${c.done ? 'bg-panel-2 text-good' : c.now ? 'bg-panel-2 text-warn' : 'bg-panel-2 text-ink-2'}`}>
					{c.done ? '✓ ' : ''}
					{c.label}
					{c.now ? ` (${c.now})` : !c.done && c.price ? ` · ${coins(c.price)}` : ''}
				</span>
			))}
		</div>
	);
}

export default function Progression() {
	const { dataVersion } = useApp();
	const { data, error, reload } = useApi<Report>('/api/progression', dataVersion);
	const [guideId, setGuideId] = useState('');
	const [stagePick, setStagePick] = useState<number | null>(null);
	const [slotPick, setSlotPick] = useState<number | null>(null);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	if (data.files === 0 || !data.guides.length)
		return (
			<Empty title="No progression data yet">
				The mod (3.58.0 or newer) writes progression.json once you have been on SkyBlock with it. Open the Progression page in the mod's dashboard once.
			</Empty>
		);
	const guide = data.guides.find((g) => g.id === guideId) ?? data.guides[0];
	const stageIndex = stagePick !== null && stagePick < guide.stages.length ? stagePick : Math.max(0, guide.suggested);
	const stage = guide.stages[stageIndex];
	const pickGuide = (id: string) => {
		setGuideId(id);
		setStagePick(null);
		setSlotPick(null);
	};
	const r = data.read;
	return (
		<div className="space-y-4">
			<div className="flex flex-wrap items-center justify-between gap-2">
				<Segmented value={guide.id} onChange={pickGuide} options={data.guides.map((g) => ({ value: g.id, label: g.title }))} />
				<span className="text-xs text-ink-3">Read by the mod {ago(data.updatedAt)}</span>
			</div>
			{!stage ? (
				<Note tone="warn">This guide has no stages yet: it is waiting for the Mining Cult guide text.</Note>
			) : (
				<StageView stage={stage} stages={guide.stages} index={stageIndex} suggested={guide.suggested} slotPick={slotPick} onStage={(i) => { setStagePick(i); setSlotPick(null); }} onSlot={setSlotPick} />
			)}
			{r && (
				<Card title="What the mod has read" subtitle="The mod only reads what you open. It never opens a menu, clicks or sends anything.">
					<dl className="grid grid-cols-1 gap-x-6 gap-y-1 text-sm sm:grid-cols-2">
						<Row k="Equipment" v={r.equipmentAt ? `${r.equipment} pieces · ${ago(r.equipmentAt)}` : 'open /equipment once'} />
						<Row k="Pets" v={r.petsAt ? `${r.pets} pets · ${ago(r.petsAt)}` : r.activePet ? `${r.activePet} out · open your pets menu for the rest` : 'open your pets menu once'} />
						<Row k="Heart of the Mountain" v={r.hotmTier >= 0 ? `Tier ${r.hotmTier} · ${ago(r.hotmAt)}` : 'open /hotm once'} />
						<Row k="Powder" v={Object.keys(r.powder).length ? Object.entries(r.powder).map(([k, v]) => `${coins(v)} ${cap(k)}`).join(', ') : 'turn on the Powders tab widget'} />
						<Row k="Attributes" v={r.attributesAt ? `${Object.keys(r.attributes).length} read · ${ago(r.attributesAt)}` : 'open the attributes menu once'} />
					</dl>
				</Card>
			)}
			<div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-line bg-panel px-4 py-3 text-sm text-ink-2">
				<span>{guide.credit.line}.{guide.credit.note ? ` ${guide.credit.note}` : ''}</span>
				{guide.credit.url.startsWith('https://') && (
					<a className="text-accent hover:underline" href={guide.credit.url} target="_blank" rel="noreferrer">
						Open guide ↗
					</a>
				)}
			</div>
		</div>
	);
}

function Row({ k, v }: { k: string; v: string }) {
	return (
		<div className="flex justify-between gap-3 border-b border-line/60 py-1">
			<dt className="text-ink-3">{k}</dt>
			<dd className="text-right">{v}</dd>
		</div>
	);
}

function StageView({ stage, stages, index, suggested, slotPick, onStage, onSlot }: {
	stage: Stage; stages: Stage[]; index: number; suggested: number; slotPick: number | null; onStage: (i: number) => void; onSlot: (i: number) => void;
}) {
	const firstOpen = stage.slots.findIndex((s) => s.state !== 'HAVE');
	const sel = slotPick !== null && slotPick < stage.slots.length ? slotPick : Math.max(0, firstOpen);
	const at = (name: string) => {
		const i = stage.slots.findIndex((s) => s.slot === name);
		return i < 0 ? null : i;
	};
	const others = (pred: (s: Slot) => boolean) => stage.slots.map((s, i) => ({ s, i })).filter(({ s }) => pred(s));
	const pets = others((s) => s.slot === 'pet');
	const tools = others((s) => s.slot !== 'pet' && !ARMOR.includes(s.slot) && !EQUIPMENT.includes(s.slot));
	const d = stage.slots[sel];
	const box = (i: number | null) => <SlotBox key={i ?? Math.random()} s={i === null ? null : stage.slots[i]} selected={i === sel} onPick={() => i !== null && onSlot(i)} />;
	return (
		<>
			<div className="grid gap-1.5" style={{ gridTemplateColumns: `repeat(${Math.min(stages.length, 4)}, minmax(0, 1fr))` }}>
				{stages.map((s, i) => (
					<button key={s.id} onClick={() => onStage(i)} className="text-left">
						<div className={`h-1 rounded ${s.complete ? 'bg-good' : i === suggested ? 'bg-accent' : 'bg-line'}`} />
						<div className={`mt-1 text-xs font-semibold ${i === index ? 'text-accent' : 'text-ink-3'}`}>
							Step {i + 1}
							{i === suggested && !s.complete ? ' · you are here' : s.complete ? ' · done' : ''}
						</div>
						<div className={`text-sm ${i === index ? 'text-ink' : 'text-ink-2'}`}>{s.name}</div>
					</button>
				))}
			</div>
			<div className="grid gap-4 md:grid-cols-[230px_minmax(0,1fr)]">
				<div className="space-y-4 rounded-xl border border-line bg-panel p-4">
					<div className="grid grid-cols-2 gap-3">
						<div>
							<div className="mb-2 text-[11px] font-semibold tracking-wider text-ink-3">ARMOR</div>
							<div className="flex flex-col gap-2.5">{ARMOR.map((n) => box(at(n)))}</div>
						</div>
						<div>
							<div className="mb-2 text-[11px] font-semibold tracking-wider text-ink-3">EQUIPMENT</div>
							<div className="flex flex-col gap-2.5">{EQUIPMENT.map((n) => box(at(n)))}</div>
						</div>
					</div>
					{pets.length > 0 && (
						<div>
							<div className="mb-2 text-[11px] font-semibold tracking-wider text-ink-3">PETS</div>
							<div className="flex flex-wrap gap-2.5">{pets.map(({ i }) => box(i))}</div>
						</div>
					)}
					{tools.length > 0 && (
						<div>
							<div className="mb-2 text-[11px] font-semibold tracking-wider text-ink-3">TOOLS</div>
							<div className="flex flex-wrap gap-2.5">{tools.map(({ i }) => box(i))}</div>
						</div>
					)}
					<dl className="space-y-1 border-t border-line pt-3 text-sm tabular-nums">
						<Row k="Items" v={`${stage.itemsOwned} of ${stage.items}`} />
						<Row k="Item enchants" v={`${stage.enchantsDone} of ${stage.enchants}`} />
						<Row k="Item upgrades" v={`${stage.upgradesDone} of ${stage.upgrades}`} />
						<Row k="To finish" v={stage.cost > 0 ? `${coins(stage.cost)}${stage.unpriced ? '+' : ''}` : stage.unpriced ? '?' : 'nothing'} />
						<Row k="Next upgrade" v={stage.cheapest || '–'} />
					</dl>
				</div>
				<div className="min-w-0 space-y-4">
					{d ? (
						<div className="space-y-3 rounded-xl border border-line bg-panel p-4">
							<div>
								<div className="text-xl font-semibold">{d.name}</div>
								<div className="mt-1.5 flex flex-wrap gap-1.5 text-sm">
									<span className="rounded border border-line px-2 py-0.5 text-ink-3">{cap(d.slot)}</span>
									<span className={`rounded border px-2 py-0.5 ${(TONE[d.state] ?? TONE.UNKNOWN).border}`}>{d.stateLabel}</span>
									{d.gain && <span className="rounded border border-line px-2 py-0.5 text-good">{d.gain}</span>}
									{d.state !== 'HAVE' && d.state !== 'PARTIAL' && d.state !== 'STORAGE' && d.price !== null && (
										<span className="rounded border border-line px-2 py-0.5">{coins(d.price)} coins</span>
									)}
								</div>
							</div>
							{(d.note || d.hint) && <p className="text-sm text-ink-2">{[d.note, d.hint].filter((x) => x).join(' ')}</p>}
							<Chips label="Enchants to apply" chips={d.enchants} />
							<Chips label="Upgrades to apply" chips={d.upgrades} />
						</div>
					) : (
						<p className="text-sm text-ink-3">This stage has no items.</p>
					)}
					<Card title={`Step ${index + 1}: ${stage.name}`}>
						<ul className="space-y-1.5 text-sm">
							{stage.steps.map((s, i) => (
								<li key={i} className="flex items-start justify-between gap-3">
									<span className={s.done ? 'text-ink-3 line-through' : ''}>
										<span className={`mr-2 ${s.done ? 'text-good' : s.done === null ? 'text-ink-3' : 'text-ink-2'}`}>{s.done ? '✓' : s.done === null ? '?' : '○'}</span>
										{s.text}
									</span>
									<span className="shrink-0 text-xs text-ink-3">{s.manual ? 'tick it in the mod' : s.now}</span>
								</li>
							))}
						</ul>
						{stage.goal && (
							<p className="mt-3 border-t border-line pt-2 text-sm text-ink-3">
								<b className="text-ink">Goal</b> {stage.goal}
							</p>
						)}
					</Card>
				</div>
			</div>
		</>
	);
}
