package dev.tige.skycompanion.loader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Changes the mods folder after the game has closed. Windows keeps a loaded jar locked until Java
 * exits, so on Windows a small hidden PowerShell waits for this game's process to end, then deletes
 * the old SkyCompanion jars and (in fallback mode) copies the new build in. Only files named
 * coaltracker-*.jar / skycompanion-*.jar are touched, never the loader or other mods.
 */
final class ExitSwap {
	private ExitSwap() {}

	private static final List<Path> delete = new ArrayList<>();
	private static Path copyFrom, copyTo;
	private static boolean hooked;

	static synchronized void deleteOnExit(Path p) {
		if (!delete.contains(p)) delete.add(p);
		hook();
	}

	static synchronized void copyOnExit(Path from, Path to) {
		copyFrom = from;
		copyTo = to;
		hook();
	}

	private static void hook() {
		if (hooked) return;
		hooked = true;
		Runtime.getRuntime().addShutdownHook(new Thread(ExitSwap::run, "SkyCompanion loader exit swap"));
	}

	private static synchronized void run() {
		boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
		if (!windows) {
			for (Path p : delete) {
				try {
					Files.deleteIfExists(p);
				} catch (IOException ignored) {
				}
			}
			if (copyFrom != null) {
				try {
					Files.copy(copyFrom, copyTo, StandardCopyOption.REPLACE_EXISTING);
				} catch (IOException ignored) {
				}
			}
			return;
		}
		StringBuilder ps = new StringBuilder();
		ps.append("Wait-Process -Id ").append(ProcessHandle.current().pid()).append(" -Timeout 120 -ErrorAction SilentlyContinue; ");
		ps.append("Start-Sleep -Milliseconds 500; ");
		for (Path p : delete) ps.append("Remove-Item -LiteralPath ").append(quote(p)).append(" -Force -ErrorAction SilentlyContinue; ");
		if (copyFrom != null) ps.append("Copy-Item -LiteralPath ").append(quote(copyFrom)).append(" -Destination ").append(quote(copyTo)).append(" -Force; ");
		try {
			new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", ps.toString())
					.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
		} catch (IOException ignored) {
			// Nothing more can be done while the game shuts down; next launch tries again.
		}
	}

	private static String quote(Path p) {
		return "'" + p.toAbsolutePath().toString().replace("'", "''") + "'";
	}
}
