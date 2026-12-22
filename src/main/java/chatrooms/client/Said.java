package chatrooms.client;

import java.util.Optional;

/**
 * What the server last said about one of the player's settings (filter, mentions: docs/PROTOCOL.md section 2), and how
 * many times anything was said. A server answers a refused change by sending the same settings again, so the settings
 * screen redraws on every saying, not only on a different one: the toggle the player just clicked goes back.
 * Client thread only, like RoomState.
 */
public final class Said<T> {
	private Optional<T> value = Optional.empty();
	private int times;

	/** The server's last word, or empty: it hasn't said, or it was forgotten at a server switch or disconnect. */
	public Optional<T> get() {
		return value;
	}

	/** Counts every saying and every forgetting, repeats included. */
	public int times() {
		return times;
	}

	public void said(T v) {
		value = Optional.of(v);
		times++;
	}

	public void forget() {
		value = Optional.empty();
		times++;
	}
}
