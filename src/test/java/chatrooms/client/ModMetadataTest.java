package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** The built mod's metadata names this mod, client only, with this entrypoint. */
class ModMetadataTest {
	@Test
	void theModIsClientOnlyWithItsEntrypoint() throws Exception {
		String json;
		try (InputStream in = getClass().getClassLoader().getResourceAsStream("fabric.mod.json")) {
			assertNotNull(in, "fabric.mod.json is on the classpath");
			json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		assertTrue(json.contains("\"id\": \"chatrooms\""), json);
		assertTrue(json.contains("\"environment\": \"client\""), "a server never loads it");
		assertTrue(json.contains("\"" + ChatRoomsClient.class.getName() + "\""), "the client entrypoint");
		assertTrue(!json.contains("${"), "processResources filled every placeholder");
		assertEquals("chatrooms", ChatRoomsClient.ID);
	}
}
