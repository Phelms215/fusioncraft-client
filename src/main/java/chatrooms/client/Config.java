package chatrooms.client;

import chatrooms.protocol.Protocol;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * config/chatrooms.json: everything the settings screen sets. The player never edits it: the screen writes it. No chat
 * text is ever saved. A missing file is written with the defaults; a missing key takes its default (so a 0.2.x file
 * keeps its four values and gains the rest); a bad value keeps its default and is reported.
 *
 * @param colours a colour per room kind (Colours.PALETTE's keys), the palette's unless the player changed one
 * @param roomColours the player's colour for a room id, over its kind's
 * @param hiddenRooms room ids the player keeps behind "more"
 * @param shownRooms room ids the server hides by default that the player keeps on the strip
 * @param tagBar each chat line's left bar in the open room's colour
 * @param sendHint the "to: room" label beside the strip
 * @param cornerBadges the HUD's corner strip shows a badge per room with unread lines
 * @param cornerOpacity the HUD's corner strip, from 20 to 100 (%)
 * @param hideHotbarInChat while chat is open, the hotbar and the bars above it aren't drawn, so the strip has the row.
 *     Off by default (the hotbar shows, and the strip stops before it and scrolls)
 */
public record Config(boolean enabled, boolean sendHello, int history, Unread unread, Layout layout, int gap,
		TabStyle tabStyle, Tint tint, boolean tagBar, boolean sendHint, Map<String, Integer> colours,
		Map<String, Integer> roomColours, Set<String> hiddenRooms, Set<String> shownRooms, Hiding hiding,
		int autoHideSeconds, boolean mouseOver, boolean cornerBadges, int cornerOpacity, boolean hideHotbarInChat) {

	public static final int MIN_HISTORY = 100;
	public static final int MAX_HISTORY = 1000;
	public static final int MIN_AUTO_HIDE = 3;
	public static final int MAX_AUTO_HIDE = 30;
	public static final int MIN_CORNER_OPACITY = 20;
	public static final int MAX_CORNER_OPACITY = 100;
	/** How many rooms the file keeps a colour or a hidden mark for: rooms from many servers, but never unbounded. */
	public static final int MAX_ROOM_ENTRIES = 256;

	/** The defaults are the approved design's look: standard tabs, 2 px apart, translucent, medium tint. */
	public static final Config DEFAULTS = new Config(true, true, 400, Unread.BADGES, Layout.STANDARD, 2,
			TabStyle.TRANSLUCENT, Tint.MEDIUM, true, true, Colours.PALETTE, Map.of(), Set.of(), Set.of(), Hiding.CHAT_OPEN, 8,
			false, true, 100, false);

	public Config {
		colours = Collections.unmodifiableMap(rgb(colours, Integer.MAX_VALUE));
		roomColours = Collections.unmodifiableMap(rgb(roomColours, MAX_ROOM_ENTRIES));
		hiddenRooms = Collections.unmodifiableSet(capped(hiddenRooms));
		shownRooms = Collections.unmodifiableSet(capped(shownRooms));
	}

	/** Sorted, colours to 24 bits, at most max entries: what the file keeps, so a saved Config reloads as it was. */
	private static TreeMap<String, Integer> rgb(Map<String, Integer> m, int max) {
		TreeMap<String, Integer> out = new TreeMap<>();
		for (Map.Entry<String, Integer> e : new TreeMap<>(m).entrySet()) {
			if (out.size() >= max) {
				break;
			}
			out.put(e.getKey(), e.getValue() & 0xffffff);
		}
		return out;
	}

	private static TreeSet<String> capped(Set<String> s) {
		TreeSet<String> out = new TreeSet<>();
		for (String id : new TreeSet<>(s)) {
			if (out.size() >= MAX_ROOM_ENTRIES) {
				break;
			}
			out.add(id);
		}
		return out;
	}

	/** 0.2.x's four settings (badges on or off), the rest at their defaults. */
	public Config(boolean enabled, boolean sendHello, int history, boolean badges) {
		this(DEFAULTS.toBuilder().enabled(enabled).sendHello(sendHello).history(history)
				.unread(badges ? Unread.BADGES : Unread.OFF).build());
	}

	private Config(Config c) {
		this(c.enabled, c.sendHello, c.history, c.unread, c.layout, c.gap, c.tabStyle, c.tint, c.tagBar, c.sendHint, c.colours,
				c.roomColours, c.hiddenRooms, c.shownRooms, c.hiding, c.autoHideSeconds, c.mouseOver, c.cornerBadges,
				c.cornerOpacity, c.hideHotbarInChat);
	}

	/** Whether unread counts show at all. */
	public boolean badges() {
		return unread != Unread.OFF;
	}

	/** How unread counts show: a pill, a bare number, or not at all. */
	public enum Unread {
		BADGES("badges"), NUMBERS("numbers"), OFF("off");

		public final String key;

		Unread(String key) {
			this.key = key;
		}
	}

	public Builder toBuilder() {
		return new Builder(this);
	}

	/** A Config to change a few settings of: the settings screen's way to make a new one. */
	public static final class Builder {
		private boolean enabled;
		private boolean sendHello;
		private int history;
		private Unread unread;
		private Layout layout;
		private int gap;
		private TabStyle tabStyle;
		private Tint tint;
		private boolean tagBar;
		private boolean sendHint;
		private Map<String, Integer> colours;
		private Map<String, Integer> roomColours;
		private Set<String> hiddenRooms;
		private Set<String> shownRooms;
		private Hiding hiding;
		private int autoHideSeconds;
		private boolean mouseOver;
		private boolean cornerBadges;
		private int cornerOpacity;
		private boolean hideHotbarInChat;

		private Builder(Config c) {
			enabled = c.enabled;
			sendHello = c.sendHello;
			history = c.history;
			unread = c.unread;
			layout = c.layout;
			gap = c.gap;
			tabStyle = c.tabStyle;
			tint = c.tint;
			tagBar = c.tagBar;
			sendHint = c.sendHint;
			colours = c.colours;
			roomColours = c.roomColours;
			hiddenRooms = c.hiddenRooms;
			shownRooms = c.shownRooms;
			hiding = c.hiding;
			autoHideSeconds = c.autoHideSeconds;
			mouseOver = c.mouseOver;
			cornerBadges = c.cornerBadges;
			cornerOpacity = c.cornerOpacity;
			hideHotbarInChat = c.hideHotbarInChat;
		}

		public Builder enabled(boolean v) { enabled = v; return this; }
		public Builder sendHello(boolean v) { sendHello = v; return this; }
		public Builder history(int v) { history = Math.max(MIN_HISTORY, Math.min(MAX_HISTORY, v)); return this; }
		public Builder unread(Unread v) { unread = v; return this; }
		public Builder layout(Layout v) { layout = v; return this; }
		public Builder gap(int v) { gap = v == 0 ? 0 : 2; return this; }
		public Builder tabStyle(TabStyle v) { tabStyle = v; return this; }
		public Builder tint(Tint v) { tint = v; return this; }
		public Builder tagBar(boolean v) { tagBar = v; return this; }
		public Builder sendHint(boolean v) { sendHint = v; return this; }
		public Builder colours(Map<String, Integer> v) { colours = v; return this; }
		public Builder roomColours(Map<String, Integer> v) { roomColours = v; return this; }
		public Builder hiddenRooms(Set<String> v) { hiddenRooms = v; return this; }
		public Builder shownRooms(Set<String> v) { shownRooms = v; return this; }
		public Builder hiding(Hiding v) { hiding = v; return this; }
		public Builder autoHideSeconds(int v) { autoHideSeconds = Math.max(MIN_AUTO_HIDE, Math.min(MAX_AUTO_HIDE, v)); return this; }
		public Builder mouseOver(boolean v) { mouseOver = v; return this; }
		public Builder cornerBadges(boolean v) { cornerBadges = v; return this; }
		public Builder cornerOpacity(int v) { cornerOpacity = Math.max(MIN_CORNER_OPACITY, Math.min(MAX_CORNER_OPACITY, v)); return this; }
		public Builder hideHotbarInChat(boolean v) { hideHotbarInChat = v; return this; }

		public Config build() {
			return new Config(enabled, sendHello, history, unread, layout, gap, tabStyle, tint, tagBar, sendHint, colours,
					roomColours, hiddenRooms, shownRooms, hiding, autoHideSeconds, mouseOver, cornerBadges, cornerOpacity,
					hideHotbarInChat);
		}
	}

	/** standard: 14 tall, text + 10; compact: 11 tall, text + 6 (the mockups' numbers). */
	public enum Layout {
		STANDARD("standard", 14, 10), COMPACT("compact", 11, 6);

		public final String key;
		public final int height;
		public final int padding;

		Layout(String key, int height, int padding) {
			this.key = key;
			this.height = height;
			this.padding = padding;
		}
	}

	/** The tab body's black alpha: solid, translucent, or none (text only). */
	public enum TabStyle {
		SOLID("solid", 210), TRANSLUCENT("translucent", 128), TEXT_ONLY("text_only", 0);

		public final String key;
		public final int bodyAlpha;

		TabStyle(String key, int bodyAlpha) {
			this.key = key;
			this.bodyAlpha = bodyAlpha;
		}
	}

	/** How much of the open tab's colour washes the chat's line fill. */
	public enum Tint {
		OFF("off", 0.0), LIGHT("light", 0.18), MEDIUM("medium", 0.30), STRONG("strong", 0.45);

		public final String key;
		public final double fraction;

		Tint(String key, double fraction) {
			this.key = key;
			this.fraction = fraction;
		}
	}

	/** When the strip shows: only with chat open, always, fading after activity, or by a key. */
	public enum Hiding {
		CHAT_OPEN("chat_open"), ALWAYS("always"), AUTO_HIDE("auto_hide"), TOGGLE("toggle");

		public final String key;

		Hiding(String key) {
			this.key = key;
		}
	}

	/** Whether the client speaks the protocol at all: off, or no hello, is vanilla chat. */
	public boolean speaks() {
		return enabled && sendHello;
	}

	/** A room's colour: the player's for its id, else its kind's (an unknown kind is "other"). */
	public int colourOf(String roomId, String knownKind) {
		Integer c = roomColours.get(roomId);
		if (c != null) {
			return c;
		}
		Integer k = colours.get(knownKind);
		return k != null ? k : colours.getOrDefault("other", Colours.PALETTE.get("other"));
	}

	public static Config parse(String json, List<String> problems) {
		JsonObject o;
		try {
			JsonElement e = JsonParser.parseString(json);
			if (!e.isJsonObject()) {
				problems.add("not a JSON object; the defaults are used");
				return DEFAULTS;
			}
			o = e.getAsJsonObject();
		} catch (RuntimeException e) {
			problems.add("not JSON (" + e.getMessage() + "); the defaults are used");
			return DEFAULTS;
		}
		boolean enabled = bool(o, "enabled", DEFAULTS.enabled, problems);
		boolean hello = bool(o, "send_hello", DEFAULTS.sendHello, problems);
		Unread unread = DEFAULTS.unread;
		if (o.has("unread")) {
			unread = choice(o, "unread", Unread.values(), u -> u.key, DEFAULTS.unread, problems);
		} else if (o.has("badges")) {
			unread = bool(o, "badges", true, problems) ? Unread.BADGES : Unread.OFF; // 0.2.x's on or off
		}
		int history = whole(o, "history", MIN_HISTORY, MAX_HISTORY, DEFAULTS.history, problems);
		Layout layout = choice(o, "layout", Layout.values(), l -> l.key, DEFAULTS.layout, problems);
		int gap = DEFAULTS.gap;
		if (o.has("gap")) {
			int g = whole(o, "gap", 0, 2, DEFAULTS.gap, problems);
			if (g == 0 || g == 2) {
				gap = g;
			} else {
				problems.add("gap is 0 or 2; " + DEFAULTS.gap + " is used");
			}
		}
		TabStyle style = choice(o, "tab_style", TabStyle.values(), s -> s.key, DEFAULTS.tabStyle, problems);
		Tint tint = choice(o, "tint", Tint.values(), t -> t.key, DEFAULTS.tint, problems);
		boolean tagBar = bool(o, "tag_bar", DEFAULTS.tagBar, problems);
		boolean sendHint = bool(o, "send_hint", DEFAULTS.sendHint, problems);
		Map<String, Integer> colours = new TreeMap<>(DEFAULTS.colours);
		if (o.has("colours")) {
			if (o.get("colours").isJsonObject()) {
				for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("colours").entrySet()) {
					OptionalInt c = colour(e.getValue());
					if (!Colours.PALETTE.containsKey(e.getKey())) {
						problems.add("colours." + e.getKey() + " isn't a room kind; it's left out");
					} else if (c.isEmpty()) {
						problems.add("colours." + e.getKey() + " is a colour like \"#60a5fa\"; the palette's is used");
					} else {
						colours.put(e.getKey(), c.getAsInt());
					}
				}
			} else {
				problems.add("colours is an object of kind: colour; the palette is used");
			}
		}
		Map<String, Integer> roomColours = new TreeMap<>();
		if (o.has("room_colours")) {
			if (o.get("room_colours").isJsonObject()) {
				for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("room_colours").entrySet()) {
					OptionalInt c = colour(e.getValue());
					if (!Protocol.isId(e.getKey()) || c.isEmpty()) {
						problems.add("room_colours." + e.getKey() + " isn't a room id with a colour; it's left out");
					} else if (roomColours.size() >= MAX_ROOM_ENTRIES) {
						problems.add("room_colours keeps at most " + MAX_ROOM_ENTRIES + " rooms; the rest are left out");
						break;
					} else {
						roomColours.put(e.getKey(), c.getAsInt());
					}
				}
			} else {
				problems.add("room_colours is an object of room id: colour; none are used");
			}
		}
		Set<String> hidden = rooms(o, "hidden_rooms", problems);
		Set<String> shown = rooms(o, "shown_rooms", problems);
		Hiding hiding = choice(o, "hiding", Hiding.values(), h -> h.key, DEFAULTS.hiding, problems);
		int autoHide = whole(o, "auto_hide_seconds", MIN_AUTO_HIDE, MAX_AUTO_HIDE, DEFAULTS.autoHideSeconds, problems);
		boolean mouseOver = bool(o, "mouse_over", DEFAULTS.mouseOver, problems);
		boolean cornerBadges = bool(o, "corner_badges", DEFAULTS.cornerBadges, problems);
		int cornerOpacity = whole(o, "corner_opacity", MIN_CORNER_OPACITY, MAX_CORNER_OPACITY, DEFAULTS.cornerOpacity, problems);
		boolean hideHotbar = bool(o, "hide_hotbar_in_chat", DEFAULTS.hideHotbarInChat, problems);
		return new Config(enabled, hello, history, unread, layout, gap, style, tint, tagBar, sendHint, colours, roomColours,
				hidden, shown, hiding, autoHide, mouseOver, cornerBadges, cornerOpacity, hideHotbar);
	}

	private static Set<String> rooms(JsonObject o, String key, List<String> problems) {
		Set<String> out = new TreeSet<>();
		if (!o.has(key)) {
			return out;
		}
		if (!o.get(key).isJsonArray()) {
			problems.add(key + " is a list of room ids; none are used");
			return out;
		}
		for (JsonElement e : o.getAsJsonArray(key)) {
			String id = e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
			if (id == null || !Protocol.isId(id)) {
				problems.add(key + " holds room ids; " + e + " is left out");
			} else if (out.size() >= MAX_ROOM_ENTRIES) {
				problems.add(key + " keeps at most " + MAX_ROOM_ENTRIES + " rooms; the rest are left out");
				break;
			} else {
				out.add(id);
			}
		}
		return out;
	}

	private static OptionalInt colour(JsonElement e) {
		return e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? Colours.parse(e.getAsString()) : OptionalInt.empty();
	}

	private static boolean bool(JsonObject o, String key, boolean fallback, List<String> problems) {
		if (!o.has(key)) {
			return fallback;
		}
		JsonElement v = o.get(key);
		if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean()) {
			return v.getAsBoolean();
		}
		problems.add(key + " is true or false; " + fallback + " is used");
		return fallback;
	}

	private static int whole(JsonObject o, String key, int min, int max, int fallback, List<String> problems) {
		if (!o.has(key)) {
			return fallback;
		}
		JsonElement h = o.get(key);
		if (h.isJsonPrimitive() && h.getAsJsonPrimitive().isNumber() && h.getAsDouble() == Math.rint(h.getAsDouble())
				&& h.getAsDouble() >= min && h.getAsDouble() <= max) {
			return h.getAsInt();
		}
		problems.add(key + " is a whole number from " + min + " to " + max + "; " + fallback + " is used");
		return fallback;
	}

	private static <E> E choice(JsonObject o, String key, E[] values, Function<E, String> name, E fallback,
			List<String> problems) {
		if (!o.has(key)) {
			return fallback;
		}
		JsonElement v = o.get(key);
		if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
			String s = v.getAsString().toLowerCase(Locale.ROOT);
			for (E e : values) {
				if (name.apply(e).equals(s)) {
					return e;
				}
			}
		}
		List<String> names = new ArrayList<>();
		for (E e : values) {
			names.add(name.apply(e));
		}
		problems.add(key + " is one of " + String.join(", ", names) + "; " + name.apply(fallback) + " is used");
		return fallback;
	}

	/**
	 * The file's text: only the settings that differ from DEFAULTS, so a first start writes {} and a later version's new
	 * default still reaches a player who never changed that setting (a missing key reads as the default).
	 */
	public String toJson() {
		JsonObject o = new JsonObject();
		Config d = DEFAULTS;
		if (enabled != d.enabled) {
			o.addProperty("enabled", enabled);
		}
		if (sendHello != d.sendHello) {
			o.addProperty("send_hello", sendHello);
		}
		if (history != d.history) {
			o.addProperty("history", history);
		}
		if (unread != d.unread) {
			o.addProperty("unread", unread.key);
		}
		if (layout != d.layout) {
			o.addProperty("layout", layout.key);
		}
		if (gap != d.gap) {
			o.addProperty("gap", gap);
		}
		if (tabStyle != d.tabStyle) {
			o.addProperty("tab_style", tabStyle.key);
		}
		if (tint != d.tint) {
			o.addProperty("tint", tint.key);
		}
		if (tagBar != d.tagBar) {
			o.addProperty("tag_bar", tagBar);
		}
		if (sendHint != d.sendHint) {
			o.addProperty("send_hint", sendHint);
		}
		JsonObject c = new JsonObject();
		colours.forEach((k, v) -> {
			if (!v.equals(d.colours.get(k))) {
				c.addProperty(k, Colours.hex(v));
			}
		});
		if (c.size() > 0) {
			o.add("colours", c);
		}
		if (!roomColours.isEmpty()) {
			JsonObject rc = new JsonObject();
			roomColours.forEach((k, v) -> rc.addProperty(k, Colours.hex(v)));
			o.add("room_colours", rc);
		}
		if (!hiddenRooms.isEmpty()) {
			JsonArray h = new JsonArray();
			hiddenRooms.forEach(h::add);
			o.add("hidden_rooms", h);
		}
		if (!shownRooms.isEmpty()) {
			JsonArray sh = new JsonArray();
			shownRooms.forEach(sh::add);
			o.add("shown_rooms", sh);
		}
		if (hiding != d.hiding) {
			o.addProperty("hiding", hiding.key);
		}
		if (autoHideSeconds != d.autoHideSeconds) {
			o.addProperty("auto_hide_seconds", autoHideSeconds);
		}
		if (mouseOver != d.mouseOver) {
			o.addProperty("mouse_over", mouseOver);
		}
		if (cornerBadges != d.cornerBadges) {
			o.addProperty("corner_badges", cornerBadges);
		}
		if (cornerOpacity != d.cornerOpacity) {
			o.addProperty("corner_opacity", cornerOpacity);
		}
		if (hideHotbarInChat != d.hideHotbarInChat) {
			o.addProperty("hide_hotbar_in_chat", hideHotbarInChat);
		}
		return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o) + "\n";
	}

	/** Reads the file, or writes one with no settings in it ({}) when there's none. Problems go to the log, never to chat. */
	public static Config load(Path file) {
		List<String> problems = new ArrayList<>();
		Config c = DEFAULTS;
		try {
			if (Files.exists(file)) {
				c = parse(Files.readString(file, StandardCharsets.UTF_8), problems);
			} else {
				DEFAULTS.save(file);
			}
		} catch (IOException e) {
			problems.add("can't read or write " + file + " (" + e.getMessage() + "); the defaults are used");
		}
		// At most ten lines: a pasted huge map mustn't flood the log.
		problems.stream().limit(10).forEach(p -> ChatRoomsClient.LOGGER.warn("config/chatrooms.json: {}", p));
		if (problems.size() > 10) {
			ChatRoomsClient.LOGGER.warn("config/chatrooms.json: and {} more problems", problems.size() - 10);
		}
		return c;
	}

	/** Writes the file whole, through a temporary file beside it, so a crash never leaves half a file. */
	public void save(Path file) throws IOException {
		Files.createDirectories(file.getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(tmp, toJson(), StandardCharsets.UTF_8);
		try {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
