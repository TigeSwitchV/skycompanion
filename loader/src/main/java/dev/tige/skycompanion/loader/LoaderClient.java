package dev.tige.skycompanion.loader;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/** Shows the launch notices (update installed, restart needed, crash guard) as toasts on the first title screen, and marks the start good for the crash guard. */
public final class LoaderClient implements ClientModInitializer {
	private static boolean shown;

	@Override
	public void onInitializeClient() {
		// Joining a world also counts as a good start, for setups that skip the title screen.
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> LoaderPreLaunch.markReached());
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (shown || !(screen instanceof TitleScreen)) return;
			shown = true;
			LoaderPreLaunch.markReached();
			for (Messages.Notice n : Messages.take())
				SystemToast.add(mc.gui.toastManager(), new SystemToast.SystemToastId(8000L), Component.literal(n.title()), Component.literal(n.body()));
		});
	}
}
