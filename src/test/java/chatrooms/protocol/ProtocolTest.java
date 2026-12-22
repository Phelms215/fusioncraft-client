package chatrooms.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chatrooms.protocol.Protocol.Hello;
import chatrooms.protocol.Protocol.Room;
import chatrooms.protocol.Protocol.Rooms;
import chatrooms.protocol.Protocol.Tag;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

/** docs/PROTOCOL.md, section 8's vectors and invalid cases, both ways. */
class ProtocolTest {
	private static byte[] hex(String s) {
		return HexFormat.of().parseHex(s.replace(" ", ""));
	}

	private static final List<Room> THREE = List.of(
			new Room("events", "Events", "events", 0),
			new Room("world.lobby", "This World", "world", 2),
			new Room("network", "Network", "network", 3));

	@Test
	void theSpecsVectorsBothWays() {
		assertArrayEquals(hex("01 01"), Protocol.encodeHello(new Hello(1, 1)));
		assertArrayEquals(hex("01 c8 01"), Protocol.encodeHello(new Hello(1, 200)));
		assertEquals(new Hello(1, 200), Protocol.decodeHello(hex("01 c8 01")).orElseThrow());
		byte[] rooms = hex("01 03 06 65 76 65 6e 74 73 06 45 76 65 6e 74 73 06 65 76 65 6e 74 73 00 0b 77 6f 72 6c 64 2e 6c 6f 62 62 79"
				+ " 0a 54 68 69 73 20 57 6f 72 6c 64 05 77 6f 72 6c 64 02 07 6e 65 74 77 6f 72 6b 07 4e 65 74 77 6f 72 6b 07 6e 65 74 77 6f 72 6b"
				+ " 03 07 6e 65 74 77 6f 72 6b");
		assertEquals(87, rooms.length);
		assertArrayEquals(rooms, Protocol.encodeRooms(new Rooms(1, THREE, "network")));
		assertEquals(new Rooms(1, THREE, "network"), Protocol.decodeRooms(rooms).orElseThrow());
		assertArrayEquals(hex("07 6e 65 74 77 6f 72 6b"), Protocol.encodeSelect("network"));
		assertEquals("network", Protocol.decodeSelect(hex("07 6e 65 74 77 6f 72 6b")).orElseThrow());
		byte[] tag = hex("02 07 6e 65 74 77 6f 72 6b 0b 77 6f 72 6c 64 2e 6c 6f 62 62 79");
		assertArrayEquals(tag, Protocol.encodeTag(new Tag(List.of("network", "world.lobby"))));
		assertEquals(List.of("network", "world.lobby"), Protocol.decodeTag(tag).orElseThrow().rooms());
		assertEquals(new Rooms(1, List.of(), ""), Protocol.decodeRooms(hex("01 00 00")).orElseThrow());
	}

	/** A rooms message whose version the client didn't offer is invalid. */
	@Test
	void roomsInAVersionTheClientDidntOfferAreRefused() {
		assertEquals(new Hello(1, 1), Protocol.CLIENT_HELLO);
		assertEquals(new Rooms(1, List.of(), ""), Protocol.acceptRooms(hex("01 00 00"), Protocol.CLIENT_HELLO).orElseThrow());
		assertTrue(Protocol.acceptRooms(hex("02 00 00"), Protocol.CLIENT_HELLO).isEmpty(), "version 2 from a 1..1 hello");
		assertTrue(Protocol.decodeRooms(hex("02 00 00")).isPresent(), "decodable all the same");
		assertEquals(2, Protocol.acceptRooms(hex("02 00 00"), new Hello(1, 3)).orElseThrow().version());
		assertTrue(Protocol.acceptRooms(hex("01 00 00"), new Hello(2, 3)).isEmpty(), "below the range");
		assertTrue(Protocol.acceptRooms(hex("01 01"), Protocol.CLIENT_HELLO).isEmpty(), "undecodable");
	}

