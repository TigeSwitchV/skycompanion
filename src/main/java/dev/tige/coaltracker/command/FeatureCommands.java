package dev.tige.coaltracker.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.tige.coaltracker.core.Mod;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;
import static dev.tige.coaltracker.command.Commands.*;

/** Feature commands: Spotify, item list, dailies, calendar, mayor, buffs, Discord. Part of the /skycompanion tree built in {@link Commands} (split out in 3.100.0, CH2). */
final class FeatureCommands {
	private FeatureCommands() {}

	static void attach(LiteralArgumentBuilder<FabricClientCommandSource> root) {
		root
			.then(literal("spotify")
					.executes(c -> say(c.getSource(), "Spotify: " + dev.tige.coaltracker.spotify.Spotify.status()
							+ ". Set up on the Spotify page of /skycompanion gui, or /skycompanion spotify clientid <id> then /skycompanion spotify login."))
					.then(literal("clientid").then(argument("id", StringArgumentType.word()).executes(c ->
							dev.tige.coaltracker.spotify.Spotify.setClientId(StringArgumentType.getString(c, "id"))
									? say(c.getSource(), "Client ID saved. Now run /skycompanion spotify login.")
									: say(c.getSource(), "That is not a Client ID (32 letters and digits). Copy it from your Spotify app's Settings, not the secret."))))
					.then(literal("login").executes(c -> {
						if (dev.tige.coaltracker.spotify.Spotify.clientId().isEmpty()) return say(c.getSource(), "Set your Client ID first: /skycompanion spotify clientid <id>");
						dev.tige.coaltracker.gui.InventoryPages.spotifyLogin();
						return say(c.getSource(), dev.tige.coaltracker.spotify.Spotify.loggingIn()
								? "Your browser opened Spotify's login. Click Agree, then come back." : dev.tige.coaltracker.spotify.Spotify.status());
					}))
					.then(literal("logout").executes(c -> {
						dev.tige.coaltracker.spotify.Spotify.logout();
						return say(c.getSource(), "Logged out of Spotify. Your login was removed from this PC.");
					})))
			.then(literal("items").executes(c -> {
				openItemListRequested = true;
				return 1;
			}))
			.then(literal("kit").executes(c -> {
				openKitRequested = true;
				return 1;
			}))
			.then(literal("dailies").executes(c -> dailies(c.getSource())))
			.then(literal("calendar").executes(c -> calendar(c.getSource())))
			.then(literal("mayor").executes(c -> mayor(c.getSource())))
			.then(literal("buffs").executes(c -> {
				for (String line : dev.tige.coaltracker.buffs.Buffs.hud()) c.getSource().sendFeedback(Component.literal(" " + line));
				return 1;
			}))
			.then(literal("discord")
					.executes(c -> say(c.getSource(), "Discord summary: " + dev.tige.coaltracker.discord.Discord.status() + ". /skycompanion help discord for the commands."))
					.then(literal("set")
							.executes(c -> discordSet(c.getSource(), net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard()))
							.then(argument("url", StringArgumentType.greedyString())
									.executes(c -> discordSet(c.getSource(), StringArgumentType.getString(c, "url")))))
					.then(literal("clear").executes(c -> {
						Mod.cfg.discordWebhook = "";
						Mod.cfg.discordEnabled = false;
						Mod.cfg.save();
						return say(c.getSource(), "Discord webhook removed and summaries switched off.");
					}))
					.then(literal("test").executes(c -> {
						dev.tige.coaltracker.discord.Discord.test(t -> say(c.getSource(), t));
						return say(c.getSource(), "Sending a test message to Discord...");
					}))
					.then(literal("on").executes(c -> {
						if (!dev.tige.coaltracker.discord.DiscordText.validWebhook(Mod.cfg.discordWebhook))
							return say(c.getSource(), "Set a webhook first: copy its link in Discord, then /skycompanion discord set");
						Mod.cfg.discordEnabled = true;
						Mod.cfg.save();
						dev.tige.coaltracker.discord.Discord.changed();
						return say(c.getSource(), "Discord summaries on: sessions over " + Mod.cfg.discordMinMinutes + " min" + (Mod.cfg.discordWeekly ? " and a weekly summary." : "."));
					}))
					.then(literal("off").executes(c -> {
						Mod.cfg.discordEnabled = false;
						Mod.cfg.save();
						return say(c.getSource(), "Discord summaries off. The webhook stays saved.");
					}))
					.then(literal("min").then(argument("minutes", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 240)).executes(c -> {
						Mod.cfg.discordMinMinutes = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "minutes");
						Mod.cfg.save();
						return say(c.getSource(), "Sessions shorter than " + Mod.cfg.discordMinMinutes + " min will not be posted.");
					})))
					.then(literal("weekly")
							.then(literal("on").executes(c -> {
								Mod.cfg.discordWeekly = true;
								Mod.cfg.save();
								return say(c.getSource(), "Weekly summary on: last week is posted after Monday 00:00.");
							}))
							.then(literal("off").executes(c -> {
								Mod.cfg.discordWeekly = false;
								Mod.cfg.save();
								return say(c.getSource(), "Weekly summary off.");
							}))
							.then(literal("now").executes(c -> {
								if (!dev.tige.coaltracker.discord.DiscordText.validWebhook(Mod.cfg.discordWebhook))
									return say(c.getSource(), "Set a webhook first: /skycompanion discord set");
								if (!Mod.cfg.discordEnabled) return say(c.getSource(), "Switch summaries on first: /skycompanion discord on");
								return say(c.getSource(), dev.tige.coaltracker.discord.Discord.weeklyNow()
										? "Posting last week's summary to Discord." : "No sessions saved on this PC last week.");
							}))));
	}

	/** Dailies checklist (3.7.0): every item that is switched on, done or not. */
	static int dailies(FabricClientCommandSource src) {
		long now = System.currentTimeMillis();
		java.util.List<dev.tige.coaltracker.dailies.DailyBook.Status> all = dev.tige.coaltracker.dailies.Dailies.statuses(now);
		if (all.isEmpty()) return say(src, "Every dailies item is switched off (dashboard, Dailies page).");
		say(src, "Dailies, resets in " + dev.tige.coaltracker.dailies.DailyBook.shortTime(dev.tige.coaltracker.dailies.DailyText.nextReset(now) - now) + ":");
		for (dev.tige.coaltracker.dailies.DailyBook.Status st : all)
			src.sendFeedback(Component.literal((st.done() ? " §a✔ " : " §c✖ ") + "§f" + st.daily().label + " §7" + st.detail()));
		return 1;
	}

	static int calendar(FabricClientCommandSource src) {
		long now = System.currentTimeMillis();
		long day = dev.tige.coaltracker.calendar.SkyblockClock.day(now);
		say(src, "SkyBlock " + dev.tige.coaltracker.calendar.SkyblockClock.date(day) + ", " + dev.tige.coaltracker.calendar.SkyblockClock.clock(now) + ". Coming up:");
		for (dev.tige.coaltracker.calendar.Schedule.Occurrence o : dev.tige.coaltracker.calendar.Schedule.upcoming(now, dev.tige.coaltracker.calendar.EventCalendar.office())) {
			boolean bell = Mod.cfg.eventLeads.containsKey(o.event().name()) && !o.event().wholeTerm();
			src.sendFeedback(Component.literal((bell ? " §e● §f" : " §8○ §f") + dev.tige.coaltracker.calendar.EventCalendar.describe(o, now) + " §7" + dev.tige.coaltracker.calendar.EventCalendar.when(o, now)));
		}
		src.sendFeedback(Component.literal("§7 ● = chat reminder on. Set reminders on the dashboard, Calendar page."));
		return 1;
	}

	/** Mayor perks (3.42.0): the mayor and minister with their perks, and the running election. */
	static int mayor(FabricClientCommandSource src) {
		long now = System.currentTimeMillis();
		dev.tige.coaltracker.mayor.Mayors.Shown s = dev.tige.coaltracker.mayor.Mayors.shown(now);
		if (s.mayor() == null) return say(src, "The mayor is not known yet: join SkyBlock and the election data is read in a few seconds.");
		say(src, "Mayor §e" + s.mayor() + (s.exact() ? "" : " §7(perks not read yet, every perk they can have:)"));
		for (dev.tige.coaltracker.mayor.ElectionData.ActivePerk p : s.mayorPerks())
			src.sendFeedback(Component.literal(" §e● §f" + p.name() + " §8" + dev.tige.coaltracker.mayor.Mayors.tagText(p)));
		if (s.minister() != null) {
			var mp = s.ministerPerk();
			src.sendFeedback(Component.literal("§fMinister §b" + s.minister() + (mp != null ? " §7● §f" + mp.name() + " §8" + dev.tige.coaltracker.mayor.Mayors.tagText(mp) : " §7(perk not known)")));
		}
		var e = dev.tige.coaltracker.mayor.Mayors.election();
		if (e.runningYear() > 0 && !e.running().isEmpty() && now < e.runningEnds()) {
			long total = Math.max(1, e.runningVotes());
			StringBuilder b = new StringBuilder("§7Election ends in " + dev.tige.coaltracker.calendar.EventCalendar.shortTime(e.runningEnds() - now) + ": ");
			boolean first = true;
			for (var c : e.runningByVotes()) {
				if (!first) b.append("§7, ");
				first = false;
				b.append("§f").append(c.name()).append(" §7").append(Math.round(c.votes() * 100.0 / total)).append("%");
			}
			src.sendFeedback(Component.literal(b.toString()));
		}
		src.sendFeedback(Component.literal("§7 Details on the dashboard, Calendar page. Predictions on the website, Mayor predictions."));
		return 1;
	}

	/** Saves the webhook link without ever printing it (DS5). */
	static int discordSet(FabricClientCommandSource src, String url) {
		String u = url == null ? "" : url.trim();
		if (!dev.tige.coaltracker.discord.DiscordText.validWebhook(u))
			return say(src, "That is not a Discord webhook link. In Discord: channel settings, Integrations, Webhooks, New Webhook, Copy Webhook URL. Then run /skycompanion discord set (it reads the copied link).");
		Mod.cfg.discordWebhook = u;
		Mod.cfg.discordEnabled = true;
		Mod.cfg.save();
		dev.tige.coaltracker.discord.Discord.changed();
		return say(src, "Webhook saved and Discord summaries switched on. Try /skycompanion discord test");
	}
}
