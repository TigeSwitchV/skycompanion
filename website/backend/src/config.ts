import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

/** Startup configuration. Paths live here only; nothing else in the code hardcodes a location. */
export interface AppConfig {
	/** Folder holding the app's own data (database, backups, exports, logs, config.json). */
	dataDir: string;
	/** Default folder the mod writes session files to. Can be changed in Settings (stored in the database). */
	sessionsDir: string;
	host: string;
	port: number;
	/**
	 * Server mode (app 1.11.0): listen on the network so other devices (LAN, Tailscale) can view the
	 * site. Off by default; only `"network": true` in data/config.json or MINING_ANALYTICS_NETWORK=1 turns it on.
	 */
	network: boolean;
	/** Extra host names allowed in server mode besides IP addresses, machine names, localhost and *.ts.net. */
	allowedHosts: string[];
	/** Folder with the built website, or null to serve no website (tests). */
	webDir: string | null;
}

/** Prism instance folders checked for the mod's sessions, in order. "26.2" is Tige's current instance. */
const PRISM_INSTANCES = ['26.2', 'TEST'];

/**
 * The mod's session folder in Tige's Prism "26.2" instance. Falls back to the older "TEST" instance or the
 * vanilla launcher's game folder only when the 26.2 folder doesn't exist and the fallback does.
 */
export function defaultSessionsDir(): string {
	const appData = process.env.APPDATA ?? path.join(os.homedir(), 'AppData', 'Roaming');
	const sessions = (game: string) => path.join(game, 'config', 'coaltracker', 'sessions');
	const candidates = [
		...PRISM_INSTANCES.map((i) => sessions(path.join(appData, 'PrismLauncher', 'instances', i, 'minecraft'))),
		sessions(path.join(appData, '.minecraft')),
	];
	return candidates.find((c) => fs.existsSync(c)) ?? candidates[0];
}

/** True for a saved session folder that is just an old built-in default (the TEST instance), not a user's choice. */
export function isOldDefaultSessionsDir(dir: string): boolean {
	return /[\\/]PrismLauncher[\\/]instances[\\/]TEST[\\/]minecraft[\\/]config[\\/]coaltracker[\\/]sessions[\\/]?$/i.test(dir);
}

/**
 * Reads `config.json` from the data folder if present. The host is never taken from the file: it is
 * 127.0.0.1, or 0.0.0.0 when server mode (`network`) is switched on deliberately.
 */
export function loadConfig(baseDir: string): AppConfig {
	const dataDir = path.join(baseDir, 'data');
	fs.mkdirSync(dataDir, { recursive: true });
	let file: Partial<AppConfig> = {};
	const cfgPath = path.join(dataDir, 'config.json');
	try {
		if (fs.existsSync(cfgPath)) file = JSON.parse(fs.readFileSync(cfgPath, 'utf8'));
	} catch {
		// A broken config.json falls back to defaults; the log says so at startup.
		file = {};
	}
	const port = Number(process.env.MINING_ANALYTICS_PORT ?? file.port ?? 3000);
	const network = process.env.MINING_ANALYTICS_NETWORK ? process.env.MINING_ANALYTICS_NETWORK === '1' : (file as any).network === true;
	const allowedHosts = Array.isArray((file as any).allowedHosts) ? ((file as any).allowedHosts as unknown[]).filter((h): h is string => typeof h === 'string').map((h) => h.toLowerCase()) : [];
	return {
		dataDir,
		sessionsDir: file.sessionsDir ?? defaultSessionsDir(),
		host: network ? '0.0.0.0' : '127.0.0.1',
		network,
		allowedHosts,
		port: Number.isInteger(port) && port > 0 && port < 65536 ? port : 3000,
		webDir: fs.existsSync(path.join(baseDir, 'web')) ? path.join(baseDir, 'web') : null,
	};
}
