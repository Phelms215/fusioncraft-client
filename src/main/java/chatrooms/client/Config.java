package chatrooms.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * config/chatrooms.json (design section 3): on or off, whether to send hello, how many messages the chat keeps, and the
 * unread badges. No chat text is ever saved. A missing file is written with the defaults; a bad value keeps its default
 * and is reported.
 */
public record Config(boolean enabled, boolean sendHello, int history, boolean badges) {
	public static final Config DEFAULTS = new Config(true, true, 400, true);
	public static final int MIN_HISTORY = 100;
	public static final int MAX_HISTORY = 1000;

	/** Whether the client speaks the protocol at all: off, or no hello, is vanilla chat. */
	public boolean speaks() {
		return enabled && sendHello;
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
		boolean enabled = bool(o, "enabled", DEFAULTS.enabled(), problems);
		boolean hello = bool(o, "send_hello", DEFAULTS.sendHello(), problems);
		boolean badges = bool(o, "badges", DEFAULTS.badges(), problems);
		int history = DEFAULTS.history();
		if (o.has("history")) {
			JsonElement h = o.get("history");
			if (h.isJsonPrimitive() && h.getAsJsonPrimitive().isNumber() && h.getAsDouble() == Math.rint(h.getAsDouble())
					&& h.getAsDouble() >= MIN_HISTORY && h.getAsDouble() <= MAX_HISTORY) {
				history = h.getAsInt();
			} else {
				problems.add("history is a whole number from " + MIN_HISTORY + " to " + MAX_HISTORY + "; " + DEFAULTS.history() + " is used");
			}
		}
		return new Config(enabled, hello, history, badges);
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

	public String toJson() {
		return "{\n  \"enabled\": " + enabled + ",\n  \"send_hello\": " + sendHello + ",\n  \"history\": " + history
				+ ",\n  \"badges\": " + badges + "\n}\n";
	}

	/** Reads the file, or writes the defaults when there's none. Problems go to the log, never to chat. */
	public static Config load(Path file) {
		List<String> problems = new ArrayList<>();
		Config c = DEFAULTS;
		try {
			if (Files.exists(file)) {
				c = parse(Files.readString(file, StandardCharsets.UTF_8), problems);
			} else {
				Files.createDirectories(file.getParent());
				Files.writeString(file, DEFAULTS.toJson(), StandardCharsets.UTF_8);
			}
		} catch (IOException e) {
			problems.add("can't read or write " + file + " (" + e.getMessage() + "); the defaults are used");
		}
		problems.forEach(p -> ChatRoomsClient.LOGGER.warn("config/chatrooms.json: {}", p));
		return c;
	}
}
