package dev.tige.coaltracker.server;

import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.hud.CardModel;

import java.util.ArrayList;
import java.util.List;

/**
 * The Server card (3.60.0): one pill-shaped row with FPS, ping, TPS and the lobby day, each with
 * a coloured status dot, split by thin dividers. Classic HUD style gets the same as one text line.
 */
public final class ServerHud {
	private ServerHud() {}

	public static final int HEIGHT = 18;
	public static final int PAD = 9, DOT = 4, DOT_GAP = 5, LABEL_GAP = 5, DIVIDER_GAP = 9;

	public static int color(ServerStats.Tone t) {
		return switch (t) {
			case GOOD -> Theme.GOOD;
			case WARN -> Theme.WARN;
			case BAD -> Theme.BAD;
			case NONE -> Theme.MUTED;
		};
	}

	/** The four items now, or example values for the HUD editor. */
	public static List<CardModel.Pill> pills(boolean sample) {
		if (sample) return List.of(
				new CardModel.Pill("FPS", "298", Theme.GOOD),
				new CardModel.Pill("PING", "88ms", Theme.WARN),
				new CardModel.Pill("TPS", "19.85", Theme.GOOD),
				new CardModel.Pill("DAY", "12", Theme.ACCENT));
		int fps = ServerStats.fps();
		int ping = ServerStats.ping();
		double tps = ServerStats.tps();
		long day = ServerStats.day();
		List<CardModel.Pill> out = new ArrayList<>(4);
		out.add(new CardModel.Pill("FPS", Integer.toString(fps), color(ServerStats.fpsTone(fps))));
		out.add(new CardModel.Pill("PING", ping < 0 ? "–" : ping + "ms", color(ServerStats.pingTone(ping))));
		out.add(new CardModel.Pill("TPS", ServerStats.tpsText(tps), color(ServerStats.tpsTone(tps))));
		out.add(new CardModel.Pill("DAY", day < 0 ? "–" : Long.toString(day), day < 0 ? Theme.MUTED : Theme.ACCENT));
		return out;
	}

	public static CardModel.Pills card(boolean sample) {
		List<CardModel.Pill> pills = pills(sample);
		return new CardModel.Pills(pills, width(pills), HEIGHT);
	}

	static int itemWidth(CardModel.Pill p) {
		return DOT + DOT_GAP + Ui.width(p.label(), Ui.Weight.SEMIBOLD) + LABEL_GAP + Ui.width(p.value(), Ui.Weight.SEMIBOLD);
	}

	public static int width(List<CardModel.Pill> pills) {
		int w = 2 * PAD;
		for (int i = 0; i < pills.size(); i++) {
			if (i > 0) w += 2 * DIVIDER_GAP + 1;
			w += itemWidth(pills.get(i));
		}
		return w;
	}

	/** Classic style: one line. */
	public static List<String> lines() {
		List<CardModel.Pill> pills = pills(false);
		StringBuilder sb = new StringBuilder();
		for (CardModel.Pill p : pills) {
			if (sb.length() > 0) sb.append(" §8| ");
			sb.append("§7").append(p.label()).append(' ').append(legacy(p.color())).append(p.value());
		}
		return List.of(sb.toString());
	}

	private static String legacy(int color) {
		if (color == Theme.GOOD) return "§a";
		if (color == Theme.WARN) return "§6";
		if (color == Theme.BAD) return "§c";
		return "§f";
	}
}
