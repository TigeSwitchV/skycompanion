package dev.tige.coaltracker.routes;

/**
 * Works out where a point in the world lands on the screen, from the camera's place, direction
 * and field of view. Markers are then drawn as ordinary HUD shapes. Pure maths, no game classes.
 */
public final class Projection {
	private Projection() {}

	/**
	 * @param yawDeg   Minecraft yaw: 0 looks south (+Z), 90 looks west (-X)
	 * @param pitchDeg Minecraft pitch: positive looks down
	 * @param fovDeg   vertical field of view
	 * @return {screenX, screenY, distance}, or null when the point is behind the camera
	 */
	public static double[] project(double camX, double camY, double camZ, double yawDeg, double pitchDeg, double fovDeg,
			int screenW, int screenH, double x, double y, double z) {
		double dx = x - camX, dy = y - camY, dz = z - camZ;
		double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
		double sy = Math.sin(yaw), cy = Math.cos(yaw), sp = Math.sin(pitch), cp = Math.cos(pitch);
		double depth = dx * (-sy * cp) + dy * (-sp) + dz * (cy * cp);
		if (depth < 0.1) return null;
		double right = dx * (-cy) + dz * (-sy);
		double up = dx * (-sy * sp) + dy * cp + dz * (cy * sp);
		double tan = Math.tan(Math.toRadians(Math.max(1, Math.min(170, fovDeg))) / 2);
		double aspect = screenH == 0 ? 1 : (double) screenW / screenH;
		double sx = screenW / 2.0 + right / (depth * tan * aspect) * screenW / 2.0;
		double sY = screenH / 2.0 - up / (depth * tan) * screenH / 2.0;
		return new double[]{sx, sY, Math.sqrt(dx * dx + dy * dy + dz * dz)};
	}
}
