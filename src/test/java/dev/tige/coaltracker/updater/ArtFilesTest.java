package dev.tige.coaltracker.updater;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class ArtFilesTest {
	private static String sha(String s) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes()));
	}

	private static void pack(Path updater, String folder, String name, String body, String recorded) throws IOException {
		Path f = updater.resolve("art").resolve(folder).resolve(name);
		Files.createDirectories(f.getParent());
		Files.writeString(f, body);
		Files.writeString(updater.resolve("art").resolve("current.json"),
				"{\"sha256\":\"" + "c".repeat(64) + "\",\"dir\":\"" + folder + "\",\"files\":{\"" + name + "\":\"" + recorded + "\"}}");
	}

	@Test
	void findsTheCheckedFile(@TempDir Path dir) throws Exception {
		pack(dir, "0123456789ab", "menus/backdrop.png", "pic", sha("pic"));
		Path p = ArtFiles.find(dir, "menus/backdrop.png");
		assertNotNull(p);
		assertEquals("pic", Files.readString(p));
		assertNull(ArtFiles.find(dir, "menus/other.png"), "not in the pack");
	}

	@Test
	void missingOrDamagedGivesNull(@TempDir Path dir) throws Exception {
		assertNull(ArtFiles.find(dir, "menus/backdrop.png"), "no pack yet");
		pack(dir, "0123456789ab", "menus/backdrop.png", "damaged", sha("pic"));
		assertNull(ArtFiles.find(dir, "menus/backdrop.png"), "SHA-256 mismatch");
		pack(dir, "../../escape", "menus/backdrop.png", "pic", sha("pic"));
		assertNull(ArtFiles.find(dir, "menus/backdrop.png"), "folder name must be 12 hex");
		Files.writeString(dir.resolve("art").resolve("current.json"), "{not json");
		assertNull(ArtFiles.find(dir, "menus/backdrop.png"), "broken current.json");
		assertNull(ArtFiles.find(dir, "../current.json"));
	}
}
