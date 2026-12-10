package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.MaterialRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PagesTest {
	private static final int COAL = MaterialRegistry.byKey("COAL").index, STONE = MaterialRegistry.byKey("HARD_STONE").index;

	@BeforeEach
	void setUp() {
		Mod.cfg = new Config();
		Mod.cfg.priceMode = Config.PriceMode.NPC;
		Mod.cfg.menuSkill = "MINING"; // the item-by-item view of the Profit Tracker and Collection (3.77.0)
		Mod.TRACKER.reset();
		Mod.TRACKER.lifetime.clear();
		Mod.TRACKER.paused = false;
		var s = Mod.TRACKER.session;
		s.units[COAL] = 16_000;
		s.bySource[COAL][Events.Source.INVENTORY.ordinal()] = 4_000;
		s.bySource[COAL][Events.Source.SACKS.ordinal()] = 4_000;
		s.bySource[COAL][Events.Source.MATERIAL_STASH.ordinal()] = 8_000;
		s.units[STONE] = 4_000;
		s.bySource[STONE][Events.Source.SACKS.ordinal()] = 4_000;
		s.coins = 20_000;
		s.coinsByMaterial[COAL] = 16_000;
		s.coinsByMaterial[STONE] = 4_000;
		s.activeMs = 1_800_000;
	}

	@AfterEach
	void tearDown() {
		Mod.TRACKER.reset();
		Mod.TRACKER.lifetime.clear();
		Mod.cfg = new Config();
	}

	private static <T extends Row> List<T> of(List<Row> rows, Class<T> type) {
		return rows.stream().filter(type::isInstance).map(type::cast).toList();
	}

	@Test
	void overviewShowsHeadlineNumbersAndMaterials() {
		List<Row> rows = Pages.overview();
		Row.Cards cards = of(rows, Row.Cards.class).get(0);
		assertEquals("40.0k", cards.cards().get(0).value()); // coins per hour
		assertEquals("20.0k", cards.cards().get(1).value());
		assertEquals("40.0k", cards.cards().get(2).value()); // items per hour
		assertEquals("0:30:00", cards.cards().get(3).value());
		List<Row.Table> table = of(rows, Row.Table.class);
		assertEquals(3, table.size()); // header, coal, hard stone
		assertArrayEquals(new String[]{"§fCoal", "16.0k", "32.0k", "§616.0k"}, table.get(1).cells());
		assertEquals("Prices: NPC", of(rows, Row.Note.class).get(0).text());
	}

	@Test
	void profitPageSharesAddUpAndExpensesShow() {
		Mod.TRACKER.addExpense(5_000);
		List<Row> rows = MiningPages.profit();
		Row.Cards cards = of(rows, Row.Cards.class).get(0);
		assertEquals("5.0k", cards.cards().get(1).value());
		assertEquals("15.0k", cards.cards().get(2).value());
		assertEquals("30.0k", cards.cards().get(3).value());
		Row.Pie pie = of(rows, Row.Pie.class).get(0); // pie chart is the default
		assertEquals(0.8, pie.slices().get(0).fraction(), 1e-9);
		assertEquals(0.2, pie.slices().get(1).fraction(), 1e-9);
		assertEquals("§fCoal", pie.slices().get(0).label());
		assertTrue(of(rows, Row.Bar.class).isEmpty());
		Row.Dropdown method = of(rows, Row.Dropdown.class).get(0); // 3.108.0: the mining method filter comes first
		assertEquals("All mining sessions", method.value());
		Row.Dropdown chart = of(rows, Row.Dropdown.class).get(1);
		assertEquals("Pie chart", chart.value());
		assertEquals(List.of("Pie chart", "Bar graph"), chart.options());
		chart.choose().accept(1);
		assertEquals(Config.ChartStyle.BAR, Mod.cfg.chartStyle);
		List<Row.Bar> bars = of(MiningPages.profit(), Row.Bar.class);
		assertEquals(0.8, bars.get(0).parts()[0], 1e-9);
		assertEquals(0.2, bars.get(1).parts()[0], 1e-9);
		assertTrue(of(MiningPages.profit(), Row.Pie.class).isEmpty());
		Mod.cfg.chartStyle = Config.ChartStyle.PIE;
		// The expense buttons change the shared tracker, not a copy.
		of(rows, Row.Buttons.class).get(0).buttons().get(3).action().run();
		assertEquals(0, Mod.TRACKER.session.expenses, 1e-9);
	}

	@Test
	void collectionPageSplitsBySourceWithoutInventingAnything() {
		List<Row> rows = MiningPages.collection();
		Row.Cards cards = of(rows, Row.Cards.class).get(0);
		assertEquals("4.0k", cards.cards().get(0).value());
		assertEquals("8.0k", cards.cards().get(1).value());
		assertEquals("8.0k", cards.cards().get(2).value());
		assertEquals("0", cards.cards().get(3).value());
		List<Row.Pie> pies = of(rows, Row.Pie.class);
		assertEquals(2, pies.size());
		assertEquals(0.8, pies.get(0).slices().get(0).fraction(), 1e-9);  // coal is 16k of 20k items
		assertEquals(0.2, pies.get(1).slices().get(0).fraction(), 1e-9);  // inventory 4k of 20k
		assertEquals(0.4, pies.get(1).slices().get(2).fraction(), 1e-9);  // stash 8k of 20k
		Mod.cfg.chartStyle = Config.ChartStyle.BAR;
		assertArrayEquals(new double[]{0.25, 0.25, 0.5}, of(MiningPages.collection(), Row.Bar.class).get(0).parts(), 1e-9);
		Mod.cfg.chartStyle = Config.ChartStyle.PIE;
		assertArrayEquals(new String[]{"§fCoal", "16.0k", "4.0k", "4.0k", "8.0k"}, of(rows, Row.Table.class).get(1).cells());

		Mod.TRACKER.onStashTotal(100);
		Mod.TRACKER.onStashTotal(1_600);
		assertEquals("1.5k", of(MiningPages.collection(), Row.Cards.class).get(0).cards().get(3).value());
	}

	@Test
	void lifetimeViewReadsTheLifetimeTotals() {
		Mod.cfg.showLifetime = true;
		assertEquals("0", of(Pages.overview(), Row.Cards.class).get(0).cards().get(1).value());
		assertEquals("Lifetime", Pages.viewName());
	}

	@Test
	void settingsRowsChangeTheSharedSettings() {
		List<Row> rows = new java.util.ArrayList<>(Pages.miningSettings());
		rows.addAll(SystemPages.settingsAll(() -> { }));
		// 3.81.0: one "Track mining in" choice replaces three toggles.
		Row.Dropdown area = of(rows, Row.Dropdown.class).stream().filter(d -> d.label().equals("Track mining in")).findFirst().orElseThrow();
		assertEquals("All mining islands", area.value());
		area.choose().accept(0);
		assertTrue(Mod.cfg.hollowsOnly);
		assertFalse(Mod.cfg.miningIslands);
		area.choose().accept(2);
		assertFalse(Mod.cfg.hollowsOnly);
		assertTrue(Mod.cfg.skyblockOnly);
		area.choose().accept(3);
		assertFalse(Mod.cfg.skyblockOnly);
		assertEquals(3, Pages.miningAreaChoice(Mod.cfg));

		Row.Dropdown method = of(rows, Row.Dropdown.class).stream().filter(c -> c.label().equals("Selling method")).findFirst().orElseThrow();
		assertEquals("NPC", method.value());
		assertEquals(List.of("Bazaar instasell", "Bazaar sell offer", "NPC"), method.options());
		method.choose().accept(1);
		assertEquals(Config.PriceMode.SELL_OFFER, Mod.cfg.priceMode);
		method.choose().accept(0);
		assertEquals(Config.PriceMode.INSTASELL, Mod.cfg.priceMode);

		Row.Slider idle = of(rows, Row.Slider.class).get(0);
		assertEquals("30 s", idle.valueText());
		idle.setFraction().accept(1.0);
		assertEquals(300, Mod.cfg.idleSeconds);
		idle.setFraction().accept(-3.0);
		assertEquals(10, Mod.cfg.idleSeconds);

		Row.Slider tax = of(rows, Row.Slider.class).stream().filter(r -> r.label().equals("Bazaar tax")).findFirst().orElseThrow();
		assertEquals("1.25%", tax.valueText());
		tax.setFraction().accept(0.5);
		assertEquals(2.5, Mod.cfg.bazaarTaxPercent, 1e-9);

		Row.Slider pause = of(rows, Row.Slider.class).stream().filter(r -> r.label().startsWith("Pause efficiency")).findFirst().orElseThrow();
		assertEquals("5 min", pause.valueText());
		pause.setFraction().accept(1.0);
		assertEquals(60, Mod.cfg.effPauseMinutes);
	}

	@Test
	void sliderStepsAndStatus() {
		assertEquals(35, Pages.fromFraction(0.09, 10, 300, 5), 1e-9);
		assertEquals(1.25, Pages.fromFraction(0.25, 0, 5, 0.125), 1e-9);
		assertEquals("Not in a tracked area", Pages.status().value()); // tests never stand in the Crystal Hollows
		Mod.cfg.hollowsOnly = false;
		Mod.cfg.skyblockOnly = false;
		assertEquals("Idle", Pages.status().value());
		Mod.TRACKER.paused = true;
		assertEquals("Paused", Pages.status().value());
		assertEquals(0xFF55FFFF, Theme.legacy("§b"));
	}

	@Test
	void pieSlicesAreInTrueProportionAndPixelsMapToSlices() {
		double[] shares = PieMath.drawnShares(new double[]{0.45, 0.0485, 0.0015, 0});
		assertArrayEquals(new double[]{0.9, 0.097, 0.003, 0}, shares, 1e-9); // no minimum size
		assertArrayEquals(new double[]{0, 0}, PieMath.drawnShares(new double[]{0, 0}), 1e-9);

		double[] quarters = {0.25, 0.25, 0.5};
		assertEquals(0, PieMath.sliceAt(quarters, 50, -50));   // top right
		assertEquals(1, PieMath.sliceAt(quarters, 50, 50));    // bottom right
		assertEquals(2, PieMath.sliceAt(quarters, -50, 50));   // left half
		assertEquals(2, PieMath.sliceAt(quarters, -50, -50));
		assertEquals(-1, PieMath.sliceAt(quarters, 0.2, -80)); // on the line at the top
		assertEquals(-1, PieMath.sliceAt(quarters, 80, 0.2));  // on the line between the first two
		assertEquals(0, PieMath.sliceAt(new double[]{1}, 0.2, -80)); // a single slice has no lines
	}

	@Test
	void menuShowsTopTwoPlusMiscWithAnOptionToListMisc() {
		int mithril = MaterialRegistry.byKey("MITHRIL").index, iron = MaterialRegistry.byKey("IRON").index;
		var s = Mod.TRACKER.session;
		s.units[mithril] = 500;  s.coinsByMaterial[mithril] = 3_000; s.bySource[mithril][Events.Source.SACKS.ordinal()] = 500;
		s.units[iron] = 300;     s.coinsByMaterial[iron] = 1_000;    s.bySource[iron][Events.Source.INVENTORY.ordinal()] = 300;
		s.coins = 24_000;

		// Coal (16k coins) and Hard Stone (4k) are the top two; Mithril and Iron become Misc.
		List<Row.Table> overview = of(Pages.overview(), Row.Table.class);
		assertEquals(4, overview.size());
		assertArrayEquals(new String[]{"§7Misc (2 drops)", "800", "1.6k", "§64.0k"}, overview.get(3).cells());

		Row.Pie profitPie = of(MiningPages.profit(), Row.Pie.class).get(0);
		assertEquals(3, profitPie.slices().size());
		assertEquals("§7Misc (2 drops)", profitPie.slices().get(2).label());
		assertEquals(4_000.0 / 24_000, profitPie.slices().get(2).fraction(), 1e-9);

		List<Row> collection = MiningPages.collection();
		assertEquals(3, of(collection, Row.Pie.class).get(0).slices().size());
		assertArrayEquals(new String[]{"§7Misc (2 drops)", "800", "300", "500", "0"}, of(collection, Row.Table.class).get(3).cells());
		assertEquals(4, of(collection, Row.Table.class).size());

		// Turn the option on: the Misc drops are listed under it, and the chart stays at three slices.
		Row.Toggle list = of(Pages.overview(), Row.Toggle.class).get(0);
		assertFalse(list.on());
		list.flip().run();
		assertTrue(Mod.cfg.showMiscItems);
		overview = of(Pages.overview(), Row.Table.class);
		assertEquals(6, overview.size());
		assertArrayEquals(new String[]{"  §bMithril", "500", "1.0k", "§63.0k"}, new String[]{overview.get(4).cells()[0].replaceAll("§.", "§b").replace("§b§b", "§b"),
				overview.get(4).cells()[1], overview.get(4).cells()[2], overview.get(4).cells()[3]});
		assertEquals(3, of(MiningPages.profit(), Row.Pie.class).get(0).slices().size());
		assertTrue(of(MiningPages.profit(), Row.Table.class).stream().anyMatch(t -> t.cells()[0].equals("Inside Misc")));
		assertEquals(6, of(MiningPages.collection(), Row.Table.class).size());

		Mod.cfg.chartStyle = Config.ChartStyle.BAR;
		assertEquals(3, of(MiningPages.profit(), Row.Bar.class).size());
		assertArrayEquals(new double[]{0.375, 0.625, 0}, of(MiningPages.collection(), Row.Bar.class).get(2).parts(), 1e-9);
	}

	@Test
	void goalPickerIsADropDownOfEveryChoice() {
		GoalPages.draftWhat = -1;
		GoalPages.draftScope = 0;
		Row.Dropdown what = of(MoneyPages.goals(), Row.Dropdown.class).stream().filter(d -> d.label().equals("What")).findFirst().orElseThrow();
		assertEquals("Coins", what.options().get(0));
		assertEquals(0, what.selected());
		int coal = what.options().indexOf("Coal");
		assertTrue(coal > 0);
		what.choose().accept(coal);
		List<Row.Dropdown> after = of(MoneyPages.goals(), Row.Dropdown.class);
		assertEquals("Coal", after.get(0).value());
		Row.Dropdown scope = after.stream().filter(d -> d.label().equals("Counted as")).findFirst().orElseThrow();
		assertEquals(2, scope.options().size()); // 3.16.0: collection goals have their own section
		scope.choose().accept(1);
		assertEquals(1, GoalPages.draftScope);
		of(MoneyPages.goals(), Row.Dropdown.class).get(0).choose().accept(0);
		GoalPages.draftScope = 0;
		Row.Dropdown amount = of(MoneyPages.goals(), Row.Dropdown.class).stream().filter(d -> d.label().equals("How much")).findFirst().orElseThrow();
		assertEquals(GoalPages.GOAL_AMOUNTS.length, amount.options().size());
		amount.choose().accept(0);
		assertEquals(0, GoalPages.draftAmount);
		GoalPages.draftAmount = 4;
	}

	@Test
	void collectionGoalSectionOffersEveryCollection() {
		Mod.cfg.goals.clear();
		GoalPages.draftCat = 0;
		GoalPages.draftColl = 0;
		GoalPages.draftTarget = 0;
		List<Row.Dropdown> d = of(MoneyPages.goals(), Row.Dropdown.class);
		Row.Dropdown skill = d.stream().filter(x -> x.label().equals("Skill")).findFirst().orElseThrow();
		assertEquals(List.of("Farming", "Mining", "Combat", "Foraging", "Fishing", "Rift"), skill.options());
		Row.Dropdown coll = d.stream().filter(x -> x.label().equals("Collection")).findFirst().orElseThrow();
		int wheat = -1;
		for (int i = 0; i < coll.options().size(); i++) if (coll.options().get(i).startsWith("Wheat")) wheat = i;
		assertTrue(wheat >= 0);
		coll.choose().accept(wheat);
		Row.Dropdown target = of(MoneyPages.goals(), Row.Dropdown.class).stream().filter(x -> x.label().equals("Target")).findFirst().orElseThrow();
		assertTrue(target.options().get(0).startsWith("Next tier: I ("));
		assertTrue(target.options().get(1).startsWith("Max tier: "));
		Row.Buttons add = (Row.Buttons) MoneyPages.goals().stream().filter(r -> r instanceof Row.Buttons b && b.buttons().get(0).label().equals("Add collection goal")).findFirst().orElseThrow();
		add.buttons().get(0).action().run();
		assertEquals("COLLECTION:WHEAT", Mod.cfg.goals.get(0).what);
		assertEquals(dev.tige.coaltracker.collections.CollectionCatalog.byId("WHEAT").tiers()[0], Mod.cfg.goals.get(0).target, 1e-9);
		Mod.cfg.goals.clear();
	}

	@Test
	void skillsHiddenInTheSetupLeaveTheSidebar() {
		Mod.cfg.menuSkill = "ALL";
		Mod.cfg.hiddenSkills.clear();
		int all = Pages.visiblePages().size();
		assertFalse(Pages.visible(Pages.Page.SETUP));
		try {
			Mod.cfg.hiddenSkills.add("FISHING");
			assertFalse(Pages.visible(Pages.Page.TROPHY_FISH));
			assertFalse(Pages.visible(Pages.Page.FISHING_LUCK));
			assertTrue(Pages.visible(Pages.Page.ROUTES));
			assertTrue(Pages.visible(Pages.Page.SETTINGS));
			assertEquals(all - 2, Pages.visiblePages().size());
			// A hidden skill picked in the switch counts as All skills.
			Mod.cfg.menuSkill = "FISHING";
			assertNull(Pages.skillFilter());
			Mod.cfg.menuSkill = "ALL";
			Mod.cfg.hiddenSkills.add("MINING");
			assertFalse(Pages.visible(Pages.Page.BREAK_TICKS));
			assertFalse(Pages.visible(Pages.Page.FORGE_LEDGER), "the Forge follows Mining");
			assertTrue(Pages.visible(Pages.Page.PROFIT));
		} finally {
			Mod.cfg.hiddenSkills.clear();
			Mod.cfg.menuSkill = "ALL";
		}
	}

	@Test
	void skillSwitchShowsGeneralPagesPlusTheChosenSkill() {
		Mod.cfg.menuSkill = "ALL";
		// Overview is folded into the Profit Tracker (3.77.0).
		// Overview is folded into the Profit Tracker (3.77.0); Mining Settings and Spotify live in Settings tabs (3.78.0).
		// ... and the first-run setup (3.111.0) is never in the sidebar.
		assertEquals(Pages.Page.values().length - Pages.MERGED.size() - 4, Pages.visiblePages().size());
		Mod.cfg.menuSkill = "FISHING";
		assertFalse(Pages.visible(Pages.Page.OVERVIEW));
		assertTrue(Pages.visible(Pages.Page.PROFIT));
		assertTrue(Pages.visible(Pages.Page.TROPHY_FISH));
		assertFalse(Pages.visible(Pages.Page.ROUTES));
		assertFalse(Pages.visible(Pages.Page.MINING_SETTINGS));
		Mod.cfg.menuSkill = "MINING";
		assertTrue(Pages.visible(Pages.Page.BREAK_TICKS));
		assertFalse(Pages.visible(Pages.Page.FISHING_LUCK));
		Mod.cfg.menuSkill = "nonsense";
		assertNull(Pages.skillFilter());
		Mod.cfg.menuSkill = "ALL";
		// Pages of one section stay together in the sidebar.
		java.util.Set<Pages.Group> seen = new java.util.HashSet<>();
		Pages.Group last = null;
		for (Pages.Page p : Pages.visiblePages()) {
			if (p.group != last) assertTrue(seen.add(p.group), p + " splits its section");
			last = p.group;
		}
		assertEquals(Pages.Group.MINING, Pages.hudSkill("coleweight"));
		assertEquals(Pages.Group.FISHING, Pages.hudSkill("luck"));
		assertEquals(Pages.Group.GENERAL, Pages.hudSkill("buffs"));
		// Audit U2 (3.64.0): History and Analytics follow the skill switch.
		Mod.cfg.menuSkill = "FISHING";
		assertEquals(Pages.Page.FISHING_HISTORY, Pages.resolved(Pages.Page.HISTORY));
		assertEquals(Pages.Page.FISHING_ANALYTICS, Pages.resolved(Pages.Page.ANALYTICS));
		// 3.77.0: with one skill picked its own History / Analytics sit in its section, right after Live.
		assertTrue(Pages.visible(Pages.Page.FISHING_HISTORY));
		assertFalse(Pages.visible(Pages.Page.HISTORY));
		assertFalse(Pages.visible(Pages.Page.MINING_HISTORY));
		List<Pages.Page> order = Pages.visiblePages();
		int firstFishing = order.indexOf(Pages.Page.FISHING_HISTORY);
		for (int i = 0; i < firstFishing; i++) assertEquals(Pages.Group.LIVE, order.get(i).group, order.get(i) + " comes before the picked skill");
		assertEquals(Pages.Page.FISHING_ANALYTICS, order.get(firstFishing + 1));
		for (dev.tige.coaltracker.data.Activity skillA : dev.tige.coaltracker.data.Activity.values()) {
			String skill = skillA.name();
			Mod.cfg.menuSkill = skill;
			java.util.Set<Pages.Group> groups = new java.util.HashSet<>();
			Pages.Group prev = null;
			for (Pages.Page p : Pages.visiblePages()) {
				if (p.group != prev) assertTrue(groups.add(p.group), skill + ": " + p + " splits its section");
				prev = p.group;
			}
			assertTrue(groups.contains(Pages.skillFilter()), skill + " has pages of its own");
		}
		// Switching skill keeps History / Analytics on the matching skill and leaves hidden pages for the Profit Tracker.
		Mod.cfg.menuSkill = "SLAYER";
		assertEquals(Pages.Page.SLAYER_HISTORY, Pages.afterSkillChange(Pages.Page.FISHING_HISTORY));
		assertEquals(Pages.Page.SLAYER_ANALYTICS, Pages.afterSkillChange(Pages.Page.ANALYTICS));
		assertEquals(Pages.Page.PROFIT, Pages.afterSkillChange(Pages.Page.TROPHY_FISH));
		assertEquals(Pages.Page.STORAGE, Pages.afterSkillChange(Pages.Page.STORAGE));
		Mod.cfg.menuSkill = "ALL";
		assertEquals(Pages.Page.HISTORY, Pages.afterSkillChange(Pages.Page.SLAYER_HISTORY));
		assertEquals(Pages.Page.ANALYTICS, Pages.afterSkillChange(Pages.Page.SLAYER_ANALYTICS));
		assertEquals(Pages.Page.ACCOUNT_HISTORY, Pages.resolved(Pages.Page.HISTORY));
		assertEquals(Pages.Page.COMPARE, Pages.resolved(Pages.Page.ANALYTICS));
		assertEquals(Pages.Page.ANALYTICS, Pages.sidebarPage(Pages.Page.DIANA_ANALYTICS));
		assertEquals(Pages.Page.HISTORY, Pages.sidebarPage(Pages.Page.MINING_HISTORY));
	}

	@Test
	void buffsAndAlertsLeftTheMiningToolsPage() {
		List<Row> tools = Pages.build(Pages.Page.UTILITIES, () -> { });
		assertTrue(tools.stream().noneMatch(r -> r instanceof Row.Title t && (t.text().startsWith("Buffs") || t.text().equals("Price alerts"))));
		List<Row> buffs = Pages.build(Pages.Page.BUFFS, () -> { });
		assertTrue(buffs.stream().anyMatch(r -> r instanceof Row.Title t && t.text().startsWith("Buffs")));
		assertTrue(buffs.stream().anyMatch(r -> r instanceof Row.Title t && t.text().equals("Price alerts")));
	}

	@Test
	void skillHistoriesNeverMixRates() {
		com.google.gson.JsonObject mine = com.google.gson.JsonParser.parseString(
				"{\"id\":\"cur-20261126-120000\",\"activeMs\":3600000,\"coins\":10000000}").getAsJsonObject();
		com.google.gson.JsonObject fish = com.google.gson.JsonParser.parseString(
				"{\"id\":\"cur-20261126-140000\",\"activity\":\"fishing\",\"activeMs\":3600000,\"coins\":1000000,\"fishing\":{\"seaCreatures\":120,\"casts\":400}}").getAsJsonObject();
		Mod.HISTORY.set(List.of(dev.tige.coaltracker.analytics.SessionSummary.fromJson(fish), dev.tige.coaltracker.analytics.SessionSummary.fromJson(mine)));
		assertEquals(1, Mod.HISTORY.sessionsOf(dev.tige.coaltracker.data.Activity.FISHING).size());
		assertEquals(10_000_000, HistoryPages.totals(Mod.HISTORY.sessionsOf(dev.tige.coaltracker.data.Activity.MINING)).perHour(), 1e-6);
		assertEquals(120, Mod.HISTORY.sessionsOf(dev.tige.coaltracker.data.Activity.FISHING).get(0).fishingPerHour("seaCreatures"), 1e-9);
		List<Row> acct = Pages.build(Pages.Page.ACCOUNT_HISTORY, () -> { });
		assertTrue(acct.stream().anyMatch(r -> r instanceof Row.Table t && t.cells()[0].equals("Mining") && t.cells()[4].equals("§6" + TextUtil.fmt(10_000_000))));
		assertTrue(acct.stream().anyMatch(r -> r instanceof Row.Table t && t.cells()[0].equals("Fishing") && t.cells()[4].equals("§6" + TextUtil.fmt(1_000_000))));
		assertTrue(Pages.build(Pages.Page.FISHING_HISTORY, () -> { }).stream().anyMatch(r -> r instanceof Row.Pick p && p.cells()[4].equals("§b120")));
		assertFalse(Pages.build(Pages.Page.FISHING_ANALYTICS, () -> { }).isEmpty());
		Mod.HISTORY.set(List.of());
	}

	@Test
	void goalsFollowTheSkillSwitch() {
		var mining = dev.tige.coaltracker.data.Activity.MINING;
		var fishing = dev.tige.coaltracker.data.Activity.FISHING;
		var coins = new dev.tige.coaltracker.goals.Goal(dev.tige.coaltracker.goals.Goal.COINS, 1e6, false);
		assertTrue(ProfitPages.goalShown(coins, fishing));
		var coal = new dev.tige.coaltracker.goals.Goal(MaterialRegistry.ALL[0].key, 1e6, false);
		assertTrue(ProfitPages.goalShown(coal, null));
		assertTrue(ProfitPages.goalShown(coal, MaterialRegistry.ALL[0].activity));
		assertFalse(ProfitPages.goalShown(coal, dev.tige.coaltracker.data.Activity.DIANA));
		assertTrue(ProfitPages.goalShown(dev.tige.coaltracker.goals.Goal.skill("FISHING", 1), fishing));
		assertFalse(ProfitPages.goalShown(dev.tige.coaltracker.goals.Goal.skill("FISHING", 1), mining));
		assertTrue(ProfitPages.goalShown(dev.tige.coaltracker.goals.Goal.skill("COMBAT", 1), dev.tige.coaltracker.data.Activity.SLAYER));
		assertFalse(ProfitPages.goalShown(dev.tige.coaltracker.goals.Goal.skill("FARMING", 1), mining));
		assertTrue(ProfitPages.goalShown(dev.tige.coaltracker.goals.Goal.collection("WHEAT", 1), null));
		assertFalse(ProfitPages.goalShown(dev.tige.coaltracker.goals.Goal.collection("WHEAT", 1), mining));
	}

	@Test
	void settingsComeInTabsAndFeaturePagesLinkToThem() {
		List<Row> rows = SystemPages.settings(() -> { });
		Row.Tabs tabs = (Row.Tabs) rows.get(0);
		assertEquals(List.of("General", "HUD", "Notifications", "Tracking", "Prices", "Connections"), tabs.names());
		tabs.pick().accept(SystemPages.TAB_PRICES);
		assertTrue(of(SystemPages.settings(() -> { }), Row.Dropdown.class).stream().anyMatch(d -> d.label().equals("Selling method")));
		SystemPages.settingsTab = SystemPages.TAB_GENERAL;
		// Every skill's "end the session" choice is in one place, fishing included.
		List<String> ends = of(SystemPages.settingsTracking(), Row.Dropdown.class).stream().map(Row.Dropdown::label).filter(l -> l.contains(": after")).toList();
		assertEquals(5, ends.size());
		Row.Dropdown fishing = of(SystemPages.settingsTracking(), Row.Dropdown.class).stream().filter(d -> d.label().startsWith("Fishing")).findFirst().orElseThrow();
		assertEquals("3 minutes", fishing.value());
		fishing.choose().accept(4);
		assertEquals(10, Mod.cfg.fishingEndMinutes);
		// A setting lives in exactly one tab.
		java.util.Map<String, Integer> seen = new java.util.HashMap<>();
		for (Row r : SystemPages.settingsAll(() -> { })) if (r instanceof Row.Toggle t) seen.merge(t.label(), 1, Integer::sum);
		seen.forEach((label, n) -> assertEquals(1, n, label + " shows in more than one tab"));
		// The slayer page no longer holds the end timer; it links to the Tracking tab.
		assertTrue(of(Pages.build(Pages.Page.SLAYER_ANALYTICS, () -> { }), Row.Dropdown.class).stream().noneMatch(d -> d.label().startsWith("End the session")));
	}

	@Test
	void mergedSettingsFoldAndShareOneChoice() {
		// 3.81.0: efficiency timings sit behind an Advanced fold but search still finds them.
		Pages.advancedOpen = false;
		assertTrue(of(Pages.miningSettings(), Row.Slider.class).stream().noneMatch(sl -> sl.label().startsWith("Pause efficiency")));
		assertTrue(of(SystemPages.settingsAll(() -> { }), Row.Slider.class).stream().anyMatch(sl -> sl.label().startsWith("Pause efficiency")));
		assertFalse(Pages.advancedOpen);
		// No "Numbers shown" or "Lifetime totals" rows any more: the top switch has Session / Profile / Lifetime.
		assertTrue(of(SystemPages.settingsAll(() -> { }), Row.Dropdown.class).stream().noneMatch(d -> d.label().equals("Numbers shown") || d.label().equals("Lifetime totals")));
		// One "sells as" row per item: the per-item method and the hand pick never both apply.
		dev.tige.coaltracker.data.Material coal = dev.tige.coaltracker.data.MaterialRegistry.ALL[0];
		Mod.cfg.priceMode = Config.PriceMode.INSTASELL;
		Mod.cfg.sellExactByMaterial.put(coal.key, "NPC");
		Row.Dropdown sells = (Row.Dropdown) MiningPages.sellAsDropdown(coal);
		int bestOffer = sells.options().indexOf(sells.options().stream().filter(o -> o.startsWith("Best item, sell offer")).findFirst().orElseThrow());
		sells.choose().accept(bestOffer);
		assertFalse(Mod.cfg.sellExactByMaterial.containsKey(coal.key));
		assertEquals(Config.PriceMode.SELL_OFFER, Mod.cfg.priceModeByMaterial.get(coal.key));
		sells = (Row.Dropdown) MiningPages.sellAsDropdown(coal);
		assertEquals(bestOffer, sells.selected());
		sells.choose().accept(0);
		assertFalse(Mod.cfg.priceModeByMaterial.containsKey(coal.key));
	}

	@Test
	void coinNumbersExplainWhereTheyComeFrom() {
		// AC2: Shift over a coin card or table row shows its source; cards that are not coins have none.
		List<Row> rows = MiningPages.profit();
		Row.Cards first = of(rows, Row.Cards.class).get(0);
		assertTrue(first.cards().get(0).source() != null);
		assertNull(first.cards().get(1).source()); // expenses: typed in by the player
		List<String> lines = first.cards().get(0).source().get();
		assertEquals(dev.tige.coaltracker.analytics.NumberSource.HEAD, lines.get(0));
		assertTrue(String.join("\n", lines).contains("Coal"));
		Row.Cards second = of(rows, Row.Cards.class).get(1);
		assertTrue(String.join("\n", second.cards().get(0).source().get()).contains("Per hour"));
		assertNull(second.cards().get(2).source());
		assertTrue(of(rows, Row.Table.class).stream().anyMatch(t -> t.source() != null && !t.header()));
		assertEquals(second.cards().get(0).source(), DashboardScreen.sourceOf(new Row.KeyValue("a", "b").from(second.cards().get(0).source())));
	}
}
