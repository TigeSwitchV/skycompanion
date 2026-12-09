package dev.tige.coaltracker.spotify;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * The cover art of the song playing (3.22.0). Downloaded and shrunk to 64 x 64 with rounded
 * corners on the Spotify thread when the song changes; turned into one texture on the render
 * thread, so a frame draws it with a single call (decision UI9).
 */
public final class SpotifyCover {
	private SpotifyCover() {}

	public static final int SIZE = 64;
	private static final Identifier ID = Identifier.fromNamespaceAndPath("coaltracker", "spotify/cover");

	/** Last URL asked for; downloads for older URLs are dropped. */
	private static volatile String wantedUrl = "";
	/** Pixels ready for the render thread, with the URL they belong to. */
	private static volatile int[] pendingPixels;
	private static volatile String pendingUrl = "";
	/** URL of the texture now registered ("" = none). Render thread only. */
	private static String loadedUrl = "";
	private static DynamicTexture texture;

	/** Called by the reader when it sees a song: starts a download when the cover changed. */
	static void want(String url) {
		if (url == null || url.isEmpty() || url.equals(wantedUrl)) return;
		wantedUrl = url;
		if (!url.startsWith("https://")) return;
		Spotify.runInBackground(() -> {
			if (!url.equals(wantedUrl)) return;
			try {
				HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET().build();
				HttpResponse<byte[]> r = dev.tige.coaltracker.core.Net.send(req, HttpResponse.BodyHandlers.ofByteArray());
				if (r.statusCode() != 200 || r.body().length > 2_000_000) return;
				BufferedImage img = ImageIO.read(new ByteArrayInputStream(r.body()));
				if (img == null) return;
				int[] px = shrink(img);
				if (!url.equals(wantedUrl)) return;
				pendingUrl = url;
				pendingPixels = px;
			} catch (Exception ignored) {
				// No cover: the card draws a plain square instead.
			}
		});
	}

	/** Development preview only: example cover pixels for {@code url}. */
	public static void preview(String url, BufferedImage img) {
		wantedUrl = url;
		pendingUrl = url;
		pendingPixels = shrink(img);
	}

	/** Scales the image to SIZE x SIZE ARGB pixels with rounded corners. */
	static int[] shrink(BufferedImage src) {
		BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		// Centre-crop to a square first (podcast art is not always square)
		int w = src.getWidth(), h = src.getHeight(), side = Math.min(w, h);
		g.drawImage(src, 0, 0, SIZE, SIZE, (w - side) / 2, (h - side) / 2, (w - side) / 2 + side, (h - side) / 2 + side, null);
		g.dispose();
		int[] px = out.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
		roundCorners(px, SIZE, 7);
		return px;
	}

	/** Fades the alpha of the corner pixels outside a circle of radius r (anti-aliased). */
	static void roundCorners(int[] px, int size, int r) {
		for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
			int cx = x < r ? r : x >= size - r ? size - r : -1;
			int cy = y < r ? r : y >= size - r ? size - r : -1;
			if (cx < 0 || cy < 0) continue;
			double dx = (x + 0.5) - cx, dy = (y + 0.5) - cy;
			double cover = Math.max(0, Math.min(1, r - Math.sqrt(dx * dx + dy * dy) + 0.5));
			int i = y * size + x;
			int a = (int) Math.round(((px[i] >>> 24) & 0xFF) * cover);
			px[i] = (a << 24) | (px[i] & 0xFFFFFF);
		}
	}

	/**
	 * The texture for {@code url}, made from downloaded pixels if they just arrived; null when the
	 * cover is not loaded (yet). Render thread only.
	 */
	public static Identifier texture(String url) {
		if (url == null || url.isEmpty()) return null;
		int[] px = pendingPixels;
		if (px != null && url.equals(pendingUrl) && !url.equals(loadedUrl)) {
			pendingPixels = null;
			NativeImage img = new NativeImage(SIZE, SIZE, true);
			for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) img.setPixel(x, y, px[y * SIZE + x]);
			if (texture == null) {
				texture = new DynamicTexture(() -> "coaltracker spotify cover", img);
				Minecraft.getInstance().getTextureManager().register(ID, texture);
			} else {
				texture.setPixels(img);
				texture.upload();
			}
			loadedUrl = url;
		}
		return url.equals(loadedUrl) ? ID : null;
	}
}
