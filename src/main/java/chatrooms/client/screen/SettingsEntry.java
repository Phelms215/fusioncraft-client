package chatrooms.client.screen;

import chatrooms.client.ChatRoomsClient;
import chatrooms.client.Keys;
import java.util.Optional;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Hands the settings screen to the client: the strip's gear and the open-settings key call it through
 * ChatRoomsClient.settingsOpener. A second client entrypoint, so the screen stays in its own package.
 */
public final class SettingsEntry implements ClientModInitializer {
	/** A debug aid for screenshots (-Dchatrooms.settingstour=true): see {@link #tour}. */
	private static final boolean TOUR = Boolean.getBoolean("chatrooms.settingstour");
	/** Ticks each step of the tour is held, for a screenshot on a slow renderer. */
	private static final int HOLD = 100;
	private static final String[] STEPS = {"tabs", "look", "hiding", "controls", "picker", "done"};
	private static int tourAt = -1;

	@Override
	public void onInitializeClient() {
		ChatRoomsClient.settingsOpener = SettingsScreen::open;
		if (!ChatRoomsClient.config().speaks()) {
			// ChatRoomsClient's entrypoint, listed first, has read the file and set nothing else up.
			Keys.registerSettingsOnly();
		}
		if (TOUR) {
			ClientTickEvents.END_CLIENT_TICK.register(SettingsEntry::tour);
		}
	}

	/**
	 * From the title screen: the settings open on Tabs, then Look, Hiding and Controls, then the colour picker over Tabs
	 * (Network's), then close. Each step is held for a screenshot and logged as "CHATROOMS SETTINGS TOUR step".
	 */
	private static void tour(Minecraft mc) {
		if (tourAt < 0) {
			if (tourAt == -1 && mc.gui.screen() instanceof TitleScreen) {
				tourAt = 0;
			} else {
				return;
			}
		}
		if (tourAt % HOLD == 0) {
			int step = tourAt / HOLD;
			if (step < 4) {
				if (mc.gui.screen() instanceof SettingsScreen settings) {
					settings.showSection(step, false);
				} else {
					SettingsScreen.showOnOpen(step);
					SettingsScreen.open();
				}
			} else if (step == 4 && mc.gui.screen() instanceof SettingsScreen settings) {
				settings.showSection(0, false);
				TabRows.targets(Optional.empty()).stream().filter(t -> t.kind().equals("network")).findFirst()
						.ifPresent(t -> mc.gui.setScreen(new ColorPicker(settings, t)));
			} else if (step == 5) {
				if (mc.gui.screen() instanceof ColorPicker picker) {
					picker.onClose();
				}
				if (mc.gui.screen() instanceof SettingsScreen settings) {
					settings.onClose();
				}
			}
			ChatRoomsClient.LOGGER.info("CHATROOMS SETTINGS TOUR {}", STEPS[Math.min(step, STEPS.length - 1)]);
			if (step == 5) {
				tourAt = -2;
				return;
			}
		}
		tourAt++;
	}
}
