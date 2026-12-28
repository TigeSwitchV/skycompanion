package dev.tige.coaltracker.debug;

import dev.tige.coaltracker.gui.DashboardScreen;
import dev.tige.coaltracker.gui.Pages;
import dev.tige.coaltracker.gui.HomePages;
import dev.tige.coaltracker.gui.MoneyPages;
import dev.tige.coaltracker.gui.SystemPages;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Development only: started with -Dcoaltracker.preview=PAGE (never set in a normal game), the
 * dashboard opens on that page at the title screen so its look can be checked without Hypixel.
 */
public final class Preview {
	private Preview() {}

	private static final String PAGE = System.getProperty("coaltracker.preview", "");
	private static boolean done = false, worldStarted = false;
	private static double[] mouseAt;
	private static net.minecraft.client.gui.screens.Screen cursorScreen;

	public static void tick(Minecraft mc) {
		if (PAGE.equals("ROUTE3D")) { // example route around the player in a singleplayer world (3.4.0)
			if (done || mc.player == null || mc.level == null || mc.player.tickCount < 60) return;
			done = true;
			dev.tige.coaltracker.routes.Route r = dev.tige.coaltracker.core.Mod.ROUTES.newRoute("Preview " + System.currentTimeMillis() % 10000, "");
			int px = (int) Math.floor(mc.player.getX()), pz = (int) Math.floor(mc.player.getZ());
			// Placed in front of wherever the player faces (side, ahead); the view is never turned.
			double yaw = Math.toRadians(mc.player.getYRot()), fx = -Math.sin(yaw), fz = Math.cos(yaw);
			int[][] at = {{2, 6}, {-5, 11}, {4, 17}, {9, 3}};
			for (int[] o : at) {
				int x = (int) Math.floor(px + fx * o[1] - fz * o[0]), z = (int) Math.floor(pz + fz * o[1] + fx * o[0]);
				int y = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
				r.points.add(new int[]{x, y, z});
			}
			r.beacon = true;
			dev.tige.coaltracker.core.Mod.ROUTES.follow(r);
			dev.tige.coaltracker.core.Mod.ROUTES.waypoints().clear();
			dev.tige.coaltracker.core.Mod.ROUTES.addWaypoint("Saved spot", "", (int) Math.floor(px + fx * 8 + fz * 6),
					mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(px + fx * 8 + fz * 6), (int) Math.floor(pz + fz * 8 - fx * 6)) - 1,
					(int) Math.floor(pz + fz * 8 - fx * 6));
			return;
		}
		if (PAGE.equals("WISP3D")) { // Will-o'-wisp sphere (WS1): -Dcoaltracker.previewWisp=OUTSIDE puts you outside it
			if (done) return;
			if (mc.player == null) {
				if (!worldStarted && mc.gui.screen() instanceof TitleScreen) {
					worldStarted = true;
					String name = "preview-" + System.currentTimeMillis() % 100000;
					mc.createWorldOpenFlows().createFreshLevel(name,
							new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE, net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
							new net.minecraft.world.level.levelgen.WorldOptions(1L, false, false),
							net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, new TitleScreen());
				}
				return;
			}
			if (mc.player.tickCount < 60) return;
			done = true;
			dev.tige.coaltracker.core.Mod.cfg.wispSphere = true;
			double ahead = System.getProperty("coaltracker.previewWisp", "").equals("OUTSIDE") ? 45 : 22;
			double yaw = Math.toRadians(mc.player.getYRot()), fx = -Math.sin(yaw), fz = Math.cos(yaw);
			dev.tige.coaltracker.wisp.WispSphere.previewAt(new net.minecraft.world.phys.Vec3(mc.player.getX() + fx * ahead, mc.player.getY() + 2, mc.player.getZ() + fz * ahead));
			return;
		}
		if (PAGE.equals("CURSOR3D")) { // menu cursor (CU1): every 3 s the server closes the open chest and opens the next; -Dcoaltracker.previewCursor=OFF shows the game's own behaviour
			if (mc.player == null) {
				if (!worldStarted && mc.gui.screen() instanceof TitleScreen) {
					worldStarted = true;
					String name = "preview-" + System.currentTimeMillis() % 100000;
					mc.createWorldOpenFlows().createFreshLevel(name,
							new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE, net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
							new net.minecraft.world.level.levelgen.WorldOptions(1L, false, false),
							net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, new TitleScreen());
				}
				return;
			}
			if (mc.gui.screen() != cursorScreen) {
				cursorScreen = mc.gui.screen();
				dev.tige.coaltracker.core.Mod.LOG.info("[cursor] {} at {},{} in {}x{}", cursorScreen == null ? "no menu" : cursorScreen.getTitle().getString(),
						mc.mouseHandler.xpos(), mc.mouseHandler.ypos(), mc.getWindow().getScreenWidth(), mc.getWindow().getScreenHeight());
			}
			if (mc.player.tickCount < 60 || mc.player.tickCount % 60 != 0 || mc.getSingleplayerServer() == null) return;
			dev.tige.coaltracker.core.Mod.cfg.keepCursor = !System.getProperty("coaltracker.previewCursor", "").equals("OFF");
			int n = mc.player.tickCount / 60;
			net.minecraft.server.MinecraftServer server = mc.getSingleplayerServer();
			server.execute(() -> {
				net.minecraft.world.SimpleContainer box = new net.minecraft.world.SimpleContainer(54);
				for (int i = 0; i < 54; i++) box.setItem(i, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, i + 1));
				server.getPlayerList().getPlayers().getFirst().openMenu(new net.minecraft.world.SimpleMenuProvider(
						(id, inv, p) -> net.minecraft.world.inventory.ChestMenu.sixRows(id, inv, box), net.minecraft.network.chat.Component.literal("Menu " + n)));
			});
			return;
		}
		if (PAGE.equals("KITMENU3D")) { // kit viewer (4.0.0-beta.48): made-up equipment and pets menus, read like Hypixel's
			if (mc.player == null) {
				if (!worldStarted && mc.gui.screen() instanceof TitleScreen) {
					worldStarted = true;
					String name = "preview-" + System.currentTimeMillis() % 100000;
					mc.createWorldOpenFlows().createFreshLevel(name,
							new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE, net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
							new net.minecraft.world.level.levelgen.WorldOptions(1L, false, false),
							net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, new TitleScreen());
				}
				return;
			}
			if (mc.player.tickCount >= 60) dev.tige.coaltracker.kit.KitPreview.menus(mc);
			return;
		}
		if (PAGE.equals("FULLBRIGHT3D")) { // a sealed, unlit stone room (FB1); -Dcoaltracker.previewFullbright=OFF shows the game's own light
			if (done) return;
			if (mc.player == null) {
				if (!worldStarted && mc.gui.screen() instanceof TitleScreen) {
					worldStarted = true;
					String name = "preview-" + System.currentTimeMillis() % 100000;
					mc.createWorldOpenFlows().createFreshLevel(name,
							new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE, net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
							new net.minecraft.world.level.levelgen.WorldOptions(1L, false, false),
							net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, new TitleScreen());
				}
				return;
			}
			if (mc.player.tickCount < 60 || mc.getSingleplayerServer() == null) return;
			done = true;
			dev.tige.coaltracker.core.Mod.cfg.fullbright = !System.getProperty("coaltracker.previewFullbright", "").equals("OFF");
			net.minecraft.server.MinecraftServer server = mc.getSingleplayerServer();
			server.execute(() -> {
				for (String c : new String[] {"fill ~-8 ~-1 ~-8 ~8 ~6 ~8 stone hollow", "fill ~-8 ~ ~7 ~8 ~2 ~7 coal_ore", "fill ~-8 ~ ~-7 ~8 ~2 ~-7 coal_ore",
						"fill ~7 ~ ~-8 ~7 ~2 ~8 gold_ore", "fill ~-7 ~ ~-8 ~-7 ~2 ~8 gold_ore"})
					server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPosition(mc.player.position()), c);
			});
			return;
		}
		if (PAGE.equals("HITBOX3D")) { // mob hitbox outlines (3.114.0): a fresh singleplayer world with mobs in front
			if (done) return;
			if (mc.player == null) {
				if (!worldStarted && mc.gui.screen() instanceof TitleScreen) {
					worldStarted = true;
					String name = "preview-" + System.currentTimeMillis() % 100000;
					mc.createWorldOpenFlows().createFreshLevel(name,
							new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE, net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
							new net.minecraft.world.level.levelgen.WorldOptions(1L, false, false),
							net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, new TitleScreen());
				}
				return;
			}
			if (mc.player.tickCount < 60 || mc.getSingleplayerServer() == null) return;
			done = true;
			dev.tige.coaltracker.core.Mod.cfg.hitboxes = true;
			String show = System.getProperty("coaltracker.previewHitbox", "");
			if (show.equals("SPECIAL")) dev.tige.coaltracker.core.Mod.cfg.hitboxSpecialOnly = true;
			else if (!show.isEmpty()) dev.tige.coaltracker.core.Mod.cfg.hitboxShow = dev.tige.coaltracker.hitbox.HitboxRules.Show.valueOf(show);
			double yaw = Math.toRadians(mc.player.getYRot()), fx = -Math.sin(yaw), fz = Math.cos(yaw);
			double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
			String[] mobs = {"zombie", "skeleton", "spider", "cow", "slime", "enderman"};
			StringBuilder cmds = new StringBuilder();
			java.util.List<String> list = new java.util.ArrayList<>();
			for (int i = 0; i < mobs.length; i++) {
				double side = (i - 2.5) * 2.2, ahead = 6 + (i % 2) * 3;
				double x = px + fx * ahead - fz * side, z = pz + fz * ahead + fx * side;
				list.add(String.format(java.util.Locale.ROOT, "summon %s %.1f %.1f %.1f {NoAI:1b}", mobs[i], x, py, z));
				// A Hypixel-style invisible nametag stand over the cow, for "special mobs only".
				if (mobs[i].equals("cow")) list.add(String.format(java.util.Locale.ROOT,
						"summon armor_stand %.1f %.1f %.1f {Invisible:1b,Marker:1b,NoGravity:1b,CustomNameVisible:1b,CustomName:\"[Lv250] Minos Inquisitor 40M/40M\"}", x, py + 1.5, z));
			}
			// An invisible one that must NOT get a box, and an armor stand that must not either.
			list.add(String.format(java.util.Locale.ROOT, "summon zombie %.1f %.1f %.1f {NoAI:1b,Invisible:1b}", px + fx * 4, py, pz + fz * 4));
			list.add(String.format(java.util.Locale.ROOT, "summon armor_stand %.1f %.1f %.1f", px + fx * 4 - fz * 2, py, pz + fz * 4 + fx * 2));
			list.add(String.format(java.util.Locale.ROOT, "summon item %.1f %.1f %.1f {Item:{id:\"minecraft:diamond\",count:1},PickupDelay:32767}", px + fx * 3 + fz * 2, py + 0.5, pz + fz * 3 - fx * 2));
			net.minecraft.server.MinecraftServer server = mc.getSingleplayerServer();
			server.execute(() -> {
				for (String c : list) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
			});
			return;
		}
		if (PAGE.startsWith("ITEMLIST")) { // item list (3.21.0), with -Dcoaltracker.itemRepoDir=<repo copy>
			if (mouseAt != null) { // keep the pretend cursor in place (Xvfb has no real one)
				try {
					for (String f : new String[]{"xpos", "ypos"}) {
						java.lang.reflect.Field fl = net.minecraft.client.MouseHandler.class.getDeclaredField(f);
						fl.setAccessible(true);
						fl.setDouble(mc.mouseHandler, f.equals("xpos") ? mouseAt[0] : mouseAt[1]);
					}
				} catch (ReflectiveOperationException ignored) {
				}
			}
			if (done) return;
			if (mc.player == null) {
				if (!worldStarted && mc.gui.screen() instanceof TitleScreen) {
					worldStarted = true;
					String name = "preview-" + System.currentTimeMillis() % 100000;
					mc.createWorldOpenFlows().createFreshLevel(name,
							new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE, net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
							new net.minecraft.world.level.levelgen.WorldOptions(1L, false, false),
							net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, new TitleScreen());
				}
				return;
			}
			if (mc.player.tickCount < 60 || dev.tige.coaltracker.itemlist.ItemList.repo().size() == 0) return;
			done = true;
			String q = System.getProperty("coaltracker.previewQuery", "");
			if (PAGE.equals("ITEMLIST_BROWSER")) {
				dev.tige.coaltracker.itemlist.ItemPanel.previewQuery(q, false);
				mc.gui.setScreen(new dev.tige.coaltracker.itemlist.ItemBrowserScreen(null));
				return;
			}
			if (PAGE.equals("ITEMLIST_PAGE")) {
				mc.gui.setScreen(new DashboardScreen(Pages.Page.ITEM_LIST));
				return;
			}
			mc.gui.setScreen(dev.tige.coaltracker.backpacks.StorageMemory.previewBar(mc.player.getInventory()));
			dev.tige.coaltracker.itemlist.ItemPanel.previewQuery(q, PAGE.equals("ITEMLIST_RECIPE"));
			// -Dcoaltracker.previewMouse=x,y puts the cursor there (GUI units) to check tooltips.
			String m = System.getProperty("coaltracker.previewMouse", "");
			if (m.contains(",")) {
				double sc = mc.getWindow().getGuiScale();
				String[] xy = m.split(",");
				mouseAt = new double[]{Double.parseDouble(xy[0]) * sc, Double.parseDouble(xy[1]) * sc};
			}
			return;
		}
		if (PAGE.equals("STORAGE_W") || PAGE.equals("STORAGEBAR_W") || PAGE.equals("STORAGEMENU_W") || PAGE.equals("TOASTS_W") || PAGE.startsWith("W_")) { // storage memory (3.20.0): items only draw inside a world
			if (done) return;
			if (mc.player == null) {
				if (!worldStarted && mc.gui.screen() instanceof TitleScreen) {
					worldStarted = true;
					String name = "preview-" + System.currentTimeMillis() % 100000;
					mc.createWorldOpenFlows().createFreshLevel(name,
							new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE, net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
							new net.minecraft.world.level.levelgen.WorldOptions(1L, false, false),
							net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, new TitleScreen());
				}
				return;
			}
			if (mc.player.tickCount < 60) return;
			done = true;
			if (PAGE.startsWith("W_")) { // 3.47.0: any page (or HUD) inside a world, where item icons draw: W_SETTINGS, W_HUD
				String rest = PAGE.substring(2);
				if (rest.equals("PROGRESSION")) dev.tige.coaltracker.progression.Progression.preview(); // 3.58.0: made-up guide and gear
				if (rest.equals("HOME")) HomePages.homePreview = true; // V9 (3.49.0): made-up card values
				if (rest.equals("ACCOUNT")) { // PM1 (4.0.0-beta.17): example armor on the preview player, preview world only
					mc.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET));
					mc.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE));
					mc.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_LEGGINGS));
					mc.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BOOTS));
					mc.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
				}
				if (rest.startsWith("KIT")) dev.tige.coaltracker.kit.KitPreview.show(mc, rest); // kit viewer (4.0.0-beta.48): W_KIT, W_KIT_OPEN, W_KIT_EMPTY
				else if (rest.equals("PAUSE")) { // SkyCompanion pause menu (3.92.0), with made-up card values
					HomePages.homePreview = true;
					mc.pauseGame(false);
				}
				else if (rest.equals("HUD")) mc.gui.setScreen(new HudPreview());
				else mc.gui.setScreen(new DashboardScreen(Pages.Page.valueOf(rest)));
			}
			else if (PAGE.equals("TOASTS_W")) dev.tige.coaltracker.toasts.Toasts.preview(); // toast notifications (V2, 3.44.0)
			else if (PAGE.equals("STORAGEBAR_W")) mc.gui.setScreen(dev.tige.coaltracker.backpacks.StorageMemory.previewBar(mc.player.getInventory()));
			else if (PAGE.equals("STORAGEMENU_W")) mc.gui.setScreen(dev.tige.coaltracker.backpacks.StorageMemory.previewMenu(mc.player.getInventory()));
			else {
				dev.tige.coaltracker.backpacks.StorageMemory.preview();
				mc.gui.setScreen(new DashboardScreen(Pages.Page.STORAGE));
			}
			return;
		}
		if (done || PAGE.isEmpty() || !(mc.gui.screen() instanceof TitleScreen)) return;
		done = true;
		if (PAGE.equals("MENU_TITLE")) return; // SkyCompanion title screen (3.92.0): it is already showing
		if (PAGE.equals("MENU_OPTIONS")) {
			mc.gui.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(mc.gui.screen(), mc.options, false));
			return;
		}
		if (PAGE.equals("MINION")) {
			mc.gui.setScreen(dev.tige.coaltracker.minions.Minions.previewPanel());
			return;
		}
		if (PAGE.equals("SACK")) {
			mc.gui.setScreen(dev.tige.coaltracker.sacks.Sacks.preview(true));
			return;
		}
		if (PAGE.equals("SPOTIFY")) {
			java.awt.image.BufferedImage art = new java.awt.image.BufferedImage(300, 300, java.awt.image.BufferedImage.TYPE_INT_RGB);
			for (int y = 0; y < 300; y++) for (int x = 0; x < 300; x++) {
				double d = Math.hypot(x - 110, y - 190) / 300;
				int r = (int) (40 + 160 * (1 - d)), gg = (int) (30 + 60 * x / 300.0), b = (int) (120 + 100 * y / 300.0);
				art.setRGB(x, y, (Math.min(255, r) << 16) | (Math.min(255, gg) << 8) | Math.min(255, b));
			}
			dev.tige.coaltracker.spotify.SpotifyCover.preview("https://example/cover", art);
			dev.tige.coaltracker.spotify.Spotify.preview(new dev.tige.coaltracker.spotify.NowPlaying("x", "Harbour Lights", "Violet Circuit",
					"https://example/cover", 83_000, 225_000, true, System.currentTimeMillis()));
			mc.gui.setScreen(new SpotifyPreview());
			return;
		}
		if (PAGE.equals("SERVER")) { // Server card (3.60.0)
			mc.gui.setScreen(new ServerPreview());
			return;
		}
		if (PAGE.equals("HUD")) {
			mc.gui.setScreen(new HudPreview());
			return;
		}
		Pages.Page page;
		try {
			page = Pages.Page.valueOf(PAGE);
		} catch (IllegalArgumentException e) {
			page = Pages.Page.SETTINGS;
		}
		// 3.81.0: -Dcoaltracker.previewTab=<0-5> opens that Settings tab.
		dev.tige.coaltracker.gui.SystemPages.settingsTab = Math.max(0, Math.min(5, Integer.getInteger("coaltracker.previewTab", 0)));
		if (PAGE.equals("GRAPHS")) { // interactive graphs (V3, 3.45.0): an example graph and pie (made up)
			page = Pages.Page.PROFIT;
			long now = System.currentTimeMillis();
			int n = 40;
			double[] rate = new double[n], coins = new double[n];
			long[] wall = new long[n], mined = new long[n];
			for (int i = 0; i < n; i++) {
				rate[i] = 3_800_000 + Math.sin(i / 4.0) * 700_000 + (i % 7) * 60_000;
				coins[i] = (i == 0 ? 0 : coins[i - 1]) + rate[i] / 30;
				mined[i] = (i + 1) * 120_000L;
				wall[i] = now - (n - i) * 125_000L;
			}
			java.util.List<dev.tige.coaltracker.gui.Row> rows = new java.util.ArrayList<>();
			rows.add(new dev.tige.coaltracker.gui.Row.Title("Interactive graphs (preview)"));
			rows.add(new dev.tige.coaltracker.gui.Row.Pie(java.util.List.of(new dev.tige.coaltracker.gui.Row.Slice("\u00a7fEnchanted Coal", "3.10M (59%)", 0.59, 0xFFFFB02E),
					new dev.tige.coaltracker.gui.Row.Slice("\u00a77Concentrated Stone", "1.62M (31%)", 0.31, 0xFF6FA8FF),
					new dev.tige.coaltracker.gui.Row.Slice("\u00a77Misc (4 drops)", "0.52M (10%)", 0.10, 0xFF9AA4B2))));
			rows.add(new dev.tige.coaltracker.gui.Row.Graph("Coins per hour over this session (two-minute average)", "peak 4.83M", rate, dev.tige.coaltracker.gui.Theme.ACCENT).at(wall, mined));
			rows.add(new dev.tige.coaltracker.gui.Row.Graph("Coins earned over that session", "5.21M", coins, dev.tige.coaltracker.gui.Theme.GOOD).at(null, mined));
			Pages.previewRows = rows;
		}
		if (page == Pages.Page.BACKUPS) SystemPages.previewBackups();
		String electionFile = System.getProperty("coaltracker.previewElection", ""); // 3.42.0: a saved answer of Hypixel's public election resource
		if (page == Pages.Page.CALENDAR && !electionFile.isEmpty()) {
			try {
				long t = System.currentTimeMillis();
				String json = java.nio.file.Files.readString(java.nio.file.Path.of(electionFile));
				dev.tige.coaltracker.mayor.Mayors.preview(json, t);
				var e = dev.tige.coaltracker.mayor.Mayors.election();
				dev.tige.coaltracker.calendar.EventCalendar.previewOffice(new dev.tige.coaltracker.calendar.Schedule.Office(e.mayor(), e.minister(), t));
			} catch (Exception ex) {
				dev.tige.coaltracker.core.Mod.LOG.warn("preview election", ex);
			}
		}
		String bagFile = System.getProperty("coaltracker.previewBag", ""); // 3.30.0: line 1 owned ids, line 2 recombobulated ids (comma separated)
		if (page == Pages.Page.ACCESSORIES && !bagFile.isEmpty()) {
			try {
				java.util.List<String> lines = java.nio.file.Files.readAllLines(java.nio.file.Path.of(bagFile));
				dev.tige.coaltracker.accessories.Accessories.STORE.recordPage(null, 1, 1, java.util.List.of(lines.get(0).trim().split(",")),
						lines.size() > 1 && !lines.get(1).isBlank() ? java.util.List.of(lines.get(1).trim().split(",")) : java.util.List.of(), System.currentTimeMillis());
			} catch (Exception e) {
				dev.tige.coaltracker.core.Mod.LOG.warn("preview bag", e);
			}
		} else if (page == Pages.Page.ACCESSORIES) // example bag: a few owned accessories on one page
			dev.tige.coaltracker.accessories.Accessories.STORE.recordPage(null, 1, 1, java.util.List.of("FEATHER_TALISMAN", "WOLF_RING", "SPEED_TALISMAN",
					"CANDY_TALISMAN", "VACCINE_TALISMAN", "ZOMBIE_TALISMAN", "INTIMIDATION_TALISMAN", "BAT_TALISMAN"), java.util.List.of("WOLF_RING"), System.currentTimeMillis());
		if (page == Pages.Page.ACCESSORIES && dev.tige.coaltracker.core.Mod.PRICES.bazaar.quote("RECOMBOBULATOR_3000") == null) // example price
			dev.tige.coaltracker.core.Mod.PRICES.bazaar.set(java.util.Map.of("RECOMBOBULATOR_3000", new dev.tige.coaltracker.economy.BazaarPrices.Quote(5_800_000, 6_000_000)), System.currentTimeMillis());
		int mpTarget = Integer.getInteger("coaltracker.previewMpTarget", 0);
		if (page == Pages.Page.ACCESSORIES && mpTarget > 0) dev.tige.coaltracker.accessories.Accessories.STORE.bagOrNew(null).mpTarget = mpTarget;
		if (page == Pages.Page.SACKS) dev.tige.coaltracker.sacks.Sacks.preview(false);
		if (page == Pages.Page.MINIONS) dev.tige.coaltracker.minions.Minions.preview();
		if (page == Pages.Page.STORAGE) dev.tige.coaltracker.backpacks.StorageMemory.preview();
		if (page == Pages.Page.AFFORD) { // example wishlist and purse (made up; only ever run in a dev client)
			var cfg = dev.tige.coaltracker.core.Mod.cfg;
			cfg.affordList.clear();
			long t = System.currentTimeMillis();
			cfg.affordList.add(new dev.tige.coaltracker.afford.AffordItem("PREVIEW_DIVAN_DRILL", "§6Divan's Drill", 245_000_000, t));
			cfg.affordList.add(new dev.tige.coaltracker.afford.AffordItem("PREVIEW_GEMSTONE_GAUNTLET", "§5Gemstone Gauntlet", 38_500_000, t));
			cfg.affordList.add(new dev.tige.coaltracker.afford.AffordItem("PREVIEW_RECOMB", "§dRecombobulator 3000", 6_000_000, t));
			cfg.affordList.add(new dev.tige.coaltracker.afford.AffordItem(null, "1.00B coins", 1_000_000_000, t));
			cfg.affordPurse.put("", new dev.tige.coaltracker.afford.Afford.Purse(19_354_333, t));
			MoneyPages.selectedAfford = 0;
		}
		if (page == Pages.Page.COMPARE || page == Pages.Page.AFFORD) { // example sessions (made up, held in memory only)
			long now = System.currentTimeMillis(), h = 3_600_000L, d = 86_400_000L;
			java.util.List<dev.tige.coaltracker.analytics.SkillCompare.Lite> l = new java.util.ArrayList<>();
			for (int i = 0; i < 40; i++) {
				long t = now - i * d / 2 - h;
				dev.tige.coaltracker.data.Activity a = i % 4 == 1 ? dev.tige.coaltracker.data.Activity.FISHING : i % 4 == 3 ? dev.tige.coaltracker.data.Activity.FORAGING : dev.tige.coaltracker.data.Activity.MINING;
				long ms = (long) (h * (1 + (i % 3) * 0.5));
				double rate = a == dev.tige.coaltracker.data.Activity.MINING ? 4_200_000 + (i % 5) * 300_000 - i * 15_000 : a == dev.tige.coaltracker.data.Activity.FISHING ? 2_100_000 + (i % 3) * 200_000 : 1_600_000 + (i % 2) * 250_000;
				long main = a == dev.tige.coaltracker.data.Activity.MINING ? 160_000 : a == dev.tige.coaltracker.data.Activity.FISHING ? 260 : 9_500;
				java.time.LocalDateTime lt = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(t), java.time.ZoneId.systemDefault());
				String id = String.format("ses-%04d%02d%02d-%02d%02d", lt.getYear(), lt.getMonthValue(), lt.getDayOfMonth(), lt.getHour(), lt.getMinute());
				l.add(new dev.tige.coaltracker.analytics.SkillCompare.Lite(id, a, t, ms, rate * ms / h, main * ms / h));
			}
			dev.tige.coaltracker.analytics.CompareHistory.previewData = true;
			dev.tige.coaltracker.core.Mod.COMPARE.set(l);
		}
		if (page == Pages.Page.HEALTH) { // example readings (made up; only ever run in a dev client)
			long now = System.currentTimeMillis();
			var book = dev.tige.coaltracker.health.Health.BOOK;
			String[] seen = {"sidebar.area", "chat.profile", "world.blocks", "chat.sacks", "chat.ability.used", "chat.ability.ready", "bar.fuel",
					"tab.stats", "tab.forge", "tab.mayor", "tab.powder", "footer.cookie", "menu.collection", "menu.hotm", "chat.chest", "web.bazaar"};
			for (int i = 0; i < seen.length; i++) for (int k = 0; k <= i * 7; k++) book.hit(seen[i], now - (long) i * 900_000, "3.18.0");
			book.error("menu.sacks", now - 120_000, "NumberFormatException: For input string: \"1.2k\"", "menu \"Mining Sack\"");
			book.odd("chat.sacks", now - 300_000, "[Sacks] +3 items. (Last 30s.) | hover: ");
		}
		if (page == Pages.Page.CHECKS) { // example readings and answers (made up, held in memory only)
			long now = System.currentTimeMillis();
			var health = dev.tige.coaltracker.health.Health.BOOK;
			for (String id : new String[]{"chat.sacks", "sidebar.area", "world.blocks", "tab.stats", "chat.drop", "web.bazaar", "chat.ability.used"})
				health.hit(id, now - 600_000, "4.0.0-beta.22");
			var book = dev.tige.coaltracker.health.CheckList.BOOK;
			var W = dev.tige.coaltracker.health.CheckBook.Answer.WORKS;
			book.answer("dash.home", W, "3.49.0", "4.0.0-beta.22", now - 86_400_000);
			book.answer("dash.back", W, "4.0.0-beta.11", "4.0.0-beta.22", now - 3_600_000);
			book.answer("hud.server", W, "3.60.0", "4.0.0-beta.20", now - 5 * 86_400_000L); // older form: shows as changed
			book.answer("hud.opacity", dev.tige.coaltracker.health.CheckBook.Answer.BROKEN, "3.19.0", "4.0.0-beta.22", now - 7_200_000);
			book.reason("hud.opacity", "Looks wrong");
			book.answer("conn.spotify", dev.tige.coaltracker.health.CheckBook.Answer.SKIP, "3.22.0", "4.0.0-beta.22", now - 7_200_000);
		}
		if (page == Pages.Page.FORAGING_ANALYTICS) { // example foraging session (made up, held in memory only)
			long now = System.currentTimeMillis();
			dev.tige.coaltracker.foraging.ForagingTracker f = dev.tige.coaltracker.core.Mod.FORAGING;
			f.onTreeBlock(now);
			dev.tige.coaltracker.core.Mod.sessions.switchActivity(dev.tige.coaltracker.data.Activity.FORAGING, now);
			for (int i = 0; i < 40; i++) f.onTreeBlock(now);
			String hover = "Forest Essence x6\nForaging Experience x300\nTender Wood x3\nForest Whispers x360";
			for (int i = 0; i < 9; i++) f.onChat("Fig Tree Gift. You helped cut 100.0% and gained 4 rewards!", hover, now);
			f.onChat("- Stretching Sticks", null, now);
			f.onChat("Mangrove Tree Gift. You helped cut 84.0% and gained 4 rewards!", hover, now);
			long[] add = new long[dev.tige.coaltracker.data.MaterialRegistry.ALL.length];
			add[dev.tige.coaltracker.data.MaterialRegistry.byKey("FIG_LOG").index] = 22_400;
			add[dev.tige.coaltracker.data.MaterialRegistry.byKey("MANGROVE_LOG").index] = 9_100;
			add[dev.tige.coaltracker.data.MaterialRegistry.byKey("TENDER_WOOD").index] = 30;
			dev.tige.coaltracker.core.Mod.TRACKER.onSackGain(add);
			dev.tige.coaltracker.core.Mod.TRACKER.session.activeMs = 6 * 60_000;
			dev.tige.coaltracker.core.Mod.cfg.menuSkill = "FORAGING";
		}
		if (page == Pages.Page.TROPHY_FISH || page == Pages.Page.FISHING_LUCK) { // example readings (made up, held in memory only)
			dev.tige.coaltracker.fishing.FishingBook b = dev.tige.coaltracker.fishing.FishingLuck.BOOK;
			String p = dev.tige.coaltracker.fishing.FishingLuck.profile();
			long now = System.currentTimeMillis();
			java.util.Map<String, long[]> odger = new java.util.LinkedHashMap<>();
			int i = 0;
			for (String f : dev.tige.coaltracker.fishing.TrophyFish.ALL) {
				i++;
				odger.put(f, new long[]{40L * i, i % 5 == 0 ? 0 : 6L * i, i % 3 == 0 ? 0 : i, i % 4 == 0 ? 1 : 0});
			}
			b.onOdger(p, odger, now - 3_600_000L * 26);
			for (int k = 0; k < 30; k++) b.onTrophy(p, "Gusher", dev.tige.coaltracker.fishing.TrophyFish.Tier.BRONZE, now);
			b.onTrophy(p, "Gusher", dev.tige.coaltracker.fishing.TrophyFish.Tier.GOLD, now);
			for (int k = 0; k < 12; k++) b.onTrophy(p, "Gusher", dev.tige.coaltracker.fishing.TrophyFish.Tier.SILVER, now);
			// S25: Angler Marvin's menu with 2 claimed, then a third caught in chat.
			java.util.List<dev.tige.coaltracker.fishing.HubChallengeText.MenuItem> hub = new java.util.ArrayList<>();
			String[][] sc = {{"[Lvl 1] Sea Walker (COMMON)", "[Lvl 1] Dolphin", "Box of Common Bait Recipe", "+100 Fishing Experience", "+1 SkyBlock XP"},
					{"[Lvl 1] Sea Archer (UNCOMMON)", "Small Dolphin Charm", "Box of Uncommon Bait Recipe", "+250 Fishing Experience", "+2 SkyBlock XP"},
					{"[Lvl 1] Sea Leech (RARE)", "Medium Dolphin Charm", "Box of Rare Bait Recipe", "+500 Fishing Experience", "+3 SkyBlock XP"},
					{"[Lvl 2] Outpost Protector (EPIC)", "Large Dolphin Charm", "Box of Epic Bait Recipe", "+750 Fishing Experience", "+4 SkyBlock XP"},
					{"[Lvl 83] Hub Guardian (LEGENDARY)", "Giant Dolphin Charm", "Box of Legendary Bait Recipe", "+1,000 Fishing Experience", "+5 SkyBlock XP"},
					{"[Lvl 124] Water Hydra (MYTHIC)", "Massive Dolphin Charm", "Box of Mythic Bait Recipe", "+1,500 Fishing Experience", "+6 SkyBlock XP"}};
			for (String[] c : sc) {
				java.util.List<String> lore = new java.util.ArrayList<>(java.util.List.of("unlock the following rewards:"));
				lore.addAll(java.util.List.of(c).subList(1, c.length));
				lore.add("");
				lore.add(hub.size() < 2 ? "REWARDS CLAIMED" : "CATCH TO CLAIM REWARDS");
				hub.add(new dev.tige.coaltracker.fishing.HubChallengeText.MenuItem(c[0], "", lore));
			}
			b.onHubMenu(p, dev.tige.coaltracker.fishing.HubChallengeText.menu(hub), now - 7_500_000L);
			b.onHubCatch(p, "Sea Leech", now - 60_000L);
			String[] common = {"Lava Leech", "Magma Slug", "Moogma", "Pyroclastic Worm", "Lava Flame", "Fire Eel", "Taurus"};
			for (int k = 0; k < 1800; k++) {
				b.onSeaCreature(p, common[k % common.length], 1, now - (1800 - k) * 20_000L);
				if (k % 160 == 0) b.onSeaCreature(p, "Thunder", 1, now - (1800 - k) * 20_000L);
				if (k == 700) b.onSeaCreature(p, "Lord Jawbus", 1, now - (1800 - k) * 20_000L);
				if (k == 1500) b.onSeaCreature(p, "Plhlegblast", 1, now - (1800 - k) * 20_000L);
				if (k == 1000 || k == 1650) b.onDrop(p, "Magma Core", now - (1800 - k) * 20_000L);
			}
		}
		if (page == Pages.Page.CALENDAR) { // example readings (made up, held in memory only)
			long now = System.currentTimeMillis();
			java.util.List<dev.tige.coaltracker.calendar.Schedule.Occurrence> next = dev.tige.coaltracker.calendar.Schedule.nextN(dev.tige.coaltracker.calendar.SbEvent.JACOB, now, dev.tige.coaltracker.calendar.Schedule.Office.NONE, 3);
			String[][] crops = {{"Wheat", "Cactus", "Sugar Cane"}, {"Pumpkin", "Melon", "Nether Wart"}};
			for (int i = 0; i < Math.min(2, next.size()); i++)
				dev.tige.coaltracker.calendar.EventCalendar.JACOB.put(dev.tige.coaltracker.calendar.SkyblockClock.day(next.get(i).start()), java.util.List.of(crops[i]));
			dev.tige.coaltracker.calendar.EventCalendar.previewOffice(new dev.tige.coaltracker.calendar.Schedule.Office("Marina", "Cole", now));
			dev.tige.coaltracker.core.Mod.cfg.eventLeads.put("DARK_AUCTION", 5);
			dev.tige.coaltracker.core.Mod.cfg.eventLeads.put("JACOB", 10);
			dev.tige.coaltracker.core.Mod.cfg.eventLeads.put("CULT", 2);
		}
		if (page == Pages.Page.RARE_DROPS) { // G41: example worm spawns and drops (made up, memory only)
			long now = System.currentTimeMillis(), h = 3_600_000L;
			String p = dev.tige.coaltracker.core.Mod.PROFILE.currentId();
			dev.tige.coaltracker.drops.ScathaLuck l = dev.tige.coaltracker.drops.RareDrops.SCATHA;
			for (int k = 0; k < 2480; k++) {
				l.onSpawn(p, now - 90 * h + k * 60_000L);
				if (k == 520 || k == 1310) l.onPet(p, 1, now - 90 * h + k * 60_000L);
			}
			dev.tige.coaltracker.drops.DropLog log = dev.tige.coaltracker.drops.RareDrops.LOG;
			for (int k = 0; k < 2; k++) log.onDrop(now - (60 - 20 * k) * h, dev.tige.coaltracker.drops.DropText.parse("PET DROP! COMMON Scatha (+212 Magic Find)"), "mining", -1, p);
		}
		if (page == Pages.Page.SLAYER_ANALYTICS) { // S26: example fragments (made up; saved in the dev client's own run folder)
			long now = System.currentTimeMillis(), hour = 3_600_000L;
			String p = dev.tige.coaltracker.slayer.SlayerFragments.profile();
			dev.tige.coaltracker.slayer.FragmentBook book = dev.tige.coaltracker.slayer.SlayerFragments.BOOK;
			dev.tige.coaltracker.slayer.SlayerText.Quest wolf = new dev.tige.coaltracker.slayer.SlayerText.Quest(dev.tige.coaltracker.slayer.SlayerText.Type.WOLF, 5);
			for (int i = 40; i > 0; i -= 5) book.onDrop(p, dev.tige.coaltracker.slayer.Fragments.Kind.SVEN, i == 20 ? 2 : 1, wolf, now - i * hour);
			book.onDrop(p, dev.tige.coaltracker.slayer.Fragments.Kind.REVENANT, 1, null, now - 30 * hour);
			book.onQuestTime(p, wolf, 9 * hour, now);
			book.onQuestTime(p, new dev.tige.coaltracker.slayer.SlayerText.Quest(dev.tige.coaltracker.slayer.SlayerText.Type.ZOMBIE, 5), 3 * hour, now);
			String[][] items = {{"SVEN_FRAGMENT", "7"}, {"REVENANT_FRAGMENT", "1"}, {"STARRED_WOLFHOUND_HELMET", "1"}, {"WOLFHOUND_CHESTPLATE", "1"}, {"STARRED_POOCH_SWORD", "1"}};
			java.util.List<dev.tige.coaltracker.backpacks.StorageStore.Slot> slots = new java.util.ArrayList<>();
			for (String[] it : items) slots.add(new dev.tige.coaltracker.backpacks.StorageStore.Slot(slots.size(), it[0], it[0], Integer.parseInt(it[1]), it[0], "minecraft:paper", null));
			dev.tige.coaltracker.backpacks.StorageMemory.STORE.record(p, new dev.tige.coaltracker.backpacks.StorageStore.Page("preview", "Preview", now, 1, slots));
			dev.tige.coaltracker.gui.FragmentRows.open = dev.tige.coaltracker.slayer.Fragments.Kind.SVEN;
		}
		if (page == Pages.Page.PETS || page == Pages.Page.WHAT_NOW) { // G40: an example pet with Kat (made up, memory only)
			long now = System.currentTimeMillis() - (page == Pages.Page.WHAT_NOW ? 4 * 3_600_000L : 0); // ready by now on What Now
			String p = dev.tige.coaltracker.pets.PetUpgrades.profile();
			dev.tige.coaltracker.pets.PetUpgrades.BOOK.onLine(p, dev.tige.coaltracker.pets.KatText.parse("[NPC] Kat: I'll get your Bal upgraded to EPIC in no time!"), now - 600_000L);
			dev.tige.coaltracker.pets.PetUpgrades.BOOK.onLine(p, dev.tige.coaltracker.pets.KatText.parse("[NPC] Kat: You can pick it up in 3h 12m 40s."), now - 120_000L);
		}
		if (page == Pages.Page.WHAT_TO_FORGE || page == Pages.Page.FORGE_LEDGER || page == Pages.Page.CRAFT_PROFIT) dev.tige.coaltracker.core.Mod.PRICES.bazaar.tick(10); // live public Bazaar prices
		if (page == Pages.Page.CRAFT_PROFIT && Boolean.getBoolean("coaltracker.previewBait")) dev.tige.coaltracker.gui.MoneyPages.previewBaitBoxes(); // S27
		if (page == Pages.Page.FORGE_LEDGER || page == Pages.Page.WHAT_NOW) { // example forges (made-up prices, held in memory only)
			dev.tige.coaltracker.forge.ForgeBook b = dev.tige.coaltracker.forge.Forge.BOOK;
			String p = dev.tige.coaltracker.forge.Forge.profile();
			long now = System.currentTimeMillis(), h = 3_600_000L;
			java.util.Map<String, double[]> fake = java.util.Map.of("Refined Diamond", new double[]{204_000, 262_000, 5.6}, "Gemstone Mixture", new double[]{1_180_000, 1_420_000, 2.8},
					"Refined Mithril", new double[]{148_000, 191_000, 4.2}, "Fuel Tank", new double[]{2_050_000, 1_930_000, 7});
			dev.tige.coaltracker.forge.ForgeBook.Pricer pr = new dev.tige.coaltracker.forge.ForgeBook.Pricer() {
				public String idOf(String name) { return fake.containsKey(name) ? name : null; }
				public dev.tige.coaltracker.forge.ForgeBook.Cost cost(String id) { return new dev.tige.coaltracker.forge.ForgeBook.Cost(fake.get(id)[0], true); }
				public double value(String id) { return fake.get(id)[1]; }
				public long durationMs(String id) { return (long) (fake.get(id)[2] * h); }
			};
			String[] seq = {"Refined Diamond", "Gemstone Mixture", "Refined Mithril", "Refined Diamond", "Fuel Tank", "Gemstone Mixture", "Refined Diamond", "Refined Mithril"};
			long t = now - 9 * 24 * h;
			for (String it : seq) {
				int n = it.equals("Gemstone Mixture") ? 2 : it.equals("Refined Mithril") ? 3 : 1;
				b.onSlots(p, java.util.List.of(dev.tige.coaltracker.dailies.DailyText.forgeSlot(n + ") EMPTY")), t, pr);
				b.onSlots(p, java.util.List.of(dev.tige.coaltracker.dailies.DailyText.forgeSlot(n + ") " + it + ": " + (long) fake.get(it)[2] + "h")), t + 60_000, pr);
				t += (long) (fake.get(it)[2] * h) + 3 * h;
				b.onSlots(p, java.util.List.of(dev.tige.coaltracker.dailies.DailyText.forgeSlot(n + ") EMPTY")), t, pr);
				t += 14 * h;
			}
			b.onSlots(p, java.util.List.of(dev.tige.coaltracker.dailies.DailyText.forgeSlot("1) EMPTY"), dev.tige.coaltracker.dailies.DailyText.forgeSlot("2) EMPTY"),
					dev.tige.coaltracker.dailies.DailyText.forgeSlot("3) EMPTY"), dev.tige.coaltracker.dailies.DailyText.forgeSlot("4) EMPTY"), dev.tige.coaltracker.dailies.DailyText.forgeSlot("5) EMPTY")), now - 4 * h, pr);
			b.onSlots(p, java.util.List.of(dev.tige.coaltracker.dailies.DailyText.forgeSlot("1) Refined Diamond: Ready!"), dev.tige.coaltracker.dailies.DailyText.forgeSlot("2) Gemstone Mixture: 1h 12m"),
					dev.tige.coaltracker.dailies.DailyText.forgeSlot("3) EMPTY"), dev.tige.coaltracker.dailies.DailyText.forgeSlot("4) Fuel Tank: 3h 4m"), dev.tige.coaltracker.dailies.DailyText.forgeSlot("5) EMPTY")), now - 2 * h, pr);
			b.onSlots(p, java.util.List.of(dev.tige.coaltracker.dailies.DailyText.forgeSlot("1) Refined Diamond: Ready!")), now, pr);
			if (page == Pages.Page.WHAT_NOW) { // G37: the made-up values as Bazaar prices, so the jobs show a worth
				java.util.Map<String, dev.tige.coaltracker.economy.BazaarPrices.Quote> q = new java.util.HashMap<>();
				fake.forEach((k, v) -> q.put(k, new dev.tige.coaltracker.economy.BazaarPrices.Quote(v[1], v[1])));
				q.put("COAL", new dev.tige.coaltracker.economy.BazaarPrices.Quote(3.1, 3.4));
				dev.tige.coaltracker.core.Mod.PRICES.bazaar.set(q, now);
				for (int i = 0; i < 2; i++) dev.tige.coaltracker.minions.Minions.BOOK.record(dev.tige.coaltracker.core.Mod.PROFILE.currentId(), i + ",70,0", // two minions, full by now
						new dev.tige.coaltracker.minions.MinionText.Reading("Coal", 11, new java.util.LinkedHashMap<>(java.util.Map.of("COAL", 200L)), java.util.List.of(), 15, 7, null, java.util.List.of(), null, 0, 0), now - 72 * h);
			}
		}
		if (page == Pages.Page.DAILIES || page == Pages.Page.WHAT_NOW) { // example readings (made up, held in memory only)
			dev.tige.coaltracker.dailies.DailyBook b = dev.tige.coaltracker.dailies.Dailies.BOOK;
			long now = System.currentTimeMillis();
			String p = dev.tige.coaltracker.core.Mod.PROFILE.currentId();
			b.onCommissions(p, java.util.Map.of(dev.tige.coaltracker.dailies.DailyText.Island.CRYSTAL_HOLLOWS, false, dev.tige.coaltracker.dailies.DailyText.Island.DWARVEN_MINES, true), now);
			b.onForge(p, java.util.List.of(dev.tige.coaltracker.dailies.DailyText.forgeSlot("1) Refined Diamond: Ready!"), dev.tige.coaltracker.dailies.DailyText.forgeSlot("2) Gemstone Mixture: 3h 20m"),
					dev.tige.coaltracker.dailies.DailyText.forgeSlot("3) EMPTY")), now);
			b.onQuests(p, new dev.tige.coaltracker.dailies.DailyText.Quests(3, 2, java.util.List.of("Sulphur x30", "Rescue Mission", "Magma Boss")), now);
		}
		if (page == Pages.Page.CHESTS) { // example chests (made-up rewards)
			dev.tige.coaltracker.chests.ChestTracker t = dev.tige.coaltracker.chests.ChestLoot.TRACKER;
			long now = System.currentTimeMillis();
			for (int i = 0; i < 46; i++) t.onLine("You uncovered a treasure chest!", now);
			String[][] loot = {{"    Gemstone Powder x1,180", "    ❤ Rough Ruby Gemstone x16", "    Treasurite x2"},
					{"    Gemstone Powder x940", "    Mithril Powder x320", "    Sludge Juice x3"},
					{"    Gemstone Powder x1,320", "    ❈ Rough Amber Gemstone x24", "    Goblin Egg"},
					{"    Gemstone Powder x1,050", "    Jungle Heart", "    Pickonimbus 2000"}};
			for (int i = 0; i < 40; i++) {
				t.onLine("  CHEST LOCKPICKED", now);
				for (String l : loot[i % loot.length]) t.onLine(l, now);
				t.onLine("▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬", now);
			}
			dev.tige.coaltracker.core.Mod.TRACKER.session.activeMs = 3_600_000L / 2;
			dev.tige.coaltracker.core.Mod.PRICES.bazaar.set(java.util.Map.of("TREASURITE", new dev.tige.coaltracker.economy.BazaarPrices.Quote(5_000, 5_400),
					"SLUDGE_JUICE", new dev.tige.coaltracker.economy.BazaarPrices.Quote(1_500, 1_700), "JUNGLE_HEART", new dev.tige.coaltracker.economy.BazaarPrices.Quote(9_000, 9_500),
					"GOBLIN_EGG", new dev.tige.coaltracker.economy.BazaarPrices.Quote(2_000, 2_300)), now);
		}
		if (page == Pages.Page.BREAK_TICKS || page == Pages.Page.MINE_NOW) { // example readings (not saved: the preview never closes the dashboard normally)
			dev.tige.coaltracker.profile.AccountSnapshot s = new dev.tige.coaltracker.profile.AccountSnapshot();
			long now = System.currentTimeMillis();
			s.tickSpeed = 8444; s.tickSpeedAt = now - 120_000; s.tickSpeedTool = "Gemstone Drill";
			s.professionalLevel = 140; s.professionalSpeed = 750; s.strongArmLevel = 100; s.strongArmSpeed = 500; s.hotmAt = now - 3_600_000;
			s.flowStateLevel = 3; s.flowStateAt = now;
			dev.tige.coaltracker.core.Mod.cfg.account.put(dev.tige.coaltracker.core.Mod.PROFILE.currentId() == null ? "" : dev.tige.coaltracker.core.Mod.PROFILE.currentId(), s);
			// M26 gem value: example tab stats (made up) and NPC prices only.
			dev.tige.coaltracker.core.Mod.UTILS.onTabLines(java.util.List.of("Mining Speed: 8,444", "Mining Fortune: 412", "Gemstone Fortune: 180", "Pristine: 9.4"), now);
			dev.tige.coaltracker.core.Mod.cfg.priceMode = dev.tige.coaltracker.config.Config.PriceMode.NPC;
			if (dev.tige.coaltracker.core.Mod.PRICES.bazaar.fetchedAt() == 0) dev.tige.coaltracker.core.Mod.PRICES.bazaar.set(java.util.Map.of(), now);
		}
		final Pages.Page start = page;
		mc.gui.setScreen(new DashboardScreen(start) {
			private long total, frames, last = System.currentTimeMillis(), lastReplay = 0;

			@Override
			protected void init() {
				super.init();
				String drop = System.getProperty("coaltracker.previewDrop", "").replace('_', ' ');
				if (!drop.isEmpty()) previewOpenDrop(drop);
				String search = System.getProperty("coaltracker.previewSearch", "");
				if (!search.isEmpty()) previewSearch(search);
				if (Boolean.getBoolean("coaltracker.previewSkill")) previewOpenSkill();
				// V24: an example long job, "-1" = unknown size, "fail" = failed, else percent done
				String job = System.getProperty("coaltracker.previewJob", "");
				if (!job.isEmpty()) {
					dev.tige.coaltracker.jobs.Jobs.start("preview", "Reading Auction House prices");
					if (job.equals("fail")) dev.tige.coaltracker.jobs.Jobs.fail("preview", "Item list download failed");
					else if (!job.equals("-1")) dev.tige.coaltracker.jobs.Jobs.progress("preview", Long.parseLong(job), 100);
					else dev.tige.coaltracker.jobs.Jobs.label("preview", "Downloading item list");
				}
			}

			@Override
			public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float pt) {
				String pm = System.getProperty("coaltracker.previewMouse", ""); // GUI units, to check hover (3.45.0)
				if (pm.contains(",")) {
					mx = Integer.parseInt(pm.split(",")[0].trim());
					my = Integer.parseInt(pm.split(",")[1].trim());
				}
				long replay = Long.getLong("coaltracker.previewReplay", 0); // V5: replay the page fade and count-up every N ms
				if (replay > 0 && System.currentTimeMillis() - lastReplay > replay) {
					lastReplay = System.currentTimeMillis();
					previewReplayMotion();
				}
				long t0 = System.nanoTime();
				super.extractRenderState(g, mx, my, pt);
				total += System.nanoTime() - t0;
				frames++;
				if (System.currentTimeMillis() - last > 5000) {
					System.out.println("[preview] dashboard extract avg " + (total / frames / 1000) + " us over " + frames + " frames, fps " + Minecraft.getInstance().getFps());
					total = frames = 0;
					last = System.currentTimeMillis();
				}
			}
		});
	}

	/** Example HUD cards (made-up numbers) drawn over the title screen. */
	static final class SpotifyPreview extends net.minecraft.client.gui.screens.Screen {
		SpotifyPreview() {
			super(net.minecraft.network.chat.Component.literal("Spotify preview"));
		}

		@Override
		public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float pt) {
			super.extractRenderState(g, mx, my, pt);
			var playing = dev.tige.coaltracker.spotify.SpotifyHud.card(false);
			g.pose().pushMatrix();
			g.pose().translate(12, 12);
			dev.tige.coaltracker.hud.HudCards.drawMusic(g, playing, false);
			g.pose().translate(0, 54);
			dev.tige.coaltracker.hud.HudCards.drawMusic(g, new dev.tige.coaltracker.hud.CardModel.Music(dev.tige.coaltracker.gui.Ui.fit("A Much Longer Song Title That Will Not Fit Here", dev.tige.coaltracker.gui.Ui.Weight.SEMIBOLD, 96),
					dev.tige.coaltracker.gui.Ui.fit("Someone, Someone Else, A Third Artist", dev.tige.coaltracker.gui.Ui.Weight.REGULAR, 106),
					"", "12:04 / 58:31", false, playing.width(), playing.height()), false);
			g.pose().translate(0, 54);
			g.pose().scale(2f, 2f);
			dev.tige.coaltracker.hud.HudCards.drawMusic(g, playing, false);
			g.pose().popMatrix();
		}
	}

	/** The Server card with example values, a laggy lobby, and at 2x. */
	static final class ServerPreview extends net.minecraft.client.gui.screens.Screen {
		ServerPreview() {
			super(net.minecraft.network.chat.Component.literal("Server preview"));
		}

		@Override
		public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float pt) {
			super.extractRenderState(g, mx, my, pt);
			g.fill(0, 0, this.width, this.height, 0xFF2A3A2A);
			var good = dev.tige.coaltracker.server.ServerHud.card(true);
			var bad = java.util.List.of(
					new dev.tige.coaltracker.hud.CardModel.Pill("FPS", "24", dev.tige.coaltracker.gui.Theme.BAD),
					new dev.tige.coaltracker.hud.CardModel.Pill("PING", "–", dev.tige.coaltracker.gui.Theme.MUTED),
					new dev.tige.coaltracker.hud.CardModel.Pill("TPS", "14.20", dev.tige.coaltracker.gui.Theme.BAD),
					new dev.tige.coaltracker.hud.CardModel.Pill("DAY", "187", dev.tige.coaltracker.gui.Theme.ACCENT));
			g.pose().pushMatrix();
			g.pose().translate(12, 12);
			dev.tige.coaltracker.hud.HudCards.drawPills(g, good, false);
			g.pose().translate(0, 26);
			dev.tige.coaltracker.hud.HudCards.drawPills(g, new dev.tige.coaltracker.hud.CardModel.Pills(bad, dev.tige.coaltracker.server.ServerHud.width(bad), dev.tige.coaltracker.server.ServerHud.HEIGHT), false);
			g.pose().translate(0, 26);
			g.pose().scale(2f, 2f);
			dev.tige.coaltracker.hud.HudCards.drawPills(g, good, false);
			g.pose().popMatrix();
		}
	}

	static final class HudPreview extends net.minecraft.client.gui.screens.Screen {
		private final dev.tige.coaltracker.hud.CardModel.Tracker tracker;
		private final dev.tige.coaltracker.hud.CardModel.Tracker lifetime;
		private final java.util.List<dev.tige.coaltracker.hud.CardModel.Simple> simple;

		HudPreview() {
			super(net.minecraft.network.chat.Component.literal("HUD preview"));
			double[] spark = {3.9e6, 4.2e6, 4.6e6, 4.1e6, 3.6e6, 4.4e6, 5.1e6, 4.9e6, 4.3e6, 4.6e6, 5.3e6, 5.0e6, 4.7e6, 4.9e6, 5.2e6};
			var drops = java.util.List.of(
					new dev.tige.coaltracker.hud.CardModel.Drop("Coal", "2.91M", "5.12M", 0xFF9AA0AA),
					new dev.tige.coaltracker.hud.CardModel.Drop("Hard Stone", "9.70M", "1.88M", 0xFFAAAAAA),
					new dev.tige.coaltracker.hud.CardModel.Drop("Misc (3)", "41.2k", "310k", 0xFF9AA4B2));
			var probe = new dev.tige.coaltracker.hud.CardModel.Tracker("Coal Tracker", "Crystal Hollows · Session", "Mining", dev.tige.coaltracker.gui.Theme.GOOD,
					"4.82M", "▲ 6% last 10 min vs average", dev.tige.coaltracker.gui.Theme.GOOD, "7.31M", spark,
					java.util.List.of("COAL/HR", "HARD STONE/HR", "TIME"), java.util.List.of("2.48M", "3.34M", "0:27:23"),
					java.util.List.of(dev.tige.coaltracker.gui.Theme.TEXT, dev.tige.coaltracker.gui.Theme.TEXT, dev.tige.coaltracker.gui.Theme.BLUE),
					drops, "Profit after 120k spent", "7.19M", "Goal 1B Coal", "41h · Dec 3 · 42%", 0.42,
					java.util.List.of(), "Bazaar instasell", "SkyCompanion v" + dev.tige.coaltracker.gui.Ui.version(), 150, 0);
			tracker = withHeight(probe);
			var probe2 = new dev.tige.coaltracker.hud.CardModel.Tracker("Coal Tracker", "Crystal Hollows · Lifetime", "Idle", dev.tige.coaltracker.gui.Theme.WARN,
					"3.95M", "", 0, "1.24B", new double[0],
					java.util.List.of("COAL/HR", "HARD STONE/HR", "TIME"), java.util.List.of("2.48M", "3.34M", "312:27:23"),
					java.util.List.of(dev.tige.coaltracker.gui.Theme.TEXT, dev.tige.coaltracker.gui.Theme.TEXT, dev.tige.coaltracker.gui.Theme.BLUE),
					drops.subList(0, 2), "", "", "", "", -1,
					java.util.List.of("Stash: +12.4k unresolved (/viewstash material)"), "Bazaar instasell", "SkyCompanion v" + dev.tige.coaltracker.gui.Ui.version(), 150, 0);
			lifetime = withHeight(probe2);
			simple = java.util.List.of(
					dev.tige.coaltracker.hud.HudCards.simple(java.util.List.of("§b§lEfficiency", "§7Now: §aActive mining", "§7Efficiency: §f87%", "§7Uptime: §f94%"), dev.tige.coaltracker.gui.IconBook.hud("efficiency", "")),
					dev.tige.coaltracker.hud.HudCards.simple(java.util.List.of("§7Mining Speed Boost: §eready in 34s", "§a||||||||||||§8||||||||"), dev.tige.coaltracker.gui.IconBook.hud("cooldown", "")),
					dev.tige.coaltracker.hud.HudCards.simple(java.util.List.of("§3§lFishing", "§7Sea creatures/hr: §b412 §8(287)", "§7Trophy fish: §63"),
							dev.tige.coaltracker.gui.IconBook.hud("fishing", ""),
							new double[] {380, 395, 420, 410, 372, 360, 401, 433, 452, 440, 418, 405, 412}),
					dev.tige.coaltracker.hud.HudCards.simple(java.util.List.of("§5§lColeweight", "§7Total: §d3,412.60 §8(#1204 at sync)", "§7CW/hr: §d18.40 §8(+27.90)"), dev.tige.coaltracker.gui.IconBook.hud("coleweight", "")),
					dev.tige.coaltracker.hud.HudCards.simple(java.util.List.of("§fDailies §7· 4 open · reset 4h 12m", "§c✖ §fDwarven commission §7bonus still listed",
							"§c✖ §fforge §71 ready, 1 empty", "§c✖ §ffaction quests §73 of 5 left", "§c✖ §fexperiments"), dev.tige.coaltracker.gui.IconBook.hud("dailies", "")));
		}

		private static dev.tige.coaltracker.hud.CardModel.Tracker withHeight(dev.tige.coaltracker.hud.CardModel.Tracker t) {
			int h = dev.tige.coaltracker.hud.HudCards.trackerHeight(t);
			return new dev.tige.coaltracker.hud.CardModel.Tracker(t.title(), t.sub(), t.status(), t.statusColor(), t.rate(), t.trend(), t.trendColor(), t.total(),
					t.spark(), t.statLabels(), t.statValues(), t.statColors(), t.drops(), t.profitLabel(), t.profit(), t.goalLabel(), t.goalRight(),
					t.goalFraction(), t.warnings(), t.footLeft(), t.footRight(), t.width(), h);
		}

		private long total, frames, last = System.currentTimeMillis();

		@Override
		public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float pt) {
			super.extractRenderState(g, mx, my, pt);
			long t0 = System.nanoTime();
			drawCards(g);
			total += System.nanoTime() - t0;
			frames++;
			if (System.currentTimeMillis() - last > 5000) {
				System.out.println("[preview] hud extract avg " + (total / frames / 1000) + " us over " + frames + " frames, fps " + Minecraft.getInstance().getFps());
				total = frames = 0;
				last = System.currentTimeMillis();
			}
		}

		private void drawCards(net.minecraft.client.gui.GuiGraphicsExtractor g) {
			g.pose().pushMatrix();
			g.pose().translate(12, 12);
			dev.tige.coaltracker.hud.HudCards.drawTracker(g, tracker, false);
			g.pose().popMatrix();
			g.pose().pushMatrix();
			g.pose().translate(172, 12);
			dev.tige.coaltracker.hud.HudCards.drawTracker(g, lifetime, false);
			g.pose().popMatrix();
			int y = 12;
			for (var c : simple) {
				g.pose().pushMatrix();
				g.pose().translate(332, y);
				dev.tige.coaltracker.hud.HudCards.drawSimple(g, c, false);
				g.pose().popMatrix();
				y += c.height() + 8;
			}
			g.pose().pushMatrix();
			g.pose().translate(332, y + 4);
			g.pose().scale(1.5f, 1.5f);
			dev.tige.coaltracker.hud.HudCards.drawSimple(g, simple.get(0), false);
			g.pose().popMatrix();
		}
	}
}
