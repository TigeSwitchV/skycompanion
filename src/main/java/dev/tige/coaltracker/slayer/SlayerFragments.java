package dev.tige.coaltracker.slayer;

import dev.tige.coaltracker.backpacks.StorageMemory;
import dev.tige.coaltracker.backpacks.StorageStore;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.progression.ItemFacts;
import dev.tige.coaltracker.progression.Owned;
import dev.tige.coaltracker.progression.Progression;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Game glue for the Slayer Fragments log (idea S26): files the drops and quest time the slayer tracker reads,
 * saves slayer-fragments.json, and answers what the player holds and has upgraded from what the mod already
 * remembers (inventory, worn gear, storage pages the player opened). Reads only; nothing is opened, clicked or sent.
 */
public final class SlayerFragments {
	private SlayerFragments() {}

	public static final FragmentBook BOOK = new FragmentBook();
	private static Path file;
	private static volatile boolean loaded;

	public static void init(Path dataDir) {
		file = dataDir.resolve("slayer-fragments.json");
		Path f = file;
		IoThread.run(() -> {
			try {
				if (Files.exists(f)) BOOK.load(Files.readString(f));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable slayer-fragments.json", e);
			}
			loaded = true;
		});
		Mod.SLAYER.onFragment = (k, n) -> {
			BOOK.onDrop(profile(), k, n, Mod.SLAYER.currentOrLast(), System.currentTimeMillis());
			DebugCapture.log("slayer", "fragment " + n + "x " + k.item);
			save();
		};
		Mod.SLAYER.onQuestTime = (q, ms) -> {
			boolean changed = BOOK.onQuestTime(profile(), q, ms, System.currentTimeMillis());
			// Slayer gear is on while a boss dies: remember upgraded pieces before they go back to the wardrobe.
			changed |= BOOK.sawItems(profile(), worn());
			if (changed) save();
		};
	}

	private static void save() {
		Path f = file;
		if (f == null) return;
		// The JSON is made on the IO thread, behind the first read, so an early drop never overwrites the file.
		IoThread.run(() -> {
			if (!loaded) return;
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, BOOK.toJson());
			} catch (Exception e) {
				Mod.LOG.warn("Could not save slayer-fragments.json", e);
			}
		});
	}

	public static String profile() {
		return Mod.PROFILE.currentId();
	}

	/** Ids of the armor worn, the equipment last seen in /equipment and the inventory. */
	private static Set<String> worn() {
		Set<String> ids = new HashSet<>();
		Owned o = Progression.owned();
		for (ItemFacts f : List.copyOf(o.armor.values())) ids.add(f.id());
		for (ItemFacts f : List.copyOf(o.equipment.values())) ids.add(f.id());
		for (ItemFacts f : List.copyOf(o.inventory)) ids.add(f.id());
		return ids;
	}

	/** What the mod last saw of the player's items. {@code held} is by fragment id; {@code read} is false when no page was ever seen. */
	public record Seen(Set<String> ids, java.util.Map<String, Long> held, boolean read) {
		public long held(Fragments.Kind k) { return held.getOrDefault(k.id, 0L); }
	}

	public static Seen seen() {
		Set<String> ids = worn();
		java.util.Map<String, Long> held = new java.util.HashMap<>();
		List<StorageStore.Page> pages = StorageMemory.STORE.pages(profile());
		for (StorageStore.Page p : pages) for (StorageStore.Slot s : p.slots()) {
			ids.add(s.id());
			if (s.id().endsWith("_FRAGMENT")) held.merge(s.id(), (long) s.count(), Long::sum);
		}
		if (BOOK.sawItems(profile(), ids)) save();
		ids.addAll(BOOK.upgraded(profile()));
		return new Seen(ids, held, !pages.isEmpty());
	}
}
