import { useState } from 'react';
import { useApp } from '../App';
import { coins, count } from '../lib';
import { Badge, Card, ErrorBox, Grid, Loading, Note, Select, Stat, Table, Td, useApi } from '../components/ui';
import { RankBars } from '../components/charts';
import { NoSessions, useRangedPath } from './shared';

/**
 * Zones & heights (app 1.18.0, mod 2.24.0+): where your blocks and coins come from, by Crystal Hollows zone
 * and height band. Every lobby is generated differently, so exact spots are only shown per session (the
 * session page's heatmap); zone and height carry over between lobbies.
 */
export default function Zones() {
	const { dataVersion } = useApp();
	const { data, error, reload } = useApi<any>(useRangedPath('/api/heatmap/zones'), dataVersion);
	const [zone, setZone] = useState('');
	if (error && !data) return <ErrorBox message={error} onRetry={reload} />;
	if (!data) return <Loading />;
	if (data.sessions === 0)
		return data.sessionsWithoutData > 0 ? (
			<Card title="No map data yet">
				<div className="text-sm text-ink-2">
					The {data.sessionsWithoutData} mining session(s) in this range were saved before mod 2.24.0, which is the first version that saves where you broke blocks. Mine a session with 2.24.0 and it shows up here.
				</div>
			</Card>
		) : (
			<NoSessions />
		);

	const zones: any[] = data.zones;
	const picked = zones.find((z) => z.zone === zone) ?? zones[0];
	const totalBlocks = zones.reduce((s, z) => s + z.blocks, 0);
	const totalCoins = zones.reduce((s, z) => s + z.coins, 0);
	const bands: any[] = picked ? [...picked.bands].reverse() : [];
	const best = [...bands].filter((b) => b.blocks >= 50 && b.coinsPerBlock !== null).sort((a, b) => b.coinsPerBlock - a.coinsPerBlock)[0];

	return (
		<div className="space-y-4">
			<Grid cols={4}>
				<Stat label="Sessions with a map" value={count(data.sessions)} sub={data.sessionsWithoutData ? `${data.sessionsWithoutData} older without` : undefined} />
				<Stat label="Blocks you broke" value={count(totalBlocks)} />
				<Stat label="Coins (est.)" value={`~${coins(totalCoins)}`} />
				<Stat label="Best height" value={best ? `y ${best.y}–${best.yTo}` : '–'} sub={best ? `~${coins(best.coinsPerBlock)} per block in ${picked.zone}` : 'needs 50+ blocks in a band'} />
			</Grid>
			<div className="grid gap-4 lg:grid-cols-2">
				<Card title="Coins by zone" subtitle="Estimated coins from the blocks you broke in each zone">
					<RankBars items={zones.map((z) => ({ key: z.zone, label: z.zone, value: z.coins, sub: `${count(z.blocks)} blocks` }))} format={(n) => `~${coins(n)}`} />
				</Card>
				<Card title="Coins per block by zone" subtitle="Which zone pays the most for each block you break">
					<RankBars
						items={zones.filter((z) => z.coinsPerBlock !== null).map((z) => ({ key: z.zone, label: z.zone, value: z.coinsPerBlock, sub: z.topBlock ? `mostly ${z.topBlock.label.toLowerCase()}` : undefined }))}
						format={(n) => `~${coins(n)}`}
					/>
				</Card>
			</div>
			{picked && (
				<Card
					title="By height"
					subtitle={`${data.bandSize}-block height bands in ${picked.zone}, highest first`}
					action={
						zones.length > 1 ? (
							<Select value={picked.zone} onChange={setZone} label="Zone">
								{zones.map((z) => (
									<option key={z.zone} value={z.zone}>
										{z.zone}
									</option>
								))}
							</Select>
						) : undefined
					}
				>
					<div className="mb-4">
						<RankBars items={bands.map((b) => ({ key: String(b.y), label: `y ${b.y} to ${b.yTo}`, value: b.coinsPerBlock ?? 0, sub: `${count(b.blocks)} blocks` }))} format={(n) => `~${coins(n)}/block`} />
					</div>
					<Table head={['Height', 'Blocks', 'Coins (est.)', 'Coins / block', 'Most broken']}>
						{bands.map((b) => (
							<tr key={b.y}>
								<Td right={false}>
									y {b.y} to {b.yTo}
								</Td>
								<Td>{count(b.blocks)}</Td>
								<Td>~{coins(b.coins)}</Td>
								<Td>{b.coinsPerBlock === null ? '–' : `~${coins(b.coinsPerBlock)}`}</Td>
								<Td>{b.topBlock ? `${b.topBlock.label} (${count(b.topBlock.blocks)})` : '–'}</Td>
							</tr>
						))}
					</Table>
				</Card>
			)}
			<Note>
				<Badge tone="warn">Estimate</Badge> {data.notes.join(' ')}
				{data.coinsNotPlaced > 0 && ` ${coins(data.coinsNotPlaced)} came from drops whose blocks were never seen and are not counted here.`}
			</Note>
		</div>
	);
}
