package dev.tige.coaltracker.goals;

/**
 * A target the player set: an amount of one material or of coins (this session or over the
 * lifetime totals), or a Hypixel collection total to reach.
 */
public class Goal {
	public static final String COINS = "COINS";
	/** Prefix of {@link #what} for a collection goal, followed by the collection id ("COLLECTION:COAL"). */
	public static final String COLLECTION = "COLLECTION:";
	/** {@link #what} of a goal to reach a Coleweight total (2.15.0). */
	public static final String COLEWEIGHT = "COLEWEIGHT";
	/** Prefix of {@link #what} for a skill goal (3.29.0), followed by the skill key ("SKILL:FARMING"); {@link #target} is total XP. */
	public static final String SKILL = "SKILL:";

	/** A material key from the registry, {@link #COINS}, or {@link #COLLECTION} plus a collection id. */
	public String what = COINS;
	public double target = 0;
	public boolean lifetime = false;
	/** Set once the goal has been announced, so it is only announced once. */
	public boolean reached = false;
	/** Shown on the HUD (2.11.0). At most one goal is pinned. */
	public boolean pinned = false;
	/** What a coin goal is for, e.g. the wishlist item it came from (3.41.0, Hours to Afford); null = none. */
	public String note = null;

	public Goal() {}

	public Goal(String what, double target, boolean lifetime) {
		this.what = what;
		this.target = target;
		this.lifetime = lifetime;
	}

	/** A goal to reach this total in a Hypixel collection, counting the player's own share. */
	public static Goal collection(String collectionId, double target) {
		return new Goal(COLLECTION + collectionId, target, true);
	}

	/** A goal to reach this Coleweight (official total from Coleweight's site plus what the mod counted since). */
	public static Goal coleweight(double target) {
		return new Goal(COLEWEIGHT, target, true);
	}

	/** A goal to reach this total XP in a skill (a level goal stores that level's total XP). */
	public static Goal skill(String skillKey, double totalXp) {
		return new Goal(SKILL + skillKey, totalXp, true);
	}

	public boolean isSkill() {
		return what != null && what.startsWith(SKILL);
	}

	/** The skill key of a skill goal ("FARMING"), otherwise null. */
	public String skillKey() {
		return isSkill() ? what.substring(SKILL.length()) : null;
	}

	public boolean isColeweight() {
		return COLEWEIGHT.equals(what);
	}

	/** Collection and Coleweight goals are totals to reach, not amounts to gather in a session or lifetime. */
	public boolean isTotal() {
		return isCollection() || isColeweight() || isSkill();
	}

	public boolean isCollection() {
		return what != null && what.startsWith(COLLECTION);
	}

	/** The collection id of a collection goal, otherwise null. */
	public String collectionId() {
		return isCollection() ? what.substring(COLLECTION.length()) : null;
	}
}
