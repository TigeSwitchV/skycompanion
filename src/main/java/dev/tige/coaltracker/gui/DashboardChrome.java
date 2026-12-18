package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.Ui.Weight;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

import static dev.tige.coaltracker.gui.DashboardCharts.*;
import static dev.tige.coaltracker.gui.DashboardScreen.*;

/** The window around the page: sidebar with logo, skill switch and page list, the top bar, the skill list and the job progress bar. Split out of {@link DashboardScreen} in 3.115.0 (CH2). */
final class DashboardChrome {

	private final DashboardScreen s;

	DashboardChrome(DashboardScreen s) {
		this.s = s;
	}

	String jobKey = "", jobText = "";

	/**
	 * Long background jobs (V24): a slim bar along the top edge of the page area and a short label at the
	 * right of the page heading. Two fills and one text when a job shows; nothing at all otherwise.
	 */
	void drawJobBar(GuiGraphicsExtractor g, int mainX, int headY) {
		dev.tige.coaltracker.jobs.JobBoard.View v = dev.tige.coaltracker.jobs.Jobs.view();
		if (v == null) return;
		boolean failed = v.state() == dev.tige.coaltracker.jobs.JobBoard.State.FAILED;
		int a = Math.round(v.alpha() * 255);
		if (a <= 0) return;
		int color = failed ? Theme.BAD : v.state() == dev.tige.coaltracker.jobs.JobBoard.State.DONE ? Theme.GOOD : Theme.ACCENT;
		int bx0 = mainX + 1, bx1 = s.x1 - 8, by0 = s.y0 + 1, by1 = s.y0 + 3;
		g.fill(bx0, by0, bx1, by1, Theme.alpha(color, Math.round(0x38 * v.alpha())));
		int w = bx1 - bx0;
		if (failed) {
			g.fill(bx0, by0, bx1, by1, Theme.alpha(color, a));
		} else if (v.fraction() >= 0) {
			g.fill(bx0, by0, bx0 + Math.round(w * v.fraction()), by1, Theme.alpha(color, a));
		} else if (Motion.on()) {
			float[] seg = dev.tige.coaltracker.jobs.JobBoard.slide(dev.tige.coaltracker.jobs.Jobs.clock(), 1400);
			int sx0 = bx0 + Math.round(w * seg[0]), sx1 = bx0 + Math.round(w * seg[1]);
			if (sx1 > sx0) g.fill(sx0, by0, sx1, by1, Theme.alpha(color, a));
		} else {
			g.fill(bx0, by0, bx1, by1, Theme.alpha(color, a / 2));
		}
		// Label, rebuilt only when what it says changes.
		String pct = failed ? "" : dev.tige.coaltracker.jobs.JobBoard.percent(v.fraction());
		String key = v.label() + '|' + pct + '|' + v.others() + '|' + v.state();
		if (!key.equals(jobKey)) {
			jobKey = key;
			String t = v.state() == dev.tige.coaltracker.jobs.JobBoard.State.DONE ? v.label() + " · done"
					: v.label() + (pct.isEmpty() ? "…" : " · " + pct);
			if (v.others() > 0) t += "  (+" + v.others() + " more)";
			jobText = Ui.fit(t, Weight.REGULAR, Ui.Size.SMALL, Math.max(40, (s.x1 - mainX) / 2));
		}
		Ui.right(g, jobText, s.x1 - Theme.PAD - 4, headY + 8, Theme.alpha(failed ? Theme.BAD : Theme.MUTED, a), Weight.REGULAR, Ui.Size.SMALL);
	}

	void drawSkillList(GuiGraphicsExtractor g, int mx, int my) {
		int[] l = s.skillList();
		int chosen = s.skillIndex();
		boolean reveal = s.reveal(g, l, s.skillShownAt, true);
		Paint.shadow(g, l[0], l[1], l[2], l[3], 4f, 6, Theme.SHADOW);
		Paint.panel(g, l[0], l[1], l[2], l[3], 4f, Theme.PANEL_2, Theme.alpha(Theme.ACCENT, 0x60));
		for (int k = 0; k < s.skillLabels.length; k++) {
			int ry = l[1] + 3 + k * DashboardDropdown.DROP_ROW;
			boolean on = k == chosen, hover = in(mx, my, l[0] + 3, ry, l[2] - 3, ry + DashboardDropdown.DROP_ROW);
			if (hover || on) Paint.box(g, l[0] + 3, ry, l[2] - 3, ry + DashboardDropdown.DROP_ROW, 3f, hover ? Theme.PANEL_HOVER : Theme.ACCENT_SOFT);
			if (on) {
				Paint.line(g, l[0] + 7, ry + 6.5f, l[0] + 9f, ry + 8.5f, 0.7f, Theme.ACCENT);
				Paint.line(g, l[0] + 9f, ry + 8.5f, l[0] + 13f, ry + 4f, 0.7f, Theme.ACCENT);
			}
			// V33: the chosen row's text sits on the accent tint, so it takes the accent made readable there.
			Ui.text(g, s.skillLabels[k], l[0] + 17, ry + 3, on ? Theme.ACCENT_ON_SOFT : k > 0 && Mod.cfg.skillColors ? s.skillLabelColor(k) : Theme.TEXT, on ? Weight.SEMIBOLD : Weight.REGULAR);
		}
		if (reveal) g.disableScissor();
	}

