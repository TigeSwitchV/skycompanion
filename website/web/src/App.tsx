import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { ago, api, date, RANGE_LABELS, resolveRange, setCurrencyStyle, type Range, type RangeKey } from './lib';
import { useApi } from './components/ui';
import Overview from './pages/Overview';
import Profit from './pages/Profit';
import Collection from './pages/Collection';
import Sessions from './pages/Sessions';
import SessionDetail from './pages/SessionDetail';
import Performance from './pages/Performance';
import Compare from './pages/Compare';
import Efficiency from './pages/Efficiency';
import Fiesta from './pages/Fiesta';
import Buffs from './pages/Buffs';
import Coach from './pages/Coach';
import Upcoming from './pages/Upcoming';
import Mayors from './pages/Mayors';
import Zones from './pages/Zones';
import Upgrades from './pages/Upgrades';
import Records from './pages/Records';
import Weekly from './pages/Weekly';
import Skills from './pages/Skills';
import SellTiming from './pages/SellTiming';
import Accessories from './pages/Accessories';
import Forge from './pages/Forge';
import BreakTicks from './pages/BreakTicks';
import Progression from './pages/Progression';
import Settings from './pages/Settings';

export interface AppState {
	range: Range;
	settings: any;
	meta: any;
	/** Changes whenever new data was imported, so pages reload. */
	dataVersion: number;
	reloadSettings: () => void;
	chartStyle: 'pie' | 'bar';
	setChartStyle: (s: 'pie' | 'bar') => void;
	/** Mining method filter for every page ('' = all methods). */
	method: string;
	setMethod: (m: string) => void;
	/** Gaming PC filter for every page ('' = all PCs). Only shown when sessions come from several PCs. */
	pc: string;
	setPc: (p: string) => void;
	/** SkyBlock profile filter for every page ('' = all profiles). Shown once two profiles are known (app 1.16.0). */
	profile: string;
	setProfile: (p: string) => void;
	/** Activity filter for every page (app 1.17.0): 'mining' by default, 'fishing'..., '' = every activity. */
	activity: string;
	setActivity: (a: string) => void;
	/** Server info: whether this browser is on the server PC itself (admin) and whether network access is on. */
	server: { network: boolean; port: number; admin: boolean; service?: boolean };
}

const Ctx = createContext<AppState>(null as unknown as AppState);
export const useApp = () => useContext(Ctx);

/** Pages only about mining; hidden while another activity is picked (app 1.17.0). */
const MINING_ONLY = ['coach', 'efficiency', 'fiesta', 'buffs', 'upgrades', 'zones', 'breakticks', 'forge', 'progression'];

/** The activity switch at the top of the menu (app 1.17.0). Shown once a second activity has sessions. */
function ActivityPicker({ value, onChange, activities }: { value: string; onChange: (a: string) => void; activities: { id: string; label: string; sessions: number }[] }) {
	const list = activities.length ? activities : [{ id: 'mining', label: 'Mining', sessions: 0 }];
	if (list.length < 2 && value === 'mining') return null;
	const options = [...list.map((a) => ({ id: a.id, label: a.label })), { id: '', label: 'All' }];
	return (
		<div className="mb-4" title="Which activity every page shows. Sessions from before activity tracking are mining.">
			<div className="mb-1 px-1 text-[11px] text-ink-3">Activity</div>
			<div className="flex flex-wrap gap-1">
				{options.map((o) => (
					<button
						key={o.id || 'all'}
						onClick={() => onChange(o.id)}
						className={`rounded-md px-2.5 py-1 text-xs ${value === o.id ? 'bg-accent/20 font-medium text-ink' : 'bg-panel-2 text-ink-2 hover:text-ink'}`}
					>
						{o.label}
					</button>
				))}
			</div>
		</div>
	);
}

