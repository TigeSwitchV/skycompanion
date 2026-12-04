/**
 * All goals in one list (app 1.28.0, mod 3.29.0, Tige's pick of idea A11 on 2026-11-28). Website goals
 * and goals set in game are shown together, soonest first, with the same order rules as the mod:
 * goals with a date by date, then goals with only hours left, then goals with no time yet, then reached.
 * Skill goals read the mod's skills.json (Skills menu readings) from every PC, read only.
 */
import fs from 'node:fs';
import path from 'node:path';

export const DAY_MS = 86_400_000;

/** XP needed for each level (index 0 = level 1); same tables as the mod's SkillTable. */
const NORMAL = [50, 125, 200, 300, 500, 750, 1_000, 1_500, 2_000, 3_500, 5_000, 7_500, 10_000, 15_000, 20_000, 30_000, 50_000, 75_000,
	100_000, 200_000, 300_000, 400_000, 500_000, 600_000, 700_000, 800_000, 900_000, 1_000_000, 1_100_000, 1_200_000, 1_300_000, 1_400_000,
	1_500_000, 1_600_000, 1_700_000, 1_800_000, 1_900_000, 2_000_000, 2_100_000, 2_200_000, 2_300_000, 2_400_000, 2_500_000, 2_600_000,
	2_750_000, 2_900_000, 3_100_000, 3_400_000, 3_700_000, 4_000_000, 4_300_000, 4_600_000, 4_900_000, 5_200_000, 5_500_000, 5_800_000,
	6_100_000, 6_400_000, 6_700_000, 7_000_000];
const RC = [50, 100, 125, 160, 200, 250, 315, 400, 500, 625, 785, 1_000, 1_250, 1_565, 2_000, 2_500, 3_125, 4_000, 5_000, 6_250, 7_850,
	9_800, 12_250, 15_300, 19_050];
const SOCIAL = [50, 100, 150, 250, 500, 750, 1_000, 1_250, 1_500, 2_000, 2_500, 3_000, 3_750, 4_500, 6_000, 8_000, 10_000, 12_500,
	15_000, 20_000, 25_000, 30_000, 35_000, 40_000, 50_000];

export const SKILLS: Record<string, { label: string; steps: number[] }> = {
	COMBAT: { label: 'Combat', steps: NORMAL }, FARMING: { label: 'Farming', steps: NORMAL }, FISHING: { label: 'Fishing', steps: NORMAL },
	MINING: { label: 'Mining', steps: NORMAL }, FORAGING: { label: 'Foraging', steps: NORMAL }, ENCHANTING: { label: 'Enchanting', steps: NORMAL },
	ALCHEMY: { label: 'Alchemy', steps: NORMAL }, CARPENTRY: { label: 'Carpentry', steps: NORMAL }, RUNECRAFTING: { label: 'Runecrafting', steps: RC },
	TAMING: { label: 'Taming', steps: NORMAL }, SOCIAL: { label: 'Social', steps: SOCIAL }, HUNTING: { label: 'Hunting', steps: NORMAL },
};

/** Total XP to reach a level. */
export function xpFor(skill: string, level: number): number {
	const steps = SKILLS[skill]?.steps ?? NORMAL;
	let t = 0;
	for (let i = 0; i < Math.min(level, steps.length); i++) t += steps[i];
	return t;
}

export function levelAt(skill: string, xp: number): number {
	const steps = SKILLS[skill]?.steps ?? NORMAL;
	let l = 0;
	let t = 0;
	while (l < steps.length && xp >= t + steps[l]) t += steps[l++];
	return l;
}

/** The level a target is exactly the total XP of, or 0 for a plain XP target. */
export function levelGoal(skill: string, target: number): number {
	const steps = SKILLS[skill]?.steps ?? NORMAL;
	for (let l = 1; l <= steps.length; l++) if (Math.abs(xpFor(skill, l) - target) < 0.5) return l;
	return 0;
}

export interface Point { at: number; xp: number; level: number; exact: boolean }

