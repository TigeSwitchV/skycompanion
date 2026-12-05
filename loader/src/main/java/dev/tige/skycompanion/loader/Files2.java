package dev.tige.skycompanion.loader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Small file helpers. Pure, tested. */
public final class Files2 {
	private Files2() {}

	public static String sha256(Path file) throws IOException {
		try (InputStream in = Files.newInputStream(file)) {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] buf = new byte[65536];
			int n;
			while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
			return HexFormat.of().formatHex(md.digest());
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** True when the file exists and its SHA-256 is the expected one. */
	public static boolean matches(Path file, String sha256) {
		if (file == null || sha256 == null || sha256.isEmpty() || !Files.isRegularFile(file)) return false;
		try {
			return sha256.equalsIgnoreCase(sha256(file));
		} catch (IOException e) {
			return false;
		}
	}

	/** True for an older SkyCompanion jar a player may have dropped in the mods folder (never the loader). */
	public static boolean isOldModJar(String fileName) {
		String n = fileName.toLowerCase();
		if (!n.endsWith(".jar") || n.startsWith("skycompanion-loader")) return false;
		return n.startsWith("coaltracker-") || n.startsWith("skycompanion-");
	}
}
