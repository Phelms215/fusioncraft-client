package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chatrooms.protocol.Protocol;
import java.util.List;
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
		s.counted(List.of("network", "events"));
		s.counted(List.of("network"));
		assertEquals(2, s.unread("network"));
		assertEquals(0, s.unread("events"), "events doesn't count unread");
		s.select("network");
		assertEquals(0, s.unread("network"), "cleared on open");
		s.counted(List.of("network"));
		assertEquals(0, s.unread("network"), "the active tab doesn't count");
		assertEquals("", s.next(1), "after the last, All");
		assertEquals("events", s.next(-1));
		assertEquals("", RoomState.badge(0));
		assertEquals("7", RoomState.badge(7));
		assertEquals("99+", RoomState.badge(100));
	}

	/** A hidden-by-default room starts collapsed, and the player can expand the strip to it. */
	@Test
	void hiddenRoomsExpandAndCollapse() {
		RoomState s = new RoomState();
		s.rooms(new Protocol.Rooms(1, List.of(new Protocol.Room("network", "Network", "network", 3),
				new Protocol.Room("staff", "Staff", "group", 2 | 4), new Protocol.Room("trade", "Trade", "group", 4)), "network"));
		assertEquals(2, s.hidden());
		assertFalse(s.select("staff"), "not on a collapsed strip");
		assertFalse(s.expand(true), "expanding changes no tab");
		assertEquals(List.of("", "network", "staff", "trade"), s.tabs());
		assertTrue(s.select("staff"));
		assertEquals("trade", s.next(1), "next goes through the expanded rooms too");
		assertTrue(s.expand(false), "collapsing on a hidden room goes to All");
		assertEquals("", s.active());
		assertEquals(List.of("", "network"), s.tabs());
		s.expand(true);
		s.select("trade");
		s.reset();
		assertFalse(s.expanded(), "a new connection starts collapsed");
		assertEquals(0, s.hidden());
	}

	/** The same-kind fallback never picks a room the collapsed strip doesn't show. */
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
		s.expand(true);
		s.select("g.hidden");
		s.rooms(new Protocol.Rooms(1, List.of(new Protocol.Room("g.hidden2", "Hidden 2", "group", 4)), ""));
		assertEquals("g.hidden2", s.active(), "expanded, a hidden room is on the strip");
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
