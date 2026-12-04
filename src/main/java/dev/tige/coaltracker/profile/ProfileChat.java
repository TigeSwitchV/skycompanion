package dev.tige.coaltracker.profile;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the two chat lines Hypixel sends when you join SkyBlock (seen in Tige's capture of
 * 2026-11-14): "You are playing on profile: Grapes (Co-op)" then "Profile ID: 09c95b5e-...".
 * Read only; nothing is sent. Pure logic so it can be unit tested.
 */
public final class ProfileChat {
	static final Pattern PLAYING = Pattern.compile("^You are playing on profile: ([A-Za-z]+)(?: \\(([^)]*)\\))?\\s*$");
	static final Pattern ID = Pattern.compile("^Profile ID: ([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\s*$");
	/** How long after the name line the id line may come. */
	static final long PAIR_MS = 10_000;

	/** A profile read from chat. {@code coop}: the name line said "(Co-op)". */
	public record Seen(String id, String name, boolean coop) {}

	private String pendingName = null;
	private boolean pendingCoop = false;
	private long pendingAt = 0;

	/** Feed every (colour-stripped) chat line. Returns the profile once its id line arrives, else null. */
	public Seen onChat(String line, long now) {
		if (line == null) return null;
		Matcher m = PLAYING.matcher(line);
		if (m.matches()) {
			pendingName = m.group(1);
			pendingCoop = m.group(2) != null && m.group(2).toLowerCase().contains("co-op");
			pendingAt = now;
			return null;
		}
		m = ID.matcher(line);
		if (m.matches()) {
			String id = m.group(1).toLowerCase();
			boolean paired = pendingName != null && now - pendingAt <= PAIR_MS;
			Seen s = new Seen(id, paired ? pendingName : null, paired && pendingCoop);
			pendingName = null;
			return s;
		}
		return null;
	}
}
