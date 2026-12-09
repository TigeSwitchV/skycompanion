package dev.tige.coaltracker.utilities;

import dev.tige.coaltracker.core.TextUtil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Read-only helpers built from what Hypixel shows the player: pickaxe ability state, drill fuel,
 * forge slots and timers on the tab list, and a few counters. Every pattern here was taken from
 * Tige's capture of 2026-11-14. It watches and reports; it never presses or sends anything.
 * No game classes, so it is unit tested with the real lines.
 */
public final class MiningUtils {
	public enum Ability { UNKNOWN, READY, ACTIVE, COOLDOWN }

	/** A line on the tab list that counts down, such as "Lushlilac IV: 5d" or "Rockfall: in 30m". */
	public record Timer(String name, String left) {}

	private static final Pattern USED = Pattern.compile("^You used your (.+) Pickaxe Ability!$");
	private static final Pattern EXPIRED = Pattern.compile("^Your (.+) has expired!$");
	private static final Pattern AVAILABLE = Pattern.compile("^(.+) is now available!$");
	private static final Pattern NO_MANA = Pattern.compile("^Not enough mana! \\(Costs ([\\d,]+) mana\\)$");
	private static final Pattern ON_COOLDOWN = Pattern.compile("^Your Pickaxe ability is on cooldown for (\\d+)s\\.$");
	private static final Pattern FUEL = Pattern.compile("([\\d,.]+[kKmM]?)/([\\d,.]+[kKmM]?) Drill Fuel");
	private static final Pattern TAB_STAT = Pattern.compile("^(Mining Speed|Mining Fortune|Gemstone Fortune|Pristine): ([\\d,.]+)$");
	private static final Pattern TAB_ABILITY = Pattern.compile("^(.+): (Available|\\d+s|\\d+m ?\\d*s?)$");
	private static final Pattern TAB_FORGE_READY = Pattern.compile("^\\d+\\) (.+): Ready!$");
	private static final Pattern TAB_TIMER = Pattern.compile("^(.+?): ((?:in )?\\d+[dhms](?: ?\\d+[dhms])*)\\s*$");
	private static final Set<String> KNOWN_ABILITIES = Set.of("Mining Speed Boost", "Pickobulus", "Maniac Miner", "Vein Seeker",
			"Gemstone Infusion", "Hazardous Miner", "Anomalous Desire", "Sheer Force", "Tunnel Vision");
	private static final long MIN_COOLDOWN_MS = 10_000, MAX_COOLDOWN_MS = 600_000;

	// Pickaxe ability
	private String abilityName = "";
	private Ability ability = Ability.UNKNOWN;
	private long usedAt = 0;
	/** When the ability should be ready again, or 0 if unknown. */
	private long readyAt = 0;
	/** True when {@link #readyAt} comes from the cooldown learned earlier rather than from Hypixel's own message. */
	private boolean readyAtEstimated = false;
	/** The cooldown measured from "used" to "available", in ms; 0 until seen once. Saved in the settings. */
	public long learnedCooldownMs = 0;
	public Runnable onCooldownLearned = () -> { };
	/** Told when Hypixel confirms a pickaxe ability cast (ability usage analysis, 2.18.0). */
	public Runnable onCast = () -> { };
	/** Told when Hypixel says "Not enough mana!" (ability usage analysis counts it while the ability is ready). */
	public Runnable onNoMana = () -> { };
	/** Told when a chat line shows the player just right-clicked with the drill (cast or "on cooldown"): the cooldown display (2.22.0) notes the held slot. */
	public Runnable onDrillHeld = () -> { };
	/** Longest cooldown Hypixel named in seconds since the ability was last ready (ms); the full length when none was learned yet. */
	private long cooldownSpanMs = 0;

	// Drill fuel
	private double fuel = -1, fuelMax = -1;
	private boolean fuelWarned = false;

	// Tab list
	private final Map<String, String> tabStats = new LinkedHashMap<>();
	private List<Timer> timers = List.of();
	private List<String> forgeReady = List.of();
	private boolean forgeSeenOnce = false;

	// Counters for the current session
	private long treasureChests = 0, compactProcs = 0;

