package chatrooms.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Who Private's typing goes to. With nobody picked, a line typed in Private is a reply to the last whisper, sent as /r;
 * with someone picked, it's sent as /msg &lt;name&gt; &lt;text&gt;. The recipient chip and its
 * online list, /to and the Next and Previous recipient keys all set it here. Recent recipients are kept newest first,
 * for those keys. Plain Java, so it's tested without the game; client thread only.
 */
public final class Recipients {
	/** How many recent recipients the keys flip through. */
	public static final int MAX_RECENT = 10;
	/**
	 * A name a whisper can go to: Minecraft's 1 to 16 letters, digits and underscores, with Floodgate's "." prefix for
	 * Bedrock players. Anything else (a space, a selector such as @a) would change what /msg does, so it's never picked.
	 */
	private static final Pattern NAME = Pattern.compile("\\.?[A-Za-z0-9_]{1,16}");

	public static boolean validName(String name) {
		return name != null && NAME.matcher(name).matches();
	}

	private final List<String> recent = new ArrayList<>();
	private String current = "";

	/** The picked recipient, or "" for a reply to the last whisper. */
	public String current() {
		return current;
	}

	/** Recent recipients, newest first. */
	public List<String> recent() {
		return List.copyOf(recent);
	}

	/**
	 * Writes to name from now on, and puts it first among the recent ones; a blank name goes back to replying. False, and
	 * nothing changes, for a name a whisper can't go to.
	 */
	public boolean pick(String name) {
		String n = name == null ? "" : name.strip();
		if (n.isEmpty()) {
			current = "";
			return true;
		}
		if (!validName(n)) {
			return false;
		}
		recent.removeIf(r -> r.equalsIgnoreCase(n));
		recent.addFirst(n);
		while (recent.size() > MAX_RECENT) {
			recent.removeLast();
		}
		current = n;
		return true;
	}

	/**
	 * The recent recipient after (+1) or before (-1) the current one, round the list; with nobody picked, the newest.
	 * Empty when there's no one recent. The keys pick what this gives.
	 */
	public Optional<String> next(int direction) {
		if (recent.isEmpty()) {
			return Optional.empty();
		}
		int at = indexOf(current);
		if (at < 0) {
			return Optional.of(recent.getFirst());
		}
		return Optional.of(recent.get(Math.floorMod(at + direction, recent.size())));
	}

	/**
	 * The command (no slash) a line typed in Private becomes: /msg to the picked recipient, or /r (a reply to the last
	 * whisper) with nobody picked, so it never depends on the server's chosen room. Empty for a command or a blank line.
	 */
	public Optional<String> command(String text) {
		if (text == null || text.isBlank() || text.startsWith("/")) {
			return Optional.empty();
		}
		return Optional.of(current.isEmpty() ? "r " + text : "msg " + current + " " + text);
	}

	/**
	 * What the chat box sends on Enter: nothing (empty) from a tab nobody types into; in Private, a line as /msg or /r
	 * (command's form, with its slash); anything else as typed.
	 */
	public static Optional<String> submitted(boolean canType, boolean toPrivate, String text, Recipients r) {
		if (!canType) {
			return Optional.empty();
		}
		return Optional.of(toPrivate ? r.command(text).map(c -> "/" + c).orElse(text) : text);
	}

	/** A new server: nobody is picked, and the recent list starts again. */
	public void reset() {
		current = "";
		recent.clear();
	}

	/**
	 * The online list's names: everyone but yourself, in name order (case aside), from the client's tab list; never a
	 * name a whisper can't go to.
	 */
	public static List<String> others(Collection<String> online, String self) {
		return online.stream().filter(n -> validName(n) && !n.equalsIgnoreCase(self)).distinct()
				.sorted((a, b) -> a.toLowerCase(Locale.ROOT).compareTo(b.toLowerCase(Locale.ROOT))).toList();
	}

	private int indexOf(String name) {
		for (int k = 0; k < recent.size(); k++) {
			if (recent.get(k).equalsIgnoreCase(name)) {
				return k;
			}
		}
		return -1;
	}
}
