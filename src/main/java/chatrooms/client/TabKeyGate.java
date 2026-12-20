package chatrooms.client;

import java.lang.ref.WeakReference;

/**
 * A printable key bound to "next tab" or "previous tab" sends a character too, and that character reached
 * the chat input after the key press had already picked the tab ("]" typed "]]]]"). The press is blocked through
 * Fabric's allowKeyPress; this remembers that it was, so the one character event right after it is blocked as well.
 * Any other key press, or this key's release, ends it, so a tab key with no character (F6, say) never swallows a later,
 * unrelated one. Free of Minecraft classes, so both builds share it and its test.
 */
public final class TabKeyGate {
	private boolean swallowNext;
	private WeakReference<Object> screen = new WeakReference<>(null);

	/**
	 * A chat screen's init. A newly opened chat screen starts clear, but the open one's re-init doesn't clear it: picking
	 * a tab resizes the open chat screen, which inits it again during the very key press this gate covers.
	 */
	public void screenInit(Object chatScreen) {
		if (screen.get() != chatScreen) {
			screen = new WeakReference<>(chatScreen);
			swallowNext = false;
		}
	}

	/** A key press reached the chat screen; {@code tabKey} says whether it was a tab key, and so was blocked. */
	public void keyPressed(boolean tabKey) {
		swallowNext = tabKey;
	}

	/** A key release: a press's character would have come by now. */
	public void reset() {
		swallowNext = false;
	}

	/** Whether a character may reach the chat input: not the one right after a tab key's press. */
	public boolean allowChar() {
		if (swallowNext) {
			swallowNext = false;
			return false;
		}
		return true;
	}
}