	// Settings (set from the config by the game glue)
	public boolean notifyAbility = true, notifyFuel = true, notifyForge = true;
	private final List<String> notices = new ArrayList<>();

	public String abilityName() { return abilityName; }
	public Ability ability() { return ability; }
	public boolean readyAtEstimated() { return readyAtEstimated; }
	public double fuel() { return fuel; }
	public double fuelMax() { return fuelMax; }
	public Map<String, String> tabStats() { return tabStats; }
	public List<Timer> timers() { return timers; }
	public List<String> forgeReady() { return forgeReady; }
	public long treasureChests() { return treasureChests; }
	public long compactProcs() { return compactProcs; }

	/** Share of drill fuel left, 0 to 1, or -1 when no drill fuel has been seen. */
	public double fuelFraction() {
		return fuel < 0 || fuelMax <= 0 ? -1 : Math.min(1, fuel / fuelMax);
	}

	/** Seconds until the ability is ready, 0 when ready, -1 when unknown. */
	public long abilitySecondsLeft(long now) {
		if (ability == Ability.READY) return 0;
		if (readyAt <= 0) return -1;
		return Math.max(0, (readyAt - now + 999) / 1000);
	}

	/**
	 * Share of the cooldown still to run, 0 to 1, for the hotbar shading (2.22.0). 0 when ready,
	 * -1 when the ability is on cooldown but how long is not known. The full length is the learned
	 * cooldown, or the longest time Hypixel named since the last ready, whichever is longer.
	 */
	public double cooldownFraction(long now) {
		if (ability == Ability.READY || ability == Ability.UNKNOWN) return 0;
		if (readyAt <= 0) return -1;
		long left = readyAt - now;
		if (left <= 0) return 0;
		long total = Math.max(left, Math.max(learnedCooldownMs, cooldownSpanMs));
		return Math.min(1.0, (double) left / total);
	}

	/** Messages for the player collected since the last call. */
	public List<String> drainNotices() {
		List<String> out = new ArrayList<>(notices);
		notices.clear();
		return out;
	}

	/** A new session started: the counters start again. Ability, fuel and tab data carry on. */
	public void newSession() {
		treasureChests = 0;
		compactProcs = 0;
	}

	// ---- chat ----------------------------------------------------------------------------------

	public void onChat(String text, long now) {
		Matcher m;
		if ((m = USED.matcher(text)).matches()) {
			dev.tige.coaltracker.health.Health.hit("chat.ability.used");
			abilityName = m.group(1);
			ability = Ability.ACTIVE;
			usedAt = now;
			readyAt = learnedCooldownMs > 0 ? now + learnedCooldownMs : 0;
			readyAtEstimated = learnedCooldownMs > 0;
			onCast.run();
			onDrillHeld.run();
		} else if (NO_MANA.matcher(text).matches()) {
			dev.tige.coaltracker.health.Health.hit("chat.ability.nomana");
			onNoMana.run();
		} else if ((m = ON_COOLDOWN.matcher(text)).matches()) {
			dev.tige.coaltracker.health.Health.hit("chat.ability.cooldown");
			long left = Long.parseLong(m.group(1)) * 1000;
			readyAt = now + left;
			readyAtEstimated = false;
			cooldownSpanMs = Math.max(cooldownSpanMs, left);
			if (ability != Ability.ACTIVE) ability = Ability.COOLDOWN;
			onDrillHeld.run();
		} else if ((m = EXPIRED.matcher(text)).matches()) {
			if (isAbility(m.group(1))) ability = Ability.COOLDOWN;
		} else if ((m = AVAILABLE.matcher(text)).matches()) {
			if (!isAbility(m.group(1))) return;
			dev.tige.coaltracker.health.Health.hit("chat.ability.ready");
			// Hypixel also sends "X is now available!" a second or so after every cast while the ability
			// is really running (Tige's capture of 2026-11-17). A real cooldown is never that short.
			if (usedAt > 0 && now - usedAt < MIN_COOLDOWN_MS) return;
			abilityName = m.group(1);
			if (usedAt > 0 && now - usedAt >= MIN_COOLDOWN_MS && now - usedAt <= MAX_COOLDOWN_MS && now - usedAt != learnedCooldownMs) {
				learnedCooldownMs = now - usedAt;
				onCooldownLearned.run();
			}
			usedAt = 0;
			becomeReady();
		} else if (text.equals("You uncovered a treasure chest!")) {
			dev.tige.coaltracker.health.Health.hit("chat.treasure");
			treasureChests++;
		} else if (text.startsWith("COMPACT! You found ")) {
			dev.tige.coaltracker.health.Health.hit("chat.compact");
			compactProcs++;
		}
	}

