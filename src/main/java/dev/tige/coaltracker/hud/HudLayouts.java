package dev.tige.coaltracker.hud;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.data.Activity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HUD layout per activity (G27, 3.34.0). "Anywhere" is the old single layout ({@link Config#hud}), so older
 * jars keep reading it; each activity has its own copy in {@link Config#hudLayouts}, made from Anywhere the
 * first time it is needed. No game classes, so it can be tested directly.
 */
public final class HudLayouts {
	private HudLayouts() {}

	public static final String ANYWHERE = "anywhere";
	/** Layout keys in editor order. Activity keys never change (see {@link Activity}). */
	public static final List<String> KEYS = keys();

	/** Anywhere, then every skill in table order (CH1). */
	private static List<String> keys() {
		List<String> k = new java.util.ArrayList<>();
		k.add(ANYWHERE);
		for (Activity a : Activity.values()) k.add(a.key);
		return List.copyOf(k);
	}

	public static String label(String key) {
		if (ANYWHERE.equals(key)) return "Anywhere";
		return Activity.of(key).label;
	}

	/**
	 * The layout that should be live: the running session's activity while one is being tracked here,
	 * otherwise Anywhere. With the setting off, always Anywhere (the pre-3.34.0 behaviour).
	 */
	public static String liveKey(boolean perActivity, Activity running) {
		if (!perActivity || running == null) return ANYWHERE;
		return running.key;
	}

	/** The placements of one layout, by card id. A missing activity layout starts as a copy of Anywhere. */
	public static Map<String, HudPlacement> layout(Config cfg, String key) {
		if (key == null || ANYWHERE.equals(key) || !KEYS.contains(key)) return cfg.hud;
		Map<String, HudPlacement> m = cfg.hudLayouts.get(key);
		if (m == null) {
			m = copyOf(cfg.hud);
			// The tracker's Anywhere place may still live only in hudX/hudY (configs from before 2.x elements).
			if (!m.containsKey("summary")) m.put("summary", new HudPlacement(cfg.hudX, cfg.hudY, 1f, true));
			cfg.hudLayouts.put(key, m);
		}
		return m;
	}

	/** Replaces layout {@code to} with a copy of layout {@code from}. */
	public static void copy(Config cfg, String from, String to) {
		if (from.equals(to)) return;
		Map<String, HudPlacement> src = copyOf(layout(cfg, from));
		if (ANYWHERE.equals(from) && !src.containsKey("summary")) src.put("summary", new HudPlacement(cfg.hudX, cfg.hudY, 1f, true));
		if (ANYWHERE.equals(to)) {
			cfg.hud.clear();
			cfg.hud.putAll(src);
			HudPlacement s = src.get("summary");
			if (s != null) { cfg.hudX = s.x; cfg.hudY = s.y; }
		} else {
			cfg.hudLayouts.put(to, src);
		}
	}

	static Map<String, HudPlacement> copyOf(Map<String, HudPlacement> m) {
		Map<String, HudPlacement> out = new LinkedHashMap<>();
		for (var e : m.entrySet()) {
			HudPlacement p = e.getValue();
			if (p != null) out.put(e.getKey(), new HudPlacement(p.x, p.y, p.scale, p.visible));
		}
		return out;
	}
}
