package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** config/chatrooms.json: values, defaults, and what a bad value does. */
class ConfigTest {
	@Test
	void theDefaultsRoundTrip() {
		List<String> problems = new ArrayList<>();
		assertEquals(Config.DEFAULTS, Config.parse(Config.DEFAULTS.toJson(), problems));
		assertTrue(problems.isEmpty(), problems.toString());
		assertTrue(Config.DEFAULTS.speaks());
	}

	@Test
	void eachValueIsRead() {
		List<String> problems = new ArrayList<>();
		Config c = Config.parse("{\"enabled\": true, \"send_hello\": false, \"history\": 250, \"badges\": false}", problems);
		assertEquals(new Config(true, false, 250, false), c);
		assertFalse(c.speaks(), "no hello is vanilla chat");
		assertFalse(Config.parse("{\"enabled\": false}", problems).speaks(), "off is vanilla chat");
		assertTrue(problems.isEmpty(), problems.toString());
	}

	@Test
	void aBadValueKeepsItsDefaultAndIsReported() {
		List<String> problems = new ArrayList<>();
		Config c = Config.parse("{\"history\": 5000, \"badges\": \"yes\", \"send_hello\": 1}", problems);
		assertEquals(Config.DEFAULTS, c);
		assertEquals(3, problems.size(), problems.toString());
		problems.clear();
		assertEquals(Config.DEFAULTS, Config.parse("{\"history\": 250.5}", problems));
		assertEquals(Config.DEFAULTS, Config.parse("not json", problems));
		assertEquals(Config.DEFAULTS, Config.parse("[1]", problems));
		assertEquals(3, problems.size(), problems.toString());
	}

	@Test
	void theDefaultsAreTheApprovedLook() {
		Config d = Config.DEFAULTS;
		assertEquals(Config.Layout.STANDARD, d.layout());
		assertEquals(2, d.gap());
		assertEquals(Config.TabStyle.TRANSLUCENT, d.tabStyle());
		assertEquals(Config.Tint.MEDIUM, d.tint());
		assertEquals(Config.Hiding.CHAT_OPEN, d.hiding());
		assertFalse(d.mouseOver());
		assertEquals(Colours.PALETTE, d.colours());
		assertTrue(d.roomColours().isEmpty() && d.hiddenRooms().isEmpty() && d.shownRooms().isEmpty());
		assertEquals(Config.Unread.BADGES, d.unread());
		assertTrue(d.tagBar() && d.sendHint() && d.cornerBadges());
		assertEquals(100, d.cornerOpacity());
	}

	@Test
	void zeroTwosBadgesFlagBecomesTheUnreadSetting() {
		List<String> problems = new ArrayList<>();
		assertEquals(Config.Unread.OFF, Config.parse("{\"badges\": false}", problems).unread());
		assertEquals(Config.Unread.BADGES, Config.parse("{\"badges\": true}", problems).unread());
		assertEquals(Config.Unread.NUMBERS, Config.parse("{\"badges\": false, \"unread\": \"numbers\"}", problems).unread(),
				"unread, once written, wins");
		assertTrue(problems.isEmpty(), problems.toString());
		assertEquals(Config.Unread.OFF, new Config(true, true, 400, false).unread());
	}

	@Test
	void aBuiltConfigIsCappedAndMaskedAsTheFileKeepsIt() {
		Set<String> many = new java.util.TreeSet<>();
		for (int i = 0; i < Config.MAX_ROOM_ENTRIES + 5; i++) {
			many.add("group.g" + i);
		}
		Config c = Config.DEFAULTS.toBuilder().hiddenRooms(many).shownRooms(many).roomColours(Map.of("events", 0xff123456)).build();
		assertEquals(Config.MAX_ROOM_ENTRIES, c.hiddenRooms().size());
		assertEquals(Config.MAX_ROOM_ENTRIES, c.shownRooms().size());
		assertEquals(0x123456, c.roomColours().get("events"), "colours are 24 bits");
		List<String> problems = new ArrayList<>();
		assertEquals(c, Config.parse(c.toJson(), problems), "so it reloads exactly as built");
		assertTrue(problems.isEmpty(), problems.toString());
		assertFalse(Config.DEFAULTS.hideHotbarInChat(), "the hotbar shows while chat is open by default");
	}

	@Test
	void theBuilderKeepsValuesInRange() {
		Config c = Config.DEFAULTS.toBuilder().history(5).autoHideSeconds(99).cornerOpacity(0).gap(7).build();
		assertEquals(Config.MIN_HISTORY, c.history());
		assertEquals(Config.MAX_AUTO_HIDE, c.autoHideSeconds());
		assertEquals(Config.MIN_CORNER_OPACITY, c.cornerOpacity());
		assertEquals(2, c.gap(), "anything but 0 is the 2 px gap");
		assertEquals(Config.DEFAULTS, Config.DEFAULTS.toBuilder().build());
	}

	@Test
	void aFileFromZeroTwoKeepsItsFourValuesAndGainsTheRest() {
		List<String> problems = new ArrayList<>();
		String old = "{\n  \"enabled\": true,\n  \"send_hello\": false,\n  \"history\": 250,\n  \"badges\": false\n}\n";
		Config c = Config.parse(old, problems);
		assertTrue(problems.isEmpty(), problems.toString());
		assertEquals(new Config(true, false, 250, false), c);
		assertEquals(Config.DEFAULTS.tint(), c.tint());
		assertEquals(Config.DEFAULTS.layout(), c.layout());
	}

