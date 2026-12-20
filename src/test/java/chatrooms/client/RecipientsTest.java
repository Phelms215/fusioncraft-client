package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RecipientsTest {
	@Test
	void nobodyPickedIsAReply() {
		Recipients r = new Recipients();
		assertEquals("", r.current());
		assertEquals(Optional.of("r hi"), r.command("hi"), "a reply, sent as /r whatever room the server has");
		assertEquals(Optional.empty(), r.next(1), "nobody recent");
	}

	@Test
	void aPickedRecipientGetsMsg() {
		Recipients r = new Recipients();
		r.pick("Maple");
		assertEquals(Optional.of("msg Maple see you at the bridge"), r.command("see you at the bridge"));
		assertEquals(Optional.empty(), r.command("/server survival"), "a command stays a command");
		assertEquals(Optional.empty(), r.command("  "), "nothing to send");
		r.pick(" ");
		assertEquals("", r.current(), "a blank pick goes back to replying");
		assertEquals(List.of("Maple"), r.recent(), "and keeps the recent list");
	}

	@Test
	void theKeysFlipThroughRecentNewestFirst() {
		Recipients r = new Recipients();
		r.pick("Maple");
		r.pick("Orrin");
		r.pick("Juniper");
		assertEquals(List.of("Juniper", "Orrin", "Maple"), r.recent());
		assertEquals(Optional.of("Orrin"), r.next(1));
		assertEquals(Optional.of("Maple"), r.next(-1), "round the list");
		r.pick("orrin");
		assertEquals(List.of("orrin", "Juniper", "Maple"), r.recent(), "picked again: first, once, case aside");
		r.pick("");
		assertEquals(Optional.of("orrin"), r.next(1), "from a reply, the newest");
		for (int k = 0; k < 15; k++) {
			r.pick("P" + k);
		}
		assertEquals(Recipients.MAX_RECENT, r.recent().size());
		r.reset();
		assertEquals(List.of(), r.recent());
		assertEquals("", r.current());
	}

	@Test
	void onlyANameAWhisperCanGoToIsPicked() {
		Recipients r = new Recipients();
		assertFalse(r.pick("Bob x"), "a space would make the rest the message");
		assertFalse(r.pick("@a"), "a selector");
		assertFalse(r.pick("ThisNameIsWayTooLong"), "over 16");
		assertEquals("", r.current(), "nothing changed");
		assertTrue(r.pick(".BedrockSteve"), "Floodgate's prefix");
		assertEquals(Optional.of("msg .BedrockSteve hi"), r.command("hi"));
		assertEquals(List.of("Maple"), Recipients.others(List.of("Maple", "Bob x", "@a", "Wren"), "Wren"));
	}

	/** Only the chat box's own Enter is shaped: a link's or a sign's command never comes here (no send hook). */
	@Test
	void whatTheChatBoxSends() {
		Recipients r = new Recipients();
		assertEquals(Optional.empty(), Recipients.submitted(false, false, "hi", r), "Events: nothing");
		assertEquals(Optional.empty(), Recipients.submitted(false, false, "/home", r), "not even a command typed before");
		assertEquals(Optional.of("hi"), Recipients.submitted(true, false, "hi", r), "another tab: as typed");
		assertEquals(Optional.of("/r hi"), Recipients.submitted(true, true, "hi", r), "Private, nobody picked: a reply");
		r.pick("Maple");
		assertEquals(Optional.of("/msg Maple hi"), Recipients.submitted(true, true, "hi", r));
		assertEquals(Optional.of("/server survival"), Recipients.submitted(true, true, "/server survival", r), "a command as typed");
	}

	@Test
	void theOnlineListLeavesYouOut() {
		assertEquals(List.of("juniper", "Maple", "Orrin"), Recipients.others(List.of("Orrin", "Wren", "juniper", "Maple", "wren"), "Wren"));
	}
}