const NAV: { path: string; label: string; icon: string }[] = [
	{ path: 'overview', label: 'Overview', icon: '◆' },
	{ path: 'weekly', label: 'Weekly report', icon: '▤' },
	{ path: 'skills', label: 'Compare skills', icon: '⚖' },
	{ path: 'upcoming', label: 'Upcoming events', icon: '◴' },
	{ path: 'mayors', label: 'Mayor predictions', icon: '♛' },
	{ path: 'profit', label: 'Profit', icon: '¢' },
	{ path: 'collection', label: 'Collection', icon: '▦' },
	{ path: 'sessions', label: 'Sessions', icon: '☰' },
	{ path: 'performance', label: 'Performance', icon: '↗' },
	{ path: 'efficiency', label: 'Efficiency', icon: '%' },
	{ path: 'coach', label: 'Coach', icon: '✎' },
	{ path: 'zones', label: 'Zones & heights', icon: '▥' },
	{ path: 'fiesta', label: 'Mining Fiesta', icon: '✦' },
	{ path: 'buffs', label: 'Buffs & events', icon: '✧' },
	{ path: 'progression', label: 'Progression', icon: '⛏' },
	{ path: 'upgrades', label: 'Upgrades', icon: '⇡' },
	{ path: 'breakticks', label: 'Break ticks', icon: '⏱' },
	{ path: 'forge', label: 'Forge', icon: '⚒' },
	{ path: 'selltiming', label: 'Sell timing', icon: '◷' },
	{ path: 'compare', label: 'Compare', icon: '⇄' },
	{ path: 'records', label: 'Records & Goals', icon: '★' },
	{ path: 'accessories', label: 'Accessories', icon: '◇' },
	{ path: 'settings', label: 'Settings & Data', icon: '⚙' },
];

