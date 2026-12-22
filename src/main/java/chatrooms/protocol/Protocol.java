package chatrooms.protocol;

import java.io.ByteArrayOutputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The chat rooms protocol, version 1 (docs/PROTOCOL.md): its four messages, their byte layouts and every rule a field
 * has. Plain Java with no Minecraft classes. Decoding never throws: a payload that breaks a
 * rule, or is over its channel's limit, is empty (ignored whole). Encoding refuses what decoding would refuse.
 */
public final class Protocol {
	private Protocol() {
	}

	public static final int VERSION = 1;
	public static final String HELLO = "chatrooms:hello";
	public static final String ROOMS = "chatrooms:rooms";
	public static final String SELECT = "chatrooms:select";
	public static final String TAG = "chatrooms:tag";
	/** The server's chat filter for this player (section 2): server to client only, no version bump. */
	public static final String FILTER = "chatrooms:filter";
	/** The server's mention settings for this player (section 2): server to client only, no version bump. */
	public static final String MENTIONS = "chatrooms:mentions";

	public static final int HELLO_LIMIT = 32;
	public static final int ROOMS_LIMIT = 4096;
	public static final int SELECT_LIMIT = 64;
	public static final int TAG_LIMIT = 256;
	public static final int FILTER_LIMIT = 16;
	public static final int MENTIONS_LIMIT = 16;
	public static final int MAX_ROOMS = 16;
	public static final int MAX_TAG_ROOMS = 4;
	public static final int MAX_ID_BYTES = 48;
	public static final int MAX_LABEL_CHARS = 24;
	public static final int MAX_LABEL_BYTES = 96;
	public static final int MAX_KIND_BYTES = 16;
	public static final int MAX_VERSION = 255;

	public static final int SENDABLE = 1;
	public static final int COUNTS_UNREAD = 2;
	public static final int HIDDEN_BY_DEFAULT = 4;

