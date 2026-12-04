package dev.tige.coaltracker.data;

/** A tracked material (Coal, Hard Stone...) and every item form that counts toward it. */
public final class Material {
	/** Position in {@link MaterialRegistry#ALL}; used to index per-material arrays. */
	public final int index;
	/** Stable name used in the lifetime save file. Never change one. */
	public final String key;
	public final String label;
	public final String color;
	/** Always shown on the HUD, even at zero. Others appear once some has been collected. */
	public final boolean pinned;
	public final ItemForm[] forms;
	/**
	 * Items this material can be crafted into and sold as, but that are never counted as collected
	 * (for example Silex for Hard Stone). Used for pricing only.
	 */
	public final ItemForm[] sellForms;
	/** {@link #forms} followed by {@link #sellForms}: every item this material can be sold as. */
	public final ItemForm[] priceForms;
	/** The activity this item is mainly collected in (2.23.0); its lifetime totals are stored with that activity. */
	public final Activity activity;
	/** Every activity whose sessions count this item (its own activity plus "alsoIn", e.g. Sulphur caught while fishing). */
	public final java.util.Set<Activity> countsIn;

	Material(int index, String key, String label, String color, boolean pinned, ItemForm[] forms) {
		this(index, key, label, color, pinned, forms, new ItemForm[0]);
	}

	Material(int index, String key, String label, String color, boolean pinned, ItemForm[] forms, ItemForm[] sellForms) {
		this(index, key, label, color, pinned, forms, sellForms, Activity.MINING, java.util.EnumSet.of(Activity.MINING));
	}

	Material(int index, String key, String label, String color, boolean pinned, ItemForm[] forms, ItemForm[] sellForms, Activity activity,
			java.util.Set<Activity> countsIn) {
		this.activity = activity;
		java.util.EnumSet<Activity> in = java.util.EnumSet.of(activity);
		in.addAll(countsIn);
		this.countsIn = java.util.Collections.unmodifiableSet(in);
		this.sellForms = sellForms;
		this.priceForms = java.util.stream.Stream.concat(java.util.Arrays.stream(forms), java.util.Arrays.stream(sellForms)).toArray(ItemForm[]::new);
		this.pinned = pinned;
		this.index = index;
		this.key = key;
		this.label = label;
		this.color = color;
		this.forms = forms;
	}

	/** True if sessions of {@code a} count this item. */
	public boolean countsIn(Activity a) {
		return countsIn.contains(a);
	}

	/** Base units in one item with this SkyBlock id, or 0. */
	public long unitsFor(String id) {
		for (ItemForm f : forms) if (f.id().equals(id)) return f.units();
		return 0;
	}

	/** The sellable form with this SkyBlock id, or null. */
	public ItemForm priceForm(String id) {
		for (ItemForm f : priceForms) if (f.id().equals(id)) return f;
		return null;
	}

	/** Best NPC coins per base unit across all forms. */
	public double npcPerUnit() {
		double best = 0;
		for (ItemForm f : forms) best = Math.max(best, f.npcPerUnit());
		return best;
	}

	@Override
	public String toString() {
		return key;
	}
}
