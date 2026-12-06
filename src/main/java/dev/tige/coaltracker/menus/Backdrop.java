package dev.tige.coaltracker.menus;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.Theme;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * The crystal cavern picture behind the title and Options screens (CM8). The picture is a 2560x1440
 * PNG painted offline by {@code tools/art/backdrop.py}. It is read and scaled to the window's exact
 * pixel size on the IO thread (rule 4), uploaded on the render thread, and drawn with one textured
 * piece at 1:1, so it stays sharp at any window size. A resize scales it again in the background;
 * until then the old copy is stretched, and before the first copy exists the screen is plain
 * {@link Theme#NAV}.
 */
public final class Backdrop {
	private Backdrop() {}

	static final Identifier SOURCE = Identifier.fromNamespaceAndPath("coaltracker", "textures/gui/menus/backdrop.png");
	private static final Identifier SCALED = Identifier.fromNamespaceAndPath("coaltracker", "menus/backdrop_scaled");

	/** Size of the uploaded copy, and the size being prepared (0 when nothing is in flight). */
	private static int haveW, haveH, wantW, wantH;
	private static boolean failed;

	public static void draw(GuiGraphicsExtractor g, int width, int height) {
		var win = Minecraft.getInstance().getWindow();
		int pxW = Math.max(16, win.getWidth()), pxH = Math.max(16, win.getHeight());
		if (!failed && (pxW != haveW || pxH != haveH) && (pxW != wantW || pxH != wantH)) prepare(pxW, pxH);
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
			try (InputStream in = mc.getResourceManager().open(SOURCE); NativeImage src = NativeImage.read(in)) {
				MenuLayout.Box crop = MenuLayout.cover(src.getWidth(), src.getHeight(), w, h);
				out = new NativeImage(w, h, false);
				src.resizeSubRectTo(crop.x(), crop.y(), crop.w(), crop.h(), out);
			} catch (Exception e) {
				Mod.LOG.warn("Could not load the menu background", e);
				if (out != null) out.close();
				mc.execute(() -> failed = true);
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
}