	@Test
	void everySettingRoundTrips() {
		List<String> problems = new ArrayList<>();
		Map<String, Integer> colours = new TreeMap<>(Colours.PALETTE);
		colours.put("network", 0x123456);
		Config c = Config.DEFAULTS.toBuilder().enabled(false).history(1000).unread(Config.Unread.NUMBERS)
				.layout(Config.Layout.COMPACT).gap(0).tabStyle(Config.TabStyle.TEXT_ONLY).tint(Config.Tint.STRONG).tagBar(false)
				.sendHint(false).colours(colours).roomColours(Map.of("group.builders", 0xabcdef))
				.hiddenRooms(Set.of("events", "world.survival")).shownRooms(Set.of("staff")).hiding(Config.Hiding.AUTO_HIDE)
				.autoHideSeconds(12).mouseOver(true).cornerBadges(false).cornerOpacity(60).hideHotbarInChat(true).build();
		Config back = Config.parse(c.toJson(), problems);
		assertTrue(problems.isEmpty(), problems.toString());
		assertEquals(c, back);
		assertEquals(0xabcdef, back.colourOf("group.builders", "group"), "a room's own colour first");
		assertEquals(0x123456, back.colourOf("network", "network"), "then its kind's, as the player set it");
		assertEquals(Colours.PALETTE.get("other"), back.colourOf("x", "other"), "an unknown kind is other's");
	}

	@Test
	void eachBadNewValueKeepsItsDefaultAndIsReported() {
		List<String> problems = new ArrayList<>();
		Config c = Config.parse("{\"layout\": \"big\", \"gap\": 1, \"tab_style\": 5, \"tint\": \"loud\", "
				+ "\"colours\": {\"weather\": \"#ffffff\", \"events\": \"red\"}, \"room_colours\": {\"Not An Id\": \"#ffffff\"}, "
				+ "\"hidden_rooms\": [3, \"network\"], \"hiding\": \"never\", \"auto_hide_seconds\": 2, \"mouse_over\": \"no\"}", problems);
		assertEquals(Config.DEFAULTS.layout(), c.layout());
		assertEquals(Config.DEFAULTS.gap(), c.gap());
		assertEquals(Config.DEFAULTS.tabStyle(), c.tabStyle());
		assertEquals(Config.DEFAULTS.tint(), c.tint());
		assertEquals(Colours.PALETTE, c.colours(), "the unknown kind and the bad colour are both left out");
		assertTrue(c.roomColours().isEmpty());
		assertEquals(Set.of("network"), c.hiddenRooms(), "the good id is kept, the number isn't");
		assertEquals(Config.DEFAULTS.hiding(), c.hiding());
		assertEquals(Config.DEFAULTS.autoHideSeconds(), c.autoHideSeconds());
		assertFalse(c.mouseOver());
		assertEquals(11, problems.size(), problems.toString());
	}

	@Test
	void roomListsAreBounded() {
		List<String> problems = new ArrayList<>();
		StringBuilder ids = new StringBuilder();
		for (int i = 0; i < Config.MAX_ROOM_ENTRIES + 10; i++) {
			ids.append(i == 0 ? "" : ",").append("\"group.g").append(i).append('"');
		}
		Config c = Config.parse("{\"hidden_rooms\": [" + ids + "]}", problems);
		assertEquals(Config.MAX_ROOM_ENTRIES, c.hiddenRooms().size());
		assertEquals(1, problems.size(), problems.toString());
	}

	@Test
	void savingWritesTheWholeFileAndLeavesNoTemporary(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("config/chatrooms.json");
		Config c = new Config(true, true, 300, true);
		c.save(file);
		List<String> problems = new ArrayList<>();
		assertEquals(c, Config.parse(Files.readString(file), problems));
		assertTrue(problems.isEmpty(), problems.toString());
		assertFalse(Files.exists(dir.resolve("config/chatrooms.json.tmp")));
	}

	/** A later default must reach players who never changed that setting, so the file never holds a default. */
	@Test
	void theFileHoldsOnlyWhatThePlayerChanged() {
		assertEquals("{}\n", Config.DEFAULTS.toJson(), "a first start pins no default");
		Config c = Config.DEFAULTS.toBuilder().tint(Config.Tint.STRONG).build();
		JsonObject o = JsonParser.parseString(c.toJson()).getAsJsonObject();
		assertEquals(Set.of("tint"), o.keySet());
		Map<String, Integer> colours = new TreeMap<>(Colours.PALETTE);
		colours.put("network", 0x123456);
		JsonObject k = JsonParser.parseString(Config.DEFAULTS.toBuilder().colours(colours).build().toJson()).getAsJsonObject();
		assertEquals(Set.of("colours"), k.keySet());
		assertEquals(Set.of("network"), k.getAsJsonObject("colours").keySet(), "only the colour that was changed");
		List<String> problems = new ArrayList<>();
		assertEquals(c, Config.parse(c.toJson(), problems), "a missing key reads as the default");
		assertTrue(problems.isEmpty(), problems.toString());
	}
}
