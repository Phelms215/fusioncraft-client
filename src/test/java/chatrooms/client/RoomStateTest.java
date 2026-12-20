package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chatrooms.protocol.Protocol;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** docs/PROTOCOL.md sections 2 to 4, on the client's state. */
class RoomStateTest {
	private static Protocol.Rooms list(String world) {
		return new Protocol.Rooms(1, List.of(new Protocol.Room("events", "Events", "events", 0),
				new Protocol.Room(world, "This World", "world", 2), new Protocol.Room("network", "Network", "network", 3)), "network");
	}

	@Test
	void aTagWaitsForTheNextLineAndANewerOneReplacesIt() {
		RoomState s = new RoomState();
		assertNull(s.take(), "untagged");
		s.tag(List.of("events"));
		s.tag(List.of("network"));
		assertEquals(List.of("network"), s.take());
		assertNull(s.take(), "taken once");
	}

	@Test
	void whatEachTabShows() {
		RoomState s = new RoomState();
		s.rooms(list("world.lobby"));
		assertTrue(s.shows(List.of("network")), "All shows everything");
		assertTrue(s.select("world.lobby"));
		assertTrue(s.shows(List.of("network", "world.lobby")));
		assertFalse(s.shows(List.of("network")));
		assertTrue(s.shows(null), "an untagged line shows in every tab");
		assertFalse(s.select("nowhere"));
		assertEquals("world.lobby", s.active());
	}

	@Test
	void unreadCountsAndTheStrip() {
		RoomState s = new RoomState();
		s.rooms(new Protocol.Rooms(1, List.of(new Protocol.Room("events", "Events", "events", 0),
				new Protocol.Room("network", "Network", "network", 3), new Protocol.Room("staff", "Staff", "group", 2 | 4)), "network"));
		assertEquals(List.of("", "events", "network"), s.tabs(), "All first; a hidden-by-default room starts collapsed");
		assertTrue(s.counted(List.of("network", "events")), "a count changed, so an open strip redraws its badges");
		assertTrue(s.counted(List.of("network")));
		assertEquals(2, s.unread("network"));
		assertFalse(s.counted(List.of("events")), "nothing to redraw: events doesn't count unread");
		assertEquals(0, s.unread("events"), "events doesn't count unread");
		assertFalse(s.counted(null), "an untagged line counts nowhere");
		s.select("network");
		assertEquals(0, s.unread("network"), "cleared on open");
		assertFalse(s.counted(List.of("network")), "nothing to redraw: the active tab doesn't count");
		assertEquals(0, s.unread("network"), "the active tab doesn't count");
		assertEquals("", s.next(1), "after the last, All");
		assertEquals("events", s.next(-1));
		assertEquals("", RoomState.badge(0));
		assertEquals("7", RoomState.badge(7));
		assertEquals("99+", RoomState.badge(100));
	}

	/** A hidden room waits behind "more"; picked from there it shows on the strip while open, then goes back. */
	@Test
	void hiddenRoomsWaitBehindMore() {
		RoomState s = new RoomState();
		s.rooms(new Protocol.Rooms(1, List.of(new Protocol.Room("network", "Network", "network", 3),
				new Protocol.Room("staff", "Staff", "group", 2 | 4), new Protocol.Room("trade", "Trade", "group", 4)), "network"));
		assertEquals(2, s.hidden());
		assertEquals(List.of("staff", "trade"), s.more().stream().map(Protocol.Room::id).toList());
		assertEquals(List.of("", "network"), s.tabs());
		assertTrue(s.select("staff"), "picked from more");
		assertEquals(List.of("", "network", "staff"), s.tabs(), "the open hidden room is on the strip");
		assertEquals(1, s.hidden(), "and no longer behind more");
		assertEquals("", s.next(1), "next goes round the strip");
		assertTrue(s.select("network"));
		assertEquals(List.of("", "network"), s.tabs(), "picking another tab puts it back behind more");
		assertFalse(s.select("weather"), "an unlisted room can't be picked");
		assertEquals(Optional.of("staff"), s.nextHidden(), "from a tab that isn't hidden: the first hidden room");
		assertTrue(s.select("staff"));
		assertEquals(Optional.of("trade"), s.nextHidden(), "then the next one");
		assertTrue(s.select("trade"));
		assertEquals(Optional.of("staff"), s.nextHidden(), "and round again");
		s.reset();
		assertEquals(0, s.hidden());
		assertEquals(Optional.empty(), s.nextHidden(), "no rooms, nothing to open");
	}

