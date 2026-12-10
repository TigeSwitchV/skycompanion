package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.analytics.NumberSource;
import dev.tige.coaltracker.analytics.OddSessions;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.tracking.Stats;

import java.util.List;

/**
 * Glue between pages and {@link NumberSource} (idea AC2, 4.0.0-beta.12): each method returns a {@link Row.Source}
 * that reads the shared data only when the player holds Shift over the number, so building a page costs one
 * lambda per number and nothing more.
 */
final class Sources {
	private Sources() {}

	/** A coin total or rate of one Stats. {@code live}: the running session, whose unresolved stash items are shown. */
	static Row.Source coins(Stats st, String scope, boolean perHour, boolean live) {
		return () -> NumberSource.coins(st, scope, perHour, Mod.PRICES::chosen, Mod.PRICES.bazaar.fetchedAt(),
				live ? Mod.TRACKER.unresolvedStashItems() : 0, System.currentTimeMillis());
	}

	/** One saved session's coins or rate. */
	static Row.Source session(SessionSummary s) {
		return () -> NumberSource.session(s, OddSessions.left(s.id()));
	}

	/**
	 * An average over saved sessions, counted the way {@code Analytics.average} counts them: sessions under
	 * 10 s and odd sessions (DS3) are left out.
	 */
	static Row.Source average(String what, List<SessionSummary> sessions) {
		return () -> {
			int used = 0, odd = 0, tooShort = 0;
			long active = 0;
			for (SessionSummary s : sessions) {
				if (s.activeMs() < 10_000) tooShort++;
				else if (OddSessions.left(s.id())) odd++;
				else {
					used++;
					active += s.activeMs();
				}
			}
			return NumberSource.average(what, used, active, odd, tooShort, "under 10 seconds");
		};
	}

	/** Today's price of one material: the rule picked, its item and how old the Bazaar data is. */
	static Row.Source price(dev.tige.coaltracker.data.Material m) {
		return () -> NumberSource.price(m, Mod.PRICES.chosen(m), Mod.PRICES.fixedChoice(m) != null && !Mod.PRICES.fixedChoice(m).isBlank(),
				Mod.PRICES.bazaar.fetchedAt(), System.currentTimeMillis());
	}

	/** A What to Mine row: the player's own amounts per hour, each material at today's price and rule. */
	static Row.Source mineNow(dev.tige.coaltracker.analytics.MineNow.Entry e) {
		return () -> {
			List<String[]> parts = new java.util.ArrayList<>();
			for (var p : e.parts())
				parts.add(new String[]{p.material().label, dev.tige.coaltracker.core.TextUtil.fmt(p.unitsPerHour()),
						dev.tige.coaltracker.core.TextUtil.fmt(p.todayPerHour()), NumberSource.rule(Mod.PRICES.chosen(p.material()))});
			return NumberSource.mineNow(e.label(), e.sessions(), e.activeMs(), parts, e.otherPerHour(), e.expensesPerHour(),
					Mod.PRICES.bazaar.fetchedAt(), System.currentTimeMillis());
		};
	}
}