function useHashRoute(): string[] {
	const read = () => (window.location.hash.replace(/^#\/?/, '').split('?')[0] || 'overview').split('/');
	const [route, setRoute] = useState(read);
	useEffect(() => {
		const on = () => setRoute(read());
		window.addEventListener('hashchange', on);
		return () => window.removeEventListener('hashchange', on);
	}, []);
	return route;
}

function readLocal<T>(key: string, fallback: T): T {
	try {
		const v = localStorage.getItem(key);
		return v ? (JSON.parse(v) as T) : fallback;
	} catch {
		return fallback;
	}
}
function writeLocal(key: string, v: unknown) {
	try {
		localStorage.setItem(key, JSON.stringify(v));
	} catch {
		// storage unavailable: preferences just are not remembered
	}
}

function toInput(t?: number) {
	if (!t) return '';
	const d = new Date(t);
	return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}
function fromInput(s: string, endOfDay = false): number | undefined {
	if (!s) return undefined;
	const [y, m, d] = s.split('-').map(Number);
	const t = new Date(y, m - 1, d);
	if (endOfDay) t.setDate(t.getDate() + 1);
	return t.getTime();
}

function RangePicker({ value, onChange }: { value: Range; onChange: (r: Range) => void }) {
	const keys: RangeKey[] = ['all', 'today', '7d', '30d', '90d', 'custom'];
	return (
		<div className="flex flex-wrap items-center gap-2">
			<div className="flex flex-wrap rounded-lg border border-line bg-panel p-0.5">
				{keys.map((k) => (
					<button
						key={k}
						onClick={() => onChange(resolveRange(k, Date.now(), k === 'custom' ? { from: value.from, to: value.to } : undefined))}
						className={`rounded-md px-2.5 py-1 text-xs font-medium ${value.key === k ? 'bg-accent text-white' : 'text-ink-2 hover:text-ink'}`}
					>
						{RANGE_LABELS[k]}
					</button>
				))}
			</div>
			{value.key === 'custom' && (
				<div className="flex items-center gap-1.5 text-xs text-ink-3">
					<input type="date" value={toInput(value.from)} onChange={(e) => onChange({ ...value, from: fromInput(e.target.value) })} className="rounded-md border border-line bg-panel-2 px-2 py-1 text-ink" />
					to
					<input
						type="date"
						value={value.to ? toInput(value.to - 1) : ''}
						onChange={(e) => onChange({ ...value, to: fromInput(e.target.value, true) })}
						className="rounded-md border border-line bg-panel-2 px-2 py-1 text-ink"
					/>
				</div>
			)}
		</div>
	);
}

function MethodPicker({ value, onChange, methods }: { value: string; onChange: (m: string) => void; methods: string[] }) {
	const order = ['Coal', 'Gemstones', 'Mithril', 'Glacite', 'Other', 'Mixed', 'Unlabeled'];
	const list = [...methods].sort((a, b) => (order.indexOf(a) + 99) % 99 - (order.indexOf(b) + 99) % 99);
	if (value && !list.includes(value)) list.push(value);
	return (
		<label className="flex items-center gap-1.5 text-xs text-ink-3" title="Show only sessions of one mining method">
			Method
			<select value={value} onChange={(e) => onChange(e.target.value)} className="rounded-md border border-line bg-panel-2 px-2 py-1 text-xs text-ink">
				<option value="">All methods</option>
				{list.map((m) => (
					<option key={m} value={m}>
						{m}
					</option>
				))}
			</select>
		</label>
	);
}

function ProfilePicker({ value, onChange, profiles }: { value: string; onChange: (p: string) => void; profiles: { id: string; label: string; sessions: number }[] }) {
	if (profiles.length < 2 && !value) return null;
	const list = value && !profiles.some((p) => p.id === value) ? [...profiles, { id: value, label: value.slice(0, 8), sessions: 0 }] : profiles;
	return (
		<label className="flex items-center gap-1.5 text-xs text-ink-3" title="Show only sessions from one SkyBlock profile. Sessions from before profile tracking count as Grapes.">
			Profile
			<select value={value} onChange={(e) => onChange(e.target.value)} className="rounded-md border border-line bg-panel-2 px-2 py-1 text-xs text-ink">
				<option value="">All profiles</option>
				{list.map((p) => (
					<option key={p.id} value={p.id}>
						{p.label}
					</option>
				))}
			</select>
		</label>
	);
}

function PcPicker({ value, onChange, sources }: { value: string; onChange: (p: string) => void; sources: string[] }) {
	if (sources.length < 2 && !value) return null;
	const list = value && !sources.includes(value) ? [...sources, value] : sources;
	return (
		<label className="flex items-center gap-1.5 text-xs text-ink-3" title="Show only sessions from one gaming PC">
			PC
			<select value={value} onChange={(e) => onChange(e.target.value)} className="rounded-md border border-line bg-panel-2 px-2 py-1 text-xs text-ink">
				<option value="">All PCs</option>
				{list.map((p) => (
					<option key={p} value={p}>
						{p}
					</option>
				))}
			</select>
		</label>
	);
}

function ImportChip({ status }: { status: any }) {
	if (!status) return null;
	const bad = !status.folderExists || status.lastRun?.error;
	return (
		<a href="#/settings" className="block rounded-lg border border-line bg-panel-2 px-3 py-2 text-[11px] text-ink-3 hover:border-ink-3" title="Import status">
			<div className="flex items-center gap-1.5">
				<span className={`size-1.5 rounded-full ${bad ? 'bg-bad' : status.scanning ? 'bg-warn animate-pulse' : 'bg-good'}`} />
				<span className="font-medium text-ink-2">{status.importedSessions} sessions</span>
			</div>
			<div className="mt-0.5">{bad ? (status.folderExists ? 'Import problem' : 'Session folder not found') : `Last import ${ago(status.lastSuccessAt)}`}</div>
			{status.pendingFiles > 0 && <div className="text-warn">{status.pendingFiles} waiting</div>}
			{status.failedFiles?.length > 0 && <div className="text-bad">{status.failedFiles.length} file(s) failed</div>}
		</a>
	);
}

export default function App() {
	const route = useHashRoute();
	const settingsReq = useApi<any>('/api/settings');
	const settings = settingsReq.data?.settings;
	const [range, setRangeState] = useState<Range | null>(null);
	const [chartStyle, setChartStyleState] = useState<'pie' | 'bar'>(() => readLocal('chartStyle', 'pie'));
	const [dataVersion, setDataVersion] = useState(0);
	const [status, setStatus] = useState<any>(null);
	const [menuOpen, setMenuOpen] = useState(false);

	// First range: last one used in this browser, else the default from Settings.
	useEffect(() => {
		if (range || !settings) return;
		const saved = readLocal<Range | null>('range', null);
		setRangeState(saved?.key ? resolveRange(saved.key, Date.now(), saved) : resolveRange(settings.defaultRange ?? 'all'));
		if (!localStorage.getItem('chartStyle') && settings.chartStyle) setChartStyleState(settings.chartStyle);
	}, [settings, range]);

	useEffect(() => {
		if (settings) setCurrencyStyle(settings.currency);
	}, [settings]);

	// Poll the import status and the data version; pages reload when new sessions arrive.
	useEffect(() => {
		let alive = true;
		let last = -1;
		const tick = async () => {
			try {
				const [st, meta] = await Promise.all([api<any>('/api/import/status'), api<any>('/api/meta')]);
				if (!alive) return;
				setStatus(st);
				if (meta.dataVersion !== last) {
					last = meta.dataVersion;
					setDataVersion((v) => v + 1);
				}
			} catch {
				if (alive) setStatus((s: any) => (s ? { ...s, lastRun: { ...(s.lastRun ?? {}), error: 'Backend not reachable' } } : s));
			}
		};
		void tick();
		const every = Math.max(5, settings?.refreshSeconds ?? 30) * 1000;
		const id = setInterval(tick, Math.min(every, 15000));
		return () => {
			alive = false;
			clearInterval(id);
		};
	}, [settings?.refreshSeconds]);

	const metaReq = useApi<any>('/api/meta', dataVersion);

	const setRange = (r: Range) => {
		setRangeState(r);
		writeLocal('range', r);
	};
	const [method, setMethodState] = useState<string>(() => readLocal<string>('method', ''));
	const setMethod = (m: string) => {
		setMethodState(m);
		writeLocal('method', m);
	};
	const [pc, setPcState] = useState<string>(() => readLocal<string>('pc', ''));
	const [profile, setProfileState] = useState<string>(() => readLocal<string>('profile', ''));
	const setProfile = (p: string) => {
		setProfileState(p);
		writeLocal('profile', p);
	};
	const setPc = (p: string) => {
		setPcState(p);
		writeLocal('pc', p);
	};
	const [activity, setActivityState] = useState<string>(() => readLocal<string>('activity', 'mining'));
	const setActivity = (a: string) => {
		setActivityState(a);
		writeLocal('activity', a);
		// Mining methods mean nothing for other activities; drop the method filter so pages are not empty.
		if (a !== 'mining' && a !== '' && method) setMethod('');
	};
	const miningPages = activity === 'mining' || activity === '';
	const server = settingsReq.data?.server ?? { network: false, port: 3000, admin: true };
	const setChartStyle = (s: 'pie' | 'bar') => {
		setChartStyleState(s);
		writeLocal('chartStyle', s);
	};

	const state: AppState | null = useMemo(
		() => (range && settings ? { range, settings, meta: metaReq.data, dataVersion, reloadSettings: settingsReq.reload, chartStyle, setChartStyle, method, setMethod, pc, setPc, profile, setProfile, activity, setActivity, server } : null),
		[range, settings, metaReq.data, dataVersion, chartStyle, method, pc, profile, activity, server.admin, server.network],
	);

	const page = route[0];
	const showsRange = ['overview', 'profit', 'collection', 'sessions', 'performance', 'efficiency', 'fiesta', 'buffs', 'zones', 'coach'].includes(page) && !(page === 'sessions' && route[1]);

	let body: ReactNode = null;
	if (state) {
		if (page === 'profit') body = <Profit />;
		else if (page === 'collection') body = <Collection />;
		else if (page === 'sessions' && route[1]) body = <SessionDetail uuid={route[1]} />;
		else if (page === 'sessions') body = <Sessions />;
		else if (page === 'performance') body = <Performance />;
		else if (MINING_ONLY.includes(page) && !miningPages)
			body = <div className="rounded-xl border border-line bg-panel p-5 text-sm text-ink-2">This page is about mining. Pick Mining (or All) under Activity in the menu to see it.</div>;
		else if (page === 'efficiency') body = <Efficiency />;
		else if (page === 'zones') body = <Zones />;
		else if (page === 'fiesta') body = <Fiesta />;
		else if (page === 'buffs') body = <Buffs />;
		else if (page === 'coach') body = <Coach />;
		else if (page === 'upcoming') body = <Upcoming />;
		else if (page === 'mayors') body = <Mayors />;
		else if (page === 'upgrades') body = <Upgrades />;
		else if (page === 'progression') body = <Progression />;
		else if (page === 'breakticks') body = <BreakTicks />;
		else if (page === 'forge') body = <Forge />;
		else if (page === 'selltiming') body = <SellTiming />;
		else if (page === 'accessories') body = <Accessories />;
		else if (page === 'compare') body = <Compare />;
		else if (page === 'records') body = <Records />;
		else if (page === 'weekly') body = <Weekly />;
		else if (page === 'skills') body = <Skills />;
		else if (page === 'settings') body = <Settings status={status} />;
		else body = <Overview />;
	}

	const title = NAV.find((n) => n.path === page)?.label ?? 'Overview';

	return (
		<div className="min-h-screen lg:flex">
			<aside className={`${menuOpen ? 'block' : 'hidden'} border-b border-line bg-panel lg:sticky lg:top-0 lg:block lg:h-screen lg:w-60 lg:shrink-0 lg:border-r lg:border-b-0`}>
				<div className="flex h-full flex-col p-4">
					<div className="mb-6 hidden items-center gap-2.5 lg:flex">
						<div className="grid size-8 place-items-center rounded-lg bg-accent/15 text-accent">⛏</div>
						<div>
							<div className="text-sm font-semibold">Mining Analytics</div>
							<div className="text-[11px] text-ink-3">SkyBlock Mining Suite</div>
						</div>
					</div>
					<ActivityPicker value={activity} onChange={setActivity} activities={metaReq.data?.activities ?? []} />
					<nav className="space-y-0.5">
						{NAV.filter((n) => miningPages || !MINING_ONLY.includes(n.path)).map((n) => (
							<a
								key={n.path}
								href={`#/${n.path}`}
								onClick={() => setMenuOpen(false)}
								className={`flex items-center gap-2.5 rounded-lg px-3 py-2 text-sm ${page === n.path ? 'bg-accent/15 font-medium text-ink' : 'text-ink-2 hover:bg-panel-2 hover:text-ink'}`}
							>
								<span className="w-4 text-center text-ink-3">{n.icon}</span>
								{n.label}
							</a>
						))}
					</nav>
					<div className="mt-auto space-y-2 pt-6">
						<ImportChip status={status} />
						{metaReq.data?.firstSessionAt && <div className="px-1 text-[11px] text-ink-3">History since {date(metaReq.data.firstSessionAt)}</div>}
					</div>
				</div>
			</aside>
			<main className="min-w-0 flex-1">
				<header className="sticky top-0 z-10 border-b border-line bg-bg/90 px-4 py-3 backdrop-blur sm:px-6">
					<div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3">
						<div className="flex items-center gap-3">
							<button className="rounded-md border border-line px-2 py-1 text-sm lg:hidden" onClick={() => setMenuOpen((o) => !o)} aria-label="Menu">
								☰
							</button>
							<h1 className="text-lg font-semibold">{title}</h1>
						</div>
						{showsRange && range && (
							<div className="flex flex-wrap items-center gap-3">
								<ProfilePicker value={profile} onChange={setProfile} profiles={metaReq.data?.profiles ?? []} />
								<PcPicker value={pc} onChange={setPc} sources={metaReq.data?.sources ?? []} />
								{miningPages && <MethodPicker value={method} onChange={setMethod} methods={(metaReq.data?.methods ?? []).filter((m: string) => !(metaReq.data?.activities ?? []).some((a: any) => a.id !== 'mining' && a.label === m))} />}
								<RangePicker value={range} onChange={setRange} />
							</div>
						)}
					</div>
				</header>
				<div className="mx-auto max-w-7xl px-4 py-5 sm:px-6">
					{settingsReq.error && !settings ? (
						<div className="rounded-xl border border-bad/40 bg-bad/10 p-5 text-sm">
							<div className="font-semibold">The analytics backend is not running</div>
							<div className="mt-1 text-ink-2">Start it with “Start Mining Analytics.bat”, then reload this page. ({settingsReq.error})</div>
						</div>
					) : state ? (
						<Ctx.Provider value={state}>{body}</Ctx.Provider>
					) : (
						<div className="py-16 text-sm text-ink-3">Loading…</div>
					)}
				</div>
			</main>
		</div>
	);
}