	/** Only the open tab can be sent to: a sendable room is its own; All's is Network; Events has none. */
	@Test
	void typingGoesToTheOpenTab() {
		RoomState s = new RoomState();
		assertTrue(s.canType(), "no rooms: vanilla chat");
		s.rooms(new Protocol.Rooms(1, List.of(new Protocol.Room("events", "Events", "events", 0),
				new Protocol.Room("world.survival", "This World", "world", 3), new Protocol.Room("network", "Network", "network", 3),
				new Protocol.Room("private", "Private", "private", 3)), "network"));
		assertEquals(Optional.of("network"), s.typingRoom(""), "All sends to Network");
		assertEquals(Optional.of("world.survival"), s.typingRoom("world.survival"));
		assertEquals(Optional.of("private"), s.typingRoom("private"));
		assertEquals(Optional.empty(), s.typingRoom("events"), "Events can't be typed into");
		assertTrue(s.canType(), "All is open");
		assertTrue(s.select("events"));
		assertFalse(s.canType(), "Events is open");
		assertTrue(s.select("private"));
		assertTrue(s.canType());
	}

	/** The player's settings: their own hidden rooms go behind more; a server-hidden one they chose to show comes out. */
	@Test
	void thePlayersChoicesComeFirst() {
		RoomState s = new RoomState();
		s.visibility(Set.of("network"), Set.of("trade"));
		s.rooms(new Protocol.Rooms(1, List.of(new Protocol.Room("network", "Network", "network", 3),
				new Protocol.Room("trade", "Trade", "group", 4)), "network"));
		assertEquals(List.of("", "trade"), s.tabs());
		assertEquals(List.of("network"), s.more().stream().map(Protocol.Room::id).toList());
	}

	/** The same-kind fallback never picks a hidden room. */
	@Test
	void theFallbackStaysOnTheStrip() {
		RoomState s = new RoomState();
		s.rooms(new Protocol.Rooms(1, List.of(new Protocol.Room("g.one", "One", "group", 2)), ""));
		s.select("g.one");
		Protocol.Rooms next = new Protocol.Rooms(1, List.of(new Protocol.Room("g.hidden", "Hidden", "group", 4),
				new Protocol.Room("g.two", "Two", "group", 2)), "");
		s.rooms(next);
		assertEquals("g.two", s.active(), "the first same-kind room on the strip, not the hidden one before it");
		s.rooms(new Protocol.Rooms(1, List.of(new Protocol.Room("g.hidden", "Hidden", "group", 4)), ""));
		assertEquals("", s.active(), "only a hidden one of the kind: All");
		s.select("g.hidden");
		s.rooms(new Protocol.Rooms(1, List.of(new Protocol.Room("g.hidden", "Hidden", "group", 4),
				new Protocol.Room("g.other", "Other", "group", 2)), ""));
		assertEquals("g.hidden", s.active(), "a hidden room the player opened stays open while it's listed");
	}

	@Test
	void aSwitchKeepsTheTabOfTheSameKind() {
		RoomState s = new RoomState();
		s.rooms(list("world.lobby"));
		s.select("world.lobby");
		s.rooms(list("world.creative"));
		assertEquals("world.creative", s.active(), "the gone tab's kind, world");
		s.rooms(new Protocol.Rooms(1, List.of(new Protocol.Room("network", "Network", "network", 3)), "network"));
		assertEquals("", s.active(), "no world room: All");
	}
}
