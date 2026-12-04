import { coins, dateTime, duration } from '../lib';
import { Card, ErrorBox, Grid, Loading, Note, Stat, Table, Td, useApi } from '../components/ui';
import { TipRow, type CoachTip } from '../components/CoachViews';
import { NoSessions, useRangedPath } from './shared';

/** Session coach (app 1.27.0, idea M22): tips that keep coming back across mining sessions. */
export default function Coach() {
	const { data, error, reload } = useApi<any>(useRangedPath('/api/coach'));
	if (error) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	if (data.sessions === 0) return <NoSessions />;
	const top = data.recurring[0];
	const lost = data.recurring.reduce((s: number, r: any) => s + r.coinsLost, 0);
	return (
		<div className="space-y-4">
			<Grid cols={4}>
				<Stat label="Mining sessions" value={data.sessions} sub="10 min or longer" />
				<Stat label="Sessions with tips" value={data.sessionsWithTips} sub={`${Math.round((data.sessionsWithTips / data.sessions) * 100)}% of them`} />
				<Stat label="Most common" value={<span className="text-lg">{top ? top.title : 'none'}</span>} sub={top ? `${top.sessions} of ${data.sessions} sessions` : undefined} />
				<Stat label="Estimated coins lost" value={coins(lost)} sub="sum of tips with an estimate" tone="muted" />
			</Grid>

			<Card title="Tips that keep coming back" subtitle="How often each tip was in a session's top three">
				{data.recurring.length === 0 ? (
					<p className="text-sm text-ink-2">No tips in this range. Your sessions were in line with your usual numbers.</p>
				) : (
					<Table head={['Tip', 'Sessions', 'Share', 'Coins lost (est.)', 'Last seen']}>
						{data.recurring.map((r: any) => (
							<tr key={r.id}>
								<Td right={false}>{r.title}</Td>
								<Td>{r.sessions}</Td>
								<Td>{r.sharePercent}%</Td>
								<Td>{r.coinsLost > 0 ? coins(r.coinsLost) : '–'}</Td>
								<Td>
									<a href={`#/sessions/${r.lastUuid}`} className="hover:text-accent">{dateTime(r.lastAt)}</a>
								</Td>
							</tr>
						))}
					</Table>
				)}
			</Card>

			<Card title="Recent sessions" subtitle="Newest first, up to 15">
				<div className="divide-y divide-line">
					{data.recent.map((s: any) => (
						<div key={s.uuid} className="py-3 first:pt-0 last:pb-0">
							<a href={`#/sessions/${s.uuid}`} className="text-sm font-medium text-ink hover:text-accent">
								{dateTime(s.startedAt)} <span className="text-ink-3">· {s.method} · {duration(s.activeMs)}</span>
							</a>
							{s.tips.length === 0 ? (
								<p className="mt-1 text-sm text-ink-3">Nothing stood out.</p>
							) : (
								<ul className="mt-2 space-y-2">
									{s.tips.map((t: CoachTip) => (
										<TipRow key={t.id} tip={t} />
									))}
								</ul>
							)}
						</div>
					))}
				</div>
			</Card>
			{data.notes.map((n: string) => (
				<Note key={n}>{n}</Note>
			))}
		</div>
	);
}
