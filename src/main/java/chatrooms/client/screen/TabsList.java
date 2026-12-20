package chatrooms.client.screen;

import chatrooms.client.ChatRoomsClient;
import com.google.common.collect.ImmutableList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;

/** The Tabs section: a row per tab (TabRows), each with its Show tick, its colour swatch (the picker) and Reset. */
final class TabsList extends ContainerObjectSelectionList<TabsList.Row> {
	private final SettingsScreen screen;

	TabsList(SettingsScreen screen, Minecraft mc, int left, int top, int rowWidth, int height) {
		super(mc, rowWidth + 34, height, top, 22);
		this.screen = screen;
		setX(left - 17);
		for (TabRows.Target t : TabRows.targets(ChatRoomsClient.STATE.rooms())) {
			addEntry(new Row(t));
		}
	}

	@Override
	public int getRowWidth() {
		return 310;
	}

	@Override
	protected void extractListBackground(GuiGraphicsExtractor graphics) {
		// the screen draws one background behind every section, as the mockups do
	}

	@Override
	protected void extractListSeparators(GuiGraphicsExtractor graphics) {
	}

	// ---------------------------------------------------------------- a row

	final class Row extends ContainerObjectSelectionList.Entry<Row> {
		private final TabRows.Target target;
		private final Checkbox show;
		private final Button swatch;
		private final Button reset;
		private int behindMore = -1;

		Row(TabRows.Target target) {
			this.target = target;
			Minecraft mc = Minecraft.getInstance();
			show = Checkbox.builder(Component.literal(target.label()), mc.font)
					.selected(TabRows.shown(screen.config(), target))
					.onValueChange((box, on) -> screen.set(TabRows.withShown(screen.config(), target, on)))
					.build();
			show.active = target.room();
			swatch = Button.builder(Component.empty(), b -> mc.gui.setScreen(new ColorPicker(screen, target)))
					.tooltip(Tooltip.create(Component.translatable("chatrooms.settings.color.help")))
					.size(20, 20)
					.createNarration(n -> Component.translatable("chatrooms.picker.title", target.label()))
					.build();
			reset = Button.builder(Component.translatable("controls.reset"),
							b -> screen.set(TabRows.withColour(screen.config(), target, null)))
					.tooltip(Tooltip.create(Component.translatable("chatrooms.settings.color.reset.help")))
					.size(50, 20)
					.build();
		}

		@Override
		public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
			int left = getRowLeft();
			int right = getRowRight();
			int y = getContentY() - 2;
			if (target.room()) {
				int more = ChatRoomsClient.STATE.hidden();
				if (more != behindMore) {
					behindMore = more;
					show.setTooltip(Tooltip.create(Component.translatable("chatrooms.settings.show.help", Math.max(more, 1))));
				}
			}
			show.setPosition(left, y + 1);
			show.extractRenderState(g);
			swatch.setPosition(right - 20 - 54, y);
			swatch.extractRenderState(g);
			int colour = TabRows.colourOf(screen.config(), target);
			g.fill(swatch.getX() + 4, y + 4, swatch.getX() + 16, y + 16, 0xff000000);
			g.fill(swatch.getX() + 5, y + 5, swatch.getX() + 15, y + 15, 0xff000000 | colour);
			reset.active = TabRows.custom(screen.config(), target);
			reset.setPosition(right - 50, y);
			reset.extractRenderState(g);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return ImmutableList.of(show, swatch, reset);
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return ImmutableList.of(show, swatch, reset);
		}
	}
}
