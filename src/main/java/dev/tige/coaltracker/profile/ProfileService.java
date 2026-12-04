package dev.tige.coaltracker.profile;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.goals.Goal;

import java.util.ArrayList;
import java.util.List;

/**
 * Knows which SkyBlock profile (and account) is being played (2.21.0, idea A2). Reads Hypixel's join
 * chat only. Remembers profiles in the config so a restart keeps using the last one until Hypixel
 * names one again. Game thread only.
 */
public final class ProfileService {
	/** A profile switch: {@code before} may be null (none known yet). */
	public record Change(ProfileInfo before, ProfileInfo after) {
		public boolean adopted() {
			return before == null;
		}
	}

	private final ProfileChat chat = new ProfileChat();
	private Config cfg;
	private ProfileInfo current;

	public void load(Config cfg) {
		this.cfg = cfg;
		this.current = cfg.lastProfile;
	}

	public ProfileInfo current() {
		return current;
	}

	public String currentId() {
		return current == null ? null : current.id;
	}

	/** The profile that owns everything saved before 2.21.0, or null until the first profile is seen. */
	public String legacyId() {
		return cfg == null ? null : cfg.legacyProfileId;
	}

	/** More than one account seen on this PC, so labels name the account too. */
	public boolean severalAccounts() {
		if (cfg == null) return false;
		String first = null;
		for (ProfileInfo p : cfg.knownProfiles.values()) {
			if (p.accountUuid == null) continue;
			if (first == null) first = p.accountUuid;
			else if (!first.equals(p.accountUuid)) return true;
		}
		return false;
	}

	public String label(ProfileInfo p) {
		return p == null ? "unknown" : p.label(severalAccounts());
	}

	/**
	 * Feed every chat line. Returns a change when Hypixel names a profile other than the current one
	 * (or the first one). The config is updated; the caller saves it and moves the per-profile data.
	 */
	public Change onChat(String line, String accountUuid, String accountName, long now) {
		ProfileChat.Seen seen = chat.onChat(line, now);
		if (seen != null) dev.tige.coaltracker.health.Health.hit("chat.profile");
		if (seen == null || cfg == null) return null;
		return apply(seen, accountUuid, accountName, now);
	}

	Change apply(ProfileChat.Seen seen, String accountUuid, String accountName, long now) {
		ProfileInfo known = cfg.knownProfiles.get(seen.id());
		if (known == null) {
			known = new ProfileInfo(seen.id(), seen.name(), seen.coop(), accountUuid, accountName, now);
			cfg.knownProfiles.put(seen.id(), known);
		} else {
			if (seen.name() != null) {
				known.name = seen.name();
				known.coop = seen.coop();
			}
			if (accountUuid != null) known.accountUuid = accountUuid;
			if (accountName != null) known.accountName = accountName;
			known.lastSeen = now;
		}
		if (cfg.legacyProfileId == null) cfg.legacyProfileId = seen.id();
		ProfileInfo before = current;
		current = known;
		cfg.lastProfile = known;
		if (before != null && before.id.equals(known.id)) return null;
		return new Change(before, known);
	}

	/**
	 * Swaps {@link Config#goals} to the goals of {@code profileId}: the current list is stored under
	 * its profile and the other profile's list comes out (empty if it has none). Goals from before
	 * 2.21.0 belong to the legacy profile.
	 */
	public static void switchGoals(Config cfg, String profileId) {
		if (profileId == null) return;
		String owner = cfg.goalsProfile != null ? cfg.goalsProfile : cfg.legacyProfileId;
		if (owner == null || owner.equals(profileId)) {
			cfg.goalsProfile = profileId;
			return;
		}
		cfg.profileGoals.put(owner, cfg.goals);
		List<Goal> mine = cfg.profileGoals.remove(profileId);
		cfg.goals = mine != null ? mine : new ArrayList<>();
		cfg.goalsProfile = profileId;
	}
}
