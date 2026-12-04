package dev.tige.coaltracker.itemlist;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.MissingItemModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Turns repo items into display-only stacks (3.21.0): the modern base item, the name and lore,
 * the player-head texture, leather colour, enchant glint and, when Hypixel's resource pack is
 * loaded, the pack's own model. These stacks only exist on screen; they are never put in an
 * inventory or sent anywhere.
 */
public final class ItemStacks {
	private ItemStacks() {}

	private record Entry(ItemStack base, ItemStack packed) {}

	private static final Map<String, Entry> CACHE = new HashMap<>();
	private static ItemRepo cachedFor;

	/** The stack to draw for a repo id; a barrier for ids the repo does not know (with the id as its name). */
	public static ItemStack of(ItemRepo repo, String id) {
		RepoItem it = repo.get(id);
		if (it != null) return of(repo, it);
		if (Recipe.Ingredient.COINS.equals(id)) {
			ItemStack st = new ItemStack(Items.GOLD_NUGGET);
			st.set(DataComponents.CUSTOM_NAME, Component.literal("§6Coins"));
			return st;
		}
		ItemStack st = new ItemStack(Items.BARRIER);
		st.set(DataComponents.CUSTOM_NAME, Component.literal("§c" + id));
		return st;
	}

	public static ItemStack of(ItemRepo repo, RepoItem it) {
		if (cachedFor != repo) {
			CACHE.clear();
			cachedFor = repo;
		}
		Entry e = CACHE.get(it.id());
		if (e == null) {
			e = build(it);
			CACHE.put(it.id(), e);
		}
		return e.packed != null && packLoaded(it.model()) ? e.packed : e.base;
	}

	/** True when the item model is loaded (Hypixel's resource pack is active). */
	static boolean packLoaded(String model) {
		if (model == null) return false;
		try {
			Identifier id = Identifier.parse(model);
			return !(Minecraft.getInstance().getModelManager().getItemModel(id) instanceof MissingItemModel);
		} catch (RuntimeException e) {
			return false;
		}
	}

	private static Entry build(RepoItem it) {
		Item item = baseItem(it);
		ItemStack st = new ItemStack(item);
		st.set(DataComponents.CUSTOM_NAME, Component.literal(it.name()));
		List<Component> lore = new ArrayList<>();
		for (String l : it.lore()) lore.add(Component.literal(l));
		st.set(DataComponents.LORE, new ItemLore(lore));
		CompoundTag tag = new CompoundTag();
		tag.putString("id", it.id());
		st.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		if (it.glint()) st.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		if (it.color() >= 0) {
			try {
				st.set(DataComponents.DYED_COLOR, new DyedItemColor(it.color()));
			} catch (RuntimeException ignored) {
				// not dyeable
			}
		}
		if (it.texture() != null && item == Items.PLAYER_HEAD) {
			try {
				PropertyMap props = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", it.texture())));
				UUID uuid = UUID.nameUUIDFromBytes(it.texture().getBytes(StandardCharsets.UTF_8));
				st.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(uuid, "", props)));
			} catch (RuntimeException ignored) {
				// plain Steve head
			}
		}
		ItemStack packed = null;
		if (it.model() != null && !it.model().startsWith("minecraft:")) {
			try {
				packed = st.copy();
				packed.set(DataComponents.ITEM_MODEL, Identifier.parse(it.model()));
			} catch (RuntimeException e) {
				packed = null;
			}
		}
		return new Entry(st, packed);
	}

	/** Modern model id first ("minecraft:coal"), else the 1.8 name translated, else paper. */
	static Item baseItem(RepoItem it) {
		if (it.model() != null && it.model().startsWith("minecraft:")) {
			Item i = item(it.model().substring(10));
			if (i != null) return i;
		}
		if (it.texture() != null) return Items.PLAYER_HEAD;
		Item i = item(LegacyItems.modern(it.legacyId(), it.damage()));
		return i != null ? i : Items.PAPER;
	}

	private static Item item(String path) {
		try {
			return BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(path)).filter(x -> x != Items.AIR).orElse(null);
		} catch (RuntimeException e) {
			return null;
		}
	}
}
