package dev.tige.coaltracker.core;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * One HTTP client for every web read the mod makes (audit A8, 3.62.0), instead of one per feature,
 * each with its own connection pool and selector thread. Daemon threads; follows redirects.
 */
public final class Net {
	private Net() {}

	public static final HttpClient HTTP = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(10))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.executor(java.util.concurrent.Executors.newFixedThreadPool(2, r -> {
				Thread t = new Thread(r, "coaltracker-net");
				t.setDaemon(true);
				return t;
			}))
			.build();
}
