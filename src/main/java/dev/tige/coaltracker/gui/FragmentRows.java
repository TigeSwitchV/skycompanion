package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.slayer.FragmentBook;
import dev.tige.coaltracker.slayer.Fragments;
import dev.tige.coaltracker.slayer.SlayerFragments;
import dev.tige.coaltracker.slayer.SlayerView;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * The Slayer Fragments block on Slayer Analytics (idea S26): one line per boss, and the picked boss's upgrades
 * with what each still needs. Shows {@link SlayerFragments}'s numbers; tracks nothing itself.
 */
public final class FragmentRows {
	private FragmentRows() {}

	/** The boss whose upgrades are open, or null. */
	public static Fragments.Kind open;

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.ENGLISH);

	static void add(List<Row> rows) {
		FragmentBook book = SlayerFragments.BOOK;
		String profile = SlayerFragments.profile();
		SlayerFragments.Seen seen = SlayerFragments.seen();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Slayer Fragments"));
		float[] c = {0.42f, 0.58f, 0.76f, 1f};
		rows.add(new Row.Table(new String[]{"Boss", "Dropped", "Per hour", "You have", "To upgrade everything"}, c, true));
		boolean any = false, rate = false;
		for (Fragments.Kind k : Fragments.Kind.values()) {
			long dropped = book.dropped(profile, k), held = seen.held(k);
			long now = Mod.SLAYER.drops().getOrDefault(k.item, 0L);
			double perHour = book.perHour(profile, k);
			any |= dropped > 0;
			rate |= perHour >= 0;
			int need = Fragments.needAll(Fragments.states(k, seen.ids(), held), held);
			rows.add(new Row.Pick(new String[]{k.type.boss, TextUtil.fmt(dropped) + (now > 0 ? " §a(+" + TextUtil.fmt(now) + " now)" : ""), rate(perHour),
					seen.read() ? TextUtil.fmt(held) : "–", need == 0 ? "§aenough" : TextUtil.fmt(need) + " more"},
					c, open == k, () -> open = open == k ? null : k));
		}
		if (!any) rows.add(new Row.Note("None dropped yet. Tier IV and V minibosses drop them while the Packmaster Shard's Fragment Extract attribute is active.", Theme.MUTED));
		else rows.add(new Row.Note((rate ? "Per hour is per hour of tier IV and V quests at that boss, counted after your first fragment." : "Per hour shows after ten minutes of tier IV or V quests at that boss.")
				+ " Every drop is also on Rare Drops.", Theme.MUTED));
		if (open == null) rows.add(new Row.Note("Click a boss for its upgrades.", Theme.MUTED));
		else upgrades(rows, open, book, profile, seen);
	}

	private static void upgrades(List<Row> rows, Fragments.Kind k, FragmentBook book, String profile, SlayerFragments.Seen seen) {
		long held = seen.held(k);
		double perHour = book.perHour(profile, k);
		rows.add(new Row.Gap());
		rows.add(new Row.Title(k.item + " upgrades"));
		float[] c = {0.5f, 0.7f, 0.85f, 1f};
		rows.add(new Row.Table(new String[]{"Upgrade", "Costs", "Yours", "Still need", "At your rate"}, c, true));
		for (Fragments.State s : Fragments.states(k, seen.ids(), held)) {
			String yours = s.total() > 1
					? s.finished() ? "§aupgraded" : s.done() > 0 ? "§a" + s.done() + " of " + s.total() + " upgraded" : s.owned() > 0 ? s.owned() + " of " + s.total() + " pieces" : "§7not seen"
					: s.finished() ? "§aupgraded" : s.owned() > 0 ? "have it" : "§7not seen";
			rows.add(new Row.Table(new String[]{s.upgrade().name(), TextUtil.fmt(s.upgrade().cost()), yours,
					s.finished() ? "§adone" : s.need() == 0 ? "§aenough" : TextUtil.fmt(s.need()) + " more",
					!s.finished() && s.need() > 0 && perHour > 0 ? "~" + SlayerView.hours(s.need() / perHour) : "–"}, c, false));
		}
		List<FragmentBook.Drop> drops = book.drops(profile, k);
		if (!drops.isEmpty()) {
			FragmentBook.Drop d = drops.get(0);
			rows.add(new Row.KeyValue("Last one dropped", DAY.format(Instant.ofEpochMilli(d.at()).atZone(ZoneId.systemDefault()))));
		}
		rows.add(new Row.Note("Each line is counted on its own, with all the fragments you have. Upgrades also take " + k.alsoTakes + ": "
				+ (k.upgrades.get(0).ids().size() > 1 ? "32 per armor piece, 128 for the others." : "128 each."), Theme.MUTED));
		rows.add(new Row.Note(seen.read() ? "\"You have\" is your inventory and the storage pages you opened. Upgraded items count once the mod has seen them there or worn in a slayer quest."
				: "Turn on Storage memory in Settings so the mod can count the fragments you have.", Theme.MUTED));
	}

	/** "0.42", "3.1" or a dash: fragments are rare, so small rates keep two decimals. */
	static String rate(double perHour) {
		if (perHour < 0) return "–";
		return String.format(Locale.ROOT, perHour < 1 ? "%.2f" : "%.1f", perHour);
	}
}
