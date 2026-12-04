import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { buildApp, APP_VERSION } from './app.js';
import { loadConfig } from './config.js';

/**
 * Entry point. Runs from the app folder (the folder holding server.mjs, web/ and data/).
 * Listens on 127.0.0.1 only. Writes a log to data/logs/server.log.
 */
const baseDir = process.env.MINING_ANALYTICS_HOME ?? path.dirname(fileURLToPath(import.meta.url));
const cfg = loadConfig(baseDir);
const logDir = path.join(cfg.dataDir, 'logs');
fs.mkdirSync(logDir, { recursive: true });
const logFile = path.join(logDir, 'server.log');
try {
	if (fs.existsSync(logFile) && fs.statSync(logFile).size > 2 * 1024 * 1024) fs.renameSync(logFile, logFile + '.old');
} catch {
	// keep logging to the existing file
}

function log(level: 'info' | 'warn' | 'error', msg: string) {
	const line = `${new Date().toISOString()} ${level.toUpperCase()} ${msg}`;
	(level === 'error' ? console.error : console.log)(line);
	try {
		fs.appendFileSync(logFile, line + '\n');
	} catch {
		// logging must never stop the app
	}
}

async function main() {
	log('info', `Mining Analytics ${APP_VERSION} starting (Node ${process.version})`);
	let app: Awaited<ReturnType<typeof buildApp>>;
	const shutdown = async (why: string) => {
		log('info', `Shutting down (${why})`);
		try {
			await app?.close();
		} catch (e) {
			log('error', 'Error while closing: ' + (e as Error).message);
		}
		process.exit(0);
	};
	try {
		app = await buildApp(cfg, { log, onShutdown: () => void shutdown('stop button') });
	} catch (e) {
		log('error', 'Could not open the database: ' + (e as Error).message);
		process.exit(2);
	}
	try {
		await app.server.listen({ host: cfg.host, port: cfg.port });
	} catch (e) {
		const code = (e as NodeJS.ErrnoException).code;
		log('error', code === 'EADDRINUSE' ? `Port ${cfg.port} is already in use. Is Mining Analytics already running?` : 'Could not start: ' + (e as Error).message);
		process.exit(3);
	}
	log('info', `Session folder: ${(await app.importer.status(true)).sessionsDir}`);
	log('info', `Ready at http://${cfg.host}:${cfg.port}${cfg.network ? ' (server mode: other devices on the network can view it)' : ''}`);
	for (const s of (await app.importer.status(true)).sources) log('info', `Source ${s.label}: ${s.sessionsDir}${s.folderExists ? '' : ' (not found yet)'}`);
	if (!cfg.webDir) log('warn', 'No web folder found next to server.mjs; only the API is available');
	void app.importer.scan('startup').then((r) => {
		if (r.error) log('warn', r.error);
		else log('info', `Startup import: ${r.imported} new, ${r.updated} updated, ${r.failed} failed, ${r.scanned} files`);
	});
	process.on('SIGINT', () => void shutdown('Ctrl+C'));
	process.on('SIGTERM', () => void shutdown('terminate'));
	process.on('SIGBREAK', () => void shutdown('window closed'));
	process.on('SIGHUP', () => void shutdown('window closed'));
}

void main();