	void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
		int lx = s.x0 + 10, ly = s.y0 + 10;
		// Logo (3.40.0, Tige's pick): an amber hexagon with a pickaxe cut out.
		Paint.logo(g, lx, ly, 19, Theme.ACCENT);
		Ui.text(g, "SkyCompanion", lx + 24, ly, Theme.TEXT, Weight.SEMIBOLD);
		String v = "v" + Ui.versionLabel();
		int vw = Ui.width(v, Weight.SEMIBOLD);
		Paint.box(g, lx + 24, ly + 11, lx + 24 + vw + 8, ly + 21, 3f, Theme.ACCENT_SOFT);
		Ui.text(g, v, lx + 28, ly + 12, Theme.ACCENT_ON_SOFT, Weight.SEMIBOLD);
		g.fill(s.x0 + 8, s.y0 + 37, s.x0 + Theme.NAV_WIDTH - 8, s.y0 + 38, Theme.LINE);

		int[] sk = s.skillSwitch();
		boolean skHover = !s.skillOpen && s.drops.dropItem < 0 && in(mx, my, sk[0], sk[1], sk[2], sk[3]);
		Paint.panel(g, sk[0], sk[1], sk[2], sk[3], 4f, skHover ? Theme.PANEL_HOVER : Theme.PANEL,
				s.skillOpen ? Theme.alpha(Theme.ACCENT, 0x90) : skHover ? Theme.DIM : Theme.BORDER);
		Ui.text(g, "Skill", sk[0] + 7, sk[1] + 3, Theme.MUTED, Weight.REGULAR);
		Ui.text(g, s.skillLabels[s.skillIndex()], sk[0] + 9 + Ui.width("Skill", Weight.REGULAR), sk[1] + 3, s.skillLabelColor(s.skillIndex()), Weight.SEMIBOLD);
		// Chevron like the page drop-downs: down when closed, up while open.
		float tip = s.skillOpen ? 4.5f : 7f, ends = s.skillOpen ? 7f : 4.5f;
		int chev = s.skillOpen ? Theme.ACCENT : Theme.MUTED;
		Paint.line(g, sk[2] - 11, sk[1] + ends, sk[2] - 8.5f, sk[1] + tip, 0.6f, chev);
		Paint.line(g, sk[2] - 8.5f, sk[1] + tip, sk[2] - 6f, sk[1] + ends, 0.6f, chev);
		if (s.skillOpen) { mx = -1000; my = -1000; } // nothing under the open list shows hover

		int ny = s.navTop() - s.navScroll;
		boolean clip = s.navMax() > 0;
		if (clip) g.enableScissor(s.x0 + 1, s.navTop(), s.x0 + Theme.NAV_WIDTH, s.navBottom());
		boolean overNav = my >= s.navTop() && my < s.navBottom();
		Pages.Group skillGroup = Pages.skillFilter();
		dev.tige.coaltracker.data.Activity skill = skillGroup == null ? null : skillGroup.activity;
		boolean dots = NewDots.on();
		String section = null;
		for (Pages.NavEntry n : s.nav) {
			Pages.Page p = n.page();
			if (!n.section().equals(section)) {
				section = n.section();
				Ui.text(g, section.toUpperCase(Locale.ROOT), s.x0 + 12, ny + s.groupRow - 9, Theme.DIM, Weight.SEMIBOLD, Ui.Size.SMALL);
				ny += s.groupRow;
			}
			boolean on = p == s.page && !s.searching();
			boolean hover = overNav && in(mx, my, s.x0 + 6, ny, s.x0 + Theme.NAV_WIDTH - 6, ny + s.navRow);
			if (on || hover) Paint.box(g, s.x0 + 6, ny, s.x0 + Theme.NAV_WIDTH - 6, ny + s.navRow - 1, 4f, on ? Theme.PANEL_2 : Theme.PANEL);
			if (on) Paint.box(g, s.x0 + 6, ny + 3, s.x0 + 8, ny + s.navRow - 4, 1f, Theme.ACCENT);
			int tx = s.x0 + 14;
			if (Icons.on()) {
				// V7: the page's item; the open page's sits on an accent chip. Rows scrolled out of view get none (each item costs a render state).
				int box = Math.max(9, Math.min(12, s.navRow - 3));
				float iy = ny + (s.navRow - 1 - box) / 2f;
				boolean seen = ny + s.navRow > s.navTop() && ny < s.navBottom();
				if (seen && on) Icons.chip(g, IconBook.page(p), tx - 1, iy, box, Theme.ACCENT_SOFT);
				else if (seen) Icons.draw(g, IconBook.page(p), tx, iy + 1, box - 2);
				tx += box + 4;
			}
			Ui.text(g, p.title, tx, ny + (s.navRow - 9) / 2f, on || hover ? Theme.TEXT : Theme.MUTED, on ? Weight.SEMIBOLD : Weight.REGULAR);
			// NV3: the open page clears its dot; others show one at the row's end while they have new entries.
			if (on) NewDots.seen(p, skill);
			else if (dots && NewDots.BOOK.shows(p, skill)) Paint.circle(g, s.x0 + Theme.NAV_WIDTH - 15, ny + (s.navRow - 1) / 2f, 2.5f, Theme.ACCENT);
			ny += s.navRow;
		}
		if (clip) {
			g.disableScissor();
			int track = s.navBottom() - s.navTop(), barH = Math.max(10, track * track / s.navHeight);
			int barY = s.navTop() + (track - barH) * s.navScroll / s.navMax();
			Paint.box(g, s.x0 + Theme.NAV_WIDTH - 4, barY, s.x0 + Theme.NAV_WIDTH - 2, barY + barH, 1f, Theme.DIM);
		}

