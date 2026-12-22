package dev.tige.coaltracker.pets;

import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a "PET DROP!" line dropped and what it is worth (idea U7). Pure, unit tested.
 *
 * Hypixel's line names the rarity ("PET DROP! EPIC Slug", Tige's log of 2026-12-06), and that word always wins.
 * A line without one is a COMMON for the pets that only drop as COMMON (0.28 patch notes of 2026-12-08, Baby
 * Yeti since 0.24.3); for any other pet the rarity stays unknown and the drop has no value.
 */
public final class PetDrops {
	private PetDrops() {}

	/** A dropped pet; {@code rarity} is null when neither the line nor the COMMON list says it. */
	public record Pet(String name, PetLevels.Rarity rarity) {
		/** The id the Auction House prices use, "PET:MAGMA_CUBE:COMMON", or null without a rarity. */
		public String priceId() {
			return rarity == null ? null : "PET:" + name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_") + ":" + rarity.name();
		}
	}

	/** Pets that drop as COMMON, with what George pays for a COMMON one (0.28 patch notes; 0 = not listed). */
	private static final Map<String, Long> COMMON = Map.ofEntries(
			Map.entry("bal", 50_000L), Map.entry("enderman", 25_000L), Map.entry("flying fish", 50_000L), Map.entry("ghoul", 25_000L),
			Map.entry("hound", 25_000L), Map.entry("magma cube", 25_000L), Map.entry("megalodon", 100_000L), Map.entry("scatha", 250_000L),
			Map.entry("slug", 250_000L), Map.entry("squid", 50_000L), Map.entry("tarantula", 50_000L), Map.entry("baby yeti", 0L));

	private static final Pattern LEVEL = Pattern.compile("^\\[Lvl \\d+] ?", Pattern.CASE_INSENSITIVE);
	private static final Pattern RARITY = Pattern.compile("^(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC) (.+)$", Pattern.CASE_INSENSITIVE);

	/** The pet in a PET DROP line's item text ("EPIC Slug", "Rare Bal", "Slug"), or null when there is no name. */
	public static Pet of(String item) {
		if (item == null) return null;
		String t = LEVEL.matcher(item.trim()).replaceFirst("").trim();
		PetLevels.Rarity rarity = null;
		Matcher m = RARITY.matcher(t);
		if (m.matches()) {
			rarity = PetLevels.Rarity.valueOf(m.group(1).toUpperCase(Locale.ROOT));
			t = LEVEL.matcher(m.group(2).trim()).replaceFirst("").trim();
		}
		if (t.regionMatches(true, Math.max(0, t.length() - 4), " Pet", 0, 4)) t = t.substring(0, t.length() - 4).trim();
		if (t.isEmpty()) return null;
		if (rarity == null && COMMON.containsKey(t.toLowerCase(Locale.ROOT))) rarity = PetLevels.Rarity.COMMON;
		return new Pet(t, rarity);
	}

	/**
	 * Coins this pet drop is worth, 0 when unknown: the price of that pet in that rarity ({@code priceOfId}), and
	 * for the COMMON ones never less than what George pays.
	 */
	public static double value(String item, ToDoubleFunction<String> priceOfId) {
		Pet p = of(item);
		if (p == null || p.rarity() == null) return 0;
		double v = Math.max(0, priceOfId.applyAsDouble(p.priceId()));
		if (p.rarity() == PetLevels.Rarity.COMMON) v = Math.max(v, COMMON.getOrDefault(p.name().toLowerCase(Locale.ROOT), 0L));
		return v;
	}
}
