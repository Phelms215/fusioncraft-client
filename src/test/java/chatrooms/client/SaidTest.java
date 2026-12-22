package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import chatrooms.protocol.Protocol;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** A refused change is answered with the same settings, and that still has to redraw the clicked toggle. */
class SaidTest {
	@Test
	void theSameSettingsSaidAgainStillCount() {
		Said<Protocol.Mentions> said = new Said<>();
		assertEquals(Optional.empty(), said.get(), "nothing until the server says");
		Protocol.Mentions pingsOff = new Protocol.Mentions(false, true, true);
		said.said(pingsOff);
		int shown = said.times();
		said.said(new Protocol.Mentions(false, true, true)); // the proxy's answer to a refused "on": what it already had
		assertEquals(Optional.of(pingsOff), said.get());
		assertNotEquals(shown, said.times(), "an equal repeat is a new saying, so the screen redraws");
	}

	@Test
	void forgettingIsASayingToo() {
		Said<Protocol.Filter> said = new Said<>();
		said.said(new Protocol.Filter(true, true));
		int shown = said.times();
		said.forget(); // a server switch or a disconnect
		assertEquals(Optional.empty(), said.get());
		assertNotEquals(shown, said.times(), "the toggles grey at once");
	}
}
