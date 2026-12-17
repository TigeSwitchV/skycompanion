package dev.tige.coaltracker.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntBinaryOperator;

/**
 * Small textures the mod paints itself, once, and then draws with a single call each: rounded
 * corners, outlines and soft shadows (as nine-slice pieces), and the HUD and dashboard graphs and
 * pies (repainted only when their numbers change). The game checks every drawn piece against the
 * ones before it, so drawing a shape as a few textured pieces instead of hundreds of one-pixel
 * fills is what keeps the menus and HUD fast (3.0.1).
 * Textures are white with an alpha, so one texture serves every colour. Render thread only.
 */
public final class Baked {
	private Baked() {}

	/** A painted texture: where it is and its size in pixels. */
	public record Tex(Identifier id, int width, int height) {}

	private static final Map<String, Tex> SHAPES = new HashMap<>();
	private static final int MAX_CHARTS = 48;
	private static final LinkedHashMap<String, Tex> CHARTS = new LinkedHashMap<>(16, 0.75f, true);
	private static int counter = 0;

	/** Paints a texture from a function giving each pixel's ARGB colour. */
	static Tex paint(String label, int w, int h, IntBinaryOperator argb) {
		NativeImage img = new NativeImage(Math.max(1, w), Math.max(1, h), true);
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setPixel(x, y, argb.applyAsInt(x, y));
		Identifier id = Identifier.fromNamespaceAndPath("coaltracker", "baked/" + label + "_" + (counter++));
		DynamicTexture tex = new DynamicTexture(() -> "coaltracker " + label, img);
		Minecraft.getInstance().getTextureManager().register(id, tex);
		return new Tex(id, Math.max(1, w), Math.max(1, h));
	}

	private static int white(double coverage) {
		int a = (int) Math.round(Math.max(0, Math.min(1, coverage)) * 255);
		return (a << 24) | 0xFFFFFF;
	}

	/**
	 * Coverage of pixel (x, y) of a (2c+1)-square nine-slice texture by a rounded box of radius
	 * {@code c} filling it: the middle row and column stand for the straight edges.
	 */
	static double boxCoverage(int c, double radius, int x, int y) {
		int i = x < c ? x : x > c ? 2 * c - x : -1;
		int j = y < c ? y : y > c ? 2 * c - y : -1;
		if (i < 0 && j < 0) return 1;
		if (i < 0 || j < 0) {
			// Straight edge: covered when inside the box's inset (radius may be smaller than c for rings).
			int k = i < 0 ? j : i;
			return k >= c - radius ? 1 : 0;
		}
		return CornerMask.coverage(c, radius, i, j);
	}

	/** A filled rounded box of corner radius c, as a nine-slice texture of size 2c+1. */
	public static Tex box(int c) {
		return SHAPES.computeIfAbsent("box" + c, k -> paint("box" + c, 2 * c + 1, 2 * c + 1, (x, y) -> white(boxCoverage(c, c, x, y))));
	}

	/** The outline of a rounded box: a band t pixels wide just inside the edge. */
	public static Tex ring(int c, int t) {
		return SHAPES.computeIfAbsent("ring" + c + "_" + t, k -> paint("ring" + c + "_" + t, 2 * c + 1, 2 * c + 1,
				(x, y) -> white(boxCoverage(c, c, x, y) - boxCoverage(c, c - t, x, y))));
	}

	/**
	 * A soft shadow around a rounded box of radius r, fading out over n pixels: nine-slice of size
	 * 2(r+n)+1, empty where the box itself is.
	 */
	public static Tex shadow(int r, int n) {
		int c = r + n;
		return SHAPES.computeIfAbsent("shadow" + r + "_" + n, k -> paint("shadow" + r + "_" + n, 2 * c + 1, 2 * c + 1, (x, y) -> {
			int i = x < c ? x : x > c ? 2 * c - x : c;
			int j = y < c ? y : y > c ? 2 * c - y : c;
			// Distance from the pixel centre to the box (whose corner circle is centred at (c, c)).
			double dx = Math.max(0, c - (i + 0.5)), dy = Math.max(0, c - (j + 0.5));
			double d = Math.sqrt(dx * dx + dy * dy) - r;
			if (d <= 0) return 0;
			double f = 1 - d / n;
			return white(f <= 0 ? 0 : f * f);
		}));
	}

	/** The SkyCompanion logo (3.40.0) painted n pixels square, white with coverage as alpha. */
	public static Tex logo(int n) {
		return SHAPES.computeIfAbsent("logo" + n, k -> paint("logo" + n, n, n, (x, y) -> white(LogoShape.coverage(n, x, y))));
	}

	/** The chart texture already painted under {@code key}, or null (PF6: lets a caller skip working out pixels). */
	public static Tex cachedChart(String key) {
		return CHARTS.get(key);
	}

	/** A chart texture, kept while it is in use; the oldest ones are freed. */
	public static Tex chart(String key, int w, int h, IntBinaryOperator argb) {
		Tex t = CHARTS.get(key);
		if (t != null) return t;
		t = paint("chart", w, h, argb);
		CHARTS.put(key, t);
		if (CHARTS.size() > MAX_CHARTS) {
			var it = CHARTS.entrySet().iterator();
			Tex old = it.next().getValue();
			it.remove();
			Minecraft.getInstance().getTextureManager().release(old.id());
		}
		return t;
	}
}
