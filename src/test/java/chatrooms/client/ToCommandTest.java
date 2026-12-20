package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** /to's decision: who it writes to, spelled as the tab list spells them, and what it says otherwise. */
class ToCommandTest {
	private static final List<String> ONLINE = List.of("Juniper", "wren_42", ".BedrockFern", "Me");

	private static ToCommand.Outcome to(String typed) {
		return ToCommand.resolve(typed, "Me", ONLINE);
	}

	@Test
	void someoneOnlineIsPickedAsTheTabListSpellsThem() {
		assertEquals(new ToCommand.Outcome(ToCommand.Kind.OK, "Juniper"), to("juniper"));
		assertEquals(new ToCommand.Outcome(ToCommand.Kind.OK, "wren_42"), to("WREN_42"));
		assertEquals(new ToCommand.Outcome(ToCommand.Kind.OK, ".BedrockFern"), to(".bedrockfern"), "Floodgate's dot");
		assertEquals(new ToCommand.Outcome(ToCommand.Kind.OK, "Juniper"), to("  Juniper "));
	}

	@Test
	void yourselfIsRefusedInAnyCase() {
		assertEquals(ToCommand.Kind.SELF, to("me").kind());
		assertEquals(ToCommand.Kind.SELF, to("ME").kind());
	}

	@Test
	void someoneNotOnlineIsSaidAsTyped() {
		assertEquals(new ToCommand.Outcome(ToCommand.Kind.OFFLINE, "Sage"), to("Sage"));
		assertEquals(ToCommand.Kind.OFFLINE, ToCommand.resolve("Juniper", "Me", List.of()).kind(), "nobody else online");
	}

	@Test
	void aNameAWhisperCantGoToIsNeverPicked() {
		assertEquals(ToCommand.Kind.OFFLINE, to("@a").kind());
		assertEquals(ToCommand.Kind.OFFLINE, to("Juniper2_but_too_long").kind());
		assertEquals(ToCommand.Kind.OFFLINE, to("Jun iper").kind());
	}

	@Test
	void blankIsUsage() {
		assertEquals(ToCommand.Kind.USAGE, to("").kind());
		assertEquals(ToCommand.Kind.USAGE, to("   ").kind());
		assertEquals(ToCommand.Kind.USAGE, to(null).kind());
	}
}
