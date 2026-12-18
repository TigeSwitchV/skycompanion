// Next Minecraft version canary (idea MV1). Test-builds SkyCompanion on a newer Minecraft than the
// one in gradle.properties and lists what breaks, so the move off 26.2 has a to-do list before it
// starts. It never blocks a merge: the workflow job always ends green and only warns when a PR adds
// errors that main doesn't have. Nothing here changes the mod, its version or a release.
//
//   node .github/scripts/mc-canary.mjs resolve <target>     target is a version ("26.3") or "newest"
//   node .github/scripts/mc-canary.mjs report --head head.log [--base base.log] ...  (see main below)
//   node .github/scripts/mc-canary.mjs --self-test
//
// Reads only: meta.fabricmc.net and maven.fabricmc.net (public, keyless) for version numbers, the
// compiler logs, the Mixin sources and the Minecraft jars (through javap). Writes the job summary.
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';

const MOD_SRC = 'src/main/java/dev/tige/coaltracker/';
const MIXIN_CONFIGS = ['src/main/resources/coaltracker.mixins.json'];
/** Build and config files that name the Minecraft version; the move has to change each of them. */
const VERSION_FILES = ['gradle.properties', 'build.gradle', 'loader/build.gradle', 'settings.gradle',
	'src/main/resources/fabric.mod.json', 'loader/src/main/resources/fabric.mod.json',
	'.github/workflows/release.yml', '.github/workflows/pr-checks.yml'];

// ---------------------------------------------------------------------------------------------
// Versions

export function parseProps(text) {
	const out = {};
	for (const line of (text || '').split(/\r?\n/)) {
		const m = /^\s*([A-Za-z0-9_.]+)\s*=\s*(.*?)\s*$/.exec(line);
		if (m) out[m[1]] = m[2];
	}
	return out;
}

/** Numbers-only compare of dotted versions ("0.169.4" vs "0.169.10"); anything after "-" or "+" is ignored. */
export function compareNums(a, b) {
	const n = (v) => String(v).split(/[-+]/)[0].split('.').map((x) => parseInt(x, 10) || 0);
	const x = n(a);
	const y = n(b);
	for (let i = 0; i < Math.max(x.length, y.length); i++) {
		const d = (x[i] || 0) - (y[i] || 0);
		if (d) return d < 0 ? -1 : 1;
	}
	return 0;
}

export function mavenVersions(xml) {
	return [...String(xml).matchAll(/<version>([^<]+)<\/version>/g)].map((m) => m[1].trim());
}

/** Newest Fabric API build for one Minecraft version ("0.169.5+26.4.1"), or null when there is none yet. */
export function pickFabricApi(versions, minecraft) {
	const mine = versions.filter((v) => v.endsWith(`+${minecraft}`) && !/-/.test(v.split('+')[0]));
	mine.sort((a, b) => compareNums(a, b));
	return mine.length ? mine[mine.length - 1] : null;
}

/**
 * Loom to build with: the newest release in the same major.minor line as the project's (1.19.4 ->
 * 1.19.7). A newer line can need a newer Gradle than the wrapper's, so that move is left to the port.
 */
export function pickLoom(versions, current) {
	const line = String(current).split('.').slice(0, 2).join('.');
	const same = versions.filter((v) => /^\d+\.\d+\.\d+$/.test(v) && v.startsWith(`${line}.`));
	same.sort(compareNums);
	const all = versions.filter((v) => /^\d+\.\d+\.\d+$/.test(v)).sort(compareNums);
	return {
		loom: same.length && compareNums(same[same.length - 1], current) > 0 ? same[same.length - 1] : current,
		newestLoom: all.length ? all[all.length - 1] : current,
	};
}

/** Newest stable Minecraft release Fabric knows about, from meta.fabricmc.net/v2/versions/game. */
export function pickNewestGame(gameVersions) {
	const stable = (gameVersions || []).find((g) => g.stable);
	return stable ? stable.version : null;
}

