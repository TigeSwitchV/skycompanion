import { useMemo, useState } from 'react';
import { useApp } from '../App';
import { Badge, Card, ErrorBox, Grid, Loading, Note, Progress, Segmented, Stat, Table, Td, useApi } from '../components/ui';

type Tag = string;
interface Perk { perk: string; mayor: string; tags: Tag[]; pNext: number; pWithin: number; medianYear: number | null; medianStart: number | null; ministerShare: number; expectedTerms: number; inOfficeNow: boolean }
interface Mayor { mayor: string; special: boolean; pNext: number; pWithin: number; medianYear: number | null; medianStart: number | null; nextScheduled: number | null; nextScheduledStart: number | null }
interface Report {
	now: number;
	live: { fetchedAt: number; mayor: string | null; mayorYear: number; minister: string | null; mayorPerks: { name: string; description: string }[]; ministerPerk: { name: string; description: string } | null } | null;
	running: { year: number; ends: number; progress: number; candidates: { name: string; votes: number; share: number; special: boolean; pWin: number; perks: string[]; ministerPerk?: string }[] } | null;
	officeYear: number;
	years: { first: number; last: number; count: number; fromMod: number };
	model: { trainedOn: number; backtest: { elections: number; favouriteWon: number }; gap: { label: string; factor: number }[] };
	horizon: number; runs: number;
	specials: { mayor: string; perks: string[]; won: number; of: number; elections: { year: number; termStart: number; termEnd: number; electionEnds: number; running: boolean }[] }[];
	mayors: Mayor[];
	perks: Perk[];
	past: { year: number; mayor: string; perks: string[]; minister: string | null; ministerPerk: string | null; termStart: number; from: string }[];
	source: string;
}

const pct = (x: number) => (x >= 0.995 ? '100%' : x < 0.005 ? (x > 0 ? '<1%' : '0%') : `${Math.round(x * 100)}%`);
function span(ms: number): string {
	const s = Math.max(0, Math.floor(ms / 1000));
	const d = Math.floor(s / 86400), h = Math.floor(s / 3600) % 24, m = Math.floor(s / 60) % 60;
	if (d > 0) return `${d}d ${h}h`;
	if (h > 0) return `${h}h ${m}m`;
	return `${m}m`;
}
const dateText = (ms: number) => new Date(ms).toLocaleDateString([], { weekday: 'short', month: 'short', day: 'numeric' });
const when = (ms: number | null, now: number) => (ms === null ? '–' : ms <= now ? 'now' : `${dateText(ms)} (in ${span(ms - now)})`);

const SKILLS = ['All', 'Mining', 'Fishing', 'Foraging', 'Slayer', 'Dungeons', 'Farming', 'Other'] as const;
type Skill = (typeof SKILLS)[number];
function forSkill(tags: Tag[], s: Skill): boolean {
	if (s === 'All' || tags.includes('All skills')) return true;
	if (s === 'Foraging') return tags.includes('Foraging') || tags.includes('Hunting');
	if (s === 'Other') return !tags.some((t) => ['Mining', 'Fishing', 'Foraging', 'Hunting', 'Slayer', 'Dungeons', 'Farming'].includes(t));
	return tags.includes(s);
}

