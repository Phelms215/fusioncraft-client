package chatrooms.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chatrooms.protocol.Protocol;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The settings screen's Discord pings and Mention highlight buttons. */
class MentionTogglesTest {
	private static final Optional<Protocol.Mentions> NONE = Optional.empty();

	@Test
	void eachButtonShowsItsOwnSetting() {
		Optional<Protocol.Mentions> pingsOff = Optional.of(new Protocol.Mentions(false, true, true));
		assertEquals(new MentionToggles.View(false, true, null), MentionToggles.view(pingsOff, true, true));
		assertEquals(new MentionToggles.View(true, true, null), MentionToggles.view(pingsOff, false, true));
		Optional<Protocol.Mentions> highlightOff = Optional.of(new Protocol.Mentions(true, false, true));
		assertEquals(new MentionToggles.View(true, true, null), MentionToggles.view(highlightOff, true, true));
		assertEquals(new MentionToggles.View(false, true, null), MentionToggles.view(highlightOff, false, true));
	}

	@Test
	void untilTheServerSaysBothShowOnAndGreyed() {
		assertEquals(new MentionToggles.View(true, false, "chatrooms.settings.mentions.unavailable"), MentionToggles.view(NONE, true, true),
				"a server that doesn't offer them, or a camera or child account (the server sends nothing for those)");
		assertEquals(new MentionToggles.View(true, false, "chatrooms.settings.mentions.unavailable"), MentionToggles.view(NONE, false, true));
		assertEquals(new MentionToggles.View(true, false, "chatrooms.settings.mentions.tabs_off"), MentionToggles.view(NONE, true, false),
				"the chat tabs were off at the game's start, so no server can say");
	}

	@Test
	void anAccountThatCantChangeThemSeesThemGreyedAndWhy() {
		Optional<Protocol.Mentions> locked = Optional.of(new Protocol.Mentions(false, true, false));
		assertEquals(new MentionToggles.View(false, false, "chatrooms.settings.mentions.locked"), MentionToggles.view(locked, true, true));
		assertEquals(new MentionToggles.View(true, false, "chatrooms.settings.mentions.locked"), MentionToggles.view(locked, false, true));
	}

	@Test
	void aChangeRunsTheServersOwnCommand() {
		assertEquals("mentions discord on", MentionToggles.command(true, true));
		assertEquals("mentions discord off", MentionToggles.command(true, false));
		assertEquals("mentions game on", MentionToggles.command(false, true));
		assertEquals("mentions game off", MentionToggles.command(false, false));
	}

	@Test
	void everyKeyTheButtonsUseHasEnglishWords() throws Exception {
		JsonObject lang;
		try (InputStream in = getClass().getClassLoader().getResourceAsStream("assets/chatrooms/lang/en_us.json")) {
			assertNotNull(in, "en_us.json is on the classpath");
			lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
		for (String key : new String[] {"chatrooms.settings.mention_pings", "chatrooms.settings.mention_pings.help",
				"chatrooms.settings.mention_highlight", "chatrooms.settings.mention_highlight.help", "chatrooms.settings.mentions.locked",
				"chatrooms.settings.mentions.unavailable", "chatrooms.settings.mentions.tabs_off"}) {
			assertTrue(lang.has(key) && !lang.get(key).getAsString().isBlank(), key);
		}
		for (Optional<Protocol.Mentions> m : java.util.List.of(NONE, Optional.of(new Protocol.Mentions(true, true, false)))) {
			for (boolean speaks : new boolean[] {true, false}) {
				String reason = MentionToggles.view(m, true, speaks).reason();
				assertTrue(lang.has(reason), "every reason a greyed button gives is worded: " + reason);
			}
		}
	}
}
