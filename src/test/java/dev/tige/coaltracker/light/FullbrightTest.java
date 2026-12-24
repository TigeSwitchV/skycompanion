package dev.tige.coaltracker.light;

import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Fullbright (4.0.0-beta.43, decisions FB1 to FB4): only the ambient light is raised. */
class FullbrightTest {
	@Test
	void raisesOnlyTheAmbientLight() {
		LightmapRenderState light = new LightmapRenderState();
		light.ambientColor = new Vector3f(0.04f, 0.04f, 0.04f);
		light.brightness = 0.5f;
		light.skyFactor = 0.2f;
		light.blockFactor = 1.4f;
		light.darknessEffectScale = 0.3f;
		light.bossOverlayWorldDarkening = 0.6f;
		Fullbright.brighten(light);
		assertEquals(1f, light.ambientColor.x());
		assertEquals(1f, light.ambientColor.y());
		assertEquals(1f, light.ambientColor.z());
		assertEquals(0.5f, light.brightness, "the Brightness option stays the player's own");
		assertEquals(0.2f, light.skyFactor);
		assertEquals(1.4f, light.blockFactor);
		assertEquals(0f, light.nightVisionEffectIntensity, "no fake Night Vision");
		assertEquals(0.3f, light.darknessEffectScale, "the Darkness effect still shows");
		assertEquals(0.6f, light.bossOverlayWorldDarkening, "boss bar darkening still shows");
	}
}