	private boolean isAbility(String name) {
		return abilityName.isEmpty() ? KNOWN_ABILITIES.contains(name) : abilityName.equalsIgnoreCase(name);
	}

	private void becomeReady() {
		boolean was = ability == Ability.READY;
		ability = Ability.READY;
		readyAt = 0;
		cooldownSpanMs = 0;
		readyAtEstimated = false;
		if (!was && notifyAbility) notices.add((abilityName.isEmpty() ? "Your pickaxe ability" : abilityName) + " is ready.");
	}

	/** Called on the game tick: a cooldown Hypixel gave in seconds runs out here. */
	public void tick(long now) {
		if (ability != Ability.READY && ability != Ability.UNKNOWN && readyAt > 0 && !readyAtEstimated && now >= readyAt) becomeReady();
	}

	// ---- action bar ----------------------------------------------------------------------------

	public void onActionBar(String text) {
		Matcher m = FUEL.matcher(text);
		if (!m.find()) return;
		double have = TextUtil.parseAmount(m.group(1)), max = TextUtil.parseAmount(m.group(2));
		if (have < 0 || max <= 0) {
			dev.tige.coaltracker.health.Health.odd("bar.fuel", text);
			return;
		}
		dev.tige.coaltracker.health.Health.hit("bar.fuel");
		fuel = have;
		fuelMax = max;
		double f = fuelFraction();
		if (f < 0.10 && !fuelWarned) {
			fuelWarned = true;
			if (notifyFuel) notices.add("Drill fuel is low: " + TextUtil.fmt(fuel) + " of " + TextUtil.fmt(fuelMax) + " left.");
		} else if (f >= 0.15) {
			fuelWarned = false;
		}
	}

	// ---- tab list ------------------------------------------------------------------------------

	/** Takes the tab list's text lines (any order) and picks out what it recognises. */
	public void onTabLines(List<String> lines, long now) {
		if (lines.isEmpty()) return; // tab list not loaded: keep what we had
		tabStats.clear();
		List<Timer> newTimers = new ArrayList<>();
		List<String> ready = new ArrayList<>();
		boolean sawStat = false, sawForge = false, sawAbility = false;
		for (String raw : lines) {
			String line = raw.trim();
			Matcher m;
			if ((m = TAB_STAT.matcher(line)).matches()) {
				sawStat = true;
				tabStats.put(m.group(1), m.group(2));
			} else if ((m = TAB_FORGE_READY.matcher(line)).matches()) {
				ready.add(m.group(1));
				sawForge = true;
			} else if ((m = TAB_ABILITY.matcher(line)).matches() && (KNOWN_ABILITIES.contains(m.group(1)) || m.group(1).equalsIgnoreCase(abilityName))) {
				sawAbility = true;
				abilityName = m.group(1);
				if (m.group(2).equals("Available")) {
					if (ability == Ability.UNKNOWN || ability == Ability.COOLDOWN) becomeReady();
				} else if (ability == Ability.UNKNOWN || ability == Ability.READY) {
					ability = Ability.COOLDOWN;
				}
			} else if ((m = TAB_TIMER.matcher(line)).matches() && !line.startsWith("[")) {
				newTimers.add(new Timer(m.group(1), m.group(2)));
			}
		}
		if (sawStat) dev.tige.coaltracker.health.Health.hit("tab.stats");
		if (sawForge) dev.tige.coaltracker.health.Health.hit("tab.forge");
		if (sawAbility) dev.tige.coaltracker.health.Health.hit("tab.ability");
		if (forgeSeenOnce && notifyForge) {
			for (String item : ready) if (!forgeReady.contains(item)) notices.add("Forge: " + item + " is ready to collect.");
		}
		forgeSeenOnce = true;
		forgeReady = List.copyOf(ready);
		timers = List.copyOf(newTimers);
	}
}
