package dev.tige.coaltracker.pets;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.*;

/** What a PET DROP line is worth (idea U7). */
class PetDropsTest {
	private static final ToDoubleFunction<String> PRICES = id -> Map.of("PET:SCATHA:COMMON", 130_000_000.0,
			"PET:SLUG:COMMON", 200_000.0, "PET:SLUG:EPIC", 900_000.0, "PET:ENDER_DRAGON:LEGENDARY", 600_000_000.0,
			"PET:MAGMA_CUBE:COMMON", 26_000.0).getOrDefault(id, 0.0);

	@Test
	void readsTheRarityWordOfTheLine() {
		assertEquals(new PetDrops.Pet("Slug", PetLevels.Rarity.EPIC), PetDrops.of("EPIC Slug"));
		assertEquals(new PetDrops.Pet("Bal", PetLevels.Rarity.RARE), PetDrops.of("Rare Bal"));
		assertEquals(new PetDrops.Pet("Magma Cube", PetLevels.Rarity.COMMON), PetDrops.of("COMMON Magma Cube"));
		assertEquals(new PetDrops.Pet("Scatha", PetLevels.Rarity.LEGENDARY), PetDrops.of("LEGENDARY [Lvl 1] Scatha Pet"));
		assertEquals("PET:MAGMA_CUBE:COMMON", PetDrops.of("COMMON Magma Cube").priceId());
	}

	@Test
	void aLineWithoutRarityIsCommonOnlyForTheListedPets() {
		assertEquals(PetLevels.Rarity.COMMON, PetDrops.of("Scatha").rarity());
		assertEquals(PetLevels.Rarity.COMMON, PetDrops.of("Baby Yeti").rarity());
		assertNull(PetDrops.of("Ender Dragon").rarity());
		assertNull(PetDrops.of("Ender Dragon").priceId());
		assertNull(PetDrops.of(" "));
		assertNull(PetDrops.of(null));
	}

	@Test
	void valuesByRarityAndNeverUnderWhatGeorgePays() {
		assertEquals(130_000_000, PetDrops.value("COMMON Scatha", PRICES), 1e-6);
		assertEquals(250_000, PetDrops.value("COMMON Slug", PRICES), 1e-6, "George pays more than the lowest BIN");
		assertEquals(900_000, PetDrops.value("EPIC Slug", PRICES), 1e-6);
		assertEquals(25_000, PetDrops.value("Hound", PRICES), 1e-6, "no auction price: George's");
		assertEquals(26_000, PetDrops.value("Magma Cube", PRICES), 1e-6);
		assertEquals(600_000_000, PetDrops.value("LEGENDARY Ender Dragon", PRICES), 1e-6);
		assertEquals(0, PetDrops.value("Ender Dragon", PRICES), 1e-6, "rarity unknown: no value");
		assertEquals(0, PetDrops.value("RARE Hound", PRICES), 1e-6, "George's list is for COMMON");
		assertEquals(0, PetDrops.value("Baby Yeti", PRICES), 1e-6);
	}
}
