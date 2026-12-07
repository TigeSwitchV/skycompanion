package dev.tige.coaltracker.discord;

import dev.tige.coaltracker.core.TextUtil;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;

/**
 * Chart images for the Discord posts (3.61.0, decisions DS9 to DS14). Drawn by the mod with Java2D
 * into a PNG that is uploaded with the webhook message, so no chart service ever sees the numbers.
 * Dark cards in the dashboard's colours, bundled Inter font. No Minecraft classes, so it is tested.
 */
public final class DiscordChart {
	private DiscordChart() {}

	public static final int W = 1200, H = 480;

	static final Color BG = new Color(0x111318);
	static final Color CARD = new Color(0x1A1D24);
	static final Color GRID = new Color(0x2A2E38);
	static final Color TEXT = new Color(0xE8EAEE);
	static final Color MUTED = new Color(0x8D929C);
	static final Color ACCENT = new Color(0xFFB02E);
	static final Color BLUE = new Color(0x3B9EFF);
	static final Color GREEN = new Color(0x4CC38A);
	static final Color MISC = new Color(0x5B606B);

	/** One pie slice / bar segment. */
	public record Slice(String label, double value, Color color) {}

	/** Coins per day for one activity, Monday first. */
	public record DayBars(String label, double[] coins, Color color) {}

	private static Font regular, bold;

	private static Font font(boolean b, float size) {
		if (regular == null) {
			regular = load("/assets/coaltracker/font/inter-regular.ttf");
			bold = load("/assets/coaltracker/font/inter-semibold.ttf");
		}
		Font f = b ? bold : regular;
		return f == null ? new Font(Font.SANS_SERIF, b ? Font.BOLD : Font.PLAIN, Math.round(size)) : f.deriveFont(size);
	}

	private static Font load(String path) {
		try (InputStream in = DiscordChart.class.getResourceAsStream(path)) {
			return in == null ? null : Font.createFont(Font.TRUETYPE_FONT, in);
		} catch (Exception e) {
			return null;
		}
	}

	private static Graphics2D canvas(BufferedImage img) {
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setColor(BG);
		g.fillRect(0, 0, img.getWidth(), img.getHeight());
		return g;
	}

	private static void card(Graphics2D g, int x, int y, int w, int h, String title) {
		g.setColor(CARD);
		g.fill(new RoundRectangle2D.Double(x, y, w, h, 28, 28));
		g.setColor(TEXT);
		g.setFont(font(true, 30f));
		g.drawString(title, x + 24, y + 48);
	}

	/**
	 * Session image: coins/hr over the session's active time (left, with the average dashed) and drops
	 * by coins (right, pie). {@code rate} is evenly spread over {@code activeMs}; {@code average} 0 = none.
	 */
	public static byte[] session(String rateTitle, double[] rate, long activeMs, double average, List<Slice> slices) {
		BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = canvas(img);
		int gap = 16, lw = 740;
		card(g, gap, gap, lw - gap, H - 2 * gap, rateTitle);
		lineChart(g, gap + 24, gap + 84, lw - gap - 48, H - 2 * gap - 130, rate, null, activeMs, average);
		card(g, lw + gap, gap, W - lw - 2 * gap, H - 2 * gap, "Drops by coins");
		pie(g, lw + gap, gap + 70, W - lw - 2 * gap, H - 2 * gap - 70, slices);
		g.dispose();
		return png(img);
	}

	/**
	 * Weekly image: coins per day stacked by activity (left) and coins/hr per day against last week
	 * (right). Arrays are Monday to Sunday; NaN = nothing played that day.
	 */
	public static byte[] weekly(List<DayBars> bars, double[] perHour, double[] lastWeekPerHour) {
		BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = canvas(img);
		int gap = 16, lw = 620;
		card(g, gap, gap, lw - gap, H - 2 * gap, "Coins per day");
		g.setFont(font(true, 30f));
		int titleEnd = gap + 24 + g.getFontMetrics().stringWidth("Coins per day") + 24;
		stackedBars(g, gap + 24, gap + 84, lw - gap - 48, H - 2 * gap - 130, bars, titleEnd);
		card(g, lw + gap, gap, W - lw - 2 * gap, H - 2 * gap, "Coins/hr");
		dayLines(g, lw + gap + 24, gap + 84, W - lw - 2 * gap - 48, H - 2 * gap - 130, perHour, lastWeekPerHour);
		g.dispose();
		return png(img);
	}

