package chatrooms.client.screen;

import chatrooms.client.ChatRoomsClient;
import chatrooms.client.Colours;
import chatrooms.client.Config;
import chatrooms.client.RoomState;
import chatrooms.client.Strip;
import chatrooms.protocol.Protocol;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The settings screen's live preview: the last chat lines and the strip, at real size, as the settings now stand. With a
 * server's rooms it shows them (labels, colours, unread, the open tab); without, sample rooms, one of each kind, with
 * Network open. The chat lines are always samples: no real chat is shown or kept.
 */
final class Preview {
	private static final String SAMPLE_OPEN = "network";

	/** The mockups' sample lines: a server tag, then the line. */
	private static final String[][] LINES = {
			{"Creative", "Juniper: build contest starts at 8, theme is bridges"},
			{"SkyBlock", "Wren: finally got the cobble gen working"},
			{"Survival", "Fern: good luck everyone!"},
			{"Creative", "Juniper: plots are open on the east side"},
			{"Lobby", "Sage: anyone want to trade some iron?"}};
	private static final int LINE = 9;
	private static final int CHAT_WIDTH = 330;
	private static final int FRAME = 0x46ffffff;

	private Preview() {
	}

	/** One tab of the preview's strip: id, label, colour, unread. */
	private record Shown(Strip.Tab tab, boolean open) {
	}

	static void draw(GuiGraphicsExtractor g, Font font, Config c, int x0, int y0, int x1, int y1) {
		g.fill(x0 - 1, y0 - 1, x1 + 1, y0, FRAME);
		g.fill(x0 - 1, y1, x1 + 1, y1 + 1, FRAME);
		g.fill(x0 - 1, y0, x0, y1, FRAME);
		g.fill(x1, y0, x1 + 1, y1, FRAME);
		g.enableScissor(x0, y0, x1, y1);
		List<Shown> tabs = new ArrayList<>();
		int hidden = tabs(c, tabs);
		int open = tabs.stream().filter(Shown::open).map(s -> s.tab().colour()).findFirst().orElse(Colours.PALETTE.get("all"));
		boolean all = tabs.stream().filter(Shown::open).anyMatch(s -> s.tab().id().isEmpty());
		int h = c.layout().height;
		int stripTop = y1 - 1 - h;
		lines(g, font, c, x0, stripTop - 1, all ? -1 : open);
		strip(g, font, c, x0, stripTop, x1, tabs, hidden);
		g.disableScissor();
	}

	/** The strip's tabs in order and the count behind "+N": the server's, or the samples. */
	private static int tabs(Config c, List<Shown> out) {
		RoomState state = ChatRoomsClient.STATE;
		var rooms = state.rooms();
		if (rooms.isPresent() && !rooms.get().rooms().isEmpty()) {
			for (String id : state.tabs()) {
				String label = id.isEmpty() ? "All" : rooms.get().rooms().stream().filter(r -> r.id().equals(id)).findFirst()
						.map(r -> Protocol.displayLabel(r.label())).orElse(id);
				String kind = rooms.get().rooms().stream().filter(r -> r.id().equals(id)).findFirst()
						.map(Protocol.Room::knownKind).orElse("other");
				int colour = id.isEmpty() ? c.colours().getOrDefault("all", Colours.PALETTE.get("all")) : c.colourOf(id, kind);
				out.add(new Shown(new Strip.Tab(id, label, colour, state.unread(id)), id.equals(state.active())));
			}
			return state.hidden();
		}
		out.add(new Shown(new Strip.Tab("", "All", c.colours().getOrDefault("all", Colours.PALETTE.get("all")), 0), false));
		int hidden = 0;
		for (TabRows.Sample s : TabRows.SAMPLES) {
			if (s.serverHidden()) {
				hidden++;
				continue;
			}
			int colour = c.colours().getOrDefault(s.kind(), Colours.PALETTE.get("other"));
			out.add(new Shown(new Strip.Tab(s.id(), s.label(), colour, s.unread()), s.id().equals(SAMPLE_OPEN)));
		}
		return hidden;
	}

