import { readFineIds, readOddSwitch } from './services/oddSessions.js';
import fs from 'node:fs';
import path from 'node:path';
import type { DatabaseSync } from 'node:sqlite';
import Fastify, { type FastifyInstance, type FastifyRequest } from 'fastify';
import type { AppConfig } from './config.js';
import { openDatabase, SCHEMA_VERSION, transaction } from './db/database.js';
import { Importer } from './import/importer.js';
import { Analytics, type Filter } from './services/analytics.js';
import * as data from './services/data.js';
import { Efficiency } from './services/efficiency.js';
import { Fiesta, type Confidence as FiestaConfidence } from './services/fiesta.js';
import * as upgrade from './services/upgrade.js';
import * as accessories from './services/accessories.js';
import * as breakTicks from './services/breakTicks.js';
import * as forge from './services/forge.js';
import * as progression from './services/progression.js';
import * as calendar from './services/calendar.js';
import * as mayors from './services/mayors.js';
import { loadPriceHistory } from './services/priceHistory.js';
import { Ability } from './services/ability.js';
import { Coach } from './services/coach.js';
import { Events } from './services/events.js';
import { Heatmap } from './services/heatmap.js';
import { effectiveSources } from './sources.js';
import { readProfiles } from './profiles.js';
import * as report from './services/report.js';
import * as skills from './services/skills.js';
import * as goalsAll from './services/goalsAll.js';
import { methodOfMaterial } from './import/miningMethod.js';

export const APP_VERSION = '1.25.0';

/**
 * Host names the browser may use. Locally only 127.0.0.1/localhost. In server mode also IP
 * addresses, single-word machine names (http://SERVER:3000), Tailscale names (*.ts.net) and any
 * name listed in config.json. A made-up website name pointing at this PC (DNS rebinding) is refused.
 */
export function hostAllowed(hostHeader: string, cfg: AppConfig): boolean {
	const h = hostHeader.toLowerCase();
	if (h === `127.0.0.1:${cfg.port}` || h === `localhost:${cfg.port}`) return true;
	if (!cfg.network) return false;
	const m = /^(\[[0-9a-f:.]+\]|[^:]+)(?::(\d+))?$/.exec(h);
	if (!m || (m[2] !== undefined && Number(m[2]) !== cfg.port)) return false;
	const name = m[1];
	if (name.startsWith('[')) return true; // IPv6 literal
	if (/^\d{1,3}(\.\d{1,3}){3}$/.test(name)) return true; // IPv4 literal
	if (/^[a-z0-9-]+$/.test(name)) return true; // machine name on the home network
	if (name.endsWith('.ts.net') || name.endsWith('.local') || name.endsWith('.lan') || name.endsWith('.home.arpa')) return true;
	return cfg.allowedHosts.includes(name);
}

/** True when the request comes from the server PC itself. */
export function isLocalRequest(ip: string): boolean {
	return ip === '127.0.0.1' || ip === '::1' || ip === '::ffff:127.0.0.1';
}

/** Changes other devices may make in server mode: goals, a rescan, and display settings. Everything else is server-only. */
const REMOTE_SETTING_KEYS = new Set(['currency', 'defaultRange', 'chartStyle', 'collectionBasis', 'fiestaEnabled', 'flaskPrice', 'flaskHours']);
function remoteChangeAllowed(method: string, url: string): boolean {
	const p = url.split('?')[0];
	if (p === '/api/goals' && method === 'POST') return true;
	if (/^\/api\/goals\/\d+$/.test(p) && method === 'DELETE') return true;
	if (p === '/api/import/scan' && method === 'POST') return true;
	if (p === '/api/settings' && method === 'PUT') return true; // checked key by key in the route
	return false;
}

const MIME: Record<string, string> = {
	'.html': 'text/html; charset=utf-8',
	'.js': 'text/javascript; charset=utf-8',
	'.css': 'text/css; charset=utf-8',
	'.svg': 'image/svg+xml',
	'.png': 'image/png',
	'.ico': 'image/x-icon',
	'.woff2': 'font/woff2',
	'.json': 'application/json',
};

export interface App {
	server: FastifyInstance;
	db: DatabaseSync;
	importer: Importer;
	analytics: Analytics;
	close: () => Promise<void>;
}

type Log = (level: 'info' | 'warn' | 'error', msg: string) => void;

