package dev.tige.coaltracker.profile;

import com.google.gson.JsonObject;

/**
 * Per-profile data in a JSON file that older versions read without knowing about profiles
 * (collections.json, coleweight.json; 2.21.0). The top level stays where it was and belongs to one
 * profile, named by {@code "profileId"} (missing = the legacy profile: the first one seen after
 * updating, which owns everything saved before). Other profiles live under {@code "profiles": {id: {...}}}
 * with the same fields. Old versions keep reading and writing the top level and keep the rest.
 */
public final class ProfileSlots {
	private ProfileSlots() {}

	public static final String OWNER = "profileId";
	public static final String PROFILES = "profiles";

	/** The profile the top level belongs to. */
	public static String owner(JsonObject root, String legacyId) {
		if (root.has(OWNER) && !root.get(OWNER).isJsonNull()) return root.get(OWNER).getAsString();
		return legacyId;
	}

	/** True if {@code profileId} reads and writes the top level: it owns it, or no profile is known yet. */
	public static boolean isTop(JsonObject root, String profileId, String legacyId) {
		if (profileId == null) return true;
		String owner = owner(root, legacyId);
		return owner == null || owner.equals(profileId);
	}

	/**
	 * The object holding one profile's fields, or null if the profile has none yet (read only).
	 */
	public static JsonObject read(JsonObject root, String profileId, String legacyId) {
		if (isTop(root, profileId, legacyId)) return root;
		if (!root.has(PROFILES) || !root.get(PROFILES).isJsonObject()) return null;
		JsonObject all = root.getAsJsonObject(PROFILES);
		return all.has(profileId) && all.get(profileId).isJsonObject() ? all.getAsJsonObject(profileId) : null;
	}

	/** The object to write one profile's fields into, created when missing. Claims the top level for its owner. */
	public static JsonObject write(JsonObject root, String profileId, String legacyId) {
		if (isTop(root, profileId, legacyId)) {
			String owner = profileId != null ? profileId : legacyId;
			if (owner != null && !root.has(OWNER)) root.addProperty(OWNER, owner);
			return root;
		}
		String owner = owner(root, legacyId);
		if (owner != null && !root.has(OWNER)) root.addProperty(OWNER, owner);
		JsonObject all = root.has(PROFILES) && root.get(PROFILES).isJsonObject() ? root.getAsJsonObject(PROFILES) : new JsonObject();
		root.add(PROFILES, all);
		JsonObject slot = all.has(profileId) && all.get(profileId).isJsonObject() ? all.getAsJsonObject(profileId) : new JsonObject();
		all.add(profileId, slot);
		return slot;
	}
}
