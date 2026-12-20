package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RecipientListTest {
	/** One build with Private open: the chip at 3,347 and the list above it, two rows of 11. */
	private static void privateBuild(RecipientList l) {
		l.begin();
		l.chip(3, 347, 60, 10);
		if (l.open()) {
			l.panel(3, 322, 80, 23, 11);
			l.row(323, "Maple");
			l.row(334, "Orrin");
		}
		l.end();
	}

	@Test
	void aRowPicksAndTheClickStopsThere() {
		RecipientList l = new RecipientList();
		privateBuild(l);
		l.toggle();
		privateBuild(l);
		assertTrue(l.open());
		assertEquals(RecipientList.Click.PICKED, l.click(10, 336));
		assertEquals("Orrin", l.picked());
		assertFalse(l.open(), "picking closes it");
	}

	@Test
	void aClickElsewhereClosesItAndGoesOn() {
		RecipientList l = new RecipientList();
		privateBuild(l);
		l.toggle();
		privateBuild(l);
		assertEquals(RecipientList.Click.NOT_MINE, l.click(400, 200));
		assertFalse(l.open());
	}

	/** Leaving Private with the list open (a tab key, a rooms message): its old place picks nobody and takes no click. */
	@Test
	void leavingPrivateClosesTheList() {
		RecipientList l = new RecipientList();
		privateBuild(l);
		l.toggle();
		privateBuild(l);
		assertTrue(l.open());
		l.begin(); // the next build has no chip: typing no longer goes to Private
		l.end();
		assertFalse(l.open());
		assertEquals(RecipientList.Click.NOT_MINE, l.click(10, 336), "not swallowed");
		assertEquals("", l.picked(), "nobody picked");
		assertFalse(l.over(10, 336), "the wheel isn't the list's either");
		l.toggle();
		assertFalse(l.open(), "and it can't open without the chip");
	}
}
