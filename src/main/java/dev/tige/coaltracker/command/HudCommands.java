package dev.tige.coaltracker.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.hud.HudElement;
import dev.tige.coaltracker.hud.HudLayout;
import dev.tige.coaltracker.hud.HudManager;
import dev.tige.coaltracker.hud.HudPlacement;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;
import static dev.tige.coaltracker.command.Commands.*;

/** HUD commands: edit, move, size and where the HUD shows. Part of the /skycompanion tree built in {@link Commands} (split out in 3.100.0, CH2). */
final class HudCommands {
	private HudCommands() {}

	static void attach(LiteralArgumentBuilder<FabricClientCommandSource> root) {
		root
			.then(literal("edit").executes(c -> {
				openEditorRequested = true;
				return 1;
			}))
			.then(literal("area")
					.executes(c -> areaList(c.getSource()))
					.then(literal("list").executes(c -> areaList(c.getSource())))
					.then(literal("here").executes(c -> {
						String area = Mod.LOCATION.area();
						if (area == null) return say(c.getSource(), "I can't tell which area this is. Turn on the Area widget in your tab list.");
						return areaAdd(c.getSource(), area);
					}))
					.then(literal("add").then(argument("name", StringArgumentType.greedyString())
							.executes(c -> areaAdd(c.getSource(), StringArgumentType.getString(c, "name")))))
					.then(literal("remove").then(argument("name", StringArgumentType.greedyString())
							.executes(c -> {
								String name = StringArgumentType.getString(c, "name").trim();
								boolean removed = Mod.cfg.extraAreas.removeIf(a -> a.equalsIgnoreCase(name));
								if (removed) Mod.cfg.save();
								return say(c.getSource(), removed ? "No longer tracking in " + name + "." : name + " was not on the list.");
							}))))
			.then(literal("toggle").executes(c -> {
				Mod.cfg.enabled = !Mod.cfg.enabled;
				Mod.cfg.save();
				return say(c.getSource(), "HUD " + (Mod.cfg.enabled ? "shown." : "hidden."));
			}))
			.then(literal("hollowsonly").executes(c -> {
				Mod.cfg.hollowsOnly = !Mod.cfg.hollowsOnly;
				Mod.cfg.save();
				return say(c.getSource(), "Crystal Hollows-only mode " + (Mod.cfg.hollowsOnly ? "on." : "off."));
			}))
			.then(literal("miningislands").executes(c -> {
				Mod.cfg.miningIslands = !Mod.cfg.miningIslands;
				Mod.cfg.save();
				return say(c.getSource(), "Mining islands " + (Mod.cfg.miningIslands ? "on: also tracking in " + String.join(", ", dev.tige.coaltracker.data.Islands.MINING) + "." : "off: only the Crystal Hollows and your added areas."));
			}))
			.then(literal("skyblockonly").executes(c -> {
				Mod.cfg.skyblockOnly = !Mod.cfg.skyblockOnly;
				Mod.cfg.save();
				return say(c.getSource(), "SkyBlock-only mode " + (Mod.cfg.skyblockOnly ? "on." : "off."));
			}))
			.then(literal("hud")
					.executes(c -> hudList(c.getSource()))
					.then(literal("reset").executes(c -> {
						for (HudElement e : HudManager.ELEMENTS) HudManager.reset(e);
						Mod.cfg.save();
						return say(c.getSource(), "The " + dev.tige.coaltracker.hud.HudLayouts.label(HudManager.layoutKey())
								+ " HUD layout is reset to the default places.");
					}))
					.then(literal("layout").executes(c -> hudLayout(c.getSource())))
					.then(argument("element", StringArgumentType.word())
							.then(literal("show").executes(c -> hudVisible(c, true)))
							.then(literal("hide").executes(c -> hudVisible(c, false)))
							.then(literal("scale").then(argument("percent", IntegerArgumentType.integer(50, 300)).executes(c -> {
								HudElement e = HudManager.byId(StringArgumentType.getString(c, "element"));
								if (e == null) return hudList(c.getSource());
								HudManager.placement(e).scale = HudLayout.clampScale(IntegerArgumentType.getInteger(c, "percent") / 100f);
								Mod.cfg.save();
								return say(c.getSource(), e.title + " is now " + Math.round(HudManager.placement(e).scale * 100) + "% size.");
							})))))
			.then(literal("pos")
					.then(argument("x", IntegerArgumentType.integer(0))
							.then(argument("y", IntegerArgumentType.integer(0)).executes(c -> {
								HudManager.moveTo(HudManager.SUMMARY, IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "y"));
								Mod.cfg.save();
								return say(c.getSource(), "HUD moved to " + Mod.cfg.hudX + ", " + Mod.cfg.hudY + ".");
							}))))
			.then(literal("idle")
					.then(argument("seconds", IntegerArgumentType.integer(10, 3600)).executes(c -> {
						Mod.cfg.idleSeconds = IntegerArgumentType.getInteger(c, "seconds");
						Mod.cfg.save();
						return say(c.getSource(), "Clock pauses after " + Mod.cfg.idleSeconds + "s without mining.");
					})));
	}

	/** "/skycompanion hud layout": which HUD layout is live and why (3.34.0). */
	static int hudLayout(FabricClientCommandSource src) {
		if (!Mod.cfg.hudPerActivity) return say(src, "HUD layout per activity is off, so the Anywhere layout is used everywhere. Turn it on in Settings > Look.");
		String live = HudManager.liveLayout();
		String why = dev.tige.coaltracker.hud.HudLayouts.ANYWHERE.equals(live) ? "no mining, fishing, foraging, slayer, dungeons or Diana session is being tracked here"
				: "a " + dev.tige.coaltracker.hud.HudLayouts.label(live).toLowerCase(java.util.Locale.ROOT) + " session is running";
		return say(src, "HUD layout in use: " + dev.tige.coaltracker.hud.HudLayouts.label(live) + " (" + why + "). Edit any layout with /skycompanion edit.");
	}

	static int hudList(FabricClientCommandSource src) {
		say(src, "HUD elements in the " + dev.tige.coaltracker.hud.HudLayouts.label(HudManager.layoutKey()) + " layout (use /skycompanion hud <name> show|hide|scale <percent>, or /skycompanion edit):");
		for (HudElement e : HudManager.ELEMENTS) {
			HudPlacement p = HudManager.placement(e);
			say(src, " " + e.id + " §7(" + e.title + "): " + (p.visible ? "§ashown" : "§chidden") + "§7, "
					+ Math.round(p.scale * 100) + "%, at " + p.x + ", " + p.y);
		}
		return 1;
	}

	static int hudVisible(com.mojang.brigadier.context.CommandContext<FabricClientCommandSource> c, boolean visible) {
		HudElement e = HudManager.byId(StringArgumentType.getString(c, "element"));
		if (e == null) return hudList(c.getSource());
		HudManager.placement(e).visible = visible;
		Mod.cfg.save();
		return say(c.getSource(), e.title + " is now " + (visible ? "shown." : "hidden."));
	}

	static int areaList(FabricClientCommandSource src) {
		if (!Mod.cfg.hollowsOnly) {
			return say(src, "Tracking everywhere" + (Mod.cfg.skyblockOnly ? " on SkyBlock" : "")
					+ ". Run /skycompanion hollowsonly to limit it to chosen areas.");
		}
		String here = Mod.LOCATION.area();
		java.util.List<String> in = new java.util.ArrayList<>(java.util.List.of("Crystal Hollows"));
		if (Mod.cfg.miningIslands) in.addAll(dev.tige.coaltracker.data.Islands.MINING);
		in.addAll(Mod.cfg.extraAreas);
		return say(src, "Tracking in: " + String.join(", ", in)
				+ ". You are in: " + (here == null ? "unknown" : here) + ". Add this area with /skycompanion area here.");
	}

	static int areaAdd(FabricClientCommandSource src, String name) {
		String area = name.trim();
		if (area.isEmpty()) return say(src, "Give an area name, as shown after \"Area:\" in the tab list.");
		if (area.equalsIgnoreCase("Crystal Hollows") || Mod.isExtraArea(area) || (Mod.cfg.miningIslands && Mod.isMiningIsland(area))) return say(src, area + " is already tracked.");
		Mod.cfg.extraAreas.add(area);
		Mod.cfg.save();
		return say(src, "Now also tracking in " + area + ".");
	}
}
