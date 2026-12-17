package dev.tige.coaltracker.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

import java.util.List;

/**
 * Shapes for the dashboard and HUD, drawn at the screen's real resolution instead of the coarser
 * GUI scale: rounded boxes with smooth (anti-aliased) corners, outlines, soft shadows, sparklines
 * and pies. Everything is made of the game's ordinary flat fills, so it runs on whichever
 * renderer the game uses (OpenGL or Vulkan) with no textures or shaders of our own.
 * Positions and sizes are in GUI units, like every other drawing call.
 */
public final class Paint {
	private Paint() {}

	/** Switches the pose to screen pixels. Returns pixels per GUI unit; call {@link #end} after. */
	private static float begin(GuiGraphicsExtractor g) {
		float s = Ui.pixelScale(g);
		g.pose().pushMatrix();
		g.pose().scale(1f / s, 1f / s);
		return s;
	}

	private static void end(GuiGraphicsExtractor g) {
		g.pose().popMatrix();
	}

	private static int px(float v, float s) {
		return Math.round(v * s);
	}

	// ---- boxes ----------------------------------------------------------------------------------

	/** A filled box with rounded corners. */
	public static void box(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float radius, int color) {
		if ((color >>> 24) == 0) return;
		float s = begin(g);
		fillPx(g, px(x0, s), px(y0, s), px(x1, s), px(y1, s), px(radius, s), color);
		end(g);
	}

	/** A one-pixel outline of a rounded box, drawn just inside its edge. */
	public static void outline(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float radius, int color) {
		if ((color >>> 24) == 0) return;
		float s = begin(g);
		outlinePx(g, px(x0, s), px(y0, s), px(x1, s), px(y1, s), px(radius, s), Math.max(1, Math.round(s / 2.5f)), color);
		end(g);
	}

	/** A box with a border: the usual card. */
	public static void panel(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float radius, int fill, int border) {
		float s = begin(g);
		int a = px(x0, s), b = px(y0, s), c = px(x1, s), d = px(y1, s), r = px(radius, s);
		fillPx(g, a, b, c, d, r, fill);
		if ((border >>> 24) != 0) outlinePx(g, a, b, c, d, r, Math.max(1, Math.round(s / 2.5f)), border);
		end(g);
	}

	/** A soft shadow around a rounded box, fading out over {@code size} GUI units. */
	public static void shadow(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float radius, float size, int color) {
		float s = begin(g);
		int a = px(x0, s), b = px(y0, s), c = px(x1, s), d = px(y1, s);
		int r = Math.max(0, Math.min(px(radius, s), Math.min(c - a, d - b) / 2));
		int n = Math.max(1, px(size, s));
		nine(g, Baked.shadow(r, n), r + n, a - n, b - n, c + n, d + n, color, false);
		end(g);
	}

	/** The SkyCompanion logo (3.40.0), {@code size} GUI units square, painted at screen resolution. */
	public static void logo(GuiGraphicsExtractor g, float x, float y, float size, int color) {
		float s = begin(g);
		int n = Math.max(4, px(size, s));
		piece(g, Baked.logo(n), px(x, s), px(y, s), n, n, 0, 0, n, n, color);
		end(g);
	}

	/** A filled circle. */
	public static void circle(GuiGraphicsExtractor g, float cx, float cy, float radius, int color) {
		box(g, cx - radius, cy - radius, cx + radius, cy + radius, radius, color);
	}

	private static void piece(GuiGraphicsExtractor g, Baked.Tex t, int x, int y, int w, int h, int u, int v, int uw, int vh, int color) {
		if (w <= 0 || h <= 0) return;
		g.blit(RenderPipelines.GUI_TEXTURED, t.id(), x, y, u, v, w, h, uw, vh, t.width(), t.height(), color);
	}

	/** Draws a nine-slice texture (corner size c, texture 2c+1) over a pixel rectangle; the centre only when asked. */
	static void nine(GuiGraphicsExtractor g, Baked.Tex t, int c, int x0, int y0, int x1, int y1, int color, boolean centre) {
		int m = c + 1;
		piece(g, t, x0, y0, c, c, 0, 0, c, c, color);
		piece(g, t, x1 - c, y0, c, c, m, 0, c, c, color);
		piece(g, t, x0, y1 - c, c, c, 0, m, c, c, color);
		piece(g, t, x1 - c, y1 - c, c, c, m, m, c, c, color);
		piece(g, t, x0 + c, y0, x1 - x0 - 2 * c, c, c, 0, 1, c, color);
		piece(g, t, x0 + c, y1 - c, x1 - x0 - 2 * c, c, c, m, 1, c, color);
		piece(g, t, x0, y0 + c, c, y1 - y0 - 2 * c, 0, c, c, 1, color);
		piece(g, t, x1 - c, y0 + c, c, y1 - y0 - 2 * c, m, c, c, 1, color);
		if (centre && x1 - x0 > 2 * c && y1 - y0 > 2 * c) g.fill(x0 + c, y0 + c, x1 - c, y1 - c, color);
	}