	private static final String[] DAYS = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

	/** Axis label without needless zeros: 15M, 3.75M, 700k. */
	static String axis(double v) {
		return TextUtil.fmt(v).replaceAll("\\.00(?=[^0-9]|$)", "").replaceAll("(\\.\\d)0(?=[^0-9]|$)", "$1");
	}

	/** Y axis grid with labels; returns the left inset taken by the labels. */
	private static int yAxis(Graphics2D g, int x, int y, int w, int h, double max) {
		g.setFont(font(false, 21f));
		FontMetrics fm = g.getFontMetrics();
		int labelW = 0;
		for (int i = 0; i <= 4; i++) labelW = Math.max(labelW, fm.stringWidth(axis(max * i / 4)));
		int inset = labelW + 12;
		g.setStroke(new BasicStroke(1f));
		for (int i = 0; i <= 4; i++) {
			int yy = y + h - (int) Math.round(h * i / 4.0);
			g.setColor(GRID);
			g.drawLine(x + inset, yy, x + w, yy);
			g.setColor(MUTED);
			String s = axis(max * i / 4);
			g.drawString(s, x + inset - 8 - fm.stringWidth(s), yy + 5);
		}
		return inset;
	}

	/** A round number at or above {@code v} for the top of an axis. */
	static double niceMax(double v) {
		if (!(v > 0)) return 1;
		double p = Math.pow(10, Math.floor(Math.log10(v)));
		for (double m : new double[]{1, 1.2, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10}) if (m * p >= v) return m * p;
		return 10 * p;
	}

