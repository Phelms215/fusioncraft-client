package chatrooms.client.screen;

import chatrooms.client.Keys;
import com.google.common.collect.ImmutableList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * The Controls section: each of the client's keys (Keys.all()), rebound as in vanilla's Key Binds. Click its button,
 * then press a key or a mouse button; Escape clears it. A key another binding also uses is marked as vanilla marks it,
 * and names that binding in its tooltip. The same keys show in Options, Controls, Key Binds.
 */
final class ControlsList extends ContainerObjectSelectionList<ControlsList.Row> {
	private final SettingsScreen screen;

	ControlsList(SettingsScreen screen, Minecraft mc, int left, int top, int rowWidth, int height) {
		super(mc, rowWidth + 34, height, top, 22);
		this.screen = screen;
		setX(left - 17);
		for (KeyMapping key : Keys.all()) {
			addEntry(new Row(key));
		}
	}

	@Override
	public int getRowWidth() {
		return 310;
	}

	@Override
	protected void extractListBackground(GuiGraphicsExtractor graphics) {
	}

	@Override
	protected void extractListSeparators(GuiGraphicsExtractor graphics) {
	}

	void refresh() {
		children().forEach(Row::refresh);
	}

	final class Row extends ContainerObjectSelectionList.Entry<Row> {
		private final KeyMapping key;
		private final Component name;
		private final Button change;
		private final Button reset;
		private boolean collision;

		Row(KeyMapping key) {
			this.key = key;
			this.name = Component.translatable(key.getName());
			change = Button.builder(name, b -> {
				screen.capturing = key;
				refresh();
			}).size(80, 20).createNarration(n -> key.isUnbound()
					? Component.translatable("narrator.controls.unbound", name)
					: Component.translatable("narrator.controls.bound", name, n.get())).build();
			reset = Button.builder(Component.translatable("controls.reset"), b -> {
				key.setKey(key.getDefaultKey());
				screen.keyChanged();
			}).size(50, 20).createNarration(n -> Component.translatable("narrator.controls.reset", name)).build();
			refresh();
		}

		/** Reset's state, and whether another binding shares this key (vanilla's own test). */
		void refresh() {
			reset.active = !key.isDefault();
			collision = false;
			MutableComponent others = Component.empty();
			if (!key.isUnbound()) {
				for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
					if (other != key && key.same(other)) {
						if (collision) {
							others.append(", ");
						}
						collision = true;
						others.append(Component.translatable(other.getName()));
					}
				}
			}
			change.setTooltip(collision ? Tooltip.create(Component.translatable("controls.keybinds.duplicateKeybinds", others)) : null);
		}

		@Override
		public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
			int left = getRowLeft();
			int right = getRowRight();
			int y = getContentY() - 2;
			Component message = key.getTranslatedKeyMessage();
			if (collision) {
				message = Component.literal("[ ").append(message.copy().withStyle(ChatFormatting.WHITE)).append(" ]")
						.withStyle(ChatFormatting.YELLOW);
			}
			if (screen.capturing == key) {
				message = Component.literal("> ").append(message.copy().withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
						.append(" <").withStyle(ChatFormatting.YELLOW);
			}
			change.setMessage(message);
			reset.setPosition(right - 50, y);
			reset.extractRenderState(g);
			change.setPosition(right - 50 - 4 - 80, y);
			change.extractRenderState(g);
			g.text(minecraft.font, name, left, y + 6, 0xffffffff);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return ImmutableList.of(change, reset);
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return ImmutableList.of(change, reset);
		}
	}
}