	/** The sample lines, bottom one just above the strip, each filled as the tint fills the real chat's. */
	private static void lines(GuiGraphicsExtractor g, Font font, Config c, int x0, int bottom, int openColour) {
		double tint = openColour < 0 ? 0 : c.tint().fraction;
		int fill = openColour < 0 ? 0 : Colours.fill(openColour, tint);
		int alpha = openColour < 0 ? Colours.BASE_ALPHA : Colours.lineAlpha(openColour, tint);
		for (int i = 0; i < LINES.length; i++) {
			int y = bottom - (LINES.length - i) * LINE;
			g.fill(x0, y, x0 + CHAT_WIDTH, y + LINE, (alpha << 24) | (tint > 0 ? fill : 0));
			if (c.tagBar()) {
				g.fill(x0, y, x0 + 2, y + LINE, 0xff000000 | (openColour < 0 ? 0x9a9a9a : openColour));
			}
			int x = x0 + 4;
			g.text(font, "[", x, y + 1, 0xff555555);
			x += font.width("[");
			g.text(font, LINES[i][0], x, y + 1, 0xff55ffff);
			x += font.width(LINES[i][0]);
			g.text(font, "] ", x, y + 1, 0xff555555);
			x += font.width("] ");
			g.text(font, LINES[i][1], x, y + 1, 0xffffffff);
		}
	}

	private static void strip(GuiGraphicsExtractor g, Font font, Config c, int x0, int y, int x1, List<Shown> tabs, int hidden) {
		Strip.Canvas canvas = new Strip.Canvas() {
			@Override
			public void fill(int ax, int ay, int bx, int by, int argb) {
				g.fill(ax + x0 - 2, ay, bx + x0 - 2, by, argb);
			}

			@Override
			public void text(String s, int x, int ty, int rgb, boolean shadow) {
				g.text(font, s, x + x0 - 2, ty, 0xff000000 | rgb, shadow);
			}

			@Override
			public int width(String s) {
				return font.width(s);
			}
		};
		// The send-to label sits at the right, and the strip ends before it, as the real one does (fitted, with "+N"
		// and the gear pinned, and arrows if it overflows).
		Shown target = c.sendHint() ? tabs.stream().filter(s -> !s.tab().id().isEmpty() && sendable(s.tab().id())).findFirst()
				.orElse(null) : null;
		String name = target == null ? "" : target.tab().label();
		int hintW = target == null ? 0 : font.width("to: ") + font.width(name) + 8;
		int limit = (x1 - x0) - hintW;
		int open = 0;
		List<Integer> widths = new ArrayList<>();
		for (int i = 0; i < tabs.size(); i++) {
			widths.add(Strip.tabWidth(tabs.get(i).tab(), tabs.get(i).open(), c, font::width));
			if (tabs.get(i).open()) {
				open = i;
			}
		}
		if (c.mouseOver()) {
			// Expand on hover, the mouse away: the slim strip, as chat shows it until you point at it.
			Strip.Tab openTab = tabs.get(open).tab();
			List<Strip.Tab> others = new ArrayList<>();
			for (Shown s : tabs) {
				if (!s.open()) {
					others.add(s.tab());
				}
			}
			Strip.paintSlim(canvas, y, openTab, others, c);
		} else {
			int more = hidden > 0 ? Strip.moreWidth(hidden, c, font::width) : 0;
			Strip.Fit fit = Strip.fit(widths, more, true, c, limit, 0, open);
			for (int k = 0; k < fit.shown().size(); k++) {
				Shown s = tabs.get(fit.shown().get(k));
				Strip.paintTab(canvas, fit.tabs().get(k), y, s.tab(), s.open(), false, c);
			}
			if (fit.left() != null) {
				Strip.paintArrow(canvas, fit.left(), y, "<", fit.leftLive(), c);
				Strip.paintArrow(canvas, fit.right(), y, ">", fit.rightLive(), c);
			}
			if (fit.more() != null) {
				Strip.paintMore(canvas, fit.more(), y, hidden, c);
			}
			if (fit.gear() != null) {
				Strip.paintGear(canvas, fit.gear(), y, c);
			}
		}
		if (target != null) {
			int w = font.width("to: ") + font.width(name);
			int ty = y + (c.layout() == Config.Layout.STANDARD ? 3 : 1);
			g.text(font, "to: ", x1 - 4 - w, ty, 0xffaaaaaa);
			g.text(font, name, x1 - 4 - w + font.width("to: "), ty, 0xff000000 | target.tab().colour());
		}
	}

	/** The room the server sends typing to (its send room), or the sample's Network. */
	private static boolean sendable(String id) {
		var rooms = ChatRoomsClient.STATE.rooms();
		if (rooms.isPresent() && !rooms.get().rooms().isEmpty()) {
			return id.equals(rooms.get().sendRoom());
		}
		return id.equals(SAMPLE_OPEN);
	}
}
