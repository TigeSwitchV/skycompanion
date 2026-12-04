import { useState } from 'react';
import { useApp } from '../App';
import { ago, qs } from '../lib';
import { Badge, Card, ErrorBox, Grid, Loading, Note, Stat, Table, Td, useApi } from '../components/ui';

const input = 'w-full rounded-lg border border-line bg-panel-2 px-2 py-1.5 font-mono text-xs outline-none focus:border-accent';
const whole = (v: number | null | undefined) => (v === null || v === undefined || v < 0 ? '?' : Math.round(v).toLocaleString());

interface Line { key: string; name: string; strength: number; category: string; speed: number | null; ticks: number; seconds: number | null; speedToNext: number | null }
interface Reading {
	profile: string; speed: number; speedAt: number; speedTool: string;
	professionalLevel: number; professionalSpeed: number; strongArmLevel: number; strongArmSpeed: number; hotmAt: number;
	flowStateLevel: number; flowStateAt: number;
}
interface Report {
	reading: Reading | null; readings: number; speed: number | null; speedTyped: boolean;
	bonus: { gems: number; metals: number; flow: number };
	groups: { name: string; lines: Line[] }[];
	source: string;
}

function Field({ label, value, onChange, placeholder }: { label: string; value: string; onChange: (v: string) => void; placeholder?: string }) {
	return (
		<label className="block text-xs text-ink-3">
			{label}
			<input value={value} inputMode="numeric" placeholder={placeholder} onChange={(e) => onChange(e.target.value.replace(/[^\d.]/g, ''))} className={`${input} mt-1`} />
		</label>
	);
}

function TicksCell({ l }: { l: Line }) {
	if (l.ticks < 0) return <span className="text-ink-3">?</span>;
	if (l.ticks === 1) return <Badge tone="good">instant</Badge>;
	return (
		<span className={l.ticks === 4 ? 'text-warn' : ''}>
			{l.ticks} <span className="text-ink-3">({l.seconds?.toFixed(2)}s)</span>
		</span>
	);
}

export default function BreakTicks() {
	const { dataVersion, profile } = useApp();
	const [speed, setSpeed] = useState('');
	const [prof, setProf] = useState('');
	const [arm, setArm] = useState('');
	const [flow, setFlow] = useState('');
	const { data, error, reload } = useApi<Report>(`/api/breakticks${qs({ profile, speed, professional: prof, strongArm: arm, flow })}`, dataVersion);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	const r = data.reading;
	return (
		<div className="space-y-4">
			{!r && <Note tone="warn">No readings from the mod yet. They appear once mod 3.2.0 or newer has seen your Mining Speed, Heart of the Mountain menu and drill. Until then, type a speed below.</Note>}
			<Grid cols={4}>
				<Stat label={data.speedTyped ? 'Mining Speed (typed)' : 'Mining Speed'} value={whole(data.speed)} sub={r && r.speed > 0 && !data.speedTyped ? `read ${ago(r.speedAt)} holding ${r.speedTool}` : undefined} />
				<Stat label="Professional (gems)" value={data.bonus.gems >= 0 ? `+${whole(data.bonus.gems)}` : '?'} sub={r && r.hotmAt > 0 && !prof ? `HotM read ${ago(r.hotmAt)}` : prof ? 'typed' : 'open HotM in game'} tone={data.bonus.gems >= 0 ? undefined : 'muted'} />
				<Stat label="Strong Arm (metals)" value={data.bonus.metals >= 0 ? `+${whole(data.bonus.metals)}` : '?'} sub={arm ? 'typed' : r && r.strongArmLevel > 0 ? `level ${r.strongArmLevel}` : undefined} tone={data.bonus.metals >= 0 ? undefined : 'muted'} />
				<Stat label="Flow State (max)" value={data.bonus.flow > 0 ? `+${whole(data.bonus.flow)}` : r && r.flowStateLevel === 0 && !flow ? 'none' : flow ? '+0' : '?'} sub={flow ? `level ${flow}, typed` : r && r.flowStateLevel > 0 ? `level ${r.flowStateLevel}` : undefined} />
			</Grid>
			<Card title="Try other numbers" subtitle="Leave a box empty to use what the mod read.">
				<div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
					<Field label="Mining Speed" value={speed} onChange={setSpeed} placeholder={r && r.speed > 0 ? String(Math.round(r.speed)) : 'e.g. 8000'} />
					<Field label="Professional speed" value={prof} onChange={setProf} placeholder={r && r.professionalSpeed >= 0 ? String(r.professionalSpeed) : '0 to 750'} />
					<Field label="Strong Arm speed" value={arm} onChange={setArm} placeholder={r && r.strongArmSpeed >= 0 ? String(r.strongArmSpeed) : '0 to 500'} />
					<Field label="Flow State level" value={flow} onChange={setFlow} placeholder={r && r.flowStateLevel >= 0 ? String(r.flowStateLevel) : '0 to 3'} />
				</div>
			</Card>
			{data.groups.map((g) => (
				<Card key={g.name} title={g.name}>
					<Table head={['Block', 'Strength', 'Speed used', 'Ticks', 'Speed for one tick less']}>
						{g.lines.map((l) => (
							<tr key={l.key}>
								<Td right={false}>{l.name}</Td>
								<Td>{l.strength.toLocaleString()}</Td>
								<Td>{whole(l.speed)}</Td>
								<Td><TicksCell l={l} /></Td>
								<Td className="text-ink-3">{l.ticks < 0 ? '?' : l.speedToNext === null ? '–' : `+${Math.ceil(l.speedToNext).toLocaleString()}`}</Td>
							</tr>
						))}
					</Table>
				</Card>
			))}
			<Note>
				Speed used = Mining Speed + Professional on gemstones + Strong Arm on Dwarven Metals + Flow State at a full 200-block streak. 4 ticks is the minimum until a block breaks
				instantly (60x its strength, 30x for stone-type blocks). Front Loaded, pets and Mining Speed Boost are not added. {data.source}.
			</Note>
		</div>
	);
}