	private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9._-]{0,47}");
	private static final Set<String> KINDS = Set.of("events", "world", "near", "network", "private", "party", "group");

	public record Hello(int min, int max) {
	}

	/** filter's flag byte: the filter is off for this player; they may turn it off (false for a child account). */
	public static final int FILTER_OFF = 1;
	public static final int FILTER_MAY_CHANGE = 2;

	/**
	 * The chat filter as the server has it for this player. A stored "off" on an account that can't change it counts as
	 * on, as the server treats it, so {@code on} is what the player actually gets.
	 */
	public record Filter(boolean on, boolean mayChange) {
	}

	/** filter's body: one flag byte; unknown bits and any bytes after it are ignored; empty or over 16 bytes, ignored whole. */
	public static Optional<Filter> decodeFilter(byte[] body) {
		if (body.length < 1 || body.length > FILTER_LIMIT) {
			return Optional.empty();
		}
		int flags = body[0] & 0xff;
		boolean mayChange = (flags & FILTER_MAY_CHANGE) != 0;
		return Optional.of(new Filter(!((flags & FILTER_OFF) != 0 && mayChange), mayChange));
	}

	/**
	 * mentions' flag byte: Discord pings are on; the in-game highlight is on; they may change these (false for a camera or
	 * child account, whose settings are the member's).
	 */
	public static final int MENTIONS_DISCORD_PINGS = 1;
	public static final int MENTIONS_GAME_HIGHLIGHT = 2;
	public static final int MENTIONS_MAY_CHANGE = 4;

	/**
	 * The mention settings as the server has them for this player: whether "@TheirName" in game chat pings their Discord,
	 * and whether a mention highlights their name in game, with a sound.
	 */
	public record Mentions(boolean discordPings, boolean gameHighlight, boolean mayChange) {
	}

	/** mentions' body: one flag byte; unknown bits and any bytes after it are ignored; empty or over 16 bytes, ignored whole. */
	public static Optional<Mentions> decodeMentions(byte[] body) {
		if (body.length < 1 || body.length > MENTIONS_LIMIT) {
			return Optional.empty();
		}
		int flags = body[0] & 0xff;
		return Optional.of(new Mentions((flags & MENTIONS_DISCORD_PINGS) != 0, (flags & MENTIONS_GAME_HIGHLIGHT) != 0,
				(flags & MENTIONS_MAY_CHANGE) != 0));
	}

	/** The hello this client sends: it speaks version 1 only. */
	public static final Hello CLIENT_HELLO = new Hello(VERSION, VERSION);

	/** One room. {@code kind} is as sent; {@link #knownKind} reads an unknown one as "other". */
	public record Room(String id, String label, String kind, int flags) {
		public boolean sendable() {
			return (flags & SENDABLE) != 0;
		}

		public boolean countsUnread() {
			return (flags & COUNTS_UNREAD) != 0;
		}

		public boolean hiddenByDefault() {
			return (flags & HIDDEN_BY_DEFAULT) != 0;
		}

		public String knownKind() {
			return KINDS.contains(kind) ? kind : "other";
		}
	}

	/** {@code sendRoom} is a listed sendable id, or "" when typing isn't routed by rooms. */
	public record Rooms(int version, List<Room> rooms, String sendRoom) {
		public Rooms {
			rooms = List.copyOf(rooms);
		}
	}

	public record Tag(List<String> rooms) {
		public Tag {
			rooms = List.copyOf(rooms);
		}
	}

	// ---------------------------------------------------------------- field rules

	public static boolean isId(String id) {
		return id != null && ID.matcher(id).matches();
	}

	public static boolean isLabel(String label) {
		if (label == null) {
			return false;
		}
		int chars = label.codePointCount(0, label.length());
		return chars >= 1 && chars <= MAX_LABEL_CHARS && utf8(label).length <= MAX_LABEL_BYTES;
	}

	public static boolean isKind(String kind) {
		return kind != null && utf8(kind).length <= MAX_KIND_BYTES;
	}

	/** The label as a client shows it, never formatted: each § with the character after it (a format code), and control characters, taken out. */
	public static String displayLabel(String label) {
		StringBuilder out = new StringBuilder();
		int[] cps = label.codePoints().toArray();
		for (int i = 0; i < cps.length; i++) {
			if (cps[i] == '§') {
				i++;
			} else if (!Character.isISOControl(cps[i])) {
				out.appendCodePoint(cps[i]);
			}
		}
		return out.toString();
	}

	// ---------------------------------------------------------------- decoding

	public static Optional<Hello> decodeHello(byte[] body) {
		if (body.length > HELLO_LIMIT) {
			return Optional.empty();
		}
		Reader in = new Reader(body);
		Integer min = in.varInt(MAX_VERSION);
		Integer max = in.varInt(MAX_VERSION);
		if (min == null || max == null || min < 1 || min > max) {
			return Optional.empty();
		}
		return Optional.of(new Hello(min, max));
	}

	public static Optional<Rooms> decodeRooms(byte[] body) {
		if (body.length > ROOMS_LIMIT) {
			return Optional.empty();
		}
		Reader in = new Reader(body);
		Integer version = in.varInt(MAX_VERSION);
		Integer n = in.varInt(MAX_ROOMS);
		if (version == null || version < 1 || n == null) {
			return Optional.empty();
		}
		List<Room> rooms = new ArrayList<>(n);
		Set<String> ids = new HashSet<>();
		for (int i = 0; i < n; i++) {
			String id = in.string(MAX_ID_BYTES);
			String label = in.string(MAX_LABEL_BYTES);
			String kind = in.string(MAX_KIND_BYTES);
			Integer flags = in.unsignedByte();
			if (!isId(id) || !isLabel(label) || !isKind(kind) || flags == null || !ids.add(id)) {
				return Optional.empty();
			}
			rooms.add(new Room(id, label, kind, flags));
		}
		String send = in.string(MAX_ID_BYTES);
		if (send == null || !send.isEmpty() && rooms.stream().noneMatch(r -> r.id().equals(send) && r.sendable())) {
			return Optional.empty();
		}
		return Optional.of(new Rooms(version, rooms, send));
	}

	/**
	 * A rooms message the client accepts: decodable, and its version one the client offered in its hello. A version from
	 * outside that range is the server's error, and makes the payload invalid (section 2, Version).
	 */
	public static Optional<Rooms> acceptRooms(byte[] body, Hello sent) {
		return decodeRooms(body).filter(r -> r.version() >= sent.min() && r.version() <= sent.max());
	}

	public static Optional<String> decodeSelect(byte[] body) {
		if (body.length > SELECT_LIMIT) {
			return Optional.empty();
		}
		String id = new Reader(body).string(MAX_ID_BYTES);
		return isId(id) ? Optional.of(id) : Optional.empty();
	}

	public static Optional<Tag> decodeTag(byte[] body) {
		if (body.length > TAG_LIMIT) {
			return Optional.empty();
		}
		Reader in = new Reader(body);
		Integer n = in.varInt(MAX_TAG_ROOMS);
		if (n == null || n < 1) {
			return Optional.empty();
		}
		List<String> rooms = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			String id = in.string(MAX_ID_BYTES);
			if (!isId(id)) {
				return Optional.empty();
			}
			rooms.add(id);
		}
		return Optional.of(new Tag(rooms));
	}

	// ---------------------------------------------------------------- encoding

	public static byte[] encodeHello(Hello h) {
		if (h.min() < 1 || h.min() > h.max() || h.max() > MAX_VERSION) {
			throw new IllegalArgumentException("hello " + h);
		}
		Writer out = new Writer();
		out.varInt(h.min());
		out.varInt(h.max());
		return out.bytes(HELLO_LIMIT);
	}

	public static byte[] encodeRooms(Rooms r) {
		Writer out = new Writer();
		out.varInt(r.version());
		out.varInt(r.rooms().size());
		for (Room room : r.rooms()) {
			out.string(room.id());
			out.string(room.label());
			out.string(room.kind());
			out.unsignedByte(room.flags());
		}
		out.string(r.sendRoom());
		byte[] body = out.bytes(ROOMS_LIMIT);
		if (decodeRooms(body).isEmpty()) {
			throw new IllegalArgumentException("rooms breaks a rule: " + r);
		}
		return body;
	}

	public static byte[] encodeSelect(String id) {
		if (!isId(id)) {
			throw new IllegalArgumentException("select id " + id);
		}
		Writer out = new Writer();
		out.string(id);
		return out.bytes(SELECT_LIMIT);
	}

	public static byte[] encodeTag(Tag t) {
		if (t.rooms().isEmpty() || t.rooms().size() > MAX_TAG_ROOMS || !t.rooms().stream().allMatch(Protocol::isId)) {
			throw new IllegalArgumentException("tag " + t);
		}
		Writer out = new Writer();
		out.varInt(t.rooms().size());
		t.rooms().forEach(out::string);
		return out.bytes(TAG_LIMIT);
	}

	// ---------------------------------------------------------------- Minecraft's VarInt and String

	private static byte[] utf8(String s) {
		return s.getBytes(StandardCharsets.UTF_8);
	}

	/** Reads fields; each returns null when the body ends early or a value breaks its limit. Trailing bytes are ignored. */
	private static final class Reader {
		private final byte[] body;
		private int at;
		private boolean bad;

		Reader(byte[] body) {
			this.body = body;
		}

		Integer varInt(int max) {
			if (bad) {
				return null;
			}
			long value = 0;
			for (int i = 0; i < 5; i++) {
				if (at >= body.length) {
					bad = true;
					return null;
				}
				int b = body[at++] & 0xff;
				value |= (long) (b & 0x7f) << (7 * i);
				if ((b & 0x80) == 0) {
					if (value > max) {
						bad = true;
						return null;
					}
					return (int) value;
				}
			}
			bad = true;
			return null;
		}

		String string(int maxBytes) {
			Integer length = varInt(maxBytes);
			if (length == null || at + length > body.length) {
				bad = true;
				return null;
			}
			try {
				String s = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
						.onUnmappableCharacter(CodingErrorAction.REPORT)
						.decode(java.nio.ByteBuffer.wrap(body, at, length)).toString();
				at += length;
				return s;
			} catch (CharacterCodingException e) {
				bad = true;
				return null;
			}
		}

		Integer unsignedByte() {
			if (bad || at >= body.length) {
				bad = true;
				return null;
			}
			return body[at++] & 0xff;
		}
	}

	private static final class Writer {
		private final ByteArrayOutputStream out = new ByteArrayOutputStream();

		void varInt(int value) {
			int v = value;
			while ((v & ~0x7f) != 0) {
				out.write((v & 0x7f) | 0x80);
				v >>>= 7;
			}
			out.write(v);
		}

		void string(String s) {
			byte[] b = utf8(s);
			varInt(b.length);
			out.write(b, 0, b.length);
		}

		void unsignedByte(int b) {
			if (b < 0 || b > 255) {
				throw new IllegalArgumentException("byte " + b);
			}
			out.write(b);
		}

		byte[] bytes(int limit) {
			byte[] b = out.toByteArray();
			if (b.length > limit) {
				throw new IllegalArgumentException(b.length + " bytes is over the limit of " + limit);
			}
			return b;
		}
	}
}
