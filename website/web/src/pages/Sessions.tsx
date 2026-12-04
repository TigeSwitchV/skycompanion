import { useEffect, useState } from 'react';
import { useApp } from '../App';
import { Button, Card, ErrorBox, Loading, Select, useApi } from '../components/ui';
import { NoSessions, SessionTable, useLabels, useRangedPath } from './shared';

const PAGE = 50;

export default function Sessions() {
	const { dataVersion, meta, method } = useApp();
	const labels = useLabels();
	const [q, setQ] = useState('');
	const [query, setQuery] = useState('');
	const [sort, setSort] = useState('date');
	const [order, setOrder] = useState<'desc' | 'asc'>('desc');
	const [area, setArea] = useState('');
	const [material, setMaterial] = useState('');
	const [status, setStatus] = useState('');
	const [offset, setOffset] = useState(0);
	useEffect(() => {
		const t = setTimeout(() => setQuery(q), 250);
		return () => clearTimeout(t);
	}, [q]);
	useEffect(() => setOffset(0), [query, sort, order, area, method, material, status]);
	const path = useRangedPath('/api/sessions', { q: query, sort, order, area, material, status, limit: PAGE, offset });
	const { data, error, reload } = useApi<any>(path, dataVersion);
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	return (
		<Card>
			<div className="mb-4 flex flex-wrap items-center gap-2">
				<input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search area, method or material…" className="w-full rounded-lg border border-line bg-panel-2 px-3 py-1.5 text-sm outline-none focus:border-accent sm:w-64" />
				<Select label="Sort" value={sort} onChange={setSort}>
					<option value="date">Date</option>
					<option value="duration">Mining time</option>
					<option value="profit">Profit</option>
					<option value="profitPerHour">Profit per hour</option>
					<option value="units">Items</option>
					<option value="blocks">Blocks</option>
					<option value="area">Area</option>
					<option value="method">Method</option>
				</Select>
				<Button onClick={() => setOrder(order === 'desc' ? 'asc' : 'desc')}>{order === 'desc' ? '↓ Highest / newest first' : '↑ Lowest / oldest first'}</Button>
				<Select label="Area" value={area} onChange={setArea}>
					<option value="">All</option>
					{(meta?.areas ?? []).map((a: string) => (
						<option key={a}>{a}</option>
					))}
				</Select>
				<Select label="Material" value={material} onChange={setMaterial}>
					<option value="">All</option>
					{(meta?.materials ?? []).map((m: any) => (
						<option key={m.key} value={m.key}>
							{m.label}
						</option>
					))}
				</Select>
				<Select label="Status" value={status} onChange={setStatus}>
					<option value="">All</option>
					<option value="completed">Completed</option>
					<option value="interrupted">Interrupted</option>
					<option value="in_progress">In progress</option>
				</Select>
			</div>
			{!data ? (
				<Loading />
			) : data.total === 0 ? (
				<NoSessions />
			) : (
				<>
					<SessionTable sessions={data.sessions} labels={labels} />
					<div className="mt-3 flex items-center justify-between text-xs text-ink-3">
						<span>
							{offset + 1}–{Math.min(offset + PAGE, data.total)} of {data.total} sessions
						</span>
						<div className="flex gap-2">
							<Button disabled={offset === 0} onClick={() => setOffset(Math.max(0, offset - PAGE))}>
								Previous
							</Button>
							<Button disabled={offset + PAGE >= data.total} onClick={() => setOffset(offset + PAGE)}>
								Next
							</Button>
						</div>
					</div>
				</>
			)}
		</Card>
	);
}