async function getText(url) {
	const res = await fetch(url, { headers: { 'User-Agent': 'skycompanion-ci-canary' } });
	if (!res.ok) throw new Error(`${url}: HTTP ${res.status}`);
	return res.text();
}

async function resolve(target) {
	const props = parseProps(fs.readFileSync('gradle.properties', 'utf8'));
	const out = { target, current: props.minecraft_version, ok: 'true', reason: '' };
	try {
		out.minecraft = target === 'newest'
			? pickNewestGame(JSON.parse(await getText('https://meta.fabricmc.net/v2/versions/game')))
			: target;
		if (!out.minecraft) throw new Error('Fabric lists no stable Minecraft release');
		const api = pickFabricApi(mavenVersions(await getText('https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml')), out.minecraft);
		const loom = pickLoom(mavenVersions(await getText('https://maven.fabricmc.net/net/fabricmc/fabric-loom/maven-metadata.xml')), props.loom_version);
		out.fabric_api = api || '';
		out.loom = loom.loom;
		out.newest_loom = loom.newestLoom;
		if (out.minecraft === props.minecraft_version) {
			out.ok = 'false';
			out.reason = `The newest Minecraft Fabric supports is ${out.minecraft}, the version the mod already uses: nothing to test.`;
		} else if (!api) {
			out.ok = 'false';
			out.reason = `Fabric API for Minecraft ${out.minecraft} isn't out yet.`;
		}
	} catch (e) {
		out.ok = 'false';
		out.reason = `Couldn't read Fabric's version lists (${e.message}).`;
	}
	const lines = Object.entries(out).map(([k, v]) => `${k}=${String(v ?? '').replace(/\r?\n/g, ' ')}`);
	if (process.env.GITHUB_OUTPUT) fs.appendFileSync(process.env.GITHUB_OUTPUT, lines.join('\n') + '\n');
	console.log(lines.join('\n'));
}

// ---------------------------------------------------------------------------------------------
// Compiler log

/** "src/main/java/..." or "loader/src/main/java/..." from an absolute path, so two checkouts compare. */
export function repoPath(p) {
	const m = /(?:^|\/)((?:loader\/)?src\/[^/]+\/java\/.+)$/.exec(String(p).replace(/\\/g, '/'));
	return m ? m[1] : String(p);
}

export function shortPath(p) {
	return p.startsWith(MOD_SRC) ? p.slice(MOD_SRC.length) : p;
}

/**
 * javac errors from a Gradle log. Gradle prints the compiler output once and then again, indented,
 * under "What went wrong"; only the first (unindented) copy is read, and exact repeats are dropped.
 */
export function parseJavacLog(text) {
	const out = [];
	const seen = new Set();
	let cur = null;
	const flush = () => {
		if (!cur) return;
		const key = cur.raw.join('\n');
		if (!seen.has(key)) {
			seen.add(key);
			out.push(finish(cur));
		}
		cur = null;
	};
	for (const line of String(text).split(/\r?\n/)) {
		const m = /^(\S.*?\.java):(\d+): error: (.*)$/.exec(line);
		if (m) {
			flush();
			cur = { file: m[1], line: Number(m[2]), message: m[3], raw: [line] };
			continue;
		}
		if (!cur) continue;
		if (line.trim() === '' || /^\S.*\.java:\d+: warning:/.test(line) || /^\d+ (errors?|warnings?)$/.test(line)
			|| /^(FAILURE|\* What went wrong|> |Note: |warning: |BUILD |Task )/.test(line)) {
			flush();
			continue;
		}
		cur.raw.push(line);
	}
	flush();
	return out;
}

function finish(e) {
	const detail = {};
	for (const l of e.raw.slice(1)) {
		const m = /^\s+(symbol|location|required|found|reason):\s+(.*)$/.exec(l);
		if (m) detail[m[1]] = m[2].replace(/\s+/g, ' ').trim();
	}
	const file = repoPath(e.file);
	return {
		file,
		line: e.line,
		message: e.message.replace(/;$/, ''),
		source: (e.raw[1] || '').trim(),
		symbol: detail.symbol || '',
		location: detail.location || '',
		text: [`${file}:${e.line}: error: ${e.message}`, ...e.raw.slice(1)].join('\n'),
	};
}

