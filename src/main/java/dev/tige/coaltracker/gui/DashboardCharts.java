package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.gui.Ui.Weight;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.tige.coaltracker.gui.DashboardScreen.*;

/** Pie charts and the line-graph hover readout of the dashboard: pure drawing, no screen state. Split out of {@link DashboardScreen} in 3.115.0 (CH2). */
final class DashboardCharts {
	private DashboardCharts() {}

	static final int PIE_RADIUS = 46;

	static void drawPie(GuiGraphicsExtractor g, Row.Pie pie, int ax, int y, int bx, int h, int mx, int my) {
		Paint.panel(g, ax, y, bx, y + h, Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
		List<Row.Slice> slices = pie.slices();
		double[] fractions = new double[slices.size()];
		List<Integer> colors = new ArrayList<>(slices.size());
		for (int i = 0; i < fractions.length; i++) {
			fractions[i] = slices.get(i).fraction();
			colors.add(slices.get(i).color());
		}
		double[] shares = PieMath.drawnShares(fractions);
		float cx = ax + 10 + PIE_RADIUS, cy = y + h / 2f;
		float hole = PIE_RADIUS * 0.56f;
		int lx = (int) (cx + PIE_RADIUS + 16), ly0 = y + Math.max(8, (h - slices.size() * 12) / 2);

		// Which slice is hovered (3.45.0): the ring itself, or that slice's legend line.
		int lifted = -1;
		if (mx != Integer.MIN_VALUE) {
			double dx = mx - cx, dy = my - cy, d = Math.sqrt(dx * dx + dy * dy);
			if (d <= PIE_RADIUS + PIE_LIFT && d >= hole - 1) lifted = GraphMath.sliceAtAngle(shares, dx, dy);
			else if (mx >= lx - 4 && mx < bx - 4 && my >= ly0 - 2 && my < ly0 - 2 + slices.size() * 12) lifted = (my - ly0 + 2) / 12;
			if (lifted >= 0 && (lifted >= shares.length || shares[lifted] <= 0)) lifted = -1;
		}

		if (lifted < 0) {
			Paint.pie(g, cx, cy, PIE_RADIUS, shares, colors, Theme.TRACK, Theme.PANEL, Theme.PANEL, hole);
		} else {
			// The ring without the hovered slice, then that slice alone, pushed out along its middle.
			List<Integer> rest = new ArrayList<>(colors), only = new ArrayList<>(colors.size());
			rest.set(lifted, 0);
			for (int i = 0; i < colors.size(); i++) only.add(i == lifted ? colors.get(i) : 0);
			Paint.pie(g, cx, cy, PIE_RADIUS, shares, rest, Theme.TRACK, Theme.PANEL, Theme.PANEL, hole);
			double turn = GraphMath.midTurn(shares, lifted) * 2 * Math.PI;
			float ox = (float) (Math.sin(turn) * PIE_LIFT), oy = (float) (-Math.cos(turn) * PIE_LIFT);
			Paint.pie(g, cx + ox, cy + oy, PIE_RADIUS, shares, only, Theme.TRACK, 0, Theme.PANEL, hole);
			// The share in the middle of the ring.
			Row.Slice sl = slices.get(lifted);
			Ui.centered(g, pct(shares[lifted]), cx, cy - 8, sl.color(), Weight.SEMIBOLD);
			String name = Ui.fit(stripCodes(sl.label()), Weight.REGULAR, (int) (hole * 1.7f));
			Ui.centered(g, name, cx, cy + 3, Theme.MUTED, Weight.REGULAR);
		}

		int ly = ly0;
		for (int i = 0; i < slices.size(); i++) {
			Row.Slice s = slices.get(i);
			if (i == lifted) Paint.box(g, lx - 4, ly - 2, bx - 4, ly + 10, 3f, Theme.PANEL_HOVER);
			Paint.circle(g, lx + 3, ly + 4, i == lifted ? 3.8f : 3f, s.color());
			Weight lw = i == lifted ? Weight.SEMIBOLD : Weight.REGULAR;
			int room = bx - 10 - Ui.width(s.value(), Weight.SEMIBOLD) - 6 - (lx + 11);
			Ui.text(g, Ui.fit(s.label(), lw, Math.max(20, room)), lx + 11, ly, Theme.TEXT, lw);
			Ui.right(g, s.value(), bx - 10, ly, Theme.TEXT, Weight.SEMIBOLD);
			ly += 12;
		}
	}

	/** How far, in GUI units, a hovered pie slice moves out from the centre. */
	static final float PIE_LIFT = 4f;

	private static String pct(double share) {
		double p = share * 100;
		return p >= 10 || p == 0 ? Math.round(p) + "%" : String.format(java.util.Locale.ROOT, "%.1f%%", p);
	}

	private static String stripCodes(String s) {
		return s.replaceAll("\u00a7.", "");
	}

	private static final java.time.format.DateTimeFormatter HOVER_TIME = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH);
	private static final java.time.format.DateTimeFormatter HOVER_DAY = java.time.format.DateTimeFormatter.ofPattern("MMM d, h:mm a", java.util.Locale.ENGLISH);

	/** A clock time; with the date when it was not today. */
	static String hoverClock(long wall) {
		java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli(wall).atZone(java.time.ZoneId.systemDefault());
		boolean today = t.toLocalDate().equals(java.time.LocalDate.now());
		return t.format(today ? HOVER_TIME : HOVER_DAY);
	}

	/**
	 * The hover readout on a line graph (3.45.0, idea V3): a guide line at the nearest point, a dot
	 * on it, and a small box with the exact value and when it happened.
	 */
	static void drawGraphHover(GuiGraphicsExtractor g, Row.Graph gr, int x0, int y0, int x1, int y1, int mx, int my) {
		double[] v = gr.values();
		int i = GraphMath.indexAt(mx, x0, x1, v.length);
		if (i < 0 || my < y0 - 14 || my > y1 + 4) return;
		GraphMath.Range r = GraphMath.range(v, true);
		float px = (float) GraphMath.xOf(i, x0, x1, v.length);
		float py = (float) GraphMath.yOf(v[i], r, y0 + 0.6, y1 - 0.6);
		Paint.box(g, px - 0.5f, y0, px + 0.5f, y1, 0f, Theme.alpha(Theme.TEXT, 0x55));
		Paint.circle(g, px, py, 3.2f, Theme.PANEL);
		Paint.circle(g, px, py, 2.3f, gr.color());

		String value = gr.format() != null ? gr.format().apply(v[i]) : dev.tige.coaltracker.core.TextUtil.fmt(v[i]);
		String when = GraphMath.when(i, gr.wall(), gr.mined(), DashboardCharts::hoverClock);
		int w = Math.max(Ui.width(value, Weight.SEMIBOLD), when.isEmpty() ? 0 : Ui.width(when, Weight.REGULAR)) + 12;
		int bh = when.isEmpty() ? 14 : 25;
		// Beside the guide line, on whichever side has room, inside the graph so nothing covers it.
		float tx = px + 6 + w <= x1 ? px + 6 : px - 6 - w;
		tx = Math.max(x0, tx);
		float ty = Math.max(y0, Math.min(y1 - bh, py - bh / 2f));
		Paint.panel(g, tx, ty, tx + w, ty + bh, 4f, Theme.PANEL_2, Theme.alpha(gr.color(), 0x90));
		Ui.text(g, value, tx + 6, ty + 3, Theme.TEXT, Weight.SEMIBOLD);
		if (!when.isEmpty()) Ui.text(g, when, tx + 6, ty + 14, Theme.MUTED, Weight.REGULAR);
	}
}
