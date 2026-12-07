// Pull request version check (idea RT1). A merge to main is a release to every PC running the
// SkyCompanion Loader, so a PR that changes the mod must take a new version:
//   1. If the PR changes the mod (anything outside docs, markdown, website/ and .github/), its
//      `version` in gradle.properties must be higher than main's.
//   2. A PR may never lower the version or keep a changed version at or below main's.
//   3. No two open PRs may claim the same version. The older PR (lower number) keeps it; the newer
//      one fails and must take the next free version.
//   4. If the PR changes loader/, `updater_version` should be higher than main's (warning only:
//      a new loader is installed by hand, so this is a reminder, not a block).
// Docs-only and website-only PRs may keep main's version.
//
// Reads only: git history in the checkout and the public GitHub API with the workflow's read-only
// token. Run locally with: node .github/scripts/version-check.mjs --self-test
import { execFileSync } from 'node:child_process';

export function parseProps(text) {
	const out = {};
	for (const line of (text || '').split(/\r?\n/)) {
		const m = /^\s*([A-Za-z0-9_.]+)\s*=\s*(.*?)\s*$/.exec(line);
		if (m) out[m[1]] = m[2];
	}
	return out;
}

/** Compares dotted numeric versions ("3.99.0" vs "3.100.0"). Returns -1, 0 or 1. */
export function compareVersions(a, b) {
	const pa = String(a).split('.').map((x) => parseInt(x, 10) || 0);
	const pb = String(b).split('.').map((x) => parseInt(x, 10) || 0);
	for (let i = 0; i < Math.max(pa.length, pb.length); i++) {
		const d = (pa[i] || 0) - (pb[i] || 0);
		if (d !== 0) return d < 0 ? -1 : 1;
	}
	return 0;
}

/** True when a changed path is part of the mod jar or its build (so it ships in a release). */
export function isModPath(path) {
	if (path.startsWith('docs/') || path.startsWith('website/') || path.startsWith('.github/')) return false;
	if (path.startsWith('tools/')) return false;
	if (/\.md$/i.test(path) && !path.startsWith('src/')) return false;
	if (path === '.gitignore' || path === '.gitattributes') return false;
	return true;
}

/**
 * Pure decision. Inputs: main's and the PR's gradle.properties values, changed paths, and the
 * other open PRs as { number, version }. Returns { errors: [], warnings: [], notes: [] }.
 */
export function decide({ prNumber, mainProps, prProps, changed, others }) {
	const errors = [];
	const warnings = [];
	const notes = [];
	const mainV = mainProps.version;
	const prV = prProps.version;
	if (!prV) {
		errors.push('gradle.properties has no `version=` line.');
		return { errors, warnings, notes };
	}
	const modFiles = changed.filter(isModPath);
	const cmp = compareVersions(prV, mainV);
	if (modFiles.length > 0) {
		if (cmp <= 0) {
			errors.push(`This PR changes the mod (${modFiles.slice(0, 5).join(', ')}${modFiles.length > 5 ? ', ...' : ''}) `
				+ `but its version ${prV} is not higher than main's ${mainV}. A merge is a release: take the next free version.`);
		} else {
			notes.push(`Mod changed: version ${mainV} -> ${prV}.`);
		}
	} else if (cmp < 0) {
		errors.push(`Version ${prV} is lower than main's ${mainV}. Rebase onto main.`);
	} else if (cmp === 0) {
		notes.push(`No mod files changed and the version stays ${prV}: nothing will be released. OK for docs or website only.`);
	} else {
		notes.push(`Version ${mainV} -> ${prV} with no mod file changed: this will publish a release.`);
	}
	if (cmp > 0) {
		for (const o of others) {
			if (o.number === prNumber || !o.version) continue;
			if (compareVersions(o.version, prV) !== 0) continue;
			if (o.number < prNumber) {
				errors.push(`Version ${prV} is already claimed by older open PR #${o.number}. Take the next free version.`);
			} else {
				warnings.push(`Newer open PR #${o.number} also claims ${prV}; that PR has to move.`);
			}
		}
	}
	if (changed.some((p) => p.startsWith('loader/'))
		&& compareVersions(prProps.updater_version, mainProps.updater_version) <= 0) {
		warnings.push(`loader/ changed but updater_version stays ${prProps.updater_version || '?'}. `
			+ 'If the loader itself changed, bump it (a new loader is installed by hand).');
	}
	return { errors, warnings, notes };
}

