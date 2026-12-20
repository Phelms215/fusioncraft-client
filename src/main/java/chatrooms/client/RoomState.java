package chatrooms.client;

import chatrooms.protocol.Protocol;
import java.util.List;
import java.util.Optional;

/**
 * The client's view of the rooms (docs/PROTOCOL.md sections 2 to 4), on the client thread. Plain Java, no Minecraft
 * classes. The active tab is "" for All. A tag waits as the pending tag until the next non-overlay system line takes it.
 */
public final class RoomState {
	private Protocol.Rooms rooms;
	private String active = "";
	private List<String> pending;
	/** Whether the strip shows the rooms hidden by default too (the player expanded it). */
	private boolean expanded;

	/**
	 * A rooms message: replaces the list; if the active tab is gone, the first room of the same kind that's on the strip,
	 * else All. A collapsed strip never picks a hidden room, which would filter chat with no tab marked.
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

	private boolean onStrip(Protocol.Room r) {
		return expanded || !r.hiddenByDefault();
	}

	public Optional<Protocol.Rooms> rooms() {
		return Optional.ofNullable(rooms);
	}

	/** A new connection (or none): no list, no tag, All, the strip collapsed. */
	public void reset() {
		rooms = null;
		active = "";
		pending = null;
		expanded = false;
		unread.clear();
	}

	/** How many listed rooms are hidden by default: the strip's expand button shows when there are any. */
	public int hidden() {
		return rooms == null ? 0 : (int) rooms.rooms().stream().filter(Protocol.Room::hiddenByDefault).count();
	}

	public boolean expanded() {
		return expanded;
	}

	/**
	 * Expands the strip to show the rooms hidden by default ("starts collapsed": the player can open them), or collapses
	 * it again; collapsing on a hidden room goes to All. True if the active tab changed.
	 */
	public boolean expand(boolean on) {
		expanded = on;
		if (!active.isEmpty() && !tabs().contains(active)) {
			active = "";
			return true;
		}
		return false;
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

	/** Picks a tab: "" (All) or a room on the strip (a hidden one only while expanded). */
	public boolean select(String id) {
		if (tabs().contains(id)) {
			active = id;
			unread.remove(id);
			return true;
		}
		return false;
	}

	// ---------------------------------------------------------------- tabs and unread (PROTOCOL.md sections 2 to 4)

	private final java.util.Map<String, Integer> unread = new java.util.HashMap<>();

	/** The strip's tabs in order: All (""), then each listed room that isn't hidden by default, or every room if expanded. */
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

	/** A tagged line arrived: one more unread in each room it names that counts unread and isn't the active tab. */
	public void counted(List<String> tag) {
		if (tag == null || rooms == null) {
			return;
		}
		rooms.rooms().stream().filter(r -> r.countsUnread() && tag.contains(r.id()) && !r.id().equals(active))
				.forEach(r -> unread.merge(r.id(), 1, Integer::sum));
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
