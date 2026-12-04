package dev.tige.coaltracker.efficiency;

/**
 * One stretch of a single activity. Times are monotonic ms; {@code end} of the interval being
 * recorded right now is moved forward every tick.
 */
public final class ActivityInterval {
	public final ActivityType type;
	public final Confidence confidence;
	public long start;
	public long end;
	/** Menu title or reason, when there is one. */
	public String label;
	/** Blocks broken during this interval. */
	public long blocks;
	/** Blocks walked or flown during this interval (teleports not included). */
	public double distance;

	public ActivityInterval(ActivityType type, Confidence confidence, long start, String label) {
		this.type = type;
		this.confidence = confidence;
		this.start = start;
		this.end = start;
		this.label = label;
	}

	public long duration() {
		return Math.max(0, end - start);
	}

	public boolean sameKind(ActivityType t, Confidence c) {
		return type == t && confidence == c;
	}

	public ActivityInterval copy() {
		ActivityInterval i = new ActivityInterval(type, confidence, start, label);
		i.end = end;
		i.blocks = blocks;
		i.distance = distance;
		return i;
	}

	@Override
	public String toString() {
		return type + "/" + confidence + " " + start + ".." + end + (label == null ? "" : " " + label);
	}
}