/** Every PC's skills.json readings of one profile, merged and sorted by time ("unknown" = no profile known). */
export function readSkillPoints(configDirs: string[], profileId: string | null): Record<string, Point[]> {
	const out: Record<string, Point[]> = {};
	for (const dir of configDirs) {
		let json: any;
		try {
			json = JSON.parse(fs.readFileSync(path.join(dir, 'skills.json'), 'utf8'));
		} catch {
			continue;
		}
		const profiles = json?.profiles ?? {};
		const slot = (profileId && profiles[profileId]) || profiles.unknown || (Object.keys(profiles).length === 1 ? Object.values(profiles)[0] : null);
		if (!slot || typeof slot !== 'object') continue;
		for (const [skill, pts] of Object.entries(slot as Record<string, any[]>)) {
			if (!SKILLS[skill] || !Array.isArray(pts)) continue;
			for (const p of pts) {
				if (typeof p?.at !== 'number' || typeof p?.xp !== 'number') continue;
				(out[skill] ??= []).push({ at: p.at, xp: p.xp, level: p.level ?? 0, exact: p.exact !== false });
			}
		}
	}
	for (const k of Object.keys(out)) out[k].sort((a, b) => a.at - b.at);
	return out;
}

/** XP per day over the last 14 days of readings (same rule as the mod's SkillBook.rate), or null. */
export function skillRate(pts: Point[], now: number): { perDay: number; days: number } | null {
	if (pts.length < 2) return null;
	const last = pts[pts.length - 1];
	const from = now - 14 * DAY_MS;
	let base = pts[0];
	for (const p of pts) if (p.at <= from) base = p;
	const span = last.at - base.at;
	const gained = last.xp - base.xp;
	if (span < 3_600_000 || gained <= 0) return null;
	const days = Math.max(1, span / DAY_MS);
	return { perDay: gained / days, days };
}

/** A skill goal set in game, in the website's goal shape. */
export function skillGoal(skill: string, target: number, pts: Point[] | undefined, now: number) {
	const label = SKILLS[skill]?.label ?? skill;
	const level = levelGoal(skill, target);
	const last = pts && pts.length ? pts[pts.length - 1] : null;
	const current = last ? last.xp : null;
	const remaining = current === null ? null : Math.max(0, target - current);
	const r = pts ? skillRate(pts, now) : null;
	const etaDate = remaining && r && r.perDay > 0 ? Math.max(now, last!.at + (remaining / r.perDay) * DAY_MS) : null;
	const lv = current === null ? null : levelAt(skill, current);
	return {
		kind: 'skill',
		// A level goal is "Farming 55"; an XP goal has no title and the page writes "Reach 600M Mining XP".
		title: level > 0 ? `${label} ${level}` : null,
		target,
		current,
		progress: current === null ? 0 : Math.min(1, current / target),
		reached: current !== null && current >= target,
		hoursToGo: null,
		etaDate,
		skill: { key: skill, label, readAt: last?.at ?? null, level: lv, exact: last?.exact ?? true, perDay: r?.perDay ?? 0, days: r ? Math.max(1, Math.round(r.days)) : 0 },
	};
}

/** 0 = has a date, 1 = only hours left, 2 = no time yet, 3 = reached. */
export function bucket(g: { reached?: boolean; current?: number | null; etaDate?: number | null; hoursToGo?: number | null }): number {
	if (g.reached) return 3;
	if (g.current === null || g.current === undefined) return 2;
	if (g.etaDate) return 0;
	if (g.hoursToGo && g.hoursToGo > 0) return 1;
	return 2;
}

/** Soonest first; ties keep their order (website goals first, then in-game goals, each in the order added). */
export function soonestFirst<T extends { reached?: boolean; current?: number | null; etaDate?: number | null; hoursToGo?: number | null }>(goals: T[]): T[] {
	return goals
		.map((g, i) => ({ g, i }))
		.sort((a, b) => {
			const ba = bucket(a.g), bb = bucket(b.g);
			if (ba !== bb) return ba - bb;
			const ka = ba === 0 ? a.g.etaDate! : ba === 1 ? a.g.hoursToGo! : 0;
			const kb = bb === 0 ? b.g.etaDate! : bb === 1 ? b.g.hoursToGo! : 0;
			return ka - kb || a.i - b.i;
		})
		.map((x) => x.g);
}
