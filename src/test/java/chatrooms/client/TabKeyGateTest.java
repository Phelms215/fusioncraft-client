package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The character a tab key's press types is kept out of the chat input, and nothing else is. */
class TabKeyGateTest {
	@Test
	void aTabKeysCharacterIsSwallowedOnce() {
		TabKeyGate gate = new TabKeyGate();
		gate.keyPressed(true);
		assertFalse(gate.allowChar(), "the ']' a tab key types");
		assertTrue(gate.allowChar(), "only that one");
	}

	@Test
	void holdingATabKeySwallowsEachRepeat() {
		TabKeyGate gate = new TabKeyGate();
		for (int i = 0; i < 3; i++) {
			gate.keyPressed(true);
			assertFalse(gate.allowChar(), "repeat " + i);
		}
		gate.reset();
		assertTrue(gate.allowChar());
	}

	@Test
	void otherKeysTypeAsBefore() {
		TabKeyGate gate = new TabKeyGate();
		gate.keyPressed(false);
		assertTrue(gate.allowChar());
		assertTrue(new TabKeyGate().allowChar(), "a character with no press seen");
	}

	@Test
	void aTabKeyWithNoCharacterSwallowsNothingLater() {
		TabKeyGate gate = new TabKeyGate();
		gate.keyPressed(true); // F6 bound: no character follows
		gate.reset(); // its release
		gate.keyPressed(false); // the player types "a"
		assertTrue(gate.allowChar(), "the 'a' arrives");
	}

	@Test
	void theOpenScreensReinitDuringThePressKeepsTheSwallow() {
		TabKeyGate gate = new TabKeyGate();
		Object chat = new Object();
		gate.screenInit(chat);
		gate.keyPressed(true);
		gate.screenInit(chat); // pick() resizes the open chat screen within the same key press
		assertFalse(gate.allowChar(), "the resize mustn't let the ']' through");
	}

	@Test
	void aNewChatScreenStartsClear() {
		TabKeyGate gate = new TabKeyGate();
		gate.screenInit(new Object());
		gate.keyPressed(true); // F6, then chat closed and opened again
		gate.screenInit(new Object());
		assertTrue(gate.allowChar());
	}

	@Test
	void aNewPressEndsAnUnusedSwallow() {
		TabKeyGate gate = new TabKeyGate();
		gate.keyPressed(true); // F6, still held
		gate.keyPressed(false); // "a" pressed meanwhile
		assertTrue(gate.allowChar());
	}
}
