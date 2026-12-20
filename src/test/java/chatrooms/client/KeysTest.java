package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** "Go to tab N" counts the strip's tabs after All: the first room is 1, and a missing tab is nothing. */
class KeysTest {
	private static final List<String> STRIP = List.of("", "events", "world.test", "network");

	@Test
	void tabOneIsTheFirstRoomAfterAll() {
		assertEquals(Optional.of("events"), Keys.goTo(STRIP, 1));
		assertEquals(Optional.of("world.test"), Keys.goTo(STRIP, 2));
		assertEquals(Optional.of("network"), Keys.goTo(STRIP, 3));
	}

	@Test
	void aTabTheStripDoesntHaveIsNothing() {
		assertEquals(Optional.empty(), Keys.goTo(STRIP, 4));
		assertEquals(Optional.empty(), Keys.goTo(STRIP, 9));
		assertEquals(Optional.empty(), Keys.goTo(List.of(""), 1), "All alone: no room 1");
		assertEquals(Optional.empty(), Keys.goTo(List.of(), 1), "no strip at all");
	}

	@Test
	void allIsNeverANumberedTab() {
		assertEquals(Optional.empty(), Keys.goTo(STRIP, 0));
		assertEquals(Optional.empty(), Keys.goTo(STRIP, -1));
	}

	@Test
	void ctrlRAndCtrlQStepTheRecipientOnlyWhileTypingToPrivate() {
		assertEquals(1, Keys.recipientStep(InputConstants.KEY_R, true, true));
		assertEquals(-1, Keys.recipientStep(InputConstants.KEY_Q, true, true));
		assertEquals(0, Keys.recipientStep(InputConstants.KEY_R, false, true), "R alone types");
		assertEquals(0, Keys.recipientStep(InputConstants.KEY_R, true, false), "not in Private");
		assertEquals(0, Keys.recipientStep(InputConstants.KEY_T, true, true), "another key");
	}
}
