package chatrooms.client.screen;

import com.google.common.collect.ImmutableList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;

/**
 * The Look and Hiding sections' buttons, in vanilla's two 150-wide columns, one row of one or two widgets each. A list
 * that scrolls when the window is too short for every row (Minecraft's default 854x480 window, at its default GUI
 * scale, leaves 240 GUI pixels), and ends above the footer, so no row is ever drawn over Reset to defaults or Done.
 * With room to spare, it looks as the rows did before: the first at y 120, 24 apart, and no scroll bar.
 */
final class OptionRows extends ContainerObjectSelectionList<OptionRows.Row> {
	/** The right column's offset from the left one: 150 wide, 10 apart. */
	private static final int RIGHT = SettingsScreen.COLUMN + 10;

	OptionRows(Minecraft mc, int left, int top, int height) {
		super(mc, 310 + 34, height, top, SettingsScreen.ROW);
		setX(left - 17);
	}

	/** One row: its widget in the left column, or one in each (a full-width widget goes alone). */
	OptionRows row(AbstractWidget... widgets) {
		addEntry(new Row(List.of(widgets)));
		return this;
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

	final class Row extends ContainerObjectSelectionList.Entry<Row> {
		private final List<AbstractWidget> widgets;

		Row(List<AbstractWidget> widgets) {
			this.widgets = widgets;
		}

		@Override
		public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
			int y = getContentY() - 2;
			for (int k = 0; k < widgets.size(); k++) {
				AbstractWidget w = widgets.get(k);
				w.setPosition(getRowLeft() + k * RIGHT, y);
				w.extractRenderState(g);
			}
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return ImmutableList.copyOf(widgets);
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return ImmutableList.copyOf(widgets);
		}
	}
}