		// Tracker status at the bottom.
		if (!s.showStatus) return;
		int sy = s.y1 - 22;
		g.fill(s.x0 + 8, sy - 6, s.x0 + Theme.NAV_WIDTH - 8, sy - 5, Theme.LINE);
		pill(g, s.x0 + 10, sy, s.statusText, s.status.color());
	}

	void drawTopBar(GuiGraphicsExtractor g, int mx, int my) {
		int[] sb = s.searchBox();
		boolean sHover = in(mx, my, sb[0], sb[1], sb[2], sb[3]);
		Paint.panel(g, sb[0], sb[1], sb[2], sb[3], 4f, Theme.PANEL, s.searchFocused ? Theme.alpha(Theme.ACCENT, 0x90) : sHover ? Theme.DIM : Theme.BORDER);
		Paint.magnifier(g, sb[0] + 9, sb[1] + 7.5f, s.searchFocused ? Theme.ACCENT : Theme.MUTED, Theme.PANEL);
		if (s.query.isEmpty() && !s.searchFocused) {
			String hint = s.page == Pages.Page.STORAGE && !s.searching() ? "Search items…" : s.page == Pages.Page.AFFORD && !s.searching() ? "Add item or coins…" : "Search settings and pages…";
			Ui.text(g, Ui.fit(hint, Weight.REGULAR, sb[2] - sb[0] - 22), sb[0] + 18, sb[1] + 4, Theme.DIM, Weight.REGULAR);
		} else {
			Ui.text(g, s.query, sb[0] + 18, sb[1] + 4, Theme.TEXT, Weight.REGULAR);
			if (s.searchFocused && (s.ticks / 10) % 2 == 0) {
				int cx = sb[0] + 18 + Ui.width(s.query, Weight.REGULAR) + 1;
				g.fill(cx, sb[1] + 3, cx + 1, sb[3] - 3, Theme.ACCENT);
			}
		}

		if (s.viewSwitchShown()) {
			int[] v = s.viewSwitch();
			Paint.panel(g, v[0], v[1], v[2], v[3], 4f, Theme.PANEL, Theme.BORDER);
			int c = viewChoice();
			int[] xs = {v[0] + 2, v[4], v[5], v[2] - 2};
			Paint.box(g, xs[c], v[1] + 2, xs[c + 1], v[3] - 2, 3f, Theme.PANEL_2);
			Ui.centered(g, "Session", (xs[0] + xs[1]) / 2f + 1, v[1] + 4, c == 0 ? Theme.GOOD : Theme.MUTED, Weight.SEMIBOLD);
			Ui.centered(g, "Profile", (xs[1] + xs[2]) / 2f, v[1] + 4, c == 1 ? Theme.BLUE : Theme.MUTED, Weight.SEMIBOLD);
			Ui.centered(g, "Lifetime", (xs[2] + xs[3]) / 2f, v[1] + 4, c == 2 ? Theme.BLUE : Theme.MUTED, Weight.SEMIBOLD);
		}

		int[] h = s.hudButton();
		boolean hHover = in(mx, my, h[0], h[1], h[2], h[3]);
		Paint.panel(g, h[0], h[1], h[2], h[3], 4f, hHover ? Theme.PANEL_HOVER : Theme.PANEL, hHover ? Theme.alpha(Theme.ACCENT, 0x90) : Theme.BORDER);
		Ui.centered(g, "Edit HUD", (h[0] + h[2]) / 2f, h[1] + 4, Theme.TEXT, Weight.SEMIBOLD);

		int[] c = s.closeButton();
		boolean cHover = in(mx, my, c[0], c[1], c[2], c[3]);
		if (cHover) Paint.box(g, c[0], c[1], c[2], c[3], 4f, Theme.alpha(Theme.BAD, 0x30));
		Paint.cross(g, (c[0] + c[2]) / 2f, (c[1] + c[3]) / 2f, 3.5f, cHover ? Theme.BAD : Theme.MUTED);
	}
}