export default function Mayors() {
	const { dataVersion } = useApp();
	const { data, error, reload } = useApi<Report>('/api/mayors', dataVersion);
	const [skill, setSkill] = useState<Skill>('All');
	const perks = useMemo(() => (data ? data.perks.filter((p) => forSkill(p.tags, skill)) : []), [data, skill]);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	const now = data.now;
	const bt = data.model.backtest;
	const days = Math.round((data.horizon * 124) / 24);
	return (
		<div className="space-y-4">
			{!data.live && <Note tone="warn">No election.json from the mod yet (mod 3.42.0 or newer reads it on SkyBlock). Predictions below use the wiki archive only, without the running election's votes.</Note>}
			<Grid cols={4}>
				<Stat label="Mayor now" value={data.live?.mayor ?? '–'} sub={data.live?.minister ? `minister ${data.live.minister}` : undefined} />
				<Stat label="Election" value={data.running ? `${data.running.candidates[0].name} leads` : 'closed'} sub={data.running ? `ends in ${span(data.running.ends - now)}` : 'opens on Late Summer 27'} />
				<Stat label="Past elections used" value={data.years.count} sub={`years ${data.years.first}-${data.years.last}${data.years.fromMod ? `, ${data.years.fromMod} read by the mod` : ''}`} />
				<Stat label="Model check" value={`${bt.favouriteWon} of ${bt.elections}`} sub="times its favourite won (random pick: 1 in 5)" />
			</Grid>

			{data.running && (
				<Card title={`Running election (term of year ${data.running.year + 1})`} subtitle={`Live votes from the mod's last read, ${span(now - (data.live?.fetchedAt ?? now))} ago. ${Math.round(data.running.progress * 100)}% of the voting time has passed.`}>
					<Table head={['Candidate', 'Votes', 'Share', 'Chance to win', 'Perks (minister perk in blue)']}>
						{data.running.candidates.map((c) => (
							<tr key={c.name} className="border-t border-line">
								<Td right={false}><span className="font-medium">{c.name}</span> {c.special && <Badge tone="accent">special</Badge>}</Td>
								<Td>{c.votes.toLocaleString()}</Td>
								<Td>{pct(c.share)}</Td>
								<Td><div className="flex items-center justify-end gap-2"><span>{pct(c.pWin)}</span><div className="w-20"><Progress value={c.pWin} /></div></div></Td>
								<Td right={false} className="text-xs">{c.perks.map((p, i) => <span key={p} className={p === c.ministerPerk ? 'text-accent' : 'text-ink-2'}>{i ? ', ' : ''}{p}</span>)}</Td>
							</tr>
						))}
					</Table>
				</Card>
			)}

			<Card title="Special mayors" subtitle="Scorpius, Derpy and Jerry run on a fixed schedule: one of them every 8th election, always in that order. The archive says how often they won.">
				<Table head={['Mayor', 'Next term starts', 'Then', 'Won when running', 'Perks']}>
					{data.specials.map((s) => (
						<tr key={s.mayor} className="border-t border-line">
							<Td right={false}><span className="font-medium">{s.mayor}</span> {s.elections[0].running && <Badge tone="warn">running now</Badge>}</Td>
							<Td>{s.elections[0].running ? `if elected: ${dateText(s.elections[0].termStart)} (${pct(data.running?.candidates.find((c) => c.name === s.mayor)?.pWin ?? 0)} chance now)` : when(s.elections[0].termStart, now)}</Td>
							<Td className="text-ink-3">{s.elections.slice(1).map((e) => dateText(e.termStart)).join(', ')}</Td>
							<Td>{s.won} of {s.of}</Td>
							<Td right={false} className="text-xs text-ink-2">{s.perks.join(', ')}</Td>
						</tr>
					))}
				</Table>
				<p className="mt-2 text-xs text-ink-3">A special mayor's term lasts one SkyBlock year (about 5 days 4 hours). The election for it closes when the term starts.</p>
			</Card>

			<Card
				title="When each perk is likely back"
				subtitle={`${data.runs.toLocaleString()} simulated futures of the next ${data.horizon + 1} elections (about ${days} days). A perk counts as the mayor's or as the minister's perk. "Likely from" is the date half of the futures have had it by.`}
				action={<Segmented value={skill} onChange={setSkill} options={SKILLS.map((s) => ({ value: s, label: s }))} size="xs" />}
			>
				<Table head={['Perk', 'Mayor', 'Helps', 'Next term', `Within ${days} days`, 'Terms in that time', 'Likely from', 'As minister']}>
					{perks.map((p) => (
						<tr key={p.perk} className="border-t border-line">
							<Td right={false}><span className="font-medium">{p.perk}</span> {p.inOfficeNow && <Badge tone="good">in office</Badge>}</Td>
							<Td right={false} className="text-ink-2">{p.mayor}</Td>
							<Td right={false} className="text-xs text-ink-3">{p.tags.join(', ')}</Td>
							<Td>{pct(p.pNext)}</Td>
							<Td>{pct(p.pWithin)}</Td>
							<Td className="text-ink-2">{p.expectedTerms.toFixed(1)}</Td>
							<Td>{p.medianStart ? when(p.medianStart, now) : <span className="text-ink-3">not likely</span>}</Td>
							<Td className="text-ink-3">{p.pWithin ? pct(p.ministerShare) : '–'}</Td>
						</tr>
					))}
				</Table>
			</Card>

			<Card title="Each mayor" subtitle="Chance of being mayor next term, and when half the futures have had them as mayor.">
				<Table head={['Mayor', 'Next term', `Within ${days} days`, 'Likely from']}>
					{[...data.mayors].sort((a, b) => (a.medianYear ?? 1e9) - (b.medianYear ?? 1e9)).map((m) => (
						<tr key={m.mayor} className="border-t border-line">
							<Td right={false}><span className="font-medium">{m.mayor}</span> {m.special && <Badge tone="accent">special</Badge>}</Td>
							<Td>{pct(m.pNext)}</Td>
							<Td>{pct(m.pWithin)}</Td>
							<Td>{m.medianStart ? when(m.medianStart, now) : <span className="text-ink-3">not likely</span>}</Td>
						</tr>
					))}
				</Table>
			</Card>

			<Card title="How the prediction works" subtitle="Plain rules from past elections; Hypixel does not publish how candidates are picked.">
				<ul className="list-disc space-y-1 pl-5 text-sm text-ink-2">
					<li>Five candidates run. Last term's mayor never runs again right away (true in 213 of 214 past elections). In special years four regular mayors run with the special one.</li>
					<li>Voters rotate. Compared with someone who has not won for 12+ years, a candidate wins this often by years since their last win: {data.model.gap.map((g) => `${g.label} ${pct(g.factor)}`).join(', ')}.</li>
					<li>On top of that each mayor has a strength fitted to the last {data.model.trainedOn} normal elections (winner and runner-up, since the runner-up is minister).</li>
					<li>A winner gets each perk as often as their last 12 wins had it; a minister keeps a perk as often as past ministers of that mayor did. Diaz's Long Term Investment puts last term's minister on the ballot again.</li>
					<li>Check: fitted only on earlier elections, its favourite won {bt.favouriteWon} of the last {bt.elections} normal elections once the candidates were known. Further out the candidates are not known yet, so treat dates as rough.</li>
				</ul>
				<p className="mt-2 text-xs text-ink-3">{data.source}</p>
			</Card>

			<Card title="Recent terms">
				<Table head={['Election', 'Term started', 'Mayor', 'Perks', 'Minister']}>
					{data.past.map((e) => (
						<tr key={e.year} className="border-t border-line">
							<Td right={false}>{e.year}</Td>
							<Td className="text-ink-3">{dateText(e.termStart)}</Td>
							<Td right={false} className="font-medium">{e.mayor}</Td>
							<Td right={false} className="text-xs text-ink-2">{e.perks.join(', ')}</Td>
							<Td right={false} className="text-xs text-ink-3">{e.minister ? `${e.minister}${e.ministerPerk ? `: ${e.ministerPerk}` : ''}` : '–'}</Td>
						</tr>
					))}
				</Table>
			</Card>
		</div>
	);
}
