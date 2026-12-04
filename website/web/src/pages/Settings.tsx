import { useEffect, useState, type ReactNode } from 'react';
import { useApp } from '../App';
import { ago, api, coins, count, dateTime, duration, qs } from '../lib';
import { Button, Card, Note, Select, Table, Td, useApi } from '../components/ui';

function Row({ label, hint, children }: { label: string; hint?: string; children: ReactNode }) {
	return (
		<div className="grid gap-1 border-b border-line/60 py-3 last:border-0 sm:grid-cols-[220px_1fr] sm:items-center sm:gap-4">
			<div>
				<div className="text-sm text-ink">{label}</div>
				{hint && <div className="text-[11px] text-ink-3">{hint}</div>}
			</div>
			<div>{children}</div>
		</div>
	);
}

/** Settings other devices may change in server mode (the rest only on the server PC). */
const REMOTE_KEYS = ['currency', 'defaultRange', 'chartStyle', 'collectionBasis', 'fiestaEnabled', 'flaskPrice', 'flaskHours'];

const input = 'w-full rounded-lg border border-line bg-panel-2 px-2 py-1.5 font-mono text-xs outline-none focus:border-accent disabled:opacity-50';

/** One row per gaming PC whose session files reach this computer (for example through Syncthing). */
function SourcesEditor({ value, onChange, disabled }: { value: { label: string; dir: string }[]; onChange: (v: { label: string; dir: string }[]) => void; disabled: boolean }) {
	const set = (i: number, k: 'label' | 'dir', v: string) => onChange(value.map((s, j) => (j === i ? { ...s, [k]: v } : s)));
	return (
		<div className="space-y-2">
			{value.map((s, i) => (
				<div key={i} className="flex flex-wrap items-center gap-2 sm:flex-nowrap">
					<input value={s.label} placeholder="PC name" disabled={disabled} onChange={(e) => set(i, 'label', e.target.value)} className={`${input} sm:w-32`} />
					<input value={s.dir} placeholder="C:\MiningSync\LOLZ" disabled={disabled} onChange={(e) => set(i, 'dir', e.target.value)} className={input} />
					{!disabled && (
						<Button onClick={() => onChange(value.filter((_, j) => j !== i))}>
							Remove
						</Button>
					)}
				</div>
			))}
			{!disabled && <Button onClick={() => onChange([...value, { label: '', dir: '' }])}>Add PC</Button>}
		</div>
	);
}

