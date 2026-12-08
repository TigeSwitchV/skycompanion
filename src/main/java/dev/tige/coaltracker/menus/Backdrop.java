package dev.tige.coaltracker.menus;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.updater.ArtFiles;
import dev.tige.coaltracker.updater.UpdaterInfo;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * The crystal cavern picture behind the title and Options screens (CM8). The picture is a 2560x1440
 * PNG painted offline by {@code tools/art/backdrop.py}. Since PF1 it is not in the mod jar: it comes
 * in the art pack ({@code src/art}), which the SkyCompanion Loader caches and downloads only when it
 * changes ({@link ArtFiles}). It is read and scaled to the window's exact
 * pixel size on the IO thread (rule 4), uploaded on the render thread, and drawn with one textured
 * piece at 1:1, so it stays sharp at any window size. A resize scales it again in the background;
 * until then the old copy is stretched, and before the first copy exists, or while the art pack is
 * missing or damaged, the screen is plain {@link Theme#NAV} and the picture is tried again every 30 s.
 */
public final class Backdrop {
	private Backdrop() {}

	/** The picture's name in the art pack. */
	static final String ART = "menus/backdrop.png";
	private static final long RETRY_MS = 30_000;
	private static final Identifier SCALED = Identifier.fromNamespaceAndPath("coaltracker", "menus/backdrop_scaled");

	/** Size of the uploaded copy, and the size being prepared (0 when nothing is in flight). */
	private static int haveW, haveH, wantW, wantH;
	private static long retryAt;
	private static boolean warned;

	public static void draw(GuiGraphicsExtractor g, int width, int height) {
		var win = Minecraft.getInstance().getWindow();
		int pxW = Math.max(16, win.getWidth()), pxH = Math.max(16, win.getHeight());
		if (System.currentTimeMillis() >= retryAt && (pxW != haveW || pxH != haveH) && (pxW != wantW || pxH != wantH)) prepare(pxW, pxH);
		if (haveW == 0) {
			g.fill(0, 0, width, height, Theme.NAV);
			return;
		}
		g.blit(RenderPipelines.GUI_TEXTURED, SCALED, 0, 0, 0, 0, width, height, haveW, haveH, haveW, haveH, 0xFFFFFFFF);
	}

	private static void prepare(int w, int h) {
		wantW = w;
		wantH = h;
		Minecraft mc = Minecraft.getInstance();
		IoThread.read(() -> {
			NativeImage out = null;
			try (InputStream in = open(); NativeImage src = NativeImage.read(in)) {
				MenuLayout.Box crop = MenuLayout.cover(src.getWidth(), src.getHeight(), w, h);
				out = new NativeImage(w, h, false);
				src.resizeSubRectTo(crop.x(), crop.y(), crop.w(), crop.h(), out);
			} catch (Exception e) {
				if (out != null) out.close();
				boolean missing = e instanceof FileNotFoundException;
				mc.execute(() -> {
					if (!warned) {
						if (missing) Mod.LOG.info("Menu background not downloaded yet (art pack); using a plain colour");
						else Mod.LOG.warn("Could not load the menu background", e);
					}
					warned = true;
					retryAt = System.currentTimeMillis() + RETRY_MS;
					wantW = wantH = 0;
				});
				return;
			}
			NativeImage ready = out;
			mc.execute(() -> {
				if (wantW != w || wantH != h) { // the window changed again while this was scaling
					ready.close();
					return;
				}
				mc.getTextureManager().register(SCALED, new DynamicTexture(() -> "coaltracker menu background", ready));
				haveW = w;
				haveH = h;
				wantW = wantH = 0;
			});
		});
	}

	/** The checked art pack copy, else the development copy from src/art. IO thread only. */
	private static InputStream open() throws java.io.IOException {
		Path p = ArtFiles.find(UpdaterInfo.dir(FabricLoader.getInstance().getGameDir()), ART);
		if (p == null) p = ArtFiles.dev(ART);
		if (p == null) throw new FileNotFoundException(ART);
		return Files.newInputStream(p);
	}
}