	private static void lineChart(Graphics2D g, int x, int y, int w, int h, double[] v, double[] unused, long activeMs, double avg) {
		double max = avg;
		for (double d : v) max = Math.max(max, d);
		max = niceMax(max * 1.05);
		int inset = yAxis(g, x, y, w, h, max);
		int px = x + inset, pw = w - inset;
		// x labels: minutes of active time
		g.setColor(MUTED);
		g.setFont(font(false, 21f));
		FontMetrics fm = g.getFontMetrics();
		for (int i = 0; i <= 4; i++) {
			String s = TextUtil.time(activeMs * i / 4).replaceAll(":\\d\\d$", "");
			int xx = px + (int) Math.round(pw * i / 4.0) - fm.stringWidth(s) / 2;
			g.drawString(s, Math.max(px - 10, Math.min(x + w - fm.stringWidth(s), xx)), y + h + 32);
		}
		if (v.length < 2) {
			g.setColor(MUTED);
			g.drawString("Not enough samples for a graph", px + 20, y + h / 2);
			return;
		}
		Path2D line = new Path2D.Double();
		Path2D area = new Path2D.Double();
		for (int i = 0; i < v.length; i++) {
			double xx = px + pw * i / (double) (v.length - 1);
			double yy = y + h - h * Math.max(0, v[i]) / max;
			if (i == 0) { line.moveTo(xx, yy); area.moveTo(xx, y + h); }
			else line.lineTo(xx, yy);
			area.lineTo(xx, yy);
		}
		area.lineTo(px + pw, y + h);
		area.closePath();
		g.setPaint(new GradientPaint(0, y, new Color(0x66FFB02E, true), 0, y + h, new Color(0x00FFB02E, true)));
		g.fill(area);
		g.setColor(ACCENT);
		g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(line);
		if (avg > 0) {
			int yy = (int) Math.round(y + h - h * avg / max);
			g.setColor(TEXT);
			g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{10f, 8f}, 0f));
			g.drawLine(px, yy, px + pw, yy);
			g.setFont(font(true, 20f));
			String s = "your average " + TextUtil.fmt(avg) + "/hr";
			int sw = g.getFontMetrics().stringWidth(s);
			int ly = yy - 8 < y + 14 ? yy + 20 : yy - 8;
			g.setColor(CARD);
			g.fillRect(px + pw - sw - 10, ly - 15, sw + 8, 20);
			g.setColor(TEXT);
			g.drawString(s, px + pw - sw - 6, ly);
		}
	}

	private static void pie(Graphics2D g, int x, int y, int w, int h, List<Slice> slices) {
		double total = 0;
		for (Slice s : slices) total += Math.max(0, s.value());
		if (total <= 0) {
			g.setColor(MUTED);
			g.setFont(font(false, 21f));
			g.drawString("No drops priced", x + 24, y + h / 2);
			return;
		}
		int d = Math.min(w - 48, h - 50 - 34 * slices.size());
		d = Math.max(120, Math.min(d, 260));
		int cx = x + w / 2, cy = y + 10 + d / 2;
		double start = 90;
		for (Slice s : slices) {
			double ext = -360 * Math.max(0, s.value()) / total;
			g.setColor(s.color());
			g.fill(new Arc2D.Double(cx - d / 2.0, cy - d / 2.0, d, d, start, ext, Arc2D.PIE));
			start += ext;
		}
		// donut hole + separators
		g.setColor(CARD);
		double hole = d * 0.56;
		g.fill(new java.awt.geom.Ellipse2D.Double(cx - hole / 2, cy - hole / 2, hole, hole));
		g.setFont(font(true, 28f));
		String t = TextUtil.fmt(total);
		g.setColor(TEXT);
		g.drawString(t, cx - g.getFontMetrics().stringWidth(t) / 2, cy + 10);
		int ly = cy + d / 2 + 34;
		for (Slice s : slices) {
			g.setColor(s.color());
			g.fill(new RoundRectangle2D.Double(x + 28, ly - 13, 14, 14, 5, 5));
			g.setColor(TEXT);
			g.setFont(font(false, 21f));
			String lab = s.label();
			g.drawString(lab, x + 50, ly);
			g.setFont(font(true, 21f));
			String pct = String.format(java.util.Locale.ROOT, "%s  %.0f%%", TextUtil.fmt(s.value()), 100 * s.value() / total);
			g.drawString(pct, x + w - 28 - g.getFontMetrics().stringWidth(pct), ly);
			ly += 34;
		}
	}

	private static void stackedBars(Graphics2D g, int x, int y, int w, int h, List<DayBars> bars, int titleEnd) {
		double[] tot = new double[7];
		for (DayBars b : bars) for (int i = 0; i < 7; i++) tot[i] += Math.max(0, b.coins()[i]);
		double max = 0;
		for (double t : tot) max = Math.max(max, t);
		max = niceMax(max * 1.05);
		// Legend: beside the title when it fits there, else in rows under the title (never over it).
		g.setFont(font(false, 21f));
		FontMetrics lfm = g.getFontMetrics();
		int[] itemW = new int[bars.size()];
		int total = 0;
		for (int i = 0; i < bars.size(); i++) {
			itemW[i] = LEGEND_SWATCH + lfm.stringWidth(bars.get(i).label());
			total += itemW[i] + (i > 0 ? LEGEND_GAP : 0);
		}
		if (total <= x + w - titleEnd) {
			int lx = x + w - total;
			for (int i = 0; i < bars.size(); i++) {
				legendItem(g, lx, y - 30, bars.get(i));
				lx += itemW[i] + LEGEND_GAP;
			}
		} else {
			int rows = legendRows(itemW, w);
			int lx = x, ly = y + 4, rowH = 30;
			for (int i = 0; i < bars.size(); i++) {
				if (lx > x && lx + itemW[i] > x + w) { lx = x; ly += rowH; }
				legendItem(g, lx, ly, bars.get(i));
				lx += itemW[i] + LEGEND_GAP;
			}
			int shift = rows * rowH + 10;
			y += shift;
			h -= shift;
		}
		int inset = yAxis(g, x, y, w, h, max);
		int px = x + inset, pw = w - inset;
		double slot = pw / 7.0, bw = slot * 0.58;
		g.setFont(font(false, 21f));
		FontMetrics fm = g.getFontMetrics();
		for (int i = 0; i < 7; i++) {
			double bx = px + slot * i + (slot - bw) / 2, base = y + h;
			for (DayBars b : bars) {
				double v = Math.max(0, b.coins()[i]);
				if (v <= 0) continue;
				double bh = h * v / max;
				g.setColor(b.color());
				g.fill(new java.awt.geom.Rectangle2D.Double(bx, base - bh, bw, bh));
				base -= bh;
			}
			if (tot[i] > 0) {
				// round the top a little
				g.setColor(MUTED);
				g.setFont(font(true, 18f));
				String s = axis(tot[i]);
				g.drawString(s, (int) (bx + bw / 2 - g.getFontMetrics().stringWidth(s) / 2.0), (int) base - 6);
				g.setFont(font(false, 21f));
			}
			g.setColor(MUTED);
			g.drawString(DAYS[i], (int) (px + slot * i + slot / 2 - fm.stringWidth(DAYS[i]) / 2.0), y + h + 32);
		}
	}

	private static final int LEGEND_SWATCH = 24, LEGEND_GAP = 18;

	/** Rows the legend needs when it wraps inside width {@code w}. */
	static int legendRows(int[] itemW, int w) {
		int rows = itemW.length == 0 ? 0 : 1, used = 0;
		for (int iw : itemW) {
			if (used > 0 && used + iw > w) { rows++; used = 0; }
			used += iw + LEGEND_GAP;
		}
		return rows;
	}

	/** Swatch and label; {@code baseline} is the text baseline. */
	private static void legendItem(Graphics2D g, int x, int baseline, DayBars b) {
		g.setColor(b.color());
		g.fill(new RoundRectangle2D.Double(x, baseline - 16, 16, 16, 4, 4));
		g.setColor(TEXT);
		g.drawString(b.label(), x + LEGEND_SWATCH, baseline);
	}

	private static void dayLines(Graphics2D g, int x, int y, int w, int h, double[] now, double[] before) {
		double max = 0;
		for (double d : now) if (!Double.isNaN(d)) max = Math.max(max, d);
		for (double d : before) if (!Double.isNaN(d)) max = Math.max(max, d);
		max = niceMax(max * 1.05);
		int inset = yAxis(g, x, y, w, h, max);
		int px = x + inset, pw = w - inset;
		g.setFont(font(false, 21f));
		FontMetrics fm = g.getFontMetrics();
		for (int i = 0; i < 7; i++) {
			g.setColor(MUTED);
			int xx = px + (int) Math.round(pw * (i + 0.5) / 7.0);
			g.drawString(DAYS[i], xx - fm.stringWidth(DAYS[i]) / 2, y + h + 32);
		}
		series(g, px, y, pw, h, before, max, MISC, true);
		series(g, px, y, pw, h, now, max, BLUE, false);
		// legend
		g.setFont(font(false, 21f));
		int lx = x + w;
		String[] labels = {"last week", "this week"};
		Color[] colors = {MISC, BLUE};
		for (int i = 0; i < 2; i++) {
			int sw = g.getFontMetrics().stringWidth(labels[1 - i]);
			lx -= sw;
			g.setColor(TEXT);
			g.drawString(labels[1 - i], lx, y - 30);
			lx -= 22;
			g.setColor(colors[1 - i]);
			g.fillOval(lx, y - 46, 16, 16);
			lx -= 18;
		}
	}

	private static void series(Graphics2D g, int px, int y, int pw, int h, double[] v, double max, Color c, boolean dashed) {
		g.setColor(c);
		g.setStroke(dashed ? new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{8f, 8f}, 0f)
				: new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		Path2D p = null;
		for (int i = 0; i < 7; i++) {
			if (Double.isNaN(v[i])) { if (p != null) g.draw(p); p = null; continue; }
			double xx = px + pw * (i + 0.5) / 7.0, yy = y + h - h * v[i] / max;
			if (p == null) { p = new Path2D.Double(); p.moveTo(xx, yy); } else p.lineTo(xx, yy);
			g.fill(new java.awt.geom.Ellipse2D.Double(xx - 5, yy - 5, 10, 10));
		}
		if (p != null) g.draw(p);
	}

	static byte[] png(BufferedImage img) {
		try {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			ImageIO.write(img, "png", out);
			return out.toByteArray();
		} catch (Exception e) {
			return new byte[0];
		}
	}
}
