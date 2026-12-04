package dev.tige.coaltracker.profile;

import com.google.gson.JsonObject;

/**
 * A SkyBlock profile as Hypixel names it in chat when you join SkyBlock (2.21.0, idea A2):
 * "You are playing on profile: Grapes (Co-op)" and "Profile ID: 09c95b5e-...". The profile id is the
 * key everywhere; the name is for display. The account is the Minecraft account that was logged in,
 * so two accounts on one PC never mix either.
 */
public final class ProfileInfo {
	public String id;
	public String name;
	public boolean coop;
	/** Minecraft account UUID without dashes, or null if unknown. */
	public String accountUuid;
	public String accountName;
	public long firstSeen;
	public long lastSeen;

	public ProfileInfo() {}

	public ProfileInfo(String id, String name, boolean coop, String accountUuid, String accountName, long now) {
		this.id = id;
		this.name = name;
		this.coop = coop;
		this.accountUuid = accountUuid;
		this.accountName = accountName;
		this.firstSeen = now;
		this.lastSeen = now;
	}

	/** "Grapes" or "Grapes (KoleeMC)" when the account should be named too. */
	public String label(boolean withAccount) {
		String n = name == null ? "?" : name;
		return withAccount && accountName != null ? n + " (" + accountName + ")" : n;
	}

	/** The session file's "profile" part (add-only field, 2.21.0). */
	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		if (name != null) o.addProperty("name", name);
		o.addProperty("coop", coop);
		if (accountUuid != null) o.addProperty("accountUuid", accountUuid);
		if (accountName != null) o.addProperty("accountName", accountName);
		o.addProperty("source", "chat");
		return o;
	}

	/** The profile id a saved session belongs to: its own tag, or {@code legacyId} for sessions saved before 2.21.0. */
	public static String idOf(JsonObject session, String legacyId) {
		try {
			if (session != null && session.has("profile") && session.get("profile").isJsonObject()) {
				JsonObject p = session.getAsJsonObject("profile");
				if (p.has("id") && !p.get("id").isJsonNull()) return p.get("id").getAsString();
			}
		} catch (Exception ignored) {}
		return legacyId;
	}
}
