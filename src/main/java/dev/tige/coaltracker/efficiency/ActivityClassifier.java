package dev.tige.coaltracker.efficiency;

/**
 * Decides what the player is doing right now from one tick of signals plus a few remembered
 * times. Pure function, no game classes. The first matching rule wins:
 * loading screen, game in the background, Escape menu, inventory menus, other known menus, unknown menus,
 * breaking blocks, moving, standing still for long, and finally unknown.
 */
public final class ActivityClassifier {
	private ActivityClassifier() {}

	public record Result(ActivityType type, Confidence confidence, String label) {}

	/**
	 * @param lastBreak        time of the last block break, 0 if none
	 * @param lastAttack       last time attack was held on a block, 0 if none
	 * @param movedInWindow    blocks moved within the last {@link EfficiencySettings#MOVE_WINDOW_MS}
	 * @param lastStir         last time anything at all happened (move, break, attack, menu)
	 */
	public static Result classify(ActivitySignals s, EfficiencySettings cfg, long lastBreak, long lastAttack, double movedInWindow, long lastStir) {
		long now = s.now();
		switch (s.screen()) {
			case LOADING:
				return cfg.waitingOnLoading() ? new Result(ActivityType.WAITING, Confidence.CONFIRMED, "Loading screen")
						: new Result(ActivityType.OTHER, Confidence.CONFIRMED, "Loading screen");
			default:
				break;
		}
		if (!s.focused()) return new Result(ActivityType.IDLE, Confidence.CONFIRMED, "Game in background");
		switch (s.screen()) {
			case PAUSE:
				return new Result(ActivityType.IDLE, Confidence.CONFIRMED, "Game menu");
			case INVENTORY:
				return new Result(ActivityType.INVENTORY_MANAGEMENT, Confidence.CONFIRMED, s.screenLabel());
			case OTHER_KNOWN:
				return new Result(ActivityType.OTHER, Confidence.CONFIRMED, s.screenLabel());
			case UNKNOWN:
				return new Result(ActivityType.UNKNOWN, Confidence.UNKNOWN, s.screenLabel());
			default:
				break;
		}
		if (s.hookActive()) {
			if (lastBreak > 0 && now - lastBreak <= cfg.burstTimeoutMs()) return new Result(ActivityType.ACTIVE_MINING, Confidence.CONFIRMED, null);
		} else if (lastAttack > 0 && now - lastAttack <= cfg.burstTimeoutMs()) {
			// Without the block hook, holding attack on a block is the best evidence there is.
			return new Result(ActivityType.ACTIVE_MINING, Confidence.ESTIMATED, "Block hook not active");
		}
		if (movedInWindow >= cfg.moveBlocks()) return new Result(ActivityType.TRAVELING, Confidence.ESTIMATED, null);
		if (now - lastStir >= cfg.idleMs()) return new Result(ActivityType.IDLE, Confidence.ESTIMATED, null);
		if (s.hookActive() && s.attackOnBlock()) return new Result(ActivityType.UNKNOWN, Confidence.UNKNOWN, "Holding attack, no blocks breaking");
		return new Result(ActivityType.UNKNOWN, Confidence.UNKNOWN, "Short pause");
	}
}
