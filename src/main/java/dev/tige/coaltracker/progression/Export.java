package dev.tige.coaltracker.progression;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * The matched guides as JSON for the website (3.58.0, "views" in progression.json): everything the page
 * shows, already worked out, so the website never repeats the matching rules. Pure, unit tested.
 */
public final class Export {
	private Export() {}

	public static JsonArray views(List<Guide> guides, Match.Context cx) {
		JsonArray out = new JsonArray();
		for (Guide g : guides) {
			JsonObject o = new JsonObject();
			o.addProperty("id", g.id());
			o.addProperty("title", g.title());
			o.addProperty("activity", g.activity());
			o.addProperty("method", g.method());
			JsonObject cr = new JsonObject();
			cr.addProperty("line", g.credit().line());
			cr.addProperty("guide", g.credit().guide());
			JsonArray authors = new JsonArray();
			g.credit().authors().forEach(authors::add);
			cr.add("authors", authors);
			cr.addProperty("source", g.credit().source());
			cr.addProperty("url", g.credit().url());
			cr.addProperty("note", g.credit().note());
			o.add("credit", cr);
			o.addProperty("suggested", g.stages().isEmpty() ? -1 : Match.suggested(g, cx));
			JsonArray stages = new JsonArray();
			for (int i = 0; i < g.stages().size(); i++) stages.add(stage(Match.stage(g, i, cx)));
			o.add("stages", stages);
			out.add(o);
		}
		return out;
	}

	static JsonObject stage(Match.StageView v) {
		JsonObject o = new JsonObject();
		o.addProperty("id", v.stage().id());
		o.addProperty("name", v.stage().name());
		o.addProperty("goal", v.stage().goal());
		o.addProperty("complete", v.complete());
		o.addProperty("items", v.items());
		o.addProperty("itemsOwned", v.itemsOwned());
		o.addProperty("enchants", v.enchants());
		o.addProperty("enchantsDone", v.enchantsDone());
		o.addProperty("upgrades", v.upgrades());
		o.addProperty("upgradesDone", v.upgradesDone());
		o.addProperty("cost", Double.isNaN(v.cost()) ? 0 : v.cost());
		o.addProperty("unpriced", v.unpriced());
		o.addProperty("cheapest", v.cheapest());
		if (!Double.isNaN(v.cheapestCost())) o.addProperty("cheapestCost", v.cheapestCost());
		JsonArray slots = new JsonArray();
		for (Match.SlotView s : v.slots()) {
			JsonObject so = new JsonObject();
			so.addProperty("slot", s.pick().slot());
			so.addProperty("item", s.pick().item());
			so.addProperty("name", Match.display(s.pick()));
			so.addProperty("state", s.state().name());
			so.addProperty("stateLabel", s.state().label);
			if (s.owned() != null) {
				so.addProperty("ownedName", s.owned().name());
				so.addProperty("where", s.owned().where());
			}
			so.addProperty("alt", s.alt());
			so.addProperty("hint", s.hint());
			so.addProperty("note", s.pick().note());
			so.addProperty("gain", s.pick().gain());
			if (!Double.isNaN(s.price())) so.addProperty("price", s.price());
			so.add("enchants", chips(s.enchants()));
			so.add("upgrades", chips(s.upgrades()));
			slots.add(so);
		}
		o.add("slots", slots);
		JsonArray steps = new JsonArray();
		for (Match.StepView s : v.steps()) {
			JsonObject so = new JsonObject();
			so.addProperty("text", s.step().text());
			if (s.done() != null) so.addProperty("done", s.done());
			so.addProperty("now", s.now());
			so.addProperty("manual", s.manual());
			steps.add(so);
		}
		o.add("steps", steps);
		return o;
	}

	private static JsonArray chips(List<Match.ChipView> l) {
		JsonArray a = new JsonArray();
		for (Match.ChipView c : l) {
			JsonObject o = new JsonObject();
			o.addProperty("label", c.chip().label());
			o.addProperty("done", c.done());
			o.addProperty("now", c.now());
			if (!Double.isNaN(c.price()) && !c.done()) o.addProperty("price", c.price());
			a.add(o);
		}
		return a;
	}
}
