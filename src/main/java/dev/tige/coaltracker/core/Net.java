package dev.tige.coaltracker.core;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/**
 * One HTTP client for every web read the mod makes (audit A8, 3.62.0), instead of one per feature,
 * each with its own connection pool and selector thread. Daemon threads; follows redirects.
 * Since 4.0.0-beta.9 (idea RL2) the client is private: every request goes through {@link #send} or
 * {@link #sendAsync}, which refuse any address {@link NetRules} does not allow and count each host in
 * {@link #LOG} for the Feature Health page.
 */
public final class Net {
	private Net() {}

	private static final HttpClient HTTP = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(10))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.executor(java.util.concurrent.Executors.newFixedThreadPool(2, r -> {
				Thread t = new Thread(r, "coaltracker-net");
				t.setDaemon(true);
				return t;
			}))
			.build();

	/** Hosts contacted and refused this run (memory only). */
	public static final NetLog LOG = new NetLog();

	/** Thrown (or the future fails with it) when an address is not on the allowed list. */
	public static final class Refused extends IOException {
		public Refused(String message) { super(message); }
	}

	public static <T> HttpResponse<T> send(HttpRequest req, HttpResponse.BodyHandler<T> body) throws IOException, InterruptedException {
		check(req);
		return HTTP.send(req, body);
	}

	public static <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest req, HttpResponse.BodyHandler<T> body) {
		try {
			check(req);
		} catch (Refused r) {
			return CompletableFuture.failedFuture(r);
		}
		return HTTP.sendAsync(req, body);
	}

	private static void check(HttpRequest req) throws Refused {
		String host = NetRules.hostOf(req.uri());
		String why = NetRules.refusal(req.uri());
		long now = System.currentTimeMillis();
		if (why == null) {
			LOG.sent(host, now);
			return;
		}
		LOG.refused(host, why, now);
		Mod.LOG.warn("Refused a web request to " + host + ": " + why);
		throw new Refused("SkyCompanion does not contact " + host + " (" + why + ")");
	}
}
