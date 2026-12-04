import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { levelAt, levelGoal, readSkillPoints, skillGoal, skillRate, soonestFirst, xpFor } from '../src/services/goalsAll.js';

const D = 86_400_000;
const NOW = 1_800_000_000_000;

describe('skill tables (same as the mod)', () => {
	it('matches the Skills menu numbers', () => {
		expect(xpFor('FARMING', 50)).toBe(55_172_425);
		expect(xpFor('MINING', 60)).toBe(111_672_425);
		expect(xpFor('RUNECRAFTING', 25)).toBe(94_450);
		expect(levelAt('MINING', 491_322_418.9)).toBe(60);
		expect(levelAt('FARMING', 59_000_000)).toBe(50);
		expect(levelGoal('FARMING', xpFor('FARMING', 55))).toBe(55);
		expect(levelGoal('MINING', 600_000_000)).toBe(0);
	});
});

describe('skill goals', () => {
	it('reads skills.json from every PC and gives a date from XP per day', () => {
		const a = fs.mkdtempSync(path.join(os.tmpdir(), 'sk-a'));
		const b = fs.mkdtempSync(path.join(os.tmpdir(), 'sk-b'));
		fs.writeFileSync(path.join(a, 'skills.json'), JSON.stringify({ formatVersion: 1, profiles: { p1: { FARMING: [{ at: NOW - 10 * D, xp: 59_000_000, level: 50 }] } } }));
		fs.writeFileSync(path.join(b, 'skills.json'), JSON.stringify({ formatVersion: 1, profiles: { p1: { FARMING: [{ at: NOW, xp: 61_000_000, level: 51 }] } } }));
		const pts = readSkillPoints([a, b, path.join(a, 'missing')], 'p1');
		expect(pts.FARMING.map((p) => p.xp)).toEqual([59_000_000, 61_000_000]);
		expect(skillRate(pts.FARMING, NOW)!.perDay).toBeCloseTo(200_000);
		const g = skillGoal('FARMING', xpFor('FARMING', 55), pts.FARMING, NOW);
		expect(g.title).toBe('Farming 55');
		expect(g.current).toBe(61_000_000);
		expect(g.etaDate).toBeCloseTo(NOW + ((xpFor('FARMING', 55) - 61_000_000) / 200_000) * D, -4);
		expect(g.skill.level).toBe(51);
		const unknown = skillGoal('HUNTING', xpFor('HUNTING', 40), undefined, NOW);
		expect(unknown.current).toBeNull();
		expect(unknown.etaDate).toBeNull();
	});
});

describe('soonest first', () => {
	it('dated, then hours only, then no time, then reached; ties keep order', () => {
		const list = [
			{ n: 'reached', reached: true, current: 5, etaDate: null, hoursToGo: 0 },
			{ n: 'unknown', reached: false, current: null, etaDate: null, hoursToGo: null },
			{ n: 'late', reached: false, current: 1, etaDate: NOW + 9 * D, hoursToGo: 50 },
			{ n: 'hours', reached: false, current: 1, etaDate: null, hoursToGo: 3 },
			{ n: 'soon', reached: false, current: 1, etaDate: NOW + D, hoursToGo: 5 },
			{ n: 'norate', reached: false, current: 1, etaDate: null, hoursToGo: null },
		];
		expect(soonestFirst(list).map((g) => g.n)).toEqual(['soon', 'late', 'hours', 'unknown', 'norate', 'reached']);
	});
});

describe('/api/goals all', () => {
	it('merges website goals and goals set in game, soonest first', async () => {
		const { buildApp } = await import('../src/app.js');
		const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ma-ga-'));
		const cfgDir = path.join(tmp, 'minecraft', 'config');
		const sessionsDir = path.join(cfgDir, 'coaltracker', 'sessions');
		fs.mkdirSync(sessionsDir, { recursive: true });
		fs.mkdirSync(path.join(tmp, 'data'));
		const now = Date.now();
		fs.writeFileSync(path.join(cfgDir, 'coaltracker.json'), JSON.stringify({ goals: [
			{ what: 'SKILL:FARMING', target: xpFor('FARMING', 55), lifetime: true, pinned: true },
			{ what: 'SKILL:HUNTING', target: xpFor('HUNTING', 40), lifetime: true },
			{ what: 'COAL', target: 1000, lifetime: false },
		] }));
		fs.writeFileSync(path.join(cfgDir, 'coaltracker', 'skills.json'), JSON.stringify({ formatVersion: 1, profiles: { unknown: { FARMING: [
			{ at: now - 10 * D, xp: 59_000_000, level: 50 }, { at: now, xp: 61_000_000, level: 51 }] } } }));
		const app = await buildApp({ dataDir: path.join(tmp, 'data'), sessionsDir, host: '127.0.0.1', port: 3996, webDir: null, network: false, allowedHosts: [] });
		app.importer.stopAuto();
		try {
			const post = await app.server.inject({ method: 'POST', url: '/api/goals', remoteAddress: '127.0.0.1', headers: { 'x-mining-analytics': '1' }, payload: { kind: 'hours', target: 5, since: null, label: 'Site goal' } });
			expect(post.statusCode, post.body).toBe(200);
			const r = (await app.server.inject({ method: 'GET', url: '/api/goals', remoteAddress: '127.0.0.1' })).json();
			expect(r.all.map((g: any) => g.title ?? g.label ?? g.material)).toEqual(['Farming 55', 'Site goal', 'Hunting 40', 'COAL']);
			expect(r.all[0].source).toBe('game');
			expect(r.all[0].pinned).toBe(true);
			expect(r.all[1].source).toBe('site');
			expect(r.all[3].gameOnly).toBe(true);
			expect(r.modGoals.length).toBe(3);
		} finally {
			await app.close();
			fs.rmSync(tmp, { recursive: true, force: true });
		}
	});
});
