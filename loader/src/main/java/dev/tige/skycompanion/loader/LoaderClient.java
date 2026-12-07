package dev.tige.skycompanion.loader;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/** Shows the launch notices (update installed, restart needed, crash guard) as toasts on the first title screen, and marks the start good for the crash guard once loading is over. */
public final class LoaderClient implements ClientModInitializer {
	private static boolean shown;

	@Override
	public void onInitializeClient() {
		// Crash guard: the start is good once loading is over and any menu shows (the title screen, or a
		// screen shown instead of it: vanilla's first-launch accessibility screen, SkyCompanion's setup,
		// another mod's menu), or a world is joined.
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!LoaderPreLaunch.reachedMarked() && mc.gui.overlay() == null && mc.gui.screen() != null) LoaderPreLaunch.markReached();
		});
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> LoaderPreLaunch.markReached());
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (shown || !(screen instanceof TitleScreen)) return;
			shown = true;
			for (Messages.Notice n : Messages.take())
				SystemToast.add(mc.gui.toastManager(), new SystemToast.SystemToastId(8000L), Component.literal(n.title()), Component.literal(n.body()));
		});
	}
}
