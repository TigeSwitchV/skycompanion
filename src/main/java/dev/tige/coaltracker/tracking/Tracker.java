package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Counts each tracked material gained, in base units (e.g. Enchanted Coal = 160 Coal,
 * Enchanted Hard Stone = 576 Hard Stone), and records which source each unit came from.
 *
 * Sources, each counted independently:
 *  - INVENTORY: inventory gains while no menu is open (so chests, Bazaar buys and trades are ignored)
 *  - SACKS: "[Sacks] +N items" chat messages, for drops that go straight into sacks
 *  - MATERIAL_STASH: growth between two readings of the "View Stash" menu, which lists exact amounts
 *
 * Movements between those places are not collection and are cancelled out:
 *  - inventory to sack: the amount that left the inventory is taken off the next sack gain
 *  - stash to inventory: after "You picked up N items from your material stash!" the next
 *    inventory gains, up to N, are treated as that pickup
 *  - sack to inventory: a sack removal that exactly matches one recent inventory gain undoes it
 *
 * Stash growth that has been noticed but not yet read from the menu is reported as unresolved.
 * It is never guessed at.
 */
public class Tracker {
	private static final long CREDIT_TTL_MS = 45_000;
	/** Sack messages cover up to the last 30s, so inventory gains are remembered a little longer. */
	private static final long RECENT_GAIN_MS = 40_000;
	private static final long STASH_PICKUP_WINDOW_MS = 2_000;
	private static final int GRACE_TICKS_AFTER_MENU = 10;
	private static final int GRACE_TICKS_AFTER_WORLD = 60;
	private static final int MAX_UNTRACKED_NAMES = 40;

	private static final int N = MaterialRegistry.size();
	/** Since you connected (or ran /skycompanion reset). */
	public final Stats session = new Stats();
	/** All time; kept in the lifetime save file. */
	public final Stats lifetime = new Stats();
	/** All time on the current SkyBlock profile (2.21.0); kept in the lifetime file's "byProfile". */
	public final Stats profileLifetime = new Stats();
	/**
	 * The running session's activity (2.23.0). Only items of this activity are counted. Mining keeps the
	 * top-level lifetime totals; every other activity has its own all-time totals in {@link #activityLifetime}
	 * (the lifetime file's "byActivity"), so the meaning of the old fields never changes.
	 */
	public dev.tige.coaltracker.data.Activity activity = dev.tige.coaltracker.data.Activity.MINING;
	/** All-time totals of each non-mining activity, kept in the lifetime file's "byActivity" (2.23.0). */
	public final java.util.EnumMap<dev.tige.coaltracker.data.Activity, Stats> activityLifetime = new java.util.EnumMap<>(dev.tige.coaltracker.data.Activity.class);
	/** Coins per base unit right now, used to value each gain when it happens. */
	public java.util.function.ToDoubleFunction<Material> price = m -> 0;
	/** Told about every credited gain; the client entry point forwards these to the event bus. */
	public java.util.function.Consumer<Events.CollectionGain> onGain = g -> {};
	public boolean dirty = false;
	public boolean paused = false;
	/** The session was ended with /skycompanion stop. Nothing is counted until a new one starts. */
	public boolean stopped = false;
	/** Asked when a gain arrives while stopped: start a new session and return true, or return false to ignore it. */
	public java.util.function.BooleanSupplier startOnGain = () -> false;
	private long lastActivityAt = 0;
	private long lastTickAt = 0;
	/** Time source; tests replace it. */
	public java.util.function.LongSupplier clock = System::currentTimeMillis;

	private final long[] lastInv = new long[N];
	private boolean haveInv = false;
	private int graceTicks = 0;
	private Object lastLevel = null;
	private final InventoryScanner scanner = new InventoryScanner();

	/** Units that left the inventory recently; a following sack gain of the same material is not new. */
	private final long[] outflow = new long[N];
	private final long[] outflowAt = new long[N];

	/** Counted inventory gains of the last {@link #RECENT_GAIN_MS}, per material, as {time, units}. */
	@SuppressWarnings("unchecked")
	private final ArrayDeque<long[]>[] recentGains = new ArrayDeque[N];

