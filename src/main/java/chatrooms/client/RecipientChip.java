package chatrooms.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

/**
 * Private's recipient chip, inside the chat box on the left while typing goes to Private (the approved design): the
 * recipient's face and name, or "Pick someone", and an arrow. A click opens the online list above the box, one row per
 * player with their face (the tab list's, network-wide in production), and picking a row sets the recipient. Typing
 * starts 3 px after the chip.
 */
final class RecipientChip {
	private static final int CHIP_X = 3;
	private static final int ROW = 11;
	private static final int ROWS_SHOWN = 8;
	private static final int PANEL = 0x101014;
	private static final int ROW_HOVER = 0x3c3c46;
	private static final int NAME = 0xd0d0d0;
	private static final String NOBODY = "Pick someone";
	private static final String HELP = "Who you're writing to. Click to pick someone else.";
	private static final String EMPTY = "Nobody else is online";

	/** The list's state (open, and where this build put things), and how far it's scrolled. */
	static final RecipientList LIST = new RecipientList();
	static int listScroll;

	private RecipientChip() {
	}

	/** The chip (and, open, the list) onto the chat screen, while typing goes to Private. */
	static void add(ChatScreen chat, int width, int height, int colour, Consumer<AbstractWidget> add) {
		Minecraft mc = Minecraft.getInstance();
		Map<String, PlayerInfo> online = online();
		String who = ChatRoomsClient.RECIPIENTS.current();
		PlayerInfo face = online.get(who);
		String text = who.isEmpty() ? NOBODY : who;
		int w = 1 + (face != null ? 10 : 2) + mc.font.width(text) + 3 + 5 + 3;
		int y = height - 13;
		LIST.chip(CHIP_X, y, w, 10);
		Chip chip = new Chip(CHIP_X, y, w, text, face, colour);
		chip.setTooltip(Tooltip.create(Component.literal(HELP)));
		add.accept(chip);
		placeInput(chat, width, CHIP_X + w + 3);
		if (!LIST.open()) {
			return;
		}
		List<String> names = Recipients.others(online.keySet(), mc.player == null ? "" : mc.player.getGameProfile().name());
		int rows = Math.max(1, Math.min(ROWS_SHOWN, names.size()));
		listScroll = Math.max(0, Math.min(listScroll, names.size() - rows));
		int listW = 15 + names.stream().mapToInt(mc.font::width).max().orElse(mc.font.width(EMPTY)) + 6;
		if (names.isEmpty()) {
			listW = 6 + mc.font.width(EMPTY) + 6;
		}
		int bottom = height - 15;
		int top = bottom - rows * ROW;
		add.accept(new Panel(CHIP_X, top - 1, listW, rows * ROW + 1, colour));
		LIST.panel(CHIP_X, top - 1, listW, rows * ROW + 1, ROW);
		if (names.isEmpty()) {
			add.accept(new Row(CHIP_X, top, listW, "", null, colour, false));
			return;
		}
		for (int k = 0; k < rows; k++) {
			String name = names.get(listScroll + k);
			add.accept(new Row(CHIP_X, top + k * ROW, listW, name, online.get(name), colour, name.equalsIgnoreCase(who)));
			LIST.row(top + k * ROW, name);
		}
	}

	/**
	 * A click with the list open. The list lies over the strip, whose tabs came first and would take the click, so a
	 * click on the list is handled here (RecipientList): a row picks that player, and the click goes no further. A click
	 * elsewhere (but the chip) closes the list and goes on as usual. True: the click was the list's.
	 */
	static boolean click(double x, double y) {
		boolean wasOpen = LIST.open();
		RecipientList.Click c = LIST.click(x, y);
		if (c == RecipientList.Click.PICKED) {
			ChatRoomsClient.RECIPIENTS.pick(LIST.picked());
		}
		if (wasOpen) {
			ChatRoomsClient.recipientChanged();
		}
		return c != RecipientList.Click.NOT_MINE;
	}

	/** The wheel over the open list: one row a notch. True when it was over the list (so the strip doesn't scroll). */
	static boolean scroll(int height, double mouseX, double mouseY, double amount) {
		if (!LIST.over(mouseX, mouseY)) {
			return false;
		}
		listScroll = Math.max(0, listScroll + (amount > 0 ? -1 : 1));
		ChatRoomsClient.recipientChanged();
		return true;
	}