/** Same error on main and on the PR, even when lines moved: file, message, code and symbol. */
export function errorKey(e) {
	return [e.file, e.message, e.source, e.symbol, e.location].join('|');
}

/** What the error is about, so 8 "cannot find symbol: class DynamicTexture" count as one cause. */
export function cause(e) {
	if (e.message === 'cannot find symbol' && e.symbol) {
		const where = e.location.replace(/^(class|interface|enum|record|package|variable \w+ of type)\s+/, '').split('.').pop();
		// "variable RenderPipelines" looked up in the file's own class is a missing type, not a member.
		const own = path.basename(e.file, '.java');
		if (/^(method|variable)\s/.test(e.symbol) && where && where !== own && !where.startsWith(`${own}<`)) return `${e.symbol} on ${where}`;
		return e.symbol;
	}
	return e.message;
}

/** Errors the PR adds (on the PR, not on main) and how many main errors it no longer has. */
export function diffErrors(head, base) {
	const left = new Map();
	for (const e of base) left.set(errorKey(e), (left.get(errorKey(e)) || 0) + 1);
	const added = [];
	for (const e of head) {
		const k = errorKey(e);
		const n = left.get(k) || 0;
		if (n > 0) left.set(k, n - 1);
		else added.push(e);
	}
	let fixed = 0;
	for (const n of left.values()) fixed += n;
	return { added, fixed };
}

function countBy(items, fn) {
	const m = new Map();
	for (const i of items) m.set(fn(i), (m.get(fn(i)) || 0) + 1);
	return [...m.entries()].sort((a, b) => b[1] - a[1] || String(a[0]).localeCompare(String(b[0])));
}

// ---------------------------------------------------------------------------------------------
// Mixin targets. Every SkyCompanion Mixin uses require = 0, so a target that is gone doesn't stop
// the game: that hook quietly stops working. The compiler can't see that, so check names here.

