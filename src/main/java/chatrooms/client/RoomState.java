package chatrooms.client;

import chatrooms.protocol.Protocol;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The client's view of the rooms (docs/PROTOCOL.md sections 2 to 4), on the client thread. Plain Java, no Minecraft
 * classes. The active tab is "" for All. A tag waits as the pending tag until the next non-overlay system line takes it.
 */
public final class RoomState {
	private Protocol.Rooms rooms;
	private String active = "";
	private List<String> pending;
	/** Rooms the player keeps behind "more" (the settings), and server-hidden rooms the player brought onto the strip. */
	private Set<String> playerHidden = Set.of();
	private Set<String> playerShown = Set.of();

	/**
	 * A rooms message: replaces the list; if the active tab is gone, the first room of the same kind that's on the strip,
	 * else All. The fallback never picks a hidden room, which would filter chat by a tab the player didn't choose.
	 */
	public void rooms(Protocol.Rooms next) {
		String kind = rooms == null ? null : rooms.rooms().stream().filter(r -> r.id().equals(active)).map(Protocol.Room::knownKind)
				.findFirst().orElse(null);
		rooms = next;
		unread.keySet().removeIf(id -> next.rooms().stream().noneMatch(r -> r.id().equals(id)));
		if (!active.isEmpty() && !tabs().contains(active)) {
			active = kind == null ? "" : next.rooms().stream().filter(r -> r.knownKind().equals(kind) && onStrip(r)).map(Protocol.Room::id)
					.findFirst().orElse("");
		}
	}

	/** Hidden: the server's "hidden by default" unless the player brought it out, or the player's own choice. */
	private boolean hidden(Protocol.Room r) {
		return r.hiddenByDefault() && !playerShown.contains(r.id()) || playerHidden.contains(r.id());
	}

	/** On the strip: not hidden, or hidden but open (picked from "more"), so the open tab is always marked. */
	private boolean onStrip(Protocol.Room r) {
		return !hidden(r) || r.id().equals(active);
	}

	/** The player's choices from the settings: rooms kept behind "more", and server-hidden rooms shown anyway. */
	public void visibility(Set<String> hidden, Set<String> shown) {
		playerHidden = Set.copyOf(hidden);
		playerShown = Set.copyOf(shown);
	}

	public Optional<Protocol.Rooms> rooms() {
		return Optional.ofNullable(rooms);
	}

	/** A new connection (or none): no list, no tag, All. */
	public void reset() {
		rooms = null;
		active = "";
		pending = null;
		unread.clear();
	}

	/** The rooms behind "more", in list order: hidden ones that aren't open. The strip's "+N" counts them. */
	public List<Protocol.Room> more() {
		return rooms == null ? List.of() : rooms.rooms().stream().filter(r -> !onStrip(r)).toList();
	}

	public int hidden() {
		return more().size();
	}

	/**
	 * For a "+N" that opens a room instead of a list (the 1.21.1 build): the hidden room after the open tab, in the
	 * server's order, or the first, so clicking it again reaches each in turn. Empty when no room is hidden.
	 */
	public Optional<String> nextHidden() {
		if (rooms == null) {
			return Optional.empty();
		}
		List<String> ids = rooms.rooms().stream().filter(this::hidden).map(Protocol.Room::id).toList();
		if (ids.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(ids.get((ids.indexOf(active) + 1) % ids.size())); // not open: -1 + 1, the first
	}

	/**
	 * Where typing goes with this tab open, since only the open tab can be sent to: the room itself when it's sendable;
	 * All's is the network room, the server's public chat; a tab nobody types into (Events) has none.
	 */
	public Optional<String> typingRoom(String tab) {
		if (rooms == null) {
			return Optional.empty();
		}
		return rooms.rooms().stream()
				.filter(r -> r.sendable() && (tab.isEmpty() ? r.knownKind().equals("network") : r.id().equals(tab)))
				.map(Protocol.Room::id).findFirst();
	}

	/** Whether the open tab can be typed into. Without rooms, chat is vanilla and always can. */
	public boolean canType() {
		return rooms == null || typingRoom(active).isPresent();
	}

	/** A tag arrived: it waits for the next line, replacing any tag still waiting. */
	public void tag(List<String> ids) {
		pending = List.copyOf(ids);
	}

	/** The next non-overlay system line takes the pending tag, if any: null means untagged. */
	public List<String> take() {
		List<String> t = pending;
		pending = null;
		return t;
	}

	public String active() {
		return active;
	}

	/** Picks a tab: "" (All) or any listed room. A hidden one picked from "more" shows on the strip while it's open. */
	public boolean select(String id) {
		if (id.isEmpty() || rooms != null && rooms.rooms().stream().anyMatch(r -> r.id().equals(id))) {
			active = id;
			unread.remove(id);
			return true;
		}
		return false;
	}

	// ---------------------------------------------------------------- tabs and unread (PROTOCOL.md sections 2 to 4)

	private final java.util.Map<String, Integer> unread = new java.util.HashMap<>();

	/** The strip's tabs in order: All (""), then each listed room that isn't hidden, and the open one if it is. */
	public List<String> tabs() {
		List<String> out = new java.util.ArrayList<>();
		out.add("");
		if (rooms != null) {
			rooms.rooms().stream().filter(this::onStrip).map(Protocol.Room::id).forEach(out::add);
		}
		return out;
	}

	/** The tab after (+1) or before (-1) the active one, round the strip. */
	public String next(int direction) {
		List<String> tabs = tabs();
		int at = Math.max(0, tabs.indexOf(active));
		return tabs.get(Math.floorMod(at + direction, tabs.size()));
	}

	/**
	 * A tagged line arrived: one more unread in each room it names that counts unread and isn't the active tab. True when
	 * a count changed, so an open strip's badges need drawing again.
	 */
	public boolean counted(List<String> tag) {
		if (tag == null || rooms == null) {
			return false;
		}
		List<Protocol.Room> counts = rooms.rooms().stream()
				.filter(r -> r.countsUnread() && tag.contains(r.id()) && !r.id().equals(active)).toList();
		counts.forEach(r -> unread.merge(r.id(), 1, Integer::sum));
		return !counts.isEmpty();
	}

	public int unread(String id) {
		return unread.getOrDefault(id, 0);
	}

	/** A badge's text: the count, or "99+", or "" for none. */
	public static String badge(int count) {
		return count <= 0 ? "" : count > 99 ? "99+" : Integer.toString(count);
	}

	/**
	 * Whether a line shows in the active tab (section 3): All shows everything; an untagged line shows everywhere; a
	 * tagged line shows in the rooms it names that are listed (a tag naming no listed room shows in All only).
	 */
	public boolean shows(List<String> tag) {
		return active.isEmpty() || tag == null || tag.contains(active) && rooms != null && rooms.rooms().stream().anyMatch(r -> r.id().equals(active));
	}
}
