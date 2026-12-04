package dev.tige.coaltracker.routes;

/** A spot the player saved. Shown only in the area it was saved in. */
public class Waypoint {
	public String name = "";
	public String area = "";
	public int x, y, z;
	public boolean visible = true;

	public Waypoint() {}

	public Waypoint(String name, String area, int x, int y, int z) {
		this.name = name;
		this.area = area;
		this.x = x;
		this.y = y;
		this.z = z;
	}
}
