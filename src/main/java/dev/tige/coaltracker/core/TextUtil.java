package dev.tige.coaltracker.core;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.util.LinkedHashSet;
import java.util.Set;

/** Text helpers shared by tracking, HUD and commands. */
public final class TextUtil {
	private TextUtil() {}

	/** Removes § colour and format codes. */
	public static String strip(String s) {
		// Same result as s.replaceAll("§.", "") without compiling a regex on every call (audit P4).
		int at = s.indexOf('§');
		if (at < 0) return s;
		StringBuilder out = new StringBuilder(s.length());
		out.append(s, 0, at);
		int n = s.length();
		for (int i = at; i < n; i++) {
			char c = s.charAt(i);
			if (c == '§' && i + 1 < n && !lineEnd(s.charAt(i + 1))) {
				i++;
				if (Character.isHighSurrogate(s.charAt(i)) && i + 1 < n && Character.isLowSurrogate(s.charAt(i + 1))) i++; // "." takes a whole code point
				continue;
			}
			out.append(c);
		}
		return out.toString();
	}

	/** Characters a regex "." does not match. */
	private static boolean lineEnd(char c) {
		return c == '\n' || c == '\r' || c == '\u0085' || c == ' ' || c == ' ';
	}

	public static String fmt(double v) {
		if (v >= 1e9) return String.format("%.2fB", v / 1e9);
		if (v >= 1e6) return String.format("%.2fM", v / 1e6);
		if (v >= 1e3) return String.format("%.1fk", v / 1e3);
		return String.format("%.0f", v);
	}

	/** Reads amounts like "250000", "250k", "1.5m" or "2b". Returns -1 if it isn't one. */
	public static double parseAmount(String text) {
		String t = text.trim().toLowerCase().replace(",", "");
		if (t.isEmpty()) return -1;
		double scale = 1;
		char last = t.charAt(t.length() - 1);
		if (last == 'k') scale = 1e3;
		else if (last == 'm') scale = 1e6;
		else if (last == 'b') scale = 1e9;
		if (scale != 1) t = t.substring(0, t.length() - 1);
		try {
			double v = Double.parseDouble(t) * scale;
			return v >= 0 && !Double.isNaN(v) && !Double.isInfinite(v) ? v : -1;
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	public static String time(long ms) {
		long s = ms / 1000;
		return String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
	}

	/**
	 * The hover texts on a chat message, each one once. Hypixel puts the same sack tooltip on
	 * several parts of the "[Sacks] +N items" line ("+N" and " items"); up to 1.3.1 each copy was
	 * counted, which doubled every sack gain.
	 */
	public static Set<String> distinctHovers(Component message) {
		Set<String> out = new LinkedHashSet<>();
		for (Component part : message.toFlatList()) {
			HoverEvent hover = part.getStyle().getHoverEvent();
			if (hover instanceof HoverEvent.ShowText(Component value)) out.add(strip(value.getString()));
		}
		return out;
	}
}