export function parseMixinSource(src, pkg) {
	const imports = new Map();
	for (const m of src.matchAll(/^import\s+([\w.]+)\.(\w+)\s*;/gm)) imports.set(m[2], `${m[1]}.${m[2]}`);
	const fqn = (name) => (name.includes('.') ? name : imports.get(name) || `${pkg}.${name}`);
	const t = /@Mixin\(\s*(?:value\s*=\s*)?\{?\s*([\w.]+)\.class/.exec(src);
	const target = t ? fqn(t[1]) : null;
	const methods = new Set();
	for (const m of src.matchAll(/\bmethod\s*=\s*(\{[^}]*\}|"[^"]*")/g)) {
		for (const s of m[1].matchAll(/"([^"]*)"/g)) methods.add(s[1].split('(')[0]);
	}
	const shadows = [];
	const mods = '(?:(?:public|protected|private|static|final|abstract|native|synchronized|transient|volatile)\\s+)*';
	const shadowRe = new RegExp(`@Shadow(?:\\([^)]*\\))?\\s+(?:@[\\w.]+(?:\\([^)]*\\))?\\s+)*${mods}[\\w.$<>\\[\\]?, ]+?\\s+(\\w+)\\s*([(;=])`, 'g');
	for (const m of src.matchAll(shadowRe)) shadows.push({ name: m[1], kind: m[2] === '(' ? 'method' : 'field' });
	const invokes = [];
	for (const m of src.matchAll(/\btarget\s*=\s*"L([\w/$]+);([\w$<>]+)(\([^"]*)"/g)) {
		invokes.push({ owner: m[1].replace(/\//g, '.'), name: m[2], desc: m[3] });
	}
	return { target, methods: [...methods], shadows, invokes };
}

/** Members of a class from `javap -p -s` output: method names, "name+descriptor" pairs and fields. */
export function parseJavap(text) {
	const methods = new Set();
	const sigs = new Set();
	const fields = new Set();
	const lines = String(text).split(/\r?\n/);
	for (let i = 0; i < lines.length; i++) {
		const l = lines[i];
		if (!/^ {2}\S/.test(l) || /^ {2}static \{\};/.test(l)) continue;
		const desc = /^\s+descriptor:\s+(\S+)/.exec(lines[i + 1] || '');
		if (l.includes('(')) {
			const name = l.slice(0, l.indexOf('(')).trim().split(/\s+/).pop();
			const simple = name.includes('.') ? '<init>' : name;
			methods.add(simple);
			if (desc) sigs.add(simple + desc[1]);
		} else {
			fields.add(l.replace(/;\s*$/, '').trim().split(/\s+/).pop());
		}
	}
	return { methods, sigs, fields };
}

function javap(cls, classpath) {
	try {
		return execFileSync('javap', ['-p', '-s', '-cp', classpath, cls], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'], maxBuffer: 32 * 1024 * 1024 });
	} catch {
		return null;
	}
}

export function checkMixins(root, classpath, read = javap) {
	const rows = [];
	const cache = new Map();
	const members = (cls) => {
		if (!cache.has(cls)) {
			const t = read(cls, classpath);
			cache.set(cls, t == null ? null : parseJavap(t));
		}
		return cache.get(cls);
	};
	for (const cfgPath of MIXIN_CONFIGS) {
		const file = path.join(root, cfgPath);
		if (!fs.existsSync(file)) continue;
		const cfg = JSON.parse(fs.readFileSync(file, 'utf8'));
		const names = [...(cfg.mixins || []), ...(cfg.client || []), ...(cfg.server || [])];
		for (const name of names) {
			const src = path.join(root, 'src/main/java', ...cfg.package.split('.'), `${name.replace(/\./g, '/')}.java`);
			if (!fs.existsSync(src)) continue;
			const p = parseMixinSource(fs.readFileSync(src, 'utf8'), cfg.package);
			const simple = p.target ? p.target.split('.').pop() : '?';
			const m = p.target ? members(p.target) : null;
			if (!m) {
				rows.push({ mixin: name, what: p.target || '(no @Mixin target found)', kind: 'class', ok: false });
				continue;
			}
			rows.push({ mixin: name, what: p.target, kind: 'class', ok: true });
			for (const n of p.methods) rows.push({ mixin: name, what: `${simple}.${n}`, kind: 'method', ok: m.methods.has(n) });
			for (const s of p.shadows) {
				rows.push({ mixin: name, what: `${simple}.${s.name}`, kind: `@Shadow ${s.kind}`, ok: s.kind === 'field' ? m.fields.has(s.name) : m.methods.has(s.name) });
			}
			for (const c of p.invokes) {
				const o = members(c.owner);
				rows.push({ mixin: name, what: `${c.owner.split('.').pop()}.${c.name}${c.desc}`, kind: 'call it wraps', ok: !!o && o.sigs.has(c.name + c.desc) });
			}
		}
	}
	return rows;
}

// ---------------------------------------------------------------------------------------------
// Report

/** Build/config files that still name the current Minecraft version. */
export function versionMentions(root, current) {
	const re = new RegExp(`(^|[^\\d.])${current.replace(/\./g, '\\.')}(?![\\d])`);
	const hits = [];
	for (const f of VERSION_FILES) {
		const p = path.join(root, f);
		if (!fs.existsSync(p)) continue;
		const n = fs.readFileSync(p, 'utf8').split(/\r?\n/).filter((l) => re.test(l)).length;
		if (n) hits.push(`\`${f}\`${n > 1 ? ` (${n})` : ''}`);
	}
	return hits;
}

const esc = (s) => String(s).replace(/\|/g, '\\|').replace(/`/g, "'");

export function renderReport({ target, minecraft, fabricApi, loom, currentLoom, newestLoom, current, head, base, baseNote, mixins, mentions, setupFailed, headLog }) {
	const files = new Set(head.map((e) => e.file));
	const out = [`## Minecraft ${minecraft} canary`, ''];
	out.push(`Test build on Minecraft **${minecraft}**${target === 'newest' ? ' (the newest release Fabric supports)' : ''}`
		+ ` with Fabric API ${fabricApi} and Loom ${loom}. The mod itself stays on ${current}: this never blocks a merge and nothing here ships.`, '');
	if (setupFailed) {
		out.push(`**The build couldn't start on ${minecraft}** (Gradle or Loom setup failed before compiling).`
			+ ` That usually means the build tools need updating first (newest Loom is ${newestLoom}). Last lines of the log:`, '');
		out.push('```', ...String(headLog || '').split(/\r?\n/).filter((l) => l.trim() && !/^Picked up/.test(l)).slice(-25), '```', '');
		return out.join('\n');
	}
	if (!head.length) out.push(`**It compiles on ${minecraft}.** No compile errors in the mod or the loader.`, '');
	else out.push(`**${head.length} compile error${head.length === 1 ? '' : 's'} in ${files.size} file${files.size === 1 ? '' : 's'}.** This is the to-do list for the move.`, '');
	let diff = null;
	if (base) {
		diff = diffErrors(head, base);
		if (!diff.added.length && !diff.fixed) out.push(`Same as main (${base.length}).`, '');
		else {
			const parts = [];
			if (diff.added.length) parts.push(`adds **${diff.added.length}**`);
			if (diff.fixed) parts.push(`fixes ${diff.fixed}`);
			out.push(`Compared with main (${base.length}): this PR ${parts.join(' and ')}.`, '');
		}
	} else if (baseNote) out.push(baseNote, '');
	if (diff && diff.added.length) {
		out.push('### New in this PR', '', '| Where | Error |', '| --- | --- |');
		for (const e of diff.added.slice(0, 50)) out.push(`| \`${esc(shortPath(e.file))}:${e.line}\` | ${esc(cause(e))} |`);
		if (diff.added.length > 50) out.push(`| ... | ${diff.added.length - 50} more |`);
		out.push('');
	}
	if (mixins && mixins.length) {
		const bad = mixins.filter((r) => !r.ok);
		out.push('### Mixin targets', '', bad.length
			? `**${bad.length} Mixin target${bad.length === 1 ? ' is' : 's are'} gone on ${minecraft}.** The Mixins use require = 0, so the game still starts but that hook silently stops working.`
			: `Every Mixin target still exists on ${minecraft} (names and wrapped calls; where inside the method they sit is not checked).`, '');
		out.push('| Mixin | Target | Kind | Found |', '| --- | --- | --- | --- |');
		for (const r of mixins) out.push(`| ${esc(r.mixin)} | \`${esc(r.what)}\` | ${r.kind} | ${r.ok ? 'yes' : '**no**'} |`);
		out.push('');
	}
	if (head.length) {
		out.push('### Most common causes', '', '| Missing or changed | Errors |', '| --- | --- |');
		const causes = countBy(head, cause);
		for (const [c, n] of causes.slice(0, 25)) out.push(`| ${esc(c)} | ${n} |`);
		if (causes.length > 25) out.push(`| ${causes.length - 25} other causes | ${causes.slice(25).reduce((s, [, n]) => s + n, 0)} |`);
		out.push('', '### By file', '', '| File | Errors |', '| --- | --- |');
		for (const [f, n] of countBy(head, (e) => e.file)) out.push(`| \`${esc(shortPath(f))}\` | ${n} |`);
		out.push('');
	}
	out.push('### Build settings for the move', '');
	out.push(`- \`gradle.properties\`: minecraft_version ${minecraft}, fabric_api_version ${fabricApi}`
		+ (loom !== currentLoom ? `, loom_version ${loom} (now ${currentLoom}; the canary builds with the newest Loom in that line)` : ''));
	if (newestLoom && compareNums(newestLoom, loom) > 0) out.push(`- Newest Loom is ${newestLoom}; a new Loom line can need a newer Gradle wrapper.`);
	if (mentions && mentions.length) out.push(`- Files that name ${current}: ${mentions.join(', ')}. The loader picks the release jar named for the running game version.`);
	out.push('');
	if (head.length) {
		const shown = head.slice(0, 300);
		out.push(`<details><summary>Every error (${head.length})</summary>`, '', '```');
		for (const e of shown) out.push(e.text.replace(/```/g, "'''"));
		if (head.length > shown.length) out.push(`... ${head.length - shown.length} more in the job's artifact`);
		out.push('```', '', '</details>', '');
	}
	return out.join('\n');
}

/** GitHub annotations: one warning per new error (at most 10, GitHub's limit), on the PR's diff. */
export function annotations(minecraft, head, base) {
	if (!base) return [];
	const { added } = diffErrors(head, base);
	if (!added.length) return [];
	const out = [`::warning title=Minecraft ${minecraft} canary::This PR adds ${added.length} compile error${added.length === 1 ? '' : 's'} on Minecraft ${minecraft} that main doesn't have. Not blocking; see the canary's job summary.`];
	for (const e of added.slice(0, 9)) out.push(`::warning file=${e.file},line=${e.line},title=Breaks on Minecraft ${minecraft}::${cause(e).replace(/[\r\n%]/g, ' ')}`);
	return out;
}

function arg(name) {
	const i = process.argv.indexOf(`--${name}`);
	return i > 0 ? process.argv[i + 1] : undefined;
}

function report() {
	const root = arg('root') || '.';
	const props = parseProps(fs.readFileSync(path.join(root, 'gradle.properties'), 'utf8'));
	const readLog = (f) => (f && fs.existsSync(f) ? fs.readFileSync(f, 'utf8') : null);
	const headLog = readLog(arg('head')) || '';
	const baseLog = readLog(arg('base'));
	const head = parseJavacLog(headLog);
	const headExit = Number(arg('head-exit') || 0);
	// A failed build with no compiler errors means Gradle or Loom never got to compiling.
	const setupFailed = headExit !== 0 && head.length === 0;
	const baseErrors = baseLog != null ? parseJavacLog(baseLog) : null;
	const baseOk = baseErrors && !(Number(arg('base-exit') || 0) !== 0 && baseErrors.length === 0);
	let mixins = null;
	const cpFile = arg('classpath');
	if (!setupFailed && cpFile && fs.existsSync(cpFile)) mixins = checkMixins(root, fs.readFileSync(cpFile, 'utf8').trim());
	const minecraft = arg('minecraft');
	const md = renderReport({
		target: arg('target'), minecraft, fabricApi: arg('fabric-api'), loom: arg('loom'), currentLoom: props.loom_version,
		newestLoom: arg('newest-loom'), current: props.minecraft_version, head, base: baseOk ? baseErrors : null,
		baseNote: arg('base-note'), mixins, mentions: versionMentions(root, props.minecraft_version), setupFailed, headLog,
	});
	if (arg('out')) fs.writeFileSync(arg('out'), md);
	if (process.env.GITHUB_STEP_SUMMARY) fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, md + '\n');
	else console.log(md);
	for (const a of annotations(minecraft, head, baseOk ? baseErrors : null)) console.log(a);
	const gone = (mixins || []).filter((r) => !r.ok).length;
	if (gone) console.log(`::notice title=Minecraft ${minecraft} canary::${gone} Mixin target(s) are gone on ${minecraft}; see the job summary.`);
}

function skipped() {
	const md = [`## ${arg('title') || 'Minecraft canary'}`, '', arg('reason') || 'Skipped.', ''].join('\n');
	if (process.env.GITHUB_STEP_SUMMARY) fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, md + '\n');
	console.log(md);
}

// ---------------------------------------------------------------------------------------------

function selfTest() {
	const assert = (c, m) => { if (!c) { console.error('FAIL', m); process.exit(1); } };
	assert(compareNums('0.169.10', '0.169.9') === 1 && compareNums('1.19.7', '1.19.7') === 0, 'compareNums');
	const apis = ['0.169.4+26.3', '0.169.5+26.4.1', '0.169.3+26.4.1', '0.161.2+26.2', '0.170.0-beta.1+26.4.1', '0.169.4+26.4'];
	assert(pickFabricApi(apis, '26.4.1') === '0.169.5+26.4.1', 'fabric api for 26.4.1');
	assert(pickFabricApi(apis, '26.4') === '0.169.4+26.4', 'fabric api for 26.4 is not 26.4.1');
	assert(pickFabricApi(apis, '26.5') === null, 'no fabric api yet');
	const looms = ['1.19.4', '1.19.7', '1.19.10', '1.20.0-alpha.3', '1.20.2', '1.20-SNAPSHOT'];
	assert(pickLoom(looms, '1.19.4').loom === '1.19.10' && pickLoom(looms, '1.19.4').newestLoom === '1.20.2', 'loom line');
	assert(pickLoom(['1.19.4'], '1.19.4').loom === '1.19.4', 'loom stays');
	assert(pickNewestGame([{ version: '26.5-snapshot-1', stable: false }, { version: '26.4.1', stable: true }]) === '26.4.1', 'newest game');
	assert(repoPath('/home/runner/work/skycompanion/skycompanion/src/main/java/dev/tige/coaltracker/gui/Paint.java') === 'src/main/java/dev/tige/coaltracker/gui/Paint.java', 'repo path');
	assert(repoPath('/tmp/base/loader/src/main/java/dev/x/A.java') === 'loader/src/main/java/dev/x/A.java', 'loader path');

	const log = [
		'/w/a/src/main/java/dev/tige/coaltracker/gui/Paint.java:5: error: cannot find symbol',
		'import net.minecraft.client.renderer.texture.DynamicTexture;',
		'                                            ^',
		'  symbol:   class DynamicTexture',
		'  location: package net.minecraft.client.renderer.texture',
		'/w/a/src/main/java/dev/tige/coaltracker/gui/Paint.java:40: error: cannot find symbol',
		'\t\tDynamicTexture t = null;',
		'\t\t^',
		'  symbol:   class DynamicTexture',
		'  location: class Paint',
		'/w/a/src/main/java/dev/tige/coaltracker/gui/YouPages.java:236: error: cannot find symbol',
		'\t\tUtil.getPlatform().openUri(uri);',
		'\t\t                  ^',
		'  symbol:   method openUri(URI)',
		'  location: class OS',
		'/w/a/src/main/java/dev/tige/coaltracker/menus/SkyOptionsScreen.java:47: error: constructor OptionsScreen in class OptionsScreen cannot be applied to given types;',
		'\t\tsuper(lastScreen, options, inWorld);',
		'\t\t^',
		'  required: Screen,Options',
		'  found:    Screen,Options,boolean',
		'  reason: actual and formal argument lists differ in length',
		'Note: Some input files use or override a deprecated API.',
		'4 errors',
		'',
		'FAILURE: Build failed with an exception.',
		'* What went wrong:',
		"Execution failed for task ':compileJava'.",
		'> Compilation failed; see the compiler output below.',
		'  /w/a/src/main/java/dev/tige/coaltracker/gui/Paint.java:5: error: cannot find symbol',
		'  import net.minecraft.client.renderer.texture.DynamicTexture;',
		'  4 errors',
	].join('\n');
	const errs = parseJavacLog(log);
	assert(errs.length === 4, `4 errors, indented repeat ignored (got ${errs.length})`);
	assert(errs[0].file === 'src/main/java/dev/tige/coaltracker/gui/Paint.java' && errs[0].line === 5, 'file and line');
	assert(cause(errs[0]) === 'class DynamicTexture' && cause(errs[1]) === 'class DynamicTexture', 'class cause ignores location');
	assert(cause(errs[2]) === 'method openUri(URI) on OS', 'method cause names its owner');
	assert(cause({ ...errs[1], symbol: 'variable RenderPipelines', location: 'class Paint' }) === 'variable RenderPipelines', 'own class not named');
	assert(cause(errs[3]) === 'constructor OptionsScreen in class OptionsScreen cannot be applied to given types', 'other message');
	assert(parseJavacLog(log + '\n' + log).length === 4, 'exact repeats dropped');

	// Same errors on main with moved lines: nothing new. One extra error on the PR: 1 added. One gone: 1 fixed.
	const base = parseJavacLog(log.replace(':40:', ':44:').replace('/w/a/', '/tmp/base/'));
	let d = diffErrors(errs, base);
	assert(d.added.length === 0 && d.fixed === 0, `moved lines are the same error (${d.added.length}/${d.fixed})`);
	d = diffErrors(errs, base.slice(1));
	assert(d.added.length === 1 && d.fixed === 0, 'one added');
	d = diffErrors(errs.slice(1), base);
	assert(d.added.length === 0 && d.fixed === 1, 'one fixed');
	assert(annotations('26.4.1', errs, base).length === 0, 'no warning when nothing new');
	const ann = annotations('26.4.1', errs, base.slice(2));
	assert(ann.length === 3 && ann[1].includes('file=src/main/java/dev/tige/coaltracker/gui/Paint.java,line=5'), 'warnings for new errors');

	const mixin = [
		'package dev.tige.coaltracker.mixin;',
		'import net.minecraft.client.gui.screens.LoadingOverlay;',
		'import org.spongepowered.asm.mixin.Mixin;',
		'@Mixin(LoadingOverlay.class)',
		'public abstract class LoadingOverlayMixin {',
		'\t@Shadow',
		'\tprivate float currentProgress;',
		'\t@Shadow protected abstract void drawThing(int x);',
		'\t@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"), require = 0)',
		'\t@Inject(method = {"extractProgressBar", "tick(I)V"}, at = @At("HEAD"), require = 0)',
		'}',
	].join('\n');
	const p = parseMixinSource(mixin, 'dev.tige.coaltracker.mixin');
	assert(p.target === 'net.minecraft.client.gui.screens.LoadingOverlay', 'mixin target from import');
	assert(p.methods.join(',') === 'extractRenderState,extractProgressBar,tick', `mixin methods (${p.methods})`);
	assert(p.shadows.length === 2 && p.shadows[0].name === 'currentProgress' && p.shadows[0].kind === 'field' && p.shadows[1].kind === 'method', 'shadows');
	assert(p.invokes.length === 1 && p.invokes[0].owner === 'java.util.function.IntSupplier' && p.invokes[0].desc === '()I', 'invoke target');

	const jp = [
		'Compiled from "LoadingOverlay.java"',
		'public class net.minecraft.client.gui.screens.LoadingOverlay extends net.minecraft.client.gui.components.Overlay {',
		'  private float currentProgress;',
		'    descriptor: F',
		'  public net.minecraft.client.gui.screens.LoadingOverlay(net.minecraft.client.Minecraft);',
		'    descriptor: (Lnet/minecraft/client/Minecraft;)V',
		'  public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor, int, int, float);',
		'    descriptor: (Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V',
		'  static {};',
		'    descriptor: ()V',
		'}',
	].join('\n');
	const m = parseJavap(jp);
	assert(m.fields.has('currentProgress') && m.methods.has('extractRenderState') && m.methods.has('<init>') && !m.methods.has('extractProgressBar'), 'javap members');
	assert(m.sigs.has('extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V'), 'javap descriptors');
	console.log('mc-canary self-test passed');
}

async function main() {
	const cmd = process.argv[2];
	if (cmd === 'resolve') await resolve(process.argv[3] || 'newest');
	else if (cmd === 'report') report();
	else if (cmd === 'skipped') skipped();
	else throw new Error('usage: mc-canary.mjs resolve <target> | report ... | skipped ... | --self-test');
}

import { pathToFileURL } from 'node:url';
const direct = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;
if (direct && process.argv.includes('--self-test')) selfTest();
// The canary never fails its job: a script problem is a notice, not a red X.
else if (direct) main().catch((e) => { console.log(`::notice title=Minecraft canary::${e.message}`); });
