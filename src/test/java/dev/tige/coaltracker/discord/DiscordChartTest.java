package dev.tige.coaltracker.discord;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The chart pictures draw headless and are valid PNGs; copies land in build/discord-preview to look at. */
class DiscordChartTest {
	private static BufferedImage read(byte[] png) throws Exception {
		return ImageIO.read(new ByteArrayInputStream(png));
	}

	private static void keep(String name, byte[] png) throws Exception {
		Path dir = Path.of("build", "discord-preview");
		Files.createDirectories(dir);
		Files.write(dir.resolve(name), png);
	}

	@Test
	void sessionChartDraws() throws Exception {
		double[] rate = new double[120];
		for (int i = 0; i < rate.length; i++) rate[i] = 9_000_000 + 2_500_000 * Math.sin(i / 9.0) + i * 20_000;
		byte[] png = DiscordChart.session("Coins/hr over the session", rate, 75 * 60_000L, 10_200_000, List.of(
				new DiscordChart.Slice("Enchanted Coal", 8_400_000, DiscordChart.ACCENT),
				new DiscordChart.Slice("Concentrated Stone", 2_900_000, DiscordChart.BLUE),
				new DiscordChart.Slice("Misc", 700_000, DiscordChart.MISC)));
		BufferedImage img = read(png);
		assertEquals(DiscordChart.W, img.getWidth());
		assertEquals(DiscordChart.H, img.getHeight());
		keep("session.png", png);
		assertNotNull(read(DiscordChart.session("x", new double[0], 0, 0, List.of())), "empty session still draws");
	}

	@Test
	void weeklyChartDraws() throws Exception {
		double n = Double.NaN;
		byte[] png = DiscordChart.weekly(List.of(
						new DiscordChart.DayBars("Mining", new double[]{12e6, 0, 30e6, 18e6, 0, 41e6, 22e6}, DiscordChart.ACCENT),
						new DiscordChart.DayBars("Fishing", new double[]{0, 6e6, 0, 4e6, 0, 0, 9e6}, DiscordChart.BLUE)),
				new double[]{10e6, 5.5e6, 11e6, 9.6e6, n, 11.4e6, 9.9e6}, new double[]{9e6, n, 9.5e6, 10e6, 8e6, n, 9.2e6});
		assertEquals(DiscordChart.W, read(png).getWidth());
		keep("weekly.png", png);
	}

	@Test
	void axisLabelsDropZeros() {
		java.util.Locale.setDefault(java.util.Locale.US);
		assertEquals("15M", DiscordChart.axis(15_000_000));
		assertEquals("12.5M", DiscordChart.axis(12_500_000));
		assertEquals("3.75M", DiscordChart.axis(3_750_000));
		assertEquals("0", DiscordChart.axis(0));
	}

	@Test
	void niceMaxIsRoundAndAbove() {
		assertEquals(15_000_000, DiscordChart.niceMax(12_300_000), 1);
		assertEquals(1, DiscordChart.niceMax(0), 0);
		assertTrue(DiscordChart.niceMax(999) >= 999);
	}

	@Test
	void multipartHoldsJsonAndPicture() {
		byte[] body = Discord.multipart("B", "{\"a\":1}", new byte[]{1, 2, 3});
		String s = new String(body, java.nio.charset.StandardCharsets.ISO_8859_1);
		assertTrue(s.startsWith("--B\r\nContent-Disposition: form-data; name=\"payload_json\""));
		assertTrue(s.contains("name=\"files[0]\"; filename=\"chart.png\""));
		assertTrue(s.endsWith("\r\n--B--\r\n"));
	}
}