function SettingsForm() {
	const { settings, reloadSettings, server } = useApp();
	const [form, setForm] = useState(settings);
	const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);
	useEffect(() => setForm(settings), [settings]);
	const local = server.admin;
	const save = async () => {
		setMsg(null);
		try {
			const body = local ? form : Object.fromEntries(Object.entries(form).filter(([k]) => REMOTE_KEYS.includes(k)));
			await api('/api/settings', { method: 'PUT', body });
			setMsg({ ok: true, text: 'Saved' });
			reloadSettings();
		} catch (e) {
			setMsg({ ok: false, text: (e as Error).message });
		}
	};
	const set = (k: string, v: unknown) => setForm({ ...form, [k]: v });
	return (
		<Card title="Settings">
			{!local && <Note>Folders and import settings can only be changed on the server PC itself. Display settings below can be changed from here.</Note>}
			{(form.sources?.length ?? 0) === 0 ? (
				<Row label="Session folder" hint="Where the mod saves session files">
					<input value={form.sessionsDir} disabled={!local} onChange={(e) => set('sessionsDir', e.target.value)} className={input} />
					{local && (
						<button className="mt-1 text-[11px] text-accent hover:underline" onClick={() => set('sources', [{ label: 'This PC', dir: form.sessionsDir }])}>
							Use session files from several PCs…
						</button>
					)}
				</Row>
			) : (
				<Row label="Gaming PCs" hint="One folder per PC: its game folder or its sessions folder. Leave the list empty to use one session folder.">
					<SourcesEditor value={form.sources} onChange={(v) => set('sources', v)} disabled={!local} />
				</Row>
			)}
			<Row label="Automatic import" hint="Watch the folders and import new sessions">
				<label className="flex items-center gap-2 text-xs text-ink-2">
					<input type="checkbox" checked={form.autoImport} disabled={!local} onChange={(e) => set('autoImport', e.target.checked)} className="accent-accent" /> On
				</label>
			</Row>
			<Row label="Refresh interval" hint="Also rescan the folders this often (seconds)">
				<input type="number" min={5} max={3600} value={form.refreshSeconds} disabled={!local} onChange={(e) => set('refreshSeconds', Number(e.target.value))} className="w-24 rounded-lg border border-line bg-panel-2 px-2 py-1.5 text-xs outline-none focus:border-accent disabled:opacity-50" />
			</Row>
			<Row label="Coin display">
				<Select value={form.currency} onChange={(v) => set('currency', v)}>
					<option value="short">Short (1.25M)</option>
					<option value="full">Full (1,250,000)</option>
				</Select>
			</Row>
			<Row label="Default date range" hint="Used when this browser has no remembered range">
				<Select value={form.defaultRange} onChange={(v) => set('defaultRange', v)}>
					<option value="all">All time</option>
					<option value="today">Today</option>
					<option value="7d">Last 7 days</option>
					<option value="30d">Last 30 days</option>
					<option value="90d">Last 90 days</option>
				</Select>
			</Row>
			<Row label="Share charts">
				<Select value={form.chartStyle} onChange={(v) => set('chartStyle', v)}>
					<option value="pie">Pie</option>
					<option value="bar">Bars</option>
				</Select>
			</Row>
			<Row label="Mining Fiesta Profit Analyzer" hint="Estimate the extra profit from Mining Fiesta and Fiesta Flasks">
				<label className="flex items-center gap-2 text-xs text-ink-2">
					<input type="checkbox" checked={form.fiestaEnabled} onChange={(e) => set('fiestaEnabled', e.target.checked)} className="accent-accent" /> On
				</label>
			</Row>
			<Row label="Fiesta Flask price" hint="Coins you pay per flask (0 = not set)">
				<input type="number" min={0} value={form.flaskPrice} onChange={(e) => set('flaskPrice', Number(e.target.value))} className="w-36 rounded-lg border border-line bg-panel-2 px-2 py-1.5 text-xs outline-none focus:border-accent" />
			</Row>
			<Row label="Fiesta Flask duration" hint="Hours one flask lasts (0 = not set)">
				<input type="number" min={0} step={0.25} value={form.flaskHours} onChange={(e) => set('flaskHours', Number(e.target.value))} className="w-24 rounded-lg border border-line bg-panel-2 px-2 py-1.5 text-xs outline-none focus:border-accent" />
			</Row>
			<div className="mt-3 flex items-center gap-3">
				<Button tone="primary" onClick={save}>
					Save settings
				</Button>
				{msg && <span className={`text-xs ${msg.ok ? 'text-good' : 'text-bad'}`}>{msg.text}</span>}
			</div>
		</Card>
	);
}

