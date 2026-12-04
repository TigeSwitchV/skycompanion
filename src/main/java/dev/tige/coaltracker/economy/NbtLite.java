package dev.tige.coaltracker.economy;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Reads the gzipped NBT item data in Hypixel's public Auction House listings ("item_bytes") into
 * plain maps and lists, to find the SkyBlock item id. Read-only, no game classes, unit tested.
 */
public final class NbtLite {
	private NbtLite() {}

	/** The SkyBlock id and stack size of an auction's item. */
	public record Item(String id, int count) {}

	/** The SkyBlock id of the first item in an auction's item_bytes ("DIVAN_DRILL", "PET:SCATHA:LEGENDARY"), or null. */
	public static String skyblockId(String itemBytesBase64) {
		Item i = item(itemBytesBase64);
		return i == null ? null : i.id();
	}

	public static Item item(String itemBytesBase64) {
		try {
			Object root = read(Base64.getDecoder().decode(itemBytesBase64));
			if (!(root instanceof Map<?, ?> r) || !(r.get("i") instanceof List<?> items) || items.isEmpty()) return null;
			if (!(items.get(0) instanceof Map<?, ?> item) || !(item.get("tag") instanceof Map<?, ?> tag)) return null;
			if (!(tag.get("ExtraAttributes") instanceof Map<?, ?> extra) || !(extra.get("id") instanceof String id)) return null;
			int count = item.get("Count") instanceof Number c ? Math.max(1, c.intValue()) : 1;
			if (id.equals("PET") && extra.get("petInfo") instanceof String info) {
				com.google.gson.JsonObject p = com.google.gson.JsonParser.parseString(info).getAsJsonObject();
				if (p.has("type") && p.has("tier")) return new Item("PET:" + p.get("type").getAsString() + ":" + p.get("tier").getAsString(), count);
			}
			return new Item(id, count);
		} catch (Exception e) {
			return null;
		}
	}

	/** Parses gzipped (or plain) NBT with a named root compound. */
	public static Object read(byte[] data) throws IOException {
		byte[] raw = data;
		if (data.length > 2 && (data[0] & 0xff) == 0x1f && (data[1] & 0xff) == 0x8b) {
			try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
				raw = in.readAllBytes();
			}
		}
		DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
		int type = in.readUnsignedByte();
		if (type != 10) throw new IOException("root is not a compound");
		in.readUTF();
		return payload(in, 10, 0);
	}

	private static Object payload(DataInputStream in, int type, int depth) throws IOException {
		if (depth > 64) throw new IOException("too deep");
		switch (type) {
			case 1: return in.readByte();
			case 2: return in.readShort();
			case 3: return in.readInt();
			case 4: return in.readLong();
			case 5: return in.readFloat();
			case 6: return in.readDouble();
			case 7: { byte[] b = new byte[len(in)]; in.readFully(b); return b; }
			case 8: return in.readUTF();
			case 9: {
				int inner = in.readUnsignedByte();
				int n = len(in);
				List<Object> list = new ArrayList<>(Math.min(n, 1024));
				for (int i = 0; i < n; i++) list.add(payload(in, inner, depth + 1));
				return list;
			}
			case 10: {
				Map<String, Object> map = new LinkedHashMap<>();
				while (true) {
					int t = in.readUnsignedByte();
					if (t == 0) return map;
					String name = in.readUTF();
					map.put(name, payload(in, t, depth + 1));
				}
			}
			case 11: { int n = len(in); int[] a = new int[n]; for (int i = 0; i < n; i++) a[i] = in.readInt(); return a; }
			case 12: { int n = len(in); long[] a = new long[n]; for (int i = 0; i < n; i++) a[i] = in.readLong(); return a; }
			default: throw new IOException("unknown tag " + type);
		}
	}

	private static int len(DataInputStream in) throws IOException {
		int n = in.readInt();
		if (n < 0 || n > 10_000_000) throw new IOException("bad length");
		return n;
	}
}
