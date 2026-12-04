// Assembles the finished app: dist/MiningAnalytics/{server.mjs, web/, *.bat, README.txt}.
import fs from 'node:fs';
import path from 'node:path';
const root = path.dirname(path.dirname(new URL(import.meta.url).pathname));
const out = path.join(root, 'dist', 'MiningAnalytics');
fs.rmSync(out, { recursive: true, force: true });
fs.mkdirSync(out, { recursive: true });
fs.copyFileSync(path.join(root, 'backend', 'dist', 'server.mjs'), path.join(out, 'server.mjs'));
fs.cpSync(path.join(root, 'web', 'dist'), path.join(out, 'web'), { recursive: true });
for (const f of fs.readdirSync(path.join(root, 'launcher'))) {
	const src = path.join(root, 'launcher', f);
	const text = fs.readFileSync(src, 'utf8');
	// Windows batch files need CRLF line endings.
	fs.writeFileSync(path.join(out, f), f.endsWith('.bat') || f.endsWith('.txt') ? text.replace(/\r?\n/g, '\r\n') : text);
}
console.log('Packaged to', out);