	// Material stash. All amounts are for this session.
	/** Base units per material at the last "View Stash" reading; null until the first one. */
	private long[] stashLast = null;
	/** Units moved from the stash to the inventory since that reading. */
	private final long[] stashPicked = new long[N];
	/** Items announced as picked up that have not yet shown up as inventory gains. */
	private long pickupCredit = 0;
	private long pickupAt = 0;
	/** Total items in the stash when it was last fully known, the latest total heard, and pickups since. */
	private long stashBaseTotal = -1, stashLatestTotal = -1, stashPickedItems = 0;

	/** Items seen going into sacks that are not tracked materials, by name. */
	private final Map<String, Long> untrackedSack = new LinkedHashMap<>();

	public Tracker() {
		for (int i = 0; i < N; i++) recentGains[i] = new ArrayDeque<>();
	}

	public void reset() {
		session.clear();
		java.util.Arrays.fill(outflow, 0);
		for (ArrayDeque<long[]> d : recentGains) d.clear();
		lastActivityAt = 0;
		haveInv = false;
		stashLast = null;
		java.util.Arrays.fill(stashPicked, 0);
		pickupCredit = 0;
		stashBaseTotal = -1;
		stashLatestTotal = -1;
		stashPickedItems = 0;
		untrackedSack.clear();
	}

	/** All-time totals of a non-mining activity (created empty on first use). */
	public Stats activityLifetime(dev.tige.coaltracker.data.Activity a) {
		return activityLifetime.computeIfAbsent(a, k -> new Stats());
	}

	/** The totals a gain, expense or active time of the running session goes into. */
	private Stats[] targets() {
		return activity == dev.tige.coaltracker.data.Activity.MINING
				? new Stats[]{session, lifetime, profileLifetime}
				: new Stats[]{session, activityLifetime(activity)};
	}

	/**
	 * The player did something that counts as doing the activity (for activities other than mining, whose
	 * own signal is the attack key on a block). Keeps the clock running like mining does.
	 */
	public void markActive() {
		lastActivityAt = clock.getAsLong();
	}

	public boolean isIdle(Config cfg) {
		return lastActivityAt == 0 || clock.getAsLong() - lastActivityAt > cfg.idleSeconds * 1000L;
	}

	public void tick(Minecraft mc, Config cfg) {
		long now = clock.getAsLong();
		long dt = lastTickAt == 0 ? 0 : Math.min(now - lastTickAt, 1000);
		lastTickAt = now;

		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			haveInv = false;
			return;
		}
		boolean menuOpen = mc.gui.screen() != null;

