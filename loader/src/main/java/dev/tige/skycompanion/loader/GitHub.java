package dev.tige.skycompanion.loader;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Optional;

/**
 * The only network code in the loader: reads one release from the GitHub API and downloads its jar.
 * Talks to api.github.com (and the download host it redirects to) only. The token goes in the
 * Authorization header to api.github.com (only if one is set: the repo is public) and is never sent to the redirect host, printed or logged.
 */
final class GitHub {
	private static final String UA = "SkyCompanion-Loader";
	private final HttpClient http = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(4))
			.followRedirects(HttpClient.Redirect.NEVER)
			.build();
	private final String repo, token;

	GitHub(String repo, String token) {
		this.repo = repo;
		this.token = token;
	}

	/** The release JSON: the newest release, or the one tagged v{pin} when a version is pinned. */
	String release(String pin) throws IOException, InterruptedException {
		String path = pin.isEmpty() ? "releases/latest" : "releases/tags/v" + Versions.clean(pin);
		HttpRequest req = api("https://api.github.com/repos/" + repo + "/" + path)
				.header("Accept", "application/vnd.github+json").timeout(Duration.ofSeconds(8)).GET().build();
		HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() == 200) return r.body();
		throw new IOException(switch (r.statusCode()) {
			case 401 -> "GitHub refused the token (expired or wrong). Remove it from updater.json or save a new one.";
			case 403, 429 -> "GitHub's hourly limit was reached; try again later.";
			case 404 -> pin.isEmpty() ? "No release found." : "No release " + pin + " found.";
			default -> "GitHub answered " + r.statusCode() + ".";
		});
	}

	/** Downloads an asset to {@code out}. */
	void download(Releases.Build b, Path out) throws IOException, InterruptedException {
		HttpRequest req = api(b.assetUrl()).header("Accept", "application/octet-stream")
				.timeout(Duration.ofSeconds(60)).GET().build();
		HttpResponse<InputStream> r = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
		for (int hops = 0; hops < 3 && r.statusCode() / 100 == 3; hops++) {
			Optional<String> loc = r.headers().firstValue("location");
			r.body().close();
			if (loc.isEmpty()) break;
			URI next = URI.create(loc.get());
			if (!"https".equals(next.getScheme())) throw new IOException("Download redirect was not https.");
			// The redirect host gets a signed link of its own; the token stays with api.github.com.
			HttpRequest.Builder rb = HttpRequest.newBuilder(next).header("User-Agent", UA).timeout(Duration.ofSeconds(60)).GET();
			if ("api.github.com".equals(next.getHost()) && !token.isEmpty()) rb.header("Authorization", "Bearer " + token);
			r = http.send(rb.build(), HttpResponse.BodyHandlers.ofInputStream());
		}
		if (r.statusCode() != 200) {
			r.body().close();
			throw new IOException("Download failed: " + r.statusCode() + ".");
		}
		try (InputStream in = r.body()) {
			Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private HttpRequest.Builder api(String url) {
		URI u = URI.create(url);
		if (!"https".equals(u.getScheme()) || !"api.github.com".equals(u.getHost())) throw new IllegalArgumentException("not a GitHub API url");
		HttpRequest.Builder b = HttpRequest.newBuilder(u)
				.header("User-Agent", UA)
				.header("X-GitHub-Api-Version", "2022-11-28");
		if (!token.isEmpty()) b.header("Authorization", "Bearer " + token);
		return b;
	}
}
