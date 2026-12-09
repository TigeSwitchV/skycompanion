package dev.tige.coaltracker.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every host the mod contacted (or refused) this run and how often (idea RL2), for the Feature Health
 * page, so anyone can see exactly what the mod talks to. Memory only, cleared on restart; never saved,
 * never sent. Addresses are not kept (a Discord webhook link is a secret), only the host name.
 */
public final class NetLog {
	/** One host: requests made, requests refused, last time (ms), last refusal reason. */
	public static final class Entry {
		public final String host;
		public int sent, refused;
		public long lastAt;
		public String reason;
		Entry(String host) { this.host = host; }
	}

	private final Map<String, Entry> byHost = new LinkedHashMap<>();

	public synchronized void sent(String host, long now) {
		Entry e = byHost.computeIfAbsent(host, Entry::new);
		e.sent++;
		e.lastAt = now;
	}

	public synchronized void refused(String host, String reason, long now) {
		Entry e = byHost.computeIfAbsent(host, Entry::new);
		e.refused++;
		e.lastAt = now;
		e.reason = reason;
	}

	/** Copies, refused hosts first, then most requests. */
	public synchronized List<Entry> entries() {
		List<Entry> out = new ArrayList<>();
		for (Entry e : byHost.values()) {
			Entry c = new Entry(e.host);
			c.sent = e.sent;
			c.refused = e.refused;
			c.lastAt = e.lastAt;
			c.reason = e.reason;
			out.add(c);
		}
		out.sort(Comparator.comparingInt((Entry e) -> e.refused > 0 ? 0 : 1).thenComparing(e -> -e.sent).thenComparing(e -> e.host));
		return out;
	}
}
