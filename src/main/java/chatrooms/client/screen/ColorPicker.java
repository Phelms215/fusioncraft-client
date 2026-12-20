package chatrooms.client.screen;

import chatrooms.client.Colours;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * "Color for Network": a popup over the settings screen, with 16 colours, a hex field, Default and Done. A pick applies
 * at once, so the preview behind it changes as you choose; Done or Escape keeps it.
 */
final class ColorPicker extends Screen {
	/** The 16 to pick from, the palette's own colours among them. */
	static final List<Integer> PICKS = List.of(0xf5c542, 0xfb923c, 0xf87171, 0xf472b6, 0xc084fc, 0x818cf8, 0x60a5fa, 0x38bdf8,
			0x2dd4bf, 0x4ade80, 0xa3e635, 0xfacc15, 0xe5e7eb, 0x9ca3af, 0xd6a46b, 0xffffff);
	private static final Identifier POPUP = Identifier.withDefaultNamespace("popup/background");
	private static final int SWATCH = 16;
	private static final int W = 8 * SWATCH + 12;
	private static final int H = 2 * SWATCH + 12 + 24 + 26;

	private final SettingsScreen settings;
	private final TabRows.Target target;
	private EditBox hex;
	private Button reset;
	private int px;
	private int py;

	ColorPicker(SettingsScreen settings, TabRows.Target target) {
		super(Component.translatable("chatrooms.picker.title", target.label()));
		this.settings = settings;
		this.target = target;
	}

	private int colour() {
		return TabRows.colourOf(settings.config(), target);
	}

	private void pick(Integer colour) {
		settings.set(TabRows.withColour(settings.config(), target, colour));
		String now = Colours.hex(colour()).toUpperCase(Locale.ROOT);
		if (hex != null && !hex.getValue().equalsIgnoreCase(now)) {
			hex.setValue(now);
		}
	}

	@Override
	protected void init() {
		// Centred where the Tabs rows sit, so it stays on screen at any size; the mockup puts it beside the swatch.
		px = width / 2 - W / 2;
		py = Math.max(30, Math.min(height - 36 - H, 128 + 2 * 22));
		for (int k = 0; k < PICKS.size(); k++) {
			int c = PICKS.get(k);
			addRenderableWidget(new Swatch(px + 6 + (k % 8) * SWATCH, py + 18 + (k / 8) * SWATCH, c));
		}
		int fy = py + 18 + 2 * SWATCH + 4;
		hex = new EditBox(font, px + 6, fy, 60, 16, Component.translatable("chatrooms.picker.hex"));
		hex.setMaxLength(7);
		hex.setHint(Component.translatable("chatrooms.picker.hex.hint"));
		hex.setValue(Colours.hex(colour()).toUpperCase(Locale.ROOT));
		hex.setResponder(text -> {
			OptionalInt c = Colours.parse(text);
			if (c.isPresent() && c.getAsInt() != colour()) {
				settings.set(TabRows.withColour(settings.config(), target, c.getAsInt()));
			}
		});
		addRenderableWidget(hex);
		reset = addRenderableWidget(Button.builder(Component.translatable("chatrooms.picker.default"), b -> pick(null))
				.bounds(px + W - 6 - 50, fy - 2, 50, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(px + 6, fy + 22, W - 12, 20).build());
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(settings);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		extractBackgroundScreen(g, settings);
		g.nextStratum();
		g.blitSprite(GuiPipeline.TEXTURED, POPUP, px, py, W, H);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		reset.active = TabRows.custom(settings.config(), target);
		super.extractRenderState(g);
		g.text(font, title, px + 6, py + 6, 0xffffffff);
		int fy = py + 18 + 2 * SWATCH + 4;
		g.fill(px + 70, fy + 2, px + 82, fy + 14, 0xff000000 | colour());
	}

	/** One of the 16: white-rimmed when it's the colour in use. */
	private final class Swatch extends AbstractButton {
		private final int colour;

		Swatch(int x, int y, int colour) {
			super(x, y, SWATCH - 2, SWATCH - 2, Component.literal(Colours.hex(colour).toUpperCase(Locale.ROOT)));
			this.colour = colour;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			pick(colour);
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g) {
			boolean selected = colour() == colour;
			g.fill(getX(), getY(), getRight(), getBottom(), selected || isHovered() || isFocused() ? 0xffffffff : 0xff000000);
			g.fill(getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1, 0xff000000 | colour);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
