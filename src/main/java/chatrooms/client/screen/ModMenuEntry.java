package chatrooms.client.screen;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu's config button opens the settings screen. Mod Menu is a soft dependency: it's compile-only, and this class
 * loads only when Mod Menu runs it (the "modmenu" entrypoint), so the client runs the same without it.
 */
public final class ModMenuEntry implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return SettingsScreen::new;
	}
}