	/** Everyone in the tab list, by name. */
	private static Map<String, PlayerInfo> online() {
		Map<String, PlayerInfo> out = new LinkedHashMap<>();
		if (Minecraft.getInstance().getConnection() != null) {
			for (PlayerInfo p : new ArrayList<>(Minecraft.getInstance().getConnection().getOnlinePlayers())) {
				out.put(p.getProfile().name(), p);
			}
		}
		return out;
	}

	/** The chat box starts after the chip. */
	private static void placeInput(ChatScreen chat, int width, int x) {
		chat.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().ifPresent(box -> {
			box.setX(x);
			box.setWidth(Math.max(20, width - x));
		});
	}

	private static int argb(int alpha, int rgb) {
		return alpha << 24 | rgb & 0xffffff;
	}

	/** The chip: Private's colour, the face and name, and the arrow (up while the list is open). */
	private static final class Chip extends AbstractWidget {
		private final String text;
		private final PlayerInfo face;
		private final int colour;

		Chip(int x, int y, int w, String text, PlayerInfo face, int colour) {
			super(x, y, w, 10, Component.literal(text));
			this.text = text;
			this.face = face;
			this.colour = colour;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			Minecraft mc = Minecraft.getInstance();
			int x = getX();
			int y = getY();
			g.fill(x, y, x + width, y + height, argb(230, Colours.mix(0x000000, colour, 0.45)));
			g.fill(x, y, x + width, y + 1, argb(255, colour));
			g.fill(x, y + height - 1, x + width, y + height, argb(255, colour));
			int tx = x + 3;
			if (face != null) {
				PlayerFaceExtractor.extractRenderState(g, face.getSkin(), x + 1, y + 1, 8);
				tx = x + 11;
			}
			g.text(mc.font, text, tx, y + 1, 0xffffffff, true);
			int ax = tx + mc.font.width(text) + 3;
			int ay = y + 4;
			for (int r = 0; r < 3; r++) { // 5 x 3: down, or up while the list is open
				int row = LIST.open() ? 2 - r : r;
				g.fill(ax + r, ay + row, ax + 5 - r, ay + row + 1, 0xffffffff);
			}
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			LIST.toggle();
			listScroll = 0;
			ChatRoomsClient.recipientChanged();
		}

		@Override
		public boolean shouldTakeFocusAfterInteraction() {
			return false;
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	/** The list's panel: dark, with Private's colour along its top. It takes no clicks. */
	private static final class Panel extends AbstractWidget {
		private final int colour;

		Panel(int x, int y, int w, int h, int colour) {
			super(x, y, w, h, Component.empty());
			this.colour = colour;
			this.active = false;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			g.fill(getX(), getY(), getX() + width, getY() + height, argb(235, PANEL));
			g.fill(getX(), getY(), getX() + width, getY() + 1, argb(255, colour));
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
		}
	}

	/** One row: a face and a name; the current recipient's row washed in Private's colour. Blank name: nobody's on. */
	private static final class Row extends AbstractWidget {
		private final String name;
		private final PlayerInfo face;
		private final int colour;
		private final boolean current;

		Row(int x, int y, int w, String name, PlayerInfo face, int colour, boolean current) {
			super(x, y, w, ROW, Component.literal(name.isEmpty() ? EMPTY : name));
			this.name = name;
			this.face = face;
			this.colour = colour;
			this.current = current;
			this.active = !name.isEmpty();
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			Minecraft mc = Minecraft.getInstance();
			int x = getX();
			int y = getY();
			if (name.isEmpty()) {
				g.text(mc.font, EMPTY, x + 6, y + 2, 0xff8a8a90, false);
				return;
			}
			if (current) {
				g.fill(x, y, x + width, y + height, argb(255, Colours.mix(PANEL, colour, 0.40)));
			} else if (isHovered()) {
				g.fill(x, y, x + width, y + height, argb(255, ROW_HOVER));
			}
			if (face != null) {
				PlayerFaceExtractor.extractRenderState(g, face.getSkin(), x + 3, y + 1, 8);
			}
			g.text(mc.font, name, x + 15, y + 2, current || isHovered() ? 0xffffffff : 0xff000000 | NAME, true);
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			ChatRoomsClient.RECIPIENTS.pick(name);
			LIST.close();
			ChatRoomsClient.recipientChanged();
		}

		@Override
		public boolean shouldTakeFocusAfterInteraction() {
			return false;
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
