package dev.tige.skycompanion.loader;

/** Version numbers like "3.67.0" (an optional "v" in front and "+26.2" behind are ignored). Pure, tested. */
public final class Versions {
	private Versions() {}

	/** "v3.67.0+26.2" -> "3.67.0". */
	public static String clean(String v) {
		if (v == null) return "";
		String s = v.trim();
		if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
		int plus = s.indexOf('+');
		return plus >= 0 ? s.substring(0, plus) : s;
	}

	/** Negative if a is older than b, 0 if equal, positive if newer. Missing parts count as 0. */
	public static int compare(String a, String b) {
		String[] x = clean(a).split("\\."), y = clean(b).split("\\.");
		for (int i = 0; i < Math.max(x.length, y.length); i++) {
			int c = Long.compare(part(x, i), part(y, i));
			if (c != 0) return c;
		}
		return 0;
	}

	private static long part(String[] p, int i) {
		if (i >= p.length) return 0;
		try {
			return Long.parseLong(p[i].replaceAll("[^0-9].*$", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** The jar name the build uses: skycompanion-3.67.0+26.2.jar. */
	public static String jarName(String version, String mcVersion) {
		return "skycompanion-" + clean(version) + "+" + mcVersion + ".jar";
	}
}
