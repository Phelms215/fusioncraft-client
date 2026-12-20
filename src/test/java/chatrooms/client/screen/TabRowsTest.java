package chatrooms.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chatrooms.client.Colours;
import chatrooms.client.Config;
import chatrooms.protocol.Protocol;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The Tabs section's rows: which there are, and what a colour, Reset or a tick changes in the settings. */
class TabRowsTest {
	private static final Protocol.Room NETWORK = new Protocol.Room("network", "Network", "network", Protocol.SENDABLE);
	private static final Protocol.Room NEAR = new Protocol.Room("near", "Near You", "near", Protocol.HIDDEN_BY_DEFAULT);
	private static final Protocol.Rooms ROOMS = new Protocol.Rooms(1, List.of(NETWORK, NEAR), "network");

	private static TabRows.Target row(List<TabRows.Target> rows, String id) {
		return rows.stream().filter(t -> t.id().equals(id)).findFirst().orElseThrow();
	}

	@Test
	void connectedTheRowsAreAllThenTheServersRoomsInOrder() {
		List<TabRows.Target> rows = TabRows.targets(Optional.of(ROOMS));
		assertEquals(List.of("", "network", "near"), rows.stream().map(TabRows.Target::id).toList());
		assertTrue(row(rows, "network").room());
		assertTrue(row(rows, "near").serverHidden());
		assertFalse(rows.get(0).room(), "All is no room");
	}

	@Test
	void notConnectedTheRowsAreAllThenOneSampleOfEachKind() {
		List<TabRows.Target> rows = TabRows.targets(Optional.empty());
		assertEquals(1 + TabRows.SAMPLES.size(), rows.size());
		assertEquals(List.of("all", "events", "world", "near", "network", "private", "party", "group"),
				rows.stream().map(TabRows.Target::kind).toList());
		assertTrue(rows.stream().noneMatch(TabRows.Target::room));
		assertEquals(rows, TabRows.targets(Optional.of(new Protocol.Rooms(1, List.of(), ""))), "an empty list is no rooms");
	}

	@Test
	void aRoomsColourIsItsOwnAndResetDropsItBackToItsKinds() {
		TabRows.Target network = row(TabRows.targets(Optional.of(ROOMS)), "network");
		Config c = Config.DEFAULTS;
		assertEquals(Colours.PALETTE.get("network"), TabRows.colourOf(c, network));
		assertFalse(TabRows.custom(c, network));
		Config red = TabRows.withColour(c, network, 0xf87171);
		assertEquals(0xf87171, TabRows.colourOf(red, network));
		assertEquals(Map.of("network", 0xf87171), red.roomColours());
		assertEquals(c.colours(), red.colours(), "the kind's colour is untouched");
		assertTrue(TabRows.custom(red, network));
		Config back = TabRows.withColour(red, network, null);
		assertEquals(Map.of(), back.roomColours());
		assertFalse(TabRows.custom(back, network));
	}

	@Test
	void notConnectedAColourIsTheKindsAndResetIsThePalettes() {
		TabRows.Target events = row(TabRows.targets(Optional.empty()), "events");
		Config gold = TabRows.withColour(Config.DEFAULTS, events, 0xfacc15);
		assertEquals(0xfacc15, gold.colours().get("events"));
		assertEquals(Map.of(), gold.roomColours());
		assertTrue(TabRows.custom(gold, events));
		Config back = TabRows.withColour(gold, events, null);
		assertEquals(Colours.PALETTE.get("events"), back.colours().get("events"));
		assertFalse(TabRows.custom(back, events));
	}

	@Test
	void allsColourIsItsOwnEntryInEitherCase() {
		for (Optional<Protocol.Rooms> rooms : List.of(Optional.of(ROOMS), Optional.<Protocol.Rooms>empty())) {
			TabRows.Target all = TabRows.targets(rooms).get(0);
			Config white = TabRows.withColour(Config.DEFAULTS, all, 0xffffff);
			assertEquals(0xffffff, white.colours().get("all"));
			assertEquals(0xffffff, TabRows.colourOf(white, all));
			assertTrue(TabRows.custom(white, all));
			assertEquals(Map.of(), white.roomColours());
		}
	}

	@Test
	void choosingThePalettesOwnColourIsNotCustomForAKind() {
		TabRows.Target events = row(TabRows.targets(Optional.empty()), "events");
		assertFalse(TabRows.custom(TabRows.withColour(Config.DEFAULTS, events, Colours.PALETTE.get("events")), events));
	}

	@Test
	void tickingARoomOffHidesItAndOnBringsItBack() {
		TabRows.Target network = row(TabRows.targets(Optional.of(ROOMS)), "network");
		assertTrue(TabRows.shown(Config.DEFAULTS, network));
		Config off = TabRows.withShown(Config.DEFAULTS, network, false);
		assertEquals(Set.of("network"), off.hiddenRooms());
		assertFalse(TabRows.shown(off, network));
		Config on = TabRows.withShown(off, network, true);
		assertEquals(Set.of(), on.hiddenRooms());
		assertEquals(Set.of(), on.shownRooms(), "a room the server shows needs no entry to show");
		assertTrue(TabRows.shown(on, network));
	}

	@Test
	void aServerHiddenRoomStartsOffAndTickingItOnShowsIt() {
		TabRows.Target near = row(TabRows.targets(Optional.of(ROOMS)), "near");
		assertFalse(TabRows.shown(Config.DEFAULTS, near));
		Config on = TabRows.withShown(Config.DEFAULTS, near, true);
		assertEquals(Set.of("near"), on.shownRooms());
		assertTrue(TabRows.shown(on, near));
		Config off = TabRows.withShown(on, near, false);
		assertEquals(Set.of(), off.shownRooms());
		assertEquals(Set.of("near"), off.hiddenRooms());
		assertFalse(TabRows.shown(off, near));
	}

	@Test
	void allAndTheSamplesHaveNoTickToChange() {
		Config c = Config.DEFAULTS;
		for (TabRows.Target t : TabRows.targets(Optional.empty())) {
			assertSame(c, TabRows.withShown(c, t, !TabRows.shown(c, t)), t.label());
		}
		assertTrue(TabRows.shown(c, TabRows.targets(Optional.of(ROOMS)).get(0)), "All always shows");
		assertFalse(TabRows.shown(c, row(TabRows.targets(Optional.empty()), "near")), "a sample of a hidden kind shows off");
	}

	@Test
	void slidersStepAndReachBothEnds() {
		assertEquals(3, TabRows.step(0.0, 3, 30, 1));
		assertEquals(30, TabRows.step(1.0, 3, 30, 1));
		assertEquals(8, TabRows.step(TabRows.position(8, 3, 30), 3, 30, 1), "a value comes back as itself");
		assertEquals(20, TabRows.step(0.0, 20, 100, 5));
		assertEquals(100, TabRows.step(1.0, 20, 100, 5));
		assertEquals(60, TabRows.step(0.5, 20, 100, 5));
		assertEquals(60, TabRows.step(0.51, 20, 100, 5), "between steps rounds to the nearer");
		assertEquals(65, TabRows.step(0.54, 20, 100, 5));
		assertEquals(0.0, TabRows.position(3, 3, 30));
		assertEquals(1.0, TabRows.position(30, 3, 30));
		assertEquals(1.0, TabRows.position(99, 3, 30), "out of range is held at the end");
	}
}