function num(v: unknown): number | undefined {
	if (v === undefined || v === null || v === '') return undefined;
	const n = Number(v);
	return Number.isFinite(n) ? n : undefined;
}

function filterFrom(q: Record<string, unknown>, prefix = ''): Filter {
	return {
		from: num(q[prefix + 'from']),
		to: num(q[prefix + 'to']),
		area: (q[prefix + 'area'] as string) || undefined,
		method: (q[prefix + 'method'] as string) || undefined,
		source: (q[prefix + 'source'] as string) || undefined,
		profile: (q[prefix + 'profile'] as string) || undefined,
		activity: (q[prefix + 'activity'] as string) || undefined,
		material: (q[prefix + 'material'] as string) || undefined,
	};
}

export async function buildApp(cfg: AppConfig, opts: { log?: Log; onShutdown?: () => void } = {}): Promise<App> {
	const log: Log = opts.log ?? (() => {});
	const dbFile = path.join(cfg.dataDir, 'analytics.db');
	let db = openDatabase(dbFile);
	let settings = () => data.readSettings(db, cfg.sessionsDir);
	let analytics = new Analytics(db);
	const sources = () => effectiveSources(settings());
	let importer = new Importer(db, sources, log);
	// SkyBlock profiles (app 1.16.0) come from each PC's mod config.
	analytics.profiles = () => readProfiles(sources());
	analytics.fineIds = () => readFineIds(sources().map((s) => s.sessionsDir));
	analytics.oddOn = () => readOddSwitch(sources().map((s) => s.gameDir));
	/** Which profile the per-profile files are read for: the one asked for, else the mod's current one, else the legacy one. */
	const scope = (q: Record<string, unknown>): data.ProfileScope => {
		const dir = analytics.profileDirectory();
		const id = typeof q.profile === 'string' && q.profile ? q.profile : null;
		return { id, fileProfile: id ?? dir.currentId ?? dir.legacyId, legacyId: dir.legacyId };
	};

	const wire = () => {
		importer.onChange = () => analytics.invalidate();
		const s = settings();
		if (s.autoImport) importer.startAuto(s.refreshSeconds);
		else importer.stopAuto();
	};
	wire();

	const server = Fastify({ logger: false, bodyLimit: 50 * 1024 * 1024 });

	// Normally the server listens on 127.0.0.1, so only this PC can connect at all. In server mode
	// it listens on the network; then other devices may view everything but only make the changes
	// in remoteChangeAllowed (database, backups, folders and the stop button stay on the server PC).
	// The Host check stops other websites reaching it through DNS rebinding, and the custom
	// header on every change means a page on another site cannot trigger changes (browsers
	// will not send that header cross-site without a CORS preflight, which this server never answers).
	// Set by the Windows service wrapper (MiningAnalyticsService.xml): the service restarts the app, so the stop button is off.
	const asService = process.env.MINING_ANALYTICS_SERVICE === '1';
	const isAdmin = (req: FastifyRequest) => !cfg.network || isLocalRequest(req.ip);
	server.addHook('onRequest', async (req, reply) => {
		if (process.env.NODE_ENV !== 'test' && !hostAllowed(String(req.headers.host ?? ''), cfg)) {
			return reply.code(403).send({ error: cfg.network ? 'Open this site by the server\'s IP address, machine name or Tailscale name' : 'Only http://127.0.0.1 or http://localhost on this computer may use this app' });
		}
		if (req.method !== 'GET' && req.method !== 'HEAD' && req.url.startsWith('/api/') && req.headers['x-mining-analytics'] !== '1') {
			return reply.code(403).send({ error: 'Missing app header' });
		}
	});
	server.addHook('preHandler', async (req, reply) => {
		if (req.method === 'GET' || req.method === 'HEAD' || !req.url.startsWith('/api/') || isAdmin(req)) return;
		if (!remoteChangeAllowed(req.method, req.url)) {
			return reply.code(403).send({ error: 'This can only be done on the server PC itself' });
		}
	});
	server.addHook('onSend', async (_req, reply, payload) => {
		reply.header('X-Content-Type-Options', 'nosniff');
		reply.header('Referrer-Policy', 'no-referrer');
		reply.header('Content-Security-Policy', "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'");
		return payload;
	});
	server.setErrorHandler((err, _req, reply) => {
		log('error', `API error: ${err.message}`);
		reply.code(err.statusCode && err.statusCode < 500 ? err.statusCode : 500).send({ error: err.message });
	});

	type Q = FastifyRequest<{ Querystring: Record<string, string> }>;
	/** Efficiency analytics over the current database (db and analytics are replaced on restore). */
	const efficiency = () => new Efficiency(db, analytics);

	server.get('/api/health', async () => ({ ok: true, version: APP_VERSION, schemaVersion: SCHEMA_VERSION }));
	server.get('/api/meta', async () => ({ ...analytics.meta(), appVersion: APP_VERSION, schemaVersion: SCHEMA_VERSION, dataVersion: analytics.dataVersion }));

	server.get('/api/import/status', async () => importer.status(settings().autoImport));
	server.post('/api/import/scan', async () => importer.scan('manual'));
	server.post('/api/import/files', async (req: FastifyRequest<{ Body: { files: { name: string; content: string }[] } }>, reply) => {
		const files = req.body?.files;
		if (!Array.isArray(files) || files.length === 0) return reply.code(400).send({ error: 'No files given' });
		const results = data.importFiles(sources()[0].sessionsDir, files.map((f) => ({ name: String(f.name), content: String(f.content) })));
		const scan = await importer.scan('manual-import');
		return { results, scan };
	});

	server.get('/api/overview', async (req: Q) => analytics.overview(filterFrom(req.query)));
	server.get('/api/profit', async (req: Q) => analytics.profit(filterFrom(req.query)));
	server.get('/api/collection', async (req: Q) => analytics.collection({ ...filterFrom(req.query), focus: req.query.focus || undefined }));
	server.get('/api/performance', async (req: Q) => analytics.performance(filterFrom(req.query)));
	server.get('/api/records', async () => analytics.records());
	server.get('/api/sessions', async (req: Q) =>
		analytics.listSessions({
			...filterFrom(req.query),
			q: req.query.q || undefined,
			sort: req.query.sort,
			order: req.query.order === 'asc' ? 'asc' : 'desc',
			limit: num(req.query.limit),
			offset: num(req.query.offset),
			status: req.query.status || undefined,
		}),
	);
	server.get('/api/sessions/:uuid', async (req: FastifyRequest<{ Params: { uuid: string } }>, reply) => {
		const s = analytics.session(req.params.uuid);
		return s ?? reply.code(404).send({ error: 'No such session' });
	});
	server.get('/api/compare/sessions', async (req: Q, reply) => {
		const r = analytics.compareSessions(req.query.a, req.query.b);
		if (!r) return reply.code(404).send({ error: 'Pick two existing sessions' });
		return { ...r, efficiency: efficiency().compareSessions(req.query.a, req.query.b) };
	});
	server.get('/api/compare/ranges', async (req: Q) => {
		const a = filterFrom(req.query, 'a.'), b = filterFrom(req.query, 'b.');
		const r = analytics.compareRanges(a, b, req.query.material || undefined);
		return { ...r, efficiency: { a: efficiency().aggregate(a), b: efficiency().aggregate(b) } };
	});
	server.get('/api/compare/groups', async (req: Q, reply) => {
		const by = req.query.by as 'area' | 'method' | 'material';
		if (!['area', 'method', 'material'].includes(by)) return reply.code(400).send({ error: 'by must be area, method or material' });
		const f = filterFrom(req.query);
		const r = analytics.compareGroups(by, f);
		return by === 'material' ? r : { ...r, efficiency: efficiency().groups(by, f) };
	});

	// Efficiency analyzer
	server.get('/api/efficiency', async (req: Q) => efficiency().overview(filterFrom(req.query)));
	server.get('/api/efficiency/trend', async (req: Q) => efficiency().trend(filterFrom(req.query), req.query.bucket === 'day' ? 'day' : 'session'));
	server.get('/api/efficiency/sessions/:uuid', async (req: FastifyRequest<{ Params: { uuid: string } }>, reply) => {
		const r = efficiency().session(req.params.uuid);
		return r ?? reply.code(404).send({ error: 'No such session' });
	});

	// Session coach (app 1.27.0, idea M22): up to three tips per mining session.
	const coach = () => new Coach(db, analytics);
	server.get('/api/coach', async (req: Q) => coach().overview(filterFrom(req.query)));
	server.get('/api/coach/sessions/:uuid', async (req: FastifyRequest<{ Params: { uuid: string } }>, reply) => {
		const r = coach().session(req.params.uuid);
		return r ?? reply.code(404).send({ error: 'No such session' });
	});

	// Pickaxe ability usage (app 1.13.0, mod 2.18.0+)
	const ability = () => new Ability(db, analytics);
	server.get('/api/ability', async (req: Q) => ability().overview(filterFrom(req.query)));
	server.get('/api/ability/sessions/:uuid', async (req: FastifyRequest<{ Params: { uuid: string } }>, reply) => {
		const r = ability().session(req.params.uuid);
		return r ?? reply.code(404).send({ error: 'No such session' });
	});

	// Sky Mall and mining events (app 1.21.0, mod 3.6.0+)
	const events = () => new Events(db, analytics);
	server.get('/api/events', async (req: Q) => events().overview(filterFrom(req.query)));
	server.get('/api/events/sessions/:uuid', async (req: FastifyRequest<{ Params: { uuid: string } }>, reply) => {
		const r = events().session(req.params.uuid);
		return r ?? reply.code(404).send({ error: 'No such session' });
	});

	// Mining heatmap of your routes (app 1.18.0, mod 2.24.0+)
	const heatmap = () => new Heatmap(db, analytics);
	server.get('/api/heatmap/zones', async (req: Q) => heatmap().zones(filterFrom(req.query)));
	server.get('/api/heatmap/sessions/:uuid', async (req: FastifyRequest<{ Params: { uuid: string } }>, reply) => {
		const r = heatmap().session(req.params.uuid);
		return r ?? reply.code(404).send({ error: 'No such session' });
	});

	// Mining Fiesta Profit Analyzer
	const fiestaSettings = () => {
		const s = settings();
		return { enabled: s.fiestaEnabled, flaskPrice: s.flaskPrice, flaskHours: s.flaskHours };
	};
	server.get('/api/fiesta', async (req: Q) =>
		new Fiesta(db).overview(
			{
				from: num(req.query.from),
				to: num(req.query.to),
				source: req.query.source || undefined,
				profile: req.query.profile || undefined,
				legacyProfile: analytics.profileDirectory().legacyId,
				material: req.query.material || undefined,
				flask: req.query.flask === 'with' || req.query.flask === 'without' ? req.query.flask : undefined,
				confidence: ['HIGH', 'MEDIUM', 'LOW', 'INSUFFICIENT'].includes(req.query.confidence) ? (req.query.confidence as FiestaConfidence) : undefined,
			},
			fiestaSettings(),
		),
	);
	server.get('/api/fiesta/sessions/:uuid', async (req: FastifyRequest<{ Params: { uuid: string } }>, reply) => {
		const r = new Fiesta(db).session(req.params.uuid, fiestaSettings());
		return r ?? reply.code(404).send({ error: 'No such session' });
	});
	// Upgrade what-if calculator (app 1.14.0). Read-only: nothing is saved and nothing is fetched from outside.
	const upgradeMethod = (m: unknown) => (m === 'Gemstones' || m === 'gems' ? 'Gemstones' : 'Coal');
	const priceDirs = () => sources().map((s) => upgrade.modDataDir(s.sessionsDir));
	const baselineProfile = (q: Record<string, unknown>) => {
		const id = typeof q.profile === 'string' && q.profile ? q.profile : null;
		return id ? { id, legacy: id === analytics.profileDirectory().legacyId } : undefined;
	};
	const withTyped = (b: upgrade.Baseline, q: Record<string, string>) => {
		const f = num(q.baseFortune), sp = num(q.baseSpeed), p = num(q.basePristine);
		return {
			...b,
			...(f !== undefined ? { fortune: f, fortuneSource: 'typed' } : {}),
			...(sp !== undefined ? { speed: sp, speedSource: 'typed' } : {}),
			...(p !== undefined ? { pristine: p, pristineSource: 'typed' } : {}),
		};
	};
	// Missing accessories (app 1.19.0): the mod's own catalog, bag and Auction House files only.
	server.get('/api/accessories', async (req: Q) => {
		const q = req.query as Record<string, string>;
		// app 1.29.0: target / typedMp from the page's MP target box; left out = what the mod saved for the profile
		const n = (v: unknown) => (typeof v === 'string' && /^\d{1,9}$/.test(v) ? Number(v) : null);
		return accessories.report(priceDirs(), typeof q.profile === 'string' ? q.profile : '', accessories.optionsFrom(q), n(q.target), n(q.typedMp),
			accessories.planQueryFrom(q));
	});
	// Forge profit ledger (app 1.26.0): the mod's own forge-ledger.json, priced by the mod when each forge started and was collected.
	server.get('/api/forge', async (req: Q) => {
		const q = req.query as Record<string, string>;
		return forge.report(priceDirs(), typeof q.profile === 'string' ? q.profile : '');
	});
	// Progression guide (app 1.34.0): the mod's own progression.json, already matched by the mod.
	server.get('/api/progression', async () => progression.report(priceDirs()));
	// Break ticks (app 1.20.0): the mod's own break-ticks.json, with optional typed numbers.
	server.get('/api/breakticks', async (req: Q) => {
		const q = req.query as Record<string, string>;
		return breakTicks.report(priceDirs(), typeof q.profile === 'string' ? q.profile : '', breakTicks.typedFrom(q));
	});
	// Upcoming events (app 1.22.0): the SkyBlock clock plus the mod's own event-calendar.json.
	server.get('/api/calendar', async () => calendar.report(priceDirs()));
	// Mayor predictions (app 1.32.0): wiki archive + the mod's election files. Nothing fetched.
	server.get('/api/mayors', async () => mayors.report(priceDirs()));
	// Sell timing (app 1.15.0): the mod's own Bazaar price history, read from its files only.
	server.get('/api/prices/history', async () => loadPriceHistory(priceDirs()));
	server.get('/api/upgrade/baseline', async (req: Q) => {
		const b = withTyped(upgrade.loadBaseline(db, upgradeMethod(req.query.method), req.query.source || undefined, baselineProfile(req.query)), req.query as Record<string, string>);
		const quick = (c: Partial<upgrade.Candidate>) => upgrade.evaluate(b, { fortune: 0, speed: 0, pristine: 0, cost: 0, ...c }).gainPerHour;
		const lines = b.speed !== null ? upgrade.blockLines(b.blockMix, b.speed) : [];
		const first = lines[0];
		return {
			baseline: b,
			blockLines: lines,
			perTenFortune: b.fortune !== null && b.sessions > 0 ? quick({ fortune: 10 }) : null,
			perPristine: b.pristine !== null && b.gemCoinShare > 0 ? quick({ pristine: 1 }) : null,
			nextStep: first && first.nextSpeed !== null && b.speed !== null ? { block: first.name, speed: first.nextSpeed, gain: quick({ speed: Math.ceil(first.nextSpeed - b.speed) }) } : null,
			prices: upgrade.priceFiles(priceDirs()),
			strengthSource: upgrade.STRENGTH_SOURCE,
			methodVersion: upgrade.METHOD_VERSION,
		};
	});
	server.get('/api/upgrade/check', async (req: Q, reply) => {
		const q = req.query as Record<string, string>;
		const b = withTyped(upgrade.loadBaseline(db, upgradeMethod(q.method), q.source || undefined, baselineProfile(q)), q);
		if (b.sessions === 0) return reply.code(400).send({ error: `No saved ${b.method} sessions of a minute or more yet.` });
		let cost = num(q.cost) ?? 0, costSource = cost > 0 ? 'typed' : '';
		if (q.item && q.item.trim()) {
			const p = upgrade.priceItem(priceDirs(), q.item, Math.max(1, Math.floor(num(q.count) ?? 1)));
			if ('error' in p) return reply.code(400).send({ error: p.error });
			cost = p.cost;
			costSource = p.source;
		}
		const c = { fortune: num(q.fortune) ?? 0, speed: num(q.speed) ?? 0, pristine: num(q.pristine) ?? 0, cost };
		if (!c.fortune && !c.speed && !c.pristine) return reply.code(400).send({ error: 'Give at least one stat change: fortune, speed or pristine.' });
		return { baseline: b, candidate: c, costSource, result: upgrade.evaluate(b, c) };
	});
	const collectionsDir = () => data.collectionsSessionsDir(sources());
	const modGoals = (sc: data.ProfileScope) => data.readModGoals(data.modGoalsSessionsDir(sources()), sc.fileProfile, sc.legacyId);
	/**
	 * App 1.28.0 (idea A11): website goals and goals set in game in one list, soonest first. In-game
	 * collection goals use the website's maths; lifetime goals the PCs' lifetime counters; skill goals
	 * the mod's Skills menu readings. Per-session and Coleweight goals have no time here (shown in game).
	 */
	const allGoals = (site: any[], mod: any[], sc: data.ProfileScope, now: number) => {
		const out: any[] = site.map((g) => ({ ...g, source: 'site' }));
		const configDirs = sources().map((s) => path.dirname(s.sessionsDir));
		const skillPts = mod.some((g) => g.scope === 'skill') ? goalsAll.readSkillPoints(configDirs, sc.fileProfile) : {};
		const lifetime = mod.some((g) => g.scope === 'lifetime') ? data.readLifetimeFiles(sources(), sc.id, sc.legacyId) : null;
		const pf = sc.id ? { profile: sc.id } : {};
		const everything = analytics.sessions(pf);
		const perDay = data.hoursPerDay(everything, now);
		mod.forEach((g, i) => {
			const base = { source: 'game', modIndex: i, pinned: g.pinned, id: null, label: null, target: g.target, materialLabel: g.label };
			if (g.scope === 'collection') {
				const [row] = data.listGoals(null, analytics, collectionsDir(), 'mine', now, sc, [{ id: null, kind: 'collection', material: g.what.slice(11), target: g.target, since: null, label: null }]);
				out.push({ ...row, ...base, materialLabel: row.materialLabel });
			} else if (g.scope === 'skill') {
				const skill = g.what.slice(6);
				out.push({ ...base, ...goalsAll.skillGoal(skill, g.target, skillPts[skill], now) });
			} else if (g.scope === 'lifetime' && lifetime && lifetime.found) {
				const coinsGoal = g.what === 'COINS';
				const current = coinsGoal ? (lifetime as any).coins ?? 0 : ((lifetime as any).units ?? []).find((u: any) => u.material === g.what)?.units ?? 0;
				const rate = data.methodRate(everything, coinsGoal ? null : methodOfMaterial(g.what), (s) => (coinsGoal ? s.coins : s.materials[g.what]?.units ?? 0));
				const remaining = Math.max(0, g.target - current);
				const hoursToGo = remaining === 0 ? 0 : rate && rate.perHour > 0 ? remaining / rate.perHour : null;
				out.push({ ...base, kind: coinsGoal ? 'coins' : 'units', material: g.what, current, progress: Math.min(1, current / g.target), reached: current >= g.target,
					hoursToGo, etaDate: hoursToGo && perDay > 0 ? now + (hoursToGo / perDay) * 86_400_000 : null, rate, hoursPerDay: perDay, lifetimeCounter: true });
			} else {
				out.push({ ...base, kind: g.scope, material: g.what, current: null, progress: 0, reached: !!g.reached, hoursToGo: null, etaDate: null, gameOnly: true });
			}
		});
		return goalsAll.soonestFirst(out);
	};
	server.get('/api/goals', async (req: Q) => {
		const sc = scope(req.query);
		// Mod 3.16.0: collection goals set in game show their progress here too.
		const mg = modGoals(sc);
		const status = mg.some((g: any) => g.scope === 'collection') ? data.collectionStatus(collectionsDir(), analytics, 'mine', sc) : [];
		const withProgress = mg.map((g: any) => {
			if (g.scope !== 'collection') return g;
			const c = status.find((x) => x.id === g.what.slice(11));
			return { ...g, current: c?.current ?? null, approx: !!c?.approx };
		});
		const now = Date.now();
		const goals = data.listGoals(db, analytics, collectionsDir(), 'mine', now, sc);
		return { goals, all: allGoals(goals, mg, sc, now), collections: data.COLLECTIONS, modGoals: withProgress, goalsProfile: sc.fileProfile };
	});
	server.post('/api/goals', async (req: FastifyRequest<{ Body: data.GoalInput }>, reply) => {
		const g = req.body ?? ({} as data.GoalInput);
		const err = data.validateGoal(g);
		if (err) return reply.code(400).send({ error: err });
		db.prepare('INSERT INTO goals (kind, material, target, since, label, created_at) VALUES (?, ?, ?, ?, ?, ?)').run(
			g.kind, g.kind === 'units' || g.kind === 'collection' ? g.material! : null, Number(g.target), g.kind === 'collection' ? null : g.since ?? null, g.label ? String(g.label).slice(0, 80) : null, Date.now(),
		);
		return { goals: data.listGoals(db, analytics, collectionsDir(), 'mine', Date.now(), scope(req.query as Record<string, unknown>)) };
	});
	server.delete('/api/goals/:id', async (req: FastifyRequest<{ Params: { id: string } }>) => {
		db.prepare('DELETE FROM goals WHERE id = ?').run(Number(req.params.id));
		return { goals: data.listGoals(db, analytics, collectionsDir(), 'mine', Date.now(), scope(req.query as Record<string, unknown>)) };
	});

	// Session recap and weekly report (app 1.12.0): the website's goals plus the mod's own goals.
	const reportGoals = (q: Record<string, unknown> = {}): report.GoalLike[] => {
		const sc = scope(q);
		let site: report.GoalLike[] = [];
		try {
			site = data.listGoals(db, analytics, collectionsDir(), 'mine', Date.now(), sc) as report.GoalLike[];
		} catch {
			site = [];
		}
		return [...site, ...report.modGoalsAsGoals(modGoals(sc), data.COLLECTIONS)];
	};
	server.get('/api/sessions/:uuid/recap', async (req: FastifyRequest<{ Params: { uuid: string } }>, reply) => {
		// The recap shows the goals of the session's own profile (app 1.16.0).
		const row = db.prepare('SELECT profile_id FROM sessions WHERE uuid = ?').get(req.params.uuid) as { profile_id: string | null } | undefined;
		const r = report.sessionRecap(db, analytics, req.params.uuid, reportGoals({ profile: row?.profile_id ?? analytics.profileDirectory().legacyId }), data.COLLECTIONS);
		return r ?? reply.code(404).send({ error: 'No such session' });
	});
	server.get('/api/skills', async (req: Q) => {
		const w = String((req.query as any).window ?? 'week') as skills.Window;
		return skills.compareSkills(analytics, filterFrom(req.query), skills.WINDOWS.includes(w) ? w : 'week');
	});
	server.get('/api/weekly', async (req: Q) => report.weeklyReport(db, analytics, filterFrom(req.query), reportGoals(req.query), data.COLLECTIONS, num(req.query.week) ?? Date.now()));
	server.get('/api/collections', async (req: Q) => {
		const sc = scope(req.query);
		return { collections: data.collectionStatus(collectionsDir(), analytics, 'mine', sc), file: data.collectionsFile(collectionsDir()), profile: sc.fileProfile };
	});
	server.get('/api/lifetime-file', async (req: Q) => {
		const sc = scope(req.query);
		return { ...data.readLifetimeFiles(sources(), sc.id, sc.legacyId), profile: sc.id };
	});

	server.get('/api/settings', async (req) => ({
		settings: settings(),
		defaultSessionsDir: cfg.sessionsDir,
		sources: sources(),
		server: { network: cfg.network, port: cfg.port, admin: isAdmin(req), service: asService },
	}));
	server.put('/api/settings', async (req: FastifyRequest<{ Body: Partial<data.Settings> }>, reply) => {
		if (!isAdmin(req) && Object.keys(req.body ?? {}).some((k) => !REMOTE_SETTING_KEYS.has(k))) {
			return reply.code(403).send({ error: 'Folders and import settings can only be changed on the server PC itself' });
		}
		const before = settings();
		const errors = data.writeSettings(db, req.body ?? {});
		if (errors.length) return reply.code(400).send({ error: errors.join('; ') });
		const after = settings();
		if (before.sessionsDir !== after.sessionsDir || JSON.stringify(before.sources) !== JSON.stringify(after.sources) || before.autoImport !== after.autoImport || before.refreshSeconds !== after.refreshSeconds) {
			wire();
			if (after.autoImport) void importer.scan('settings');
		}
		return { settings: after };
	});

	server.get('/api/backups', async () => ({ backups: data.listBackups(cfg.dataDir), folder: data.backupDir(cfg.dataDir) }));
	server.post('/api/backups', async () => ({ file: data.backupDatabase(db, cfg.dataDir) }));

	/** Replaces the database with a backup. A safety backup of the current database is taken first. */
	server.post('/api/restore', async (req: FastifyRequest<{ Body: { name: string; confirm: string } }>, reply) => {
		if (req.body?.confirm !== 'RESTORE') return reply.code(400).send({ error: 'Restoring needs confirmation' });
		const src = data.resolveBackup(cfg.dataDir, String(req.body?.name ?? ''));
		if (!src) return reply.code(404).send({ error: 'No such backup' });
		const safety = data.backupDatabase(db, cfg.dataDir, 'before-restore');
		importer.stopAuto();
		await importer.idle();
		db.close();
		for (const ext of ['-wal', '-shm']) fs.rmSync(dbFile + ext, { force: true });
		fs.copyFileSync(src, dbFile);
		db = openDatabase(dbFile);
		analytics = new Analytics(db);
		analytics.profiles = () => readProfiles(sources());
		analytics.fineIds = () => readFineIds(sources().map((s) => s.sessionsDir));
		analytics.oddOn = () => readOddSwitch(sources().map((s) => s.gameDir));
		importer = new Importer(db, sources, log);
		wire();
		log('info', `Restored database from ${path.basename(src)} (previous database saved as ${path.basename(safety)})`);
		return { restored: path.basename(src), safetyBackup: path.basename(safety) };
	});

	/** Empties the analytics tables and imports every session file again. Settings and goals are kept. */
	server.post('/api/rebuild', async (req: FastifyRequest<{ Body: { confirm: string } }>, reply) => {
		if (req.body?.confirm !== 'REBUILD') return reply.code(400).send({ error: 'Rebuilding needs confirmation' });
		const safety = data.backupDatabase(db, cfg.dataDir, 'before-rebuild');
		await importer.idle();
		transaction(db, () => {
			db.exec('DELETE FROM session_bursts; DELETE FROM session_activity; DELETE FROM session_efficiency; DELETE FROM session_materials; DELETE FROM session_areas; DELETE FROM sessions; DELETE FROM import_files;');
		});
		analytics.invalidate();
		const scan = await importer.scan('rebuild');
		analytics.invalidate();
		return { scan, safetyBackup: path.basename(safety) };
	});

	server.get('/api/export/sessions.json', async (_req, reply) => {
		reply.header('Content-Disposition', 'attachment; filename="mining-sessions.json"');
		return reply.type('application/json').send(data.exportSessionsJson(db));
	});
	server.get('/api/export/analytics.csv', async (_req, reply) => {
		reply.header('Content-Disposition', 'attachment; filename="mining-analytics.csv"');
		return reply.type('text/csv; charset=utf-8').send(data.exportAnalyticsCsv(analytics));
	});
	server.post('/api/export/save', async () => ({
		sessions: data.writeExport(cfg.dataDir, 'sessions-{stamp}.json', data.exportSessionsJson(db)),
		analytics: data.writeExport(cfg.dataDir, 'analytics-{stamp}.csv', data.exportAnalyticsCsv(analytics)),
	}));

	server.post('/api/shutdown', async (_req, reply) => {
		if (asService) return reply.code(409).send({ error: 'Mining Analytics runs as a Windows service here. Stop it with "Server mode - uninstall service.bat" or in Services.' });
		setTimeout(() => opts.onShutdown?.(), 200);
		return { ok: true };
	});

	// The built website. Unknown paths that are not API calls get index.html (client-side routing).
	if (cfg.webDir) {
		const root = path.resolve(cfg.webDir);
		server.get('/*', async (req, reply) => {
			const urlPath = decodeURIComponent(req.url.split('?')[0]);
			let file = path.resolve(root, '.' + urlPath);
			if (!file.startsWith(root) || urlPath.startsWith('/api/')) return reply.code(404).send({ error: 'Not found' });
			if (!fs.existsSync(file) || fs.statSync(file).isDirectory()) file = path.join(root, 'index.html');
			const ext = path.extname(file);
			reply.header('Cache-Control', ext === '.html' ? 'no-cache' : 'public, max-age=31536000, immutable');
			return reply.type(MIME[ext] ?? 'application/octet-stream').send(fs.createReadStream(file));
		});
	}

	return {
		server,
		get db() {
			return db;
		},
		get importer() {
			return importer;
		},
		get analytics() {
			return analytics;
		},
		close: async () => {
			importer.stopAuto();
			await importer.idle();
			await server.close();
			db.close();
		},
	} as App;
}