	@Test
	void trailingBytesAreIgnored() {
		assertEquals(new Hello(1, 1), Protocol.decodeHello(hex("01 01 ff ff")).orElseThrow());
		assertEquals(List.of("network"), Protocol.decodeTag(hex("01 07 6e 65 74 77 6f 72 6b 09")).orElseThrow().rooms());
	}

	private static byte[] rooms(List<Room> list, String send) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(1);
		out.write(list.size());
		for (Room r : list) {
			str(out, r.id());
			str(out, r.label());
			str(out, r.kind());
			out.write(r.flags());
		}
		str(out, send);
		return out.toByteArray();
	}

	private static void str(ByteArrayOutputStream out, String s) {
		byte[] b = s.getBytes(StandardCharsets.UTF_8);
		out.write(b.length);
		out.write(b, 0, b.length);
	}

	@Test
	void theSpecsInvalidCasesAreIgnoredWhole() {
		assertTrue(Protocol.decodeTag(hex("00")).isEmpty(), "a tag with n = 0");
		byte[] five = hex("05 01 61 01 62 01 63 01 64 01 65");
		assertTrue(Protocol.decodeTag(five).isEmpty(), "a tag with n = 5");
		List<Room> seventeen = new ArrayList<>();
		for (int i = 0; i < 17; i++) {
			seventeen.add(new Room("r" + i, "R" + i, "other", 0));
		}
		assertTrue(Protocol.decodeRooms(rooms(seventeen, "")).isEmpty(), "17 rooms");
		assertTrue(Protocol.decodeRooms(rooms(List.of(THREE.get(0), THREE.get(0)), "")).isEmpty(), "a repeated id");
		assertTrue(Protocol.decodeRooms(rooms(List.of(new Room("Events", "E", "events", 0)), "")).isEmpty(), "a capital letter");
		assertTrue(Protocol.decodeRooms(rooms(List.of(new Room("a".repeat(49), "E", "events", 0)), "")).isEmpty(), "an id over 48 bytes");
		assertTrue(Protocol.decodeRooms(rooms(List.of(new Room("e", "x".repeat(25), "events", 0)), "")).isEmpty(), "a 25-character label");
		assertTrue(Protocol.decodeRooms(rooms(List.of(new Room("e", "E", "k".repeat(17), 0)), "")).isEmpty(), "a kind over 16 bytes");
		assertTrue(Protocol.decodeRooms(rooms(THREE, "elsewhere")).isEmpty(), "a send room that isn't listed");
		assertTrue(Protocol.decodeRooms(rooms(THREE, "world.lobby")).isEmpty(), "a send room that isn't sendable");
		assertTrue(Protocol.decodeHello(hex("02 01")).isEmpty(), "min over max");
		assertTrue(Protocol.decodeHello(hex("00 01")).isEmpty(), "min 0");
		assertTrue(Protocol.decodeHello(hex("01")).isEmpty(), "ends early");
		assertTrue(Protocol.decodeHello(new byte[33]).isEmpty(), "over the channel's limit");
		assertTrue(Protocol.decodeSelect(hex("07 6e 65 74 77 6f 72")).isEmpty(), "a string that runs past the end");
		assertTrue(Protocol.decodeSelect(hex("02 c3 28")).isEmpty(), "malformed UTF-8");
		assertTrue(Protocol.decodeRooms(hex("01 ff ff ff ff 0f")).isEmpty(), "a negative VarInt");
	}

	@Test
	void encodingRefusesWhatDecodingWould() {
		assertThrows(IllegalArgumentException.class, () -> Protocol.encodeTag(new Tag(List.of())));
		assertThrows(IllegalArgumentException.class, () -> Protocol.encodeTag(new Tag(List.of("a", "b", "c", "d", "e"))));
		assertThrows(IllegalArgumentException.class, () -> Protocol.encodeRooms(new Rooms(1, THREE, "world.lobby")));
		assertThrows(IllegalArgumentException.class, () -> Protocol.encodeSelect("Network"));
		assertThrows(IllegalArgumentException.class, () -> Protocol.encodeHello(new Hello(0, 1)));
	}

	@Test
	void labelsAndKindsAsAClientReadsThem() {
		assertEquals("Red Room", Protocol.displayLabel("§cRed\u0007 Room"));
		assertEquals("Bold", Protocol.displayLabel("Bold§"), "a § at the end goes too");
		assertEquals("other", new Room("x", "X", "weather", 0).knownKind());
		assertEquals("network", THREE.get(2).knownKind());
		assertEquals("party", new Room("party", "Party", "party", 3).knownKind(), "party is a kind (PROTOCOL.md section 2)");
		assertTrue(THREE.get(2).sendable() && THREE.get(2).countsUnread() && !THREE.get(2).hiddenByDefault());
	}

	/** filter's flag byte, with the server's vectors (docs/PROTOCOL.md section 2). */
	@Test
	void filterReadsItsFlagByte() {
		assertEquals(Optional.of(new Protocol.Filter(true, false)), Protocol.decodeFilter(new byte[] {0x00}), "on, can't change");
		assertEquals(Optional.of(new Protocol.Filter(true, true)), Protocol.decodeFilter(new byte[] {0x02}), "on, may turn off");
		assertEquals(Optional.of(new Protocol.Filter(false, true)), Protocol.decodeFilter(new byte[] {0x03}), "off, may change");
		// A stored off on an account that can't change it: the server treats it as on, and so does the client.
		assertEquals(Optional.of(new Protocol.Filter(true, false)), Protocol.decodeFilter(new byte[] {0x01}));
	}

	@Test
	void filterIgnoresUnknownBitsAndExtraBytesButNotTooMany() {
		assertEquals(Optional.of(new Protocol.Filter(false, true)), Protocol.decodeFilter(new byte[] {(byte) 0xFF, 9, 9}));
		byte[] sixteen = new byte[Protocol.FILTER_LIMIT];
		sixteen[0] = 0x02;
		assertEquals(Optional.of(new Protocol.Filter(true, true)), Protocol.decodeFilter(sixteen), "at its limit");
		assertEquals(Optional.empty(), Protocol.decodeFilter(new byte[0]), "empty");
		assertEquals(Optional.empty(), Protocol.decodeFilter(new byte[Protocol.FILTER_LIMIT + 1]), "over its limit");
	}

	@Test
	void mentionsReadsItsFlagByte() {
		assertEquals(Optional.of(new Protocol.Mentions(true, true, true)), Protocol.decodeMentions(new byte[] {0x07}), "both on, may change");
		assertEquals(Optional.of(new Protocol.Mentions(false, true, true)), Protocol.decodeMentions(new byte[] {0x06}), "pings off");
		assertEquals(Optional.of(new Protocol.Mentions(true, false, true)), Protocol.decodeMentions(new byte[] {0x05}), "highlight off");
		assertEquals(Optional.of(new Protocol.Mentions(false, false, true)), Protocol.decodeMentions(new byte[] {0x04}), "both off");
		assertEquals(Optional.of(new Protocol.Mentions(true, true, false)), Protocol.decodeMentions(new byte[] {0x03}),
				"both on, can't change: a later server may say so for a camera or child account");
	}

	@Test
	void mentionsIgnoresUnknownBitsAndExtraBytesButNotTooMany() {
		assertEquals(Optional.of(new Protocol.Mentions(false, true, true)), Protocol.decodeMentions(new byte[] {(byte) 0xF6, 9, 9}));
		byte[] sixteen = new byte[Protocol.MENTIONS_LIMIT];
		sixteen[0] = 0x07;
		assertEquals(Optional.of(new Protocol.Mentions(true, true, true)), Protocol.decodeMentions(sixteen), "at its limit");
		assertEquals(Optional.empty(), Protocol.decodeMentions(new byte[0]), "empty");
		assertEquals(Optional.empty(), Protocol.decodeMentions(new byte[Protocol.MENTIONS_LIMIT + 1]), "over its limit");
	}
}