function ImportCard({ status }: { status: any }) {
	const { server } = useApp();
	const [busy, setBusy] = useState(false);
	const [msg, setMsg] = useState<string | null>(null);
	const scan = async () => {
		setBusy(true);
		try {
			const r = await api<any>('/api/import/scan', { method: 'POST' });
			setMsg(r.error ? r.error : `Scanned ${r.scanned} files: ${r.imported} new, ${r.updated} updated, ${r.failed} failed`);
		} catch (e) {
			setMsg((e as Error).message);
		}
		setBusy(false);
	};
	const pick = async (files: FileList | null) => {
		if (!files?.length) return;
		setBusy(true);
		try {
			const payload = await Promise.all([...files].map(async (f) => ({ name: f.name, content: await f.text() })));
			const r = await api<any>('/api/import/files', { method: 'POST', body: { files: payload } });
			setMsg(`${r.results.map((x: any) => `${x.name}: ${x.result}`).join('; ')}. Import: ${r.scan.imported} new, ${r.scan.duplicates} already known, ${r.scan.failed} failed.`);
		} catch (e) {
			setMsg((e as Error).message);
		}
		setBusy(false);
	};
	return (
		<Card title="Import" subtitle={status?.sources?.length > 1 ? `${status.sources.length} PCs` : status?.sessionsDir}>
			{status && (
				<div className="mb-4 grid grid-cols-2 gap-3 text-xs sm:grid-cols-4">
					<div>
						<div className="text-ink-3">Imported sessions</div>
						<div className="tabular text-lg font-semibold">{status.importedSessions}</div>
					</div>
					<div>
						<div className="text-ink-3">Waiting</div>
						<div className={`tabular text-lg font-semibold ${status.pendingFiles ? 'text-warn' : ''}`}>{status.pendingFiles}</div>
					</div>
					<div>
						<div className="text-ink-3">Last import</div>
						<div className="text-sm">{ago(status.lastSuccessAt)}</div>
					</div>
					<div>
						<div className="text-ink-3">Failed files</div>
						<div className={`tabular text-lg font-semibold ${status.failedFiles.length ? 'text-bad' : ''}`}>{status.failedFiles.length}</div>
					</div>
				</div>
			)}
			{status?.sources?.length > 1 && (
				<div className="mb-3">
					<Table head={['PC', 'Sessions', 'Latest session', 'Folder']}>
						{status.sources.map((s: any) => (
							<tr key={s.label}>
								<Td right={false} className="font-medium">
									{s.label}
								</Td>
								<Td>{s.sessions}</Td>
								<Td>{s.lastSessionAt ? dateTime(s.lastSessionAt) : '–'}</Td>
								<Td right={false} className={`font-mono text-[11px] break-all whitespace-normal ${s.folderExists ? 'text-ink-3' : 'text-bad'}`}>
									{s.folderExists ? s.sessionsDir : `Not found yet: ${s.sessionsDir}`}
								</Td>
							</tr>
						))}
					</Table>
				</div>
			)}
			{status && !status.folderExists && status.sources?.length <= 1 && <Note tone="warn">The session folder does not exist yet. It is created by the mod (2.1.0 or newer) the first time a session is saved. Check the path in Settings.</Note>}
			{status?.lastRun?.error && <Note tone="warn">{status.lastRun.error}</Note>}
			{status?.failedFiles.length > 0 && (
				<div className="mt-3">
					<Table head={['File', 'Problem']}>
						{status.failedFiles.map((f: any) => (
							<tr key={f.fileName}>
								<Td right={false} className="font-mono text-xs">
									{f.fileName}
								</Td>
								<Td className="text-xs text-ink-2">{f.error}</Td>
							</tr>
						))}
					</Table>
				</div>
			)}
			<div className="mt-4 flex flex-wrap items-center gap-2">
				<Button tone="primary" onClick={scan} disabled={busy}>
					Scan folder now
				</Button>
				{server.admin && (
					<label className={`cursor-pointer rounded-lg border border-line bg-panel-2 px-3 py-1.5 text-xs font-medium hover:border-ink-3 ${busy ? 'pointer-events-none opacity-40' : ''}`}>
						Import session files…
						<input type="file" accept=".json,application/json" multiple className="hidden" onChange={(e) => pick(e.target.files)} />
					</label>
				)}
			</div>
			{server.admin && <p className="mt-2 text-[11px] text-ink-3">Imported files are copied into the {status?.sources?.length > 1 ? `first PC's (${status.sources[0].label})` : ''} session folder (never replacing a file there). A session already in the database is never added twice.</p>}
			{msg && <div className="mt-2 text-xs text-ink-2">{msg}</div>}
		</Card>
	);
}

function DataCard() {
	const { server } = useApp();
	const { data: backups, reload } = useApi<any>('/api/backups');
	const [msg, setMsg] = useState<string | null>(null);
	const run = async (fn: () => Promise<string>) => {
		setMsg('Working…');
		try {
			setMsg(await fn());
		} catch (e) {
			setMsg((e as Error).message);
		}
		reload();
	};
	const restore = (name: string) => {
		if (!window.confirm(`Replace the current analytics database with ${name}?\n\nA backup of the current database is taken first, and your session files are not touched.`)) return;
		void run(async () => {
			const r = await api<any>('/api/restore', { method: 'POST', body: { name, confirm: 'RESTORE' } });
			return `Restored ${r.restored}. The previous database was saved as ${r.safetyBackup}. Reload the page to see it.`;
		});
	};
	const rebuild = () => {
		if (!window.confirm('Rebuild the database from the session files?\n\nAll sessions are imported again from the folder. A backup is taken first. Settings and goals are kept.')) return;
		void run(async () => {
			const r = await api<any>('/api/rebuild', { method: 'POST', body: { confirm: 'REBUILD' } });
			return `Rebuilt: ${r.scan.imported} sessions imported, ${r.scan.failed} files failed. Backup: ${r.safetyBackup}.`;
		});
	};
	return (
		<Card title="Data management" subtitle="Session files are the original records; the database can always be rebuilt from them">
			<div className="flex flex-wrap gap-2">
				<a href="/api/export/sessions.json" className="rounded-lg border border-line bg-panel-2 px-3 py-1.5 text-xs font-medium hover:border-ink-3">
					Download sessions (JSON)
				</a>
				<a href="/api/export/analytics.csv" className="rounded-lg border border-line bg-panel-2 px-3 py-1.5 text-xs font-medium hover:border-ink-3">
					Download analytics (CSV)
				</a>
				{server.admin && (
					<>
						<Button onClick={() => run(async () => { const r = await api<any>('/api/export/save', { method: 'POST' }); return `Saved ${r.sessions} and ${r.analytics}`; })}>Save exports to the data folder</Button>
						<Button onClick={() => run(async () => `Backup saved: ${(await api<any>('/api/backups', { method: 'POST' })).file}`)}>Back up database</Button>
						<Button tone="danger" onClick={rebuild}>
							Rebuild from session files…
						</Button>
					</>
				)}
			</div>
			{!server.admin && <p className="mt-2 text-[11px] text-ink-3">Backups, restore and rebuild are only available on the server PC itself.</p>}
			{msg && <div className="mt-3 text-xs text-ink-2">{msg}</div>}
			<h3 className="mt-5 mb-2 text-xs font-semibold text-ink-2">Backups {backups?.folder && <span className="font-normal text-ink-3">in {backups.folder}</span>}</h3>
			{backups?.backups.length ? (
				<Table head={['File', 'Size', 'Made', '']}>
					{backups.backups.map((b: any) => (
						<tr key={b.name}>
							<Td right={false} className="font-mono text-xs">
								{b.name}
							</Td>
							<Td>{(b.size / 1024).toFixed(0)} KB</Td>
							<Td>{dateTime(b.createdAt)}</Td>
							<Td>
								{server.admin && <Button onClick={() => restore(b.name)}>Restore…</Button>}
							</Td>
						</tr>
					))}
				</Table>
			) : (
				<div className="text-xs text-ink-3">No backups yet.</div>
			)}
		</Card>
	);
}