	static void fillPx(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int r, int color) {
		int w = x1 - x0, h = y1 - y0;
		if (w <= 0 || h <= 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		if (r == 0) {
			g.fill(x0, y0, x1, y1, color);
			return;
		}
		nine(g, Baked.box(r), r, x0, y0, x1, y1, color, true);
	}

	static void outlinePx(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int r, int t, int color) {
		int w = x1 - x0, h = y1 - y0;
		if (w <= 0 || h <= 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		t = Math.max(1, Math.min(t, Math.min(w, h) / 2));
		if (r <= t) {
			g.fill(x0, y0, x1, y0 + t, color);
			g.fill(x0, y1 - t, x1, y1, color);
			g.fill(x0, y0 + t, x0 + t, y1 - t, color);
			g.fill(x1 - t, y0 + t, x1, y1 - t, color);
			return;
		}
		nine(g, Baked.ring(r, t), r, x0, y0, x1, y1, color, false);
	}

	// ---- lines and icons ------------------------------------------------------------------------

	/** A straight line about {@code width} GUI units thick. */
	public static void line(GuiGraphicsExtractor g, float ax, float ay, float bx, float by, float width, int color) {
		float s = begin(g);
		float x0 = ax * s, y0 = ay * s, x1 = bx * s, y1 = by * s;
		int t = Math.max(1, Math.round(width * s));
		int steps = Math.max(1, Math.round(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));
		for (int i = 0; i <= steps; i++) {
			int x = Math.round(x0 + (x1 - x0) * i / steps - t / 2f), y = Math.round(y0 + (y1 - y0) * i / steps - t / 2f);
			g.fill(x, y, x + t, y + t, color);
		}
		end(g);
	}

	/** The close button's cross. */
	public static void cross(GuiGraphicsExtractor g, float cx, float cy, float half, int color) {
		line(g, cx - half, cy - half, cx + half, cy + half, 0.75f, color);
		line(g, cx - half, cy + half, cx + half, cy - half, 0.75f, color);
	}

	/** The search box's magnifying glass. */
	public static void magnifier(GuiGraphicsExtractor g, float cx, float cy, int color, int background) {
		circle(g, cx, cy, 3f, color);
		circle(g, cx, cy, 2.1f, background);
		line(g, cx + 2.2f, cy + 2.2f, cx + 4f, cy + 4f, 0.8f, color);
	}

	// ---- charts ---------------------------------------------------------------------------------

	/**
	 * A line graph filling its box: a smooth line, a fading area under it and a dot on the last
	 * value. With {@code fromZero} the bottom of the box is 0, otherwise the line uses the full
	 * height between the lowest and highest value.
	 */
	public static void sparkline(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, double[] values, int color, boolean fromZero) {
		if (values == null || values.length < 2) return;
		float s = begin(g);
		int a = px(x0, s), b = px(y0, s), c = px(x1, s), d = px(y1, s);
		int w = c - a, h = d - b;
		if (w >= 2 && h >= 2) {
			int lw = Math.max(1, Math.round(s * 0.6f));
			// PF6: the picture's name is looked up, not built, and its pixels are only worked out when it is new.
			String key = SPARK_KEYS.key(values, w, h, lw, fromZero);
			Baked.Tex t = Baked.cachedChart(key);
			if (t == null) {
				GraphMath.Range range = GraphMath.range(values, fromZero);
				t = Baked.chart(key, w, h, sparkPixels(values, w, h, lw, range.lo(), range.hi()));
			}
			g.blit(RenderPipelines.GUI_TEXTURED, t.id(), a, b, 0, 0, w, h, w, h, t.width(), t.height(), color | 0xFF000000);
		}
		end(g);
	}

	static final SparkKeys SPARK_KEYS = new SparkKeys();

	/**
	 * The last few sparkline picture names (PF6, 4.0.0-beta.27). A HUD card draws the same line every frame,
	 * so the name ("spark" + values hash + size) is built once and found again by the same hash and size,
	 * instead of being built as new text each frame. Same names as before, so the same cached pictures.
	 */
	static final class SparkKeys {
		static final int SIZE = 16;
		private final int[] hash = new int[SIZE], w = new int[SIZE], h = new int[SIZE], lw = new int[SIZE];
		private final boolean[] zero = new boolean[SIZE];
		private final String[] text = new String[SIZE];
		private int next = 0;

		String key(double[] values, int width, int height, int line, boolean fromZero) {
			int hv = java.util.Arrays.hashCode(values);
			for (int i = 0; i < SIZE; i++)
				if (text[i] != null && hash[i] == hv && w[i] == width && h[i] == height && lw[i] == line && zero[i] == fromZero) return text[i];
			String k = "spark" + hv + "_" + width + "x" + height + "_" + line + (fromZero ? "z" : "");
			hash[next] = hv;
			w[next] = width;
			h[next] = height;
			lw[next] = line;
			zero[next] = fromZero;
			text[next] = k;
			next = (next + 1) % SIZE;
			return k;
		}
	}

	/**
	 * The pixels of a sparkline, white with alpha: the line (with smooth edges), a fading area
	 * under it and a dot on the last value.
	 */
	static java.util.function.IntBinaryOperator sparkPixels(double[] values, int w, int h, int lw, double lo, double hi) {
		int n = values.length;
		double[] yAt = new double[w];
		for (int x = 0; x < w; x++) {
			double at = x * (n - 1) / (double) (w - 1);
			int i = Math.min(n - 2, (int) at);
			double f = at - i;
			f = f * f * (3 - 2 * f);
			double v = values[i] + (values[i + 1] - values[i]) * f;
			yAt[x] = lw + (h - 2.0 * lw - 1) * (1 - (v - lo) / (hi - lo));
		}
		double dot = Math.max(2, lw + 1);
		double dx = w - 1 - dot, dy = yAt[w - 1];
		return (x, y) -> {
			double cy = yAt[x];
			double lo2 = Math.min(cy, x > 0 ? yAt[x - 1] : cy), hi2 = Math.max(cy, x > 0 ? yAt[x - 1] : cy);
			double dist = y + 0.5 < lo2 ? lo2 - (y + 0.5) : y + 0.5 > hi2 ? (y + 0.5) - hi2 : 0;
			double line = Math.max(0, Math.min(1, lw / 2.0 + 0.5 - dist));
			double area = y + 0.5 > cy ? 0.38 * (1 - (y - cy) / Math.max(1, h - cy)) : 0;
			double rd = Math.hypot(x + 0.5 - dx, y + 0.5 - dy);
			double dotCov = Math.max(0, Math.min(1, dot + 0.5 - rd));
			double cov = Math.max(Math.max(line, area), dotCov);
			int al = (int) Math.round(cov * 255);
			return (al << 24) | 0xFFFFFF;
		};
	}

	/**
	 * A pie (or a ring, with a hole) of slices in true proportion, starting at the top and going
	 * clockwise, with smooth edges. {@code shares} come from {@link PieMath#drawnShares}.
	 */
	public static void pie(GuiGraphicsExtractor g, float cx, float cy, float radius, double[] shares, List<Integer> colors,
			int emptyColor, int gapColor, int holeColor, float holeRadius) {
		// Rounded so the picture is only repainted when a slice visibly changes.
		shares = shares.clone();
		for (int i = 0; i < shares.length; i++) shares[i] = Math.round(shares[i] * 1000) / 1000.0;
		final double[] cut = shares;
		boolean empty = true;
		for (double v : shares) if (v > 0) empty = false;
		final boolean none = empty;
		float s = begin(g);
		int ox = px(cx, s), oy = px(cy, s), r = px(radius, s), hole = px(holeRadius, s);
		int size = 2 * r;
		String key = "pie" + java.util.Arrays.hashCode(shares) + colors.hashCode() + "_" + r + "_" + hole + "_" + emptyColor + "_" + gapColor;
		Baked.Tex t = Baked.chart(key, size, size, (x, y) -> {
			// 3x3 samples per pixel for smooth edges.
			int a = 0, rr = 0, gg = 0, bb = 0;
			for (int sy = 0; sy < 3; sy++) for (int sx = 0; sx < 3; sx++) {
				double px = x + (sx + 0.5) / 3 - r, py = y + (sy + 0.5) / 3 - r;
				double d2 = px * px + py * py;
				if (d2 > (double) r * r || d2 < (double) hole * hole) continue;
				int col;
				if (none) col = emptyColor;
				else {
					int slice = PieMath.sliceAt(cut, px, py);
					col = slice < 0 ? gapColor : colors.get(slice);
				}
				if ((col >>> 24) == 0) continue;
				a++;
				rr += (col >> 16) & 0xFF;
				gg += (col >> 8) & 0xFF;
				bb += col & 0xFF;
			}
			if (a == 0) return 0;
			return ((a * 255 / 9) << 24) | ((rr / a) << 16) | ((gg / a) << 8) | (bb / a);
		});
		g.blit(RenderPipelines.GUI_TEXTURED, t.id(), ox - r, oy - r, 0, 0, size, size, size, size, t.width(), t.height(), 0xFFFFFFFF);
		end(g);
	}
}