function git(...args) {
	return execFileSync('git', args, { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
}

async function api(path) {
	const res = await fetch(`https://api.github.com${path}`, {
		headers: {
			Accept: 'application/vnd.github+json',
			Authorization: `Bearer ${process.env.GITHUB_TOKEN}`,
			'X-GitHub-Api-Version': '2022-11-28',
		},
	});
	if (!res.ok) throw new Error(`GitHub API ${path}: ${res.status}`);
	return res.json();
}

async function otherOpenPrs(repo) {
	const out = [];
	for (let page = 1; page <= 10; page++) {
		const prs = await api(`/repos/${repo}/pulls?state=open&per_page=100&page=${page}`);
		for (const pr of prs) {
			try {
				const file = await api(`/repos/${repo}/contents/gradle.properties?ref=${pr.head.sha}`);
				const props = parseProps(Buffer.from(file.content, 'base64').toString('utf8'));
				out.push({ number: pr.number, version: props.version });
			} catch (e) {
				console.log(`::notice::Could not read PR #${pr.number}'s version (${e.message}); skipped.`);
			}
		}
		if (prs.length < 100) break;
	}
	return out;
}

async function main() {
	const prNumber = Number(process.env.PR_NUMBER);
	const base = process.env.BASE_REF || 'main';
	const repo = process.env.GITHUB_REPOSITORY;
	const mainProps = parseProps(git('show', `origin/${base}:gradle.properties`));
	const prProps = parseProps(git('show', 'HEAD:gradle.properties'));
	const changed = git('diff', '--name-only', `origin/${base}...HEAD`).split('\n').filter(Boolean);
	const others = await otherOpenPrs(repo);
	const { errors, warnings, notes } = decide({ prNumber, mainProps, prProps, changed, others });

	const summary = ['## Version check', '',
		`main: **${mainProps.version}** · this PR: **${prProps.version}** · files changed: ${changed.length}`, ''];
	const claimed = others.filter((o) => o.number !== prNumber && o.version)
		.sort((a, b) => compareVersions(a.version, b.version) || a.number - b.number)
		.map((o) => `#${o.number} ${o.version}`);
	if (claimed.length) summary.push(`Other open PRs: ${claimed.join(', ')}`, '');
	for (const n of notes) { console.log(n); summary.push(`- ${n}`); }
	for (const w of warnings) { console.log(`::warning::${w}`); summary.push(`- ⚠️ ${w}`); }
	for (const e of errors) { console.log(`::error::${e}`); summary.push(`- ❌ ${e}`); }
	if (!errors.length) summary.push('', '✅ Version OK.');
	if (process.env.GITHUB_STEP_SUMMARY) {
		const fs = await import('node:fs');
		fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, summary.join('\n') + '\n');
	}
	process.exit(errors.length ? 1 : 0);
}

function selfTest() {
	const assert = (c, m) => { if (!c) { console.error('FAIL', m); process.exit(1); } };
	const m = { version: '3.92.0', updater_version: '1.1.0' };
	const p = (v, u = '1.1.0') => ({ version: v, updater_version: u });
	assert(compareVersions('3.100.0', '3.99.0') === 1, 'numeric compare');
	assert(compareVersions('3.93.0', '3.93.0') === 0, 'equal');
	assert(compareVersions('3.9.1', '3.10.0') === -1, 'minor');
	let r = decide({ prNumber: 9, mainProps: m, prProps: p('3.92.0'), changed: ['src/main/java/X.java'], others: [] });
	assert(r.errors.length === 1, 'mod change without bump fails');
	r = decide({ prNumber: 9, mainProps: m, prProps: p('3.92.0'), changed: ['docs/A.md', 'website/web/src/x.ts', 'README.md'], others: [] });
	assert(r.errors.length === 0, 'docs/website only may keep version');
	r = decide({ prNumber: 9, mainProps: m, prProps: p('3.91.0'), changed: ['docs/A.md'], others: [] });
	assert(r.errors.length === 1, 'lower version fails');
	r = decide({ prNumber: 16, mainProps: m, prProps: p('3.93.0'), changed: ['src/a.java'], others: [{ number: 8, version: '3.93.0' }, { number: 15, version: '3.93.0' }] });
	assert(r.errors.length === 2, 'newer PR clashing with two older ones fails twice');
	r = decide({ prNumber: 8, mainProps: m, prProps: p('3.93.0'), changed: ['src/a.java'], others: [{ number: 16, version: '3.93.0' }] });
	assert(r.errors.length === 0 && r.warnings.length === 1, 'older PR keeps its claim, warned');
	r = decide({ prNumber: 9, mainProps: m, prProps: p('3.93.0'), changed: ['loader/src/X.java'], others: [] });
	assert(r.errors.length === 0 && r.warnings.length === 1, 'loader change without updater bump warns');
	r = decide({ prNumber: 9, mainProps: m, prProps: p('3.93.0', '1.2.0'), changed: ['loader/src/X.java'], others: [] });
	assert(r.warnings.length === 0, 'loader bump ok');
	assert(isModPath('src/main/resources/x.json') && isModPath('build.gradle') && isModPath('gradle.properties'), 'mod paths');
	assert(!isModPath('CLAUDE.md') && !isModPath('tools/genforms.py') && !isModPath('.github/workflows/pr.yml'), 'non-mod paths');
	console.log('version-check self-test passed');
}

import { pathToFileURL } from 'node:url';
const direct = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;
if (direct && process.argv.includes('--self-test')) selfTest();
else if (direct) main().catch((e) => { console.log(`::error::${e.message}`); process.exit(1); });