function LifetimeCard() {
	const { profile } = useApp();
	const pq = qs({ profile: profile || undefined });
	const { data } = useApi<any>('/api/lifetime-file' + pq, pq);
	if (!data?.found) return null;
	return (
		<Card title="The mod's lifetime counter" subtitle={data.sources?.length > 1 ? 'coaltracker-lifetime.json of every PC, added up, read only' : 'coaltracker-lifetime.json, read only'}>
			<div className="mb-3 grid grid-cols-2 gap-3 text-xs sm:grid-cols-3">
				<div>
					<div className="text-ink-3">Coins</div>
					<div className="tabular text-lg font-semibold">{coins(data.coins)}</div>
				</div>
				<div>
					<div className="text-ink-3">Mining time</div>
					<div className="tabular text-lg font-semibold">{duration(data.activeMs)}</div>
				</div>
				<div>
					<div className="text-ink-3">Top item</div>
					<div className="tabular text-lg font-semibold">{data.units[0] ? `${count(data.units[0].units)} ${data.units[0].label}` : '–'}</div>
				</div>
			</div>
			{data.sources?.length > 1 && (
				<div className="mb-3">
					<Table head={['PC', 'Coins', 'Mining time', 'Top item']}>
						{data.sources.map((s: any) => (
							<tr key={s.label}>
								<Td right={false} className="font-medium">
									{s.label}
								</Td>
								<Td>{s.found ? coins(s.coins) : '–'}</Td>
								<Td>{s.found ? duration(s.activeMs) : '–'}</Td>
								<Td>{s.found && s.units[0] ? `${count(s.units[0].units)} ${s.units[0].label}` : s.found ? '–' : 'No lifetime file yet'}</Td>
							</tr>
						))}
					</Table>
				</div>
			)}
			<Note>{data.note}</Note>
		</Card>
	);
}

export default function Settings({ status }: { status: any }) {
	const { meta, server } = useApp();
	const stop = async () => {
		if (!window.confirm('Stop Mining Analytics? This page stops working until you start it again.')) return;
		await api('/api/shutdown', { method: 'POST' }).catch(() => null);
		document.body.innerHTML = '<div style="font-family:system-ui;color:#c3c2b7;background:#0f1012;height:100vh;display:grid;place-items:center">Mining Analytics has stopped. Start it again with “Start Mining Analytics”.</div>';
	};
	return (
		<div className="space-y-4">
			<ImportCard status={status} />
			<SettingsForm />
			<DataCard />
			<LifetimeCard />
			<Card title="About">
				<div className="flex flex-wrap items-center justify-between gap-3 text-xs text-ink-3">
					<span>
						Mining Analytics {meta?.appVersion} · database schema {meta?.schemaVersion} ·{' '}
						{server.network ? `server mode: other devices on your network can view it on port ${server.port}` : 'runs only on this computer (127.0.0.1)'}, nothing is sent to the internet
					</span>
					{server.admin && !server.service && (
						<Button tone="danger" onClick={stop}>
							Stop Mining Analytics
						</Button>
					)}
				</div>
			</Card>
		</div>
	);
}
