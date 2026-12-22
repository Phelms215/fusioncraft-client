package chatrooms.client.screen;

import chatrooms.protocol.Protocol;
import java.util.Optional;

/**
 * What the settings screen's two mention buttons show (docs/PROTOCOL.md section 2's mentions): the
 * server's last word on each setting, and whether and why it can't be changed. Pure, so it's tested.
 */
final class MentionToggles {
	/** One button: its value, whether it's live, and the reason's lang key when it isn't (null when it is). */
	record View(boolean value, boolean active, String reason) {
	}

	private MentionToggles() {
	}

	/**
	 * {@code discord}: the Discord pings button, else the in-game highlight's. Until a server has sent mentions, both
	 * show on (the api's default) and are greyed: the server doesn't offer them, the account is a camera or child account
	 * (whose settings are the member's, so the server sends nothing), or the chat tabs are off this session.
	 */
	static View view(Optional<Protocol.Mentions> m, boolean discord, boolean speaks) {
		if (m.isEmpty()) {
			return new View(true, false, speaks ? "chatrooms.settings.mentions.unavailable" : "chatrooms.settings.mentions.tabs_off");
		}
		Protocol.Mentions s = m.get();
		return new View(discord ? s.discordPings() : s.gameHighlight(), s.mayChange(), s.mayChange() ? null : "chatrooms.settings.mentions.locked");
	}

	/** The command a change runs for the player, as typing it would; the server answers with mentions again. */
	static String command(boolean discord, boolean on) {
		return "mentions " + (discord ? "discord" : "game") + " " + (on ? "on" : "off");
	}
}
