package chatrooms.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;

/**
 * The client's keys: next and previous tab, show or hide the tabs, open the settings, go to tab 1 to 9, and go to All.
 * They're listed under "FusionCraft Client" in Options, Controls, Key Binds and in the settings screen's Controls
 * section, and saved in options.txt with vanilla's own. All start unbound: plain 1 to 9 are the hotbar with chat closed
 * and text with chat open, so no default would be safe. Next and previous tab keep 0.2.x's names, so a binding made then
 * carries over.
 * <p>
 * With chat open, a tab key acts and goes no further, and its character is kept out of the chat input (TabKeyGate).
 * With chat closed, each key acts once per press, from the client tick.
 */
public final class Keys {
	/** "Go to tab 1" to "Go to tab 9". */
	public static final int GO_TO_TABS = 9;

	private static KeyMapping nextTab;
	private static KeyMapping previousTab;
	private static KeyMapping toggleStrip;
	private static KeyMapping openSettings;
	private static final KeyMapping[] GO_TO = new KeyMapping[GO_TO_TABS];
	private static KeyMapping allTab;
	private static List<KeyMapping> all = List.of();
	private static final TabKeyGate GATE = new TabKeyGate();

	private Keys() {
	}

	/** Registers every key, once, at start (only when the client speaks the protocol, as 0.2.x's two were). */
	public static void register() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ChatRoomsClient.ID,
				"fusioncraft_client"));
		List<KeyMapping> keys = new ArrayList<>();
		nextTab = key(category, "next_tab", keys);
		previousTab = key(category, "previous_tab", keys);
		toggleStrip = key(category, "toggle_strip", keys);
		openSettings = key(category, "open_settings", keys);
		for (int n = 1; n <= GO_TO_TABS; n++) {
			GO_TO[n - 1] = key(category, "tab_" + n, keys);
		}
		allTab = key(category, "tab_all", keys);
		all = List.copyOf(keys);
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof ChatScreen chat) {
				gate(chat);
			}
		});
		if (ChatRoomsClient.config().speaks()) {
			ToCommand.register(); // /to, only when the client speaks the protocol (not with the tabs off)
		}
	}

	/**
	 * With chat tabs off, the client sets nothing else up at start, but its settings must still open, or turning the tabs
	 * off would leave no way back but the file. So the keys are registered (they keep their bindings in Key Binds), and
	 * only open settings acts; the others' presses are dropped.
	 */
	public static void registerSettingsOnly() {
		register();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			for (KeyMapping key : all) {
				while (key != openSettings && key.consumeClick()) {
					// not used while the tabs are off
				}
			}
			while (openSettings.consumeClick()) {
				if (mc.gui.screen() == null) {
					ChatRoomsClient.openSettings();
				}
			}
		});
	}

	/** One unbound key, ordered as the design lists them (the Key Binds list sorts by order, then by name). */
	private static KeyMapping key(KeyMapping.Category category, String name, List<KeyMapping> keys) {
		KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + ChatRoomsClient.ID + "." + name,
				InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category, keys.size()));
		keys.add(key);
		return key;
	}

	/** Every key, in the design's order: the settings screen's Controls rows. Empty before {@link #register}. */
	public static List<KeyMapping> all() {
		return all;
	}

	/**
	 * "Go to tab N": the strip's Nth tab after All (the first room is 1), from RoomState.tabs(), which starts with All
	 * (""). Empty when the strip has fewer.
	 */
	public static Optional<String> goTo(List<String> tabs, int n) {
		return n >= 1 && n < tabs.size() ? Optional.of(tabs.get(n)) : Optional.empty();
	}

	/** Each client tick, with chat closed: each press acts once. */
	public static void tick(Minecraft mc) {
		while (nextTab.consumeClick()) {
			ChatRoomsClient.pick(ChatRoomsClient.STATE.next(1));
		}
		while (previousTab.consumeClick()) {
			ChatRoomsClient.pick(ChatRoomsClient.STATE.next(-1));
		}
		for (int n = 1; n <= GO_TO_TABS; n++) {
			while (GO_TO[n - 1].consumeClick()) {
				goTo(ChatRoomsClient.STATE.tabs(), n).ifPresent(ChatRoomsClient::pick);
			}
		}
		while (allTab.consumeClick()) {
			ChatRoomsClient.pick("");
		}
		while (toggleStrip.consumeClick()) {
			ChatRoomsClient.toggleStrip();
		}
		while (openSettings.consumeClick()) {
			if (mc.gui.screen() == null) {
				ChatRoomsClient.openSettings();
			}
		}
	}

	/**
	 * Each chat screen's init: the gate's half that isn't a key press. A key's release ends what its press started, and
	 * the one character right after a tab key's press is dropped.
	 */
	private static void gate(ChatScreen chat) {
		GATE.screenInit(chat);
		ScreenKeyboardEvents.allowKeyRelease(chat).register((s, key) -> {
			GATE.reset();
			return true;
		});
		ScreenKeyboardEvents.allowCharType(chat).register((s, character) -> GATE.allowChar());
	}

	/**
	 * A key pressed while chat is open (with the strip): true lets the chat screen have it, false means it was one of
	 * ours. Ours act and stop there, and the gate keeps their character out of the input. Show or hide the tabs isn't one
	 * here: with chat open the strip always shows, so that key types as any other.
	 */
	public static boolean chatKey(KeyEvent key) {
		boolean ours = act(key);
		GATE.keyPressed(ours);
		return !ours;
	}

	/**
	 * Ctrl+R and Ctrl+Q while typing goes to Private: the next (+1) or previous (-1) recent recipient; 0 for anything else.
	 * Fixed keys, not KeyMappings, since a KeyMapping can't hold a modifier; the Controls section lists them as text.
	 */
	static int recipientStep(int key, boolean control, boolean typingToPrivate) {
		if (!control || !typingToPrivate) {
			return 0;
		}
		return key == InputConstants.KEY_R ? 1 : key == InputConstants.KEY_Q ? -1 : 0;
	}

	private static boolean act(KeyEvent key) {
		int step = recipientStep(key.key(), key.hasControlDown(), ToCommand.typingToPrivate());
		if (step != 0) {
			// Checked first: a plain R bound to a tab key would match Ctrl+R too. With no one recent, nothing changes.
			ChatRoomsClient.RECIPIENTS.next(step).ifPresent(name -> {
				ChatRoomsClient.RECIPIENTS.pick(name);
				ChatRoomsClient.recipientChanged();
			});
			return true;
		}
		if (nextTab.matches(key)) {
			ChatRoomsClient.pick(ChatRoomsClient.STATE.next(1));
		} else if (previousTab.matches(key)) {
			ChatRoomsClient.pick(ChatRoomsClient.STATE.next(-1));
		} else if (allTab.matches(key)) {
			ChatRoomsClient.pick("");
		} else if (openSettings.matches(key)) {
			ChatRoomsClient.openSettings();
		} else {
			for (int n = 1; n <= GO_TO_TABS; n++) {
				if (GO_TO[n - 1].matches(key)) {
					goTo(ChatRoomsClient.STATE.tabs(), n).ifPresent(ChatRoomsClient::pick);
					return true;
				}
			}
			return false;
		}
		return true;
	}
}