		// "Mining" = breaking a block, or holding attack while looking at one.
		boolean mining = activity == dev.tige.coaltracker.data.Activity.MINING && mc.gameMode != null && (mc.gameMode.isDestroying()
				|| (!menuOpen && mc.options.keyAttack.isDown()
					&& mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK));
		if (mining) lastActivityAt = now;
		if (!paused && !stopped && !isIdle(cfg) && dt > 0) {
			for (Stats s : targets()) s.activeMs += dt;
			dirty = true;
		}

		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			graceTicks = GRACE_TICKS_AFTER_WORLD;
			haveInv = false;
		}

		onInventory(scanner.totals(player.getInventory()), menuOpen, now);
	}

	/** One tick's inventory totals (base units per material). Split from tick() so it can be tested. */
	public void onInventory(long[] inv, boolean menuOpen, long now) {
		if (!haveInv) {
			System.arraycopy(inv, 0, lastInv, 0, N);
			haveInv = true;
			return;
		}

		if (menuOpen) graceTicks = Math.max(graceTicks, GRACE_TICKS_AFTER_MENU);
		else if (graceTicks > 0) graceTicks--;

		for (Material m : MaterialRegistry.ALL) {
			int i = m.index;
			long delta = inv[i] - lastInv[i];
			lastInv[i] = inv[i];
			if (delta < 0) {
				if (now - outflowAt[i] > CREDIT_TTL_MS) outflow[i] = 0;
				outflow[i] += -delta;
				outflowAt[i] = now;
			} else if (delta > 0 && !menuOpen && graceTicks == 0) {
				long gain = delta - takeFromStashPickup(i, delta, now);
				if (gain <= 0) continue;
				lastActivityAt = now;
				if (addGain(m, gain, Events.Source.INVENTORY)) {
					ArrayDeque<long[]> recent = recentGains[i];
					while (!recent.isEmpty() && now - recent.peekFirst()[0] > RECENT_GAIN_MS) recent.pollFirst();
					recent.addLast(new long[]{now, gain});
				}
			}
		}
	}

	/** A "[Sacks]" message: base units of each material added to sacks. */
	public void onSackGain(long[] units) {
		long now = clock.getAsLong();
		for (Material m : MaterialRegistry.ALL) {
			int i = m.index;
			long u = units[i];
			if (u <= 0) continue;
			if (now - outflowAt[i] > CREDIT_TTL_MS) outflow[i] = 0;
			long offset = Math.min(outflow[i], u);
			outflow[i] -= offset;
			addGain(m, u - offset, Events.Source.SACKS);
		}
	}

	/**
	 * A "[Sacks]" message listing items taken out of sacks. If one recent inventory gain is exactly
	 * that amount, it was the withdrawal landing in the inventory and is uncounted. Anything else is
	 * left alone: items sold or used straight from a sack never touched the inventory.
	 */
	public void onSackRemoval(long[] units) {
		long now = clock.getAsLong();
		for (Material m : MaterialRegistry.ALL) {
			long u = units[m.index];
			if (u <= 0) continue;
			Iterator<long[]> it = recentGains[m.index].descendingIterator();
			while (it.hasNext()) {
				long[] g = it.next();
				if (now - g[0] > RECENT_GAIN_MS) break;
				if (g[1] == u) {
					it.remove();
					removeGain(m, u, Events.Source.INVENTORY);
					break;
				}
			}
		}
	}

	/** Items that went into sacks but are not tracked materials. */
	public void onUntrackedSackItems(Map<String, Long> items) {
		if (paused || stopped) return;
		for (Map.Entry<String, Long> e : items.entrySet()) {
			if (untrackedSack.size() >= MAX_UNTRACKED_NAMES && !untrackedSack.containsKey(e.getKey())) continue;
			untrackedSack.merge(e.getKey(), e.getValue(), Long::sum);
		}
	}

	/** Adds (or with a negative amount, removes) a session expense. Never goes below zero. */
	public void addExpense(double coins) {
		for (Stats s : targets()) s.expenses = Math.max(0, s.expenses + coins);
		dirty = true;
	}

	/**
	 * Coins earned from something that is not a tracked material (3.36.0: slayer drop lines valued at the
	 * price when dropped). Goes into coins only, so coinsByMaterial may sum to less than coins.
	 */
	public void addOtherCoins(double coins) {
		if (paused || stopped || coins <= 0) return;
		for (Stats s : targets()) s.coins += coins;
		dirty = true;
	}

	/**
	 * A drop that is not a tracked material went into a sack during a mining session (3.48.0). Counted in
	 * coins at today's price and listed by name in the session; the lifetime file only gains the coins.
	 */
	public void addOtherDrop(String name, long count, double coins) {
		if (paused || stopped || count <= 0 || coins <= 0) return;
		for (Stats s : targets()) s.coins += coins;
		if (session.other.size() < MAX_UNTRACKED_NAMES || session.other.containsKey(name)) {
			double[] v = session.other.computeIfAbsent(name, k -> new double[2]);
			v[0] += count;
			v[1] += coins;
		}
		dirty = true;
	}

	public Map<String, Long> untrackedSackItems() {
		return untrackedSack;
	}

	// ------------------------------------------------------------------------------------------
	// Material stash
	// ------------------------------------------------------------------------------------------

	/**
	 * The "View Stash" menu was read: exact base units per material, and the total item count.
	 * The first reading of a session is only a starting point. After that, whatever a material
	 * grew by (plus what was picked up in between) was collected into the stash.
	 */
	public void onStashSnapshot(long[] units, long totalItems) {
		if (stashLast != null) {
			for (Material m : MaterialRegistry.ALL) {
				int i = m.index;
				long growth = units[i] - stashLast[i] + stashPicked[i];
				if (growth > 0) addGain(m, growth, Events.Source.MATERIAL_STASH);
			}
		}
		stashLast = units.clone();
		java.util.Arrays.fill(stashPicked, 0);
		stashBaseTotal = totalItems;
		stashLatestTotal = totalItems;
		stashPickedItems = 0;
	}

	/** "You picked up N items from your material stash!" */
	public void onStashPickup(long items) {
		long now = clock.getAsLong();
		if (now - pickupAt > STASH_PICKUP_WINDOW_MS) pickupCredit = 0;
		pickupCredit += items;
		pickupAt = now;
		stashPickedItems += items;
	}

	/** The whole material stash was picked up; the amount is the last total heard, if any. */
	public void onStashPickupAll() {
		long known = Math.max(stashLatestTotal, 0);
		onStashPickup(known);
		if (known == 0) pickupCredit = Long.MAX_VALUE / 4; // amount unknown: treat the next 2s of gains as the pickup
		stashLatestTotal = 0;
	}

	/** A chat line gave the stash's total item count (all item types together). */
	public void onStashTotal(long totalItems) {
		if (stashBaseTotal < 0) {
			stashBaseTotal = totalItems;
			stashPickedItems = 0;
		}
		stashLatestTotal = totalItems;
	}

	/**
	 * Items the stash is known to have gained this session that have not been attributed to a
	 * material, because the stash menu has not been read since. Opening the menu resolves them.
	 */
	public long unresolvedStashItems() {
		if (stashBaseTotal < 0) return 0;
		return Math.max(0, stashLatestTotal - stashBaseTotal + stashPickedItems);
	}

	/** True once the stash menu has been read this session, so stash growth can be measured. */
	public boolean hasStashBaseline() {
		return stashLast != null;
	}

	private long takeFromStashPickup(int material, long units, long now) {
		if (pickupCredit <= 0) return 0;
		if (now - pickupAt > STASH_PICKUP_WINDOW_MS) {
			pickupCredit = 0;
			return 0;
		}
		long take = Math.min(pickupCredit, units);
		pickupCredit -= take;
		stashPicked[material] += take;
		return take;
	}

	// ------------------------------------------------------------------------------------------

	private boolean addGain(Material m, long units, Events.Source source) {
		if (units <= 0 || paused) return false;
		if (!m.countsIn(activity)) return false; // collected outside its activity (e.g. coal picked up while fishing)
		if (stopped && !startOnGain.getAsBoolean()) return false;
		double coins = units * price.applyAsDouble(m);
		for (Stats s : targets()) {
			s.units[m.index] += units;
			s.bySource[m.index][source.ordinal()] += units;
			s.coins += coins;
			s.coinsByMaterial[m.index] += coins;
		}
		dirty = true;
		onGain.accept(new Events.CollectionGain(m, units, coins, source));
		return true;
	}

	/** Undoes a gain that turned out to be a transfer. Never takes more than was counted. */
	private void removeGain(Material m, long units, Events.Source source) {
		units = Math.min(units, session.bySource[m.index][source.ordinal()]);
		if (units <= 0) return;
		double coins = units * price.applyAsDouble(m);
		for (Stats s : targets()) {
			long take = Math.min(units, s.units[m.index]);
			s.units[m.index] -= take;
			s.bySource[m.index][source.ordinal()] = Math.max(0, s.bySource[m.index][source.ordinal()] - take);
			s.coins = Math.max(0, s.coins - coins);
			s.coinsByMaterial[m.index] = Math.max(0, s.coinsByMaterial[m.index] - coins);
		}
		dirty = true;
		onGain.accept(new Events.CollectionGain(m, -units, -coins, source));
	}
}
