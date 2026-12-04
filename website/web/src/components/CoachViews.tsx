import { useApp } from '../App';
import { coins } from '../lib';
import { Badge, Card, Note, useApi } from './ui';

export interface CoachTip {
	id: string;
	title: string;
	text: string;
	coinsLost: number | null;
}

/** One tip line: number, title, text and the coins estimate. */
export function TipRow({ tip, n }: { tip: CoachTip; n?: number }) {
	return (
		<li className="flex gap-3">
			{n !== undefined && <span className="mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-accent/15 text-xs font-semibold text-accent">{n}</span>}
			<div className="min-w-0">
				<div className="flex flex-wrap items-center gap-2">
					<span className="font-medium text-ink">{tip.title}</span>
					{tip.coinsLost !== null ? <Badge tone="warn">about {coins(tip.coinsLost)} lost</Badge> : <Badge>no coin estimate</Badge>}
				</div>
				<p className="text-sm text-ink-2">{tip.text}</p>
			</div>
		</li>
	);
}

/** Coach card on a mining session's page (app 1.27.0, idea M22). */
export function CoachCard({ uuid }: { uuid: string }) {
	const { dataVersion } = useApp();
	const { data: c } = useApi<any>(`/api/coach/sessions/${encodeURIComponent(uuid)}`, dataVersion);
	if (!c) return null;
	return (
		<Card title="Coach" subtitle={c.available ? `Up to three tips, compared with your earlier ${c.method} sessions` : undefined} action={<a href="#/coach" className="text-xs text-ink-3 hover:text-accent">All tips →</a>}>
			{!c.available ? (
				<Note>{c.reason}</Note>
			) : c.tips.length === 0 ? (
				<p className="text-sm text-ink-2">Nothing stood out. This session was in line with your usual numbers.</p>
			) : (
				<ol className="space-y-3">
					{c.tips.map((t: CoachTip, i: number) => (
						<TipRow key={t.id} tip={t} n={i + 1} />
					))}
				</ol>
			)}
		</Card>
	);
}
