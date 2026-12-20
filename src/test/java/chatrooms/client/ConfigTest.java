package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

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
}
