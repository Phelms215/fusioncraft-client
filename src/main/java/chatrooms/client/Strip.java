package chatrooms.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The tab strip's geometry and paint, exactly as the approved design draws it. Plain Java with no Minecraft classes:
 * it draws through a Canvas, which the game backs with its GUI fills and font, and tests back with a recorder.
 * Coordinates are GUI pixels; a fill is [x1, x2) by [y1, y2).
 */
public final class Strip {
	private Strip() {
	}

	/** The colour of the "+N" and gear tabs. */
	public static final int MORE_COLOUR = 0x9aa0a8;
	private static final int TEXT = 0xc8ccd2;
	private static final int TEXT_HOVER = 0xe6e6e6;
	private static final int TEXT_OPEN = 0xffffff;
	private static final int BADGE_TEXT = 0x141414;
	private static final int GEAR = 0xd8d8d8;
	/** How far the strip's bottom edge sits above the screen's: the input box is below it. */
	public static final int BOTTOM = 18;
	/** The gear glyph, 7 x 7. */
	private static final String[] GEAR_SHAPE = {"..#.#..", ".#####.", "##...##", ".#...#.", "##...##", ".#####.", "..#.#.."};

	public interface Canvas {
		void fill(int x1, int y1, int x2, int y2, int argb);

		void text(String s, int x, int y, int rgb, boolean shadow);

		int width(String s);
	}

	/** One room's tab: unread 0 shows no badge (the open tab never shows one). */
	public record Tab(String id, String label, int colour, int unread) {
	}

	/** Where a tab sits in the strip, and which of its ends are rounded (1 px corners) and whether a divider follows. */
	public record Placed(int x, int w, boolean roundLeft, boolean roundRight, boolean divider) {
	}

	public static int top(int screenHeight, Config c) {
		return screenHeight - BOTTOM - c.layout().height;
	}

	/** A pill (standard layout, badges) or a bare number (compact, or numbers). */
	static boolean pill(Config c) {
		return c.layout() == Config.Layout.STANDARD && c.unread() == Config.Unread.BADGES;
	}

	public static int badgeWidth(String n, Config c, ToIntFunction<String> width) {
		return width.applyAsInt(n) + (pill(c) ? 4 : 0);
	}

	/** A room tab's width: its label plus padding, plus its badge and 3 px if it shows one. */
	public static int tabWidth(Tab t, boolean open, Config c, ToIntFunction<String> width) {
		int w = width.applyAsInt(t.label()) + c.layout().padding;
		if (t.unread() > 0 && !open && c.badges()) {
			w += badgeWidth(RoomState.badge(t.unread()), c, width) + 3;
		}
		return w;
	}

	/** A collapsed tab's padding, both sides together: the design's 3 a side, or the layout's own if that's less. */
	static int letterPad(Config c) {
		return Math.min(6, c.layout().padding);
	}

	/** A tab as its letter, the strip's collapsed form: the label's first character; its colour and count stay. */
	public static Tab letter(Tab t) {
		String l = t.label().isEmpty() ? "?" : t.label().substring(0, Character.charCount(t.label().codePointAt(0)));
		return new Tab(t.id(), l, t.colour(), t.unread());
	}

	/** Whether every room tab fits whole within limit, with "+N" and the gear: then nothing collapses or scrolls. */
	public static boolean fitsWhole(List<Integer> widths, int moreW, boolean gear, Config c, int limit) {
		int total = 2;
		for (int w : widths) {
			total += w + c.gap();
		}
		return total + (moreW > 0 ? moreW + c.gap() : 0) + (gear ? c.layout().height : 0) <= limit;
	}

	/** The collapsed strip's widths: tab whole is whole, every other one its letter (with its badge, as a whole tab). */
	public static List<Integer> collapsedWidths(List<Tab> tabs, int whole, int open, Config c, ToIntFunction<String> width) {
		List<Integer> out = new ArrayList<>();
		for (int k = 0; k < tabs.size(); k++) {
			out.add(k == whole ? tabWidth(tabs.get(k), k == open, c, width)
					: tabWidth(letter(tabs.get(k)), k == open, c, width) - c.layout().padding + letterPad(c));
		}
		return out;
	}

	/**
	 * The collapsed strip's whole tab, the stretch of the row (zoneLeft to zoneRight) where the pointer keeps it whole,
	 * and anchor: the x its letter had when it was pointed at, where it stays (-1: not pointed at). Off the row, it's the
	 * open tab with no zone.
	 */
	public record Hover(int whole, int zoneLeft, int zoneRight, int anchor) {
		boolean holds(int x) {
			return x >= zoneLeft && x < zoneRight;
		}
	}

	/**
	 * The collapsed strip laid out with tab whole whole. When it was pointed at (anchor 0 or more), it and everything
	 * after it move right so it starts where its letter was: making it whole shrinks a whole tab to its left, which would
	 * otherwise slide it out from under the pointer, and a click there would open the next tab. The move is cut so the
	 * strip still ends within limit.
	 */
	public static List<Placed> collapsedPlace(List<Tab> tabs, int whole, int open, int moreW, boolean gear, Config c,
			ToIntFunction<String> width, int limit, int anchor) {
		List<Placed> p = place(collapsedWidths(tabs, whole, open, c, width), moreW, gear, c);
		int d = shift(p, whole, anchor, limit);
		if (d == 0) {
			return p;
		}
		List<Placed> out = new ArrayList<>();
		for (int i = 0; i < p.size(); i++) {
			Placed q = p.get(i);
			out.add(i >= whole ? new Placed(q.x() + d, q.w(), q.roundLeft(), q.roundRight(), q.divider()) : q);
		}
		return out;
	}

	/** How far right tab whole moves: to its anchor, but no further than keeps the strip's last piece within limit. */
	public static int shift(List<Placed> placed, int whole, int anchor, int limit) {
		if (anchor < 0 || whole < 0 || whole >= placed.size()) {
			return 0;
		}
		Placed last = placed.get(placed.size() - 1);
		return Math.max(0, Math.min(anchor - placed.get(whole).x(), limit - (last.x() + last.w())));
	}

	/**
	 * Which tab is whole in the collapsed strip: the one under the pointer in the strip as drawn (shown's whole tab, at
	 * its anchor), so the player gets what they point at. It's laid out to stay where its letter was (collapsedPlace),
	 * and stays whole while the pointer is in the zone of its letter and its whole tab. Off the row (pointerX -1), or on
	 * nothing, the open tab.
	 */
	public static Hover hover(List<Tab> tabs, int open, int moreW, boolean gear, Config c, ToIntFunction<String> width,
			int limit, int pointerX, Hover shown) {
		if (pointerX < 0) {
			return new Hover(open, -1, -1, -1);
		}
		if (shown != null && shown.holds(pointerX)) {
			return shown;
		}
		int drawn = shown == null ? open : shown.whole();
		List<Placed> now = collapsedPlace(tabs, drawn, open, moreW, gear, c, width, limit, shown == null ? -1 : shown.anchor());
		for (int k = 0; k < tabs.size(); k++) {
			Placed p = now.get(k);
			if (pointerX >= p.x() && pointerX < p.x() + p.w()) {
				Placed then = collapsedPlace(tabs, k, open, moreW, gear, c, width, limit, p.x()).get(k);
				return new Hover(k, Math.min(p.x(), then.x()), Math.max(p.x() + p.w(), then.x() + then.w()), p.x());
			}
		}
		return new Hover(open, -1, -1, -1);
	}

	/** The fit with the room tabs from index fromTab on, and "+N" and the gear, moved right by d. */
	public static Fit shifted(Fit f, int fromTab, int d) {
		if (d == 0) {
			return f;
		}
		List<Placed> tabs = new ArrayList<>();
		for (int i = 0; i < f.tabs().size(); i++) {
			Placed q = f.tabs().get(i);
			tabs.add(f.shown().get(i) >= fromTab ? new Placed(q.x() + d, q.w(), q.roundLeft(), q.roundRight(), q.divider()) : q);
		}
		Placed more = f.more() == null ? null : new Placed(f.more().x() + d, f.more().w(), f.more().roundLeft(), f.more().roundRight(), false);
		Placed gear = f.gear() == null ? null : new Placed(f.gear().x() + d, f.gear().w(), true, true, false);
		return new Fit(f.shown(), tabs, f.left(), f.right(), f.leftLive(), f.rightLive(), more, gear, f.offset(), f.maxOffset());
	}

	public static int moreWidth(int hidden, Config c, ToIntFunction<String> width) {
		return width.applyAsInt("+" + hidden) + c.layout().padding;
	}

	/**
	 * Lays tabs out left to right from x 2: the room tabs' widths, then "+N" if any rooms are hidden, then the gear if
	 * shown. With a gap every tab is rounded at both ends; joined (gap 0), only the strip's two ends are, and each room
	 * tab but the last joined one gets a divider. "+N" and the gear are always rounded on the right.
	 */
	public static List<Placed> place(List<Integer> tabWidths, int moreWidth, boolean gear, Config c) {
		List<Placed> out = new ArrayList<>();
		boolean gapped = c.gap() > 0;
		boolean more = moreWidth > 0;
		int x = 2;
		int n = tabWidths.size();
		for (int i = 0; i < n; i++) {
			int w = tabWidths.get(i);
			boolean last = i == n - 1 && !more;
			out.add(new Placed(x, w, gapped || i == 0, gapped || last, !gapped && !last && c.tabStyle() != Config.TabStyle.TEXT_ONLY));
			x += w + c.gap();
		}
		if (more) {
			out.add(new Placed(x, moreWidth, gapped, true, false));
			x += moreWidth + c.gap();
		}
		if (gear) {
			out.add(new Placed(x, c.layout().height, true, true, false));
		}
		return out;
	}

	/** A room tab, as the approved design draws it. */
	public static void paintTab(Canvas g, Placed p, int y, Tab t, boolean open, boolean hover, Config c) {
		paintTab(g, p, y, t, open, hover, c, c.layout().padding);
	}

	/** A collapsed tab: its letter on its colour line, with its badge; the open one keeps its wash and rim. */
	public static void paintLetter(Canvas g, Placed p, int y, Tab t, boolean open, boolean hover, Config c) {
		paintTab(g, p, y, letter(t), open, hover, c, letterPad(c));
	}

	private static void paintTab(Canvas g, Placed p, int y, Tab t, boolean open, boolean hover, Config c, int pad) {
		int h = c.layout().height;
		body(g, p, y, h, t.colour(), open, hover, c);
		if (p.divider()) {
			g.fill(p.x() + p.w() - 1, y + 2, p.x() + p.w(), y + h - 2, argb(110, 0x000000));
		}
		int tx = p.x() + pad / 2;
		int ty = y + (c.layout() == Config.Layout.STANDARD ? 3 : 1);
		g.text(t.label(), tx, ty, open ? TEXT_OPEN : hover ? TEXT_HOVER : TEXT, true);
		if (t.unread() > 0 && !open && c.badges()) {
			String n = RoomState.badge(t.unread());
			int bx = tx + g.width(t.label()) + 3;
			if (pill(c)) {
				int bw = g.width(n) + 3;
				int by = y + 2;
				rounded(g, bx, by, bw, 9, 0, 9, argb(255, t.colour()), true, true);
				g.text(n, bx + 2, by + 1, BADGE_TEXT, false);
			} else {
				g.text(n, bx, ty, t.colour(), true);
			}
		}
	}

	/** The "+N" tab: the rooms waiting behind "more". */
	public static void paintMore(Canvas g, Placed p, int y, int hidden, Config c) {
		body(g, p, y, c.layout().height, MORE_COLOUR, false, false, c);
		g.text("+" + hidden, p.x() + c.layout().padding / 2, y + (c.layout() == Config.Layout.STANDARD ? 3 : 1), TEXT, true);
	}

	/** The gear tab: the settings. */
	public static void paintGear(Canvas g, Placed p, int y, Config c) {
		int h = c.layout().height;
		body(g, p, y, h, MORE_COLOUR, false, false, c);
		int gx = p.x() + (p.w() - 7) / 2;
		int gy = y + (h - 7) / 2 - (c.layout() == Config.Layout.STANDARD ? 1 : 0);
		for (int pass = 0; pass < 2; pass++) {
			int off = pass == 0 ? 1 : 0;
			int col = pass == 0 ? argb(255, 0x000000) : argb(255, GEAR);
			for (int j = 0; j < 7; j++) {
				for (int i = 0; i < 7; i++) {
					if (GEAR_SHAPE[j].charAt(i) == '#') {
						g.fill(gx + i + off, gy + j + off, gx + i + off + 1, gy + j + off + 1, col);
					}
				}
			}
		}
	}

	/** The arrows' text when there's nothing beyond them. */
	private static final int ARROW_DIM = 0x6a6e74;

	/**
	 * The chat-open strip fitted into x 2..limit (the hotbar's left end, centre - 93, when 26.4 draws the hotbar over the
	 * chat screen; else the "to:" hint's left). The room tabs sit in a window from x 2; pinned after it come "<" and
	 * ">" (only when the strip overflows), "+N" and the gear, so the settings are always one click away.
	 *
	 * @param shown the room tabs' indexes in view, left to right
	 * @param tabs where each shown tab sits, in the same order
	 * @param left and right: the arrows, null when the strip fits; leftLive and rightLive: whether there's more that way
	 * @param offset how many tabs are scrolled off on the left; maxOffset the most that shows the last tab
	 */
	public record Fit(List<Integer> shown, List<Placed> tabs, Placed left, Placed right, boolean leftLive, boolean rightLive,
			Placed more, Placed gear, int offset, int maxOffset) {
	}

	/**
	 * Fits the strip. offset is the player's scroll (tabs off on the left), clamped; pullTo, if 0 or more, is a tab just
	 * opened: the offset becomes the least one that shows it whole.
	 */
	public static Fit fit(List<Integer> widths, int moreW, boolean gear, Config c, int limit, int offset, int pullTo) {
		int h = c.layout().height;
		int gap = c.gap();
		boolean gapped = gap > 0;
		int n = widths.size();
		int pinned = (moreW > 0 ? moreW + gap : 0) + (gear ? h : 0);
		int total = 2;
		for (int w : widths) {
			total += w + gap;
		}
		boolean overflow = total + pinned > limit;
		int arrowW = h - 2;
		int roomFor = limit - 2 - pinned - (overflow ? 2 * (arrowW + gap) : 0);
		int maxOffset = overflow ? leastOffset(widths, gap, roomFor, n - 1) : 0;
		int off = pullTo >= 0 && overflow ? leastOffset(widths, gap, roomFor, pullTo) : offset;
		off = overflow ? Math.max(0, Math.min(off, maxOffset)) : 0;
		List<Integer> shown = fits(widths, gap, roomFor, off);
		List<Placed> placed = new ArrayList<>();
		boolean pinnedFollows = !overflow && (moreW > 0 || gear);
		int x = 2;
		for (int k = 0; k < shown.size(); k++) {
			int w = widths.get(shown.get(k));
			boolean last = k == shown.size() - 1;
			boolean rr = gapped || last && !pinnedFollows;
			placed.add(new Placed(x, w, gapped || k == 0, rr, !gapped && !rr && c.tabStyle() != Config.TabStyle.TEXT_ONLY));
			x += w + gap;
		}
		Placed left = null;
		Placed right = null;
		boolean leftLive = false;
		boolean rightLive = false;
		if (overflow) {
			x = 2 + roomFor;
			left = new Placed(x, arrowW, true, true, false);
			x += arrowW + gap;
			right = new Placed(x, arrowW, true, true, false);
			x += arrowW + gap;
			leftLive = off > 0;
			rightLive = !shown.isEmpty() && shown.get(shown.size() - 1) < n - 1;
		}
		Placed more = null;
		if (moreW > 0) {
			more = new Placed(x, moreW, gapped || overflow, true, false);
			x += moreW + gap;
		}
		Placed gearAt = gear ? new Placed(x, h, true, true, false) : null;
		return new Fit(shown, placed, left, right, leftLive, rightLive, more, gearAt, off, maxOffset);
	}

	/** The tabs from start that fit in roomFor, left to right (at least the start tab, even if it alone is too wide). */
	static List<Integer> fits(List<Integer> widths, int gap, int roomFor, int start) {
		List<Integer> out = new ArrayList<>();
		int x = 2;
		for (int i = start; i < widths.size(); i++) {
			if (x + widths.get(i) > 2 + roomFor && !out.isEmpty()) {
				break;
			}
			out.add(i);
			x += widths.get(i) + gap;
			if (x > 2 + roomFor) {
				break;
			}
		}
		return out;
	}

	/** The least offset whose window shows tab target whole (target itself if none does). */
	static int leastOffset(List<Integer> widths, int gap, int roomFor, int target) {
		for (int o = 0; o <= target; o++) {
			List<Integer> f = fits(widths, gap, roomFor, o);
			int x = 2;
			for (int i : f) {
				x += widths.get(i) + gap;
			}
			if (f.contains(target) && x - gap <= 2 + roomFor) {
				return o;
			}
		}
		return Math.max(0, target);
	}

	/** An arrow tab: "<" or ">", white with more that way, dim at the end. */
	public static void paintArrow(Canvas g, Placed p, int y, String arrow, boolean live, Config c) {
		body(g, p, y, c.layout().height, MORE_COLOUR, false, false, c);
		g.text(arrow, p.x() + (p.w() - g.width(arrow)) / 2, y + (c.layout() == Config.Layout.STANDARD ? 3 : 1),
				live ? TEXT_OPEN : ARROW_DIM, true);
	}

	/**
	 * "+N"'s list: where row k sits, stacked upward from the strip and wrapping into another column to the right
	 * before it would leave the screen's top. Returns {x, y}.
	 */
	public static int[] listRow(int k, int stripY, int rowW, Config c) {
		int h = c.layout().height;
		int perColumn = Math.max(1, (stripY - 2) / (h + 1));
		int column = k / perColumn;
		return new int[] {2 + column * (rowW + 2), stripY - (k % perColumn + 1) * (h + 1)};
	}

	// ---------------------------------------------------------------- hiding: the HUD corner strip and the slim strip

	/** The pills' grey "+N" when they don't all fit. */
	private static final int MORE_PILL = 0x9aa0a8;

	/**
	 * How much of the HUD corner strip shows with chat closed (0 to 1), before the corner opacity: chat_open never;
	 * always; toggle by the key; auto_hide for its seconds after the last activity (a line, or a tab change), then
	 * fading out over a second, as vanilla's chat lines do.
	 */
	public static double hudAlpha(Config c, boolean toggledOn, long ticksSinceActivity) {
		return switch (c.hiding()) {
			case CHAT_OPEN -> 0;
			case ALWAYS -> 1;
			case TOGGLE -> toggledOn ? 1 : 0;
			case AUTO_HIDE -> {
				long shown = c.autoHideSeconds() * 20L;
				if (ticksSinceActivity <= shown) {
					yield 1;
				}
				yield Math.max(0, 1 - (ticksSinceActivity - shown) / 20.0);
			}
		};
	}

	/** A canvas whose fills and text are faded by f (0 to 1). */
	public static Canvas faded(Canvas g, double f) {
		if (f >= 1) {
			return g;
		}
		return new Canvas() {
			@Override
			public void fill(int x1, int y1, int x2, int y2, int argb) {
				int a = (int) Math.round((argb >>> 24) * f);
				if (a > 0) {
					g.fill(x1, y1, x2, y2, a << 24 | argb & 0xffffff);
				}
			}

			@Override
			public void text(String s, int x, int y, int rgb, boolean shadow) {
				int a = (int) Math.round(255 * f);
				if (a > 3) { // the game skips text this faint anyway
					g.text(s, x, y, a << 24 | rgb & 0xffffff, shadow);
				}
			}

			@Override
			public int width(String s) {
				return g.width(s);
			}
		};
	}

	/**
	 * The HUD corner strip with chat closed, fitted into x 2..limit (limit = centre - 120, so the offhand slot's space
	 * stays free whether it shows or not), its bottom 3 px above the screen's: the open tab (compact) with its label,
	 * then a pill per room with unread lines, as many as fit, then a grey "+N" for the rest. If the label can't fit
	 * beside one pill, the open room is a 6 px colour block instead. Pills only with corner badges on. Returns the end x.
	 */
	public static int paintHud(Canvas g, int screenH, int limit, Tab open, List<Tab> unread, Config c) {
		Config compact = c.toBuilder().layout(Config.Layout.COMPACT).build();
		int h = compact.layout().height;
		int y = screenH - 14;
		List<Tab> pills = c.cornerBadges() ? unread : List.of();
		int labelW = g.width(open.label()) + compact.layout().padding;
		int first = pills.isEmpty() ? 0 : pillWidth(g, RoomState.badge(pills.get(0).unread())) + 2;
		int x = 2;
		if (2 + labelW + 3 + first <= limit) {
			body(g, new Placed(x, labelW, true, true, false), y, h, open.colour(), true, false, compact);
			g.text(open.label(), x + compact.layout().padding / 2, y + 1, TEXT_OPEN, true);
			x += labelW + 3;
		} else {
			rounded(g, x, y, 6, h, 0, h, argb(255, open.colour()), true, true);
			x += 6 + 3;
		}
		int shown = 0;
		for (int i = 0; i < pills.size(); i++) {
			String t = RoomState.badge(pills.get(i).unread());
			int rest = pills.size() - i - 1;
			int moreW = rest > 0 ? pillWidth(g, "+" + rest) + 2 : 0;
			if (x + pillWidth(g, t) + moreW > limit) {
				break;
			}
			pill(g, x, y + 1, t, pills.get(i).colour());
			x += pillWidth(g, t) + 2;
			shown++;
		}
		if (shown < pills.size()) {
			String more = "+" + (pills.size() - shown);
			pill(g, x, y + 1, more, MORE_PILL);
			x += pillWidth(g, more) + 2;
		}
		return x;
	}

	private static int pillWidth(Canvas g, String t) {
		return g.width(t) + 3;
	}

	private static void pill(Canvas g, int x, int y, String t, int colour) {
		rounded(g, x, y, pillWidth(g, t), 9, 0, 9, argb(255, colour), true, true);
		g.text(t, x + 2, y + 1, BADGE_TEXT, false);
	}

	/**
	 * The slim strip (mouse-over, chat open, the mouse away): the open tab in full, then each other room as a 10 x 3
	 * tick in its colour along the strip's bottom, brighter with unread lines. Returns the end x.
	 */
	public static int paintSlim(Canvas g, int y, Tab open, List<Tab> others, Config c) {
		int h = c.layout().height;
		int w = g.width(open.label()) + c.layout().padding;
		paintTab(g, new Placed(2, w, true, true, false), y, new Tab(open.id(), open.label(), open.colour(), 0), true, false, c);
		int x = 2 + w + 4;
		for (Tab t : others) {
			g.fill(x, y + h - 4, x + 10, y + h - 1, argb(t.unread() > 0 ? 255 : 120, t.colour()));
			x += 13;
		}
		return x;
	}

	/** A tab's body: black (or, open, black washed 0.30 toward its colour), its colour bar, and the open tab's rim. */
	private static void body(Canvas g, Placed p, int y, int h, int colour, boolean open, boolean hover, Config c) {
		boolean textOnly = c.tabStyle() == Config.TabStyle.TEXT_ONLY;
		int a = c.tabStyle().bodyAlpha;
		int body;
		if (open) {
			body = textOnly ? 0 : argb(Math.max(a, 150), Colours.mix(0x000000, colour, 0.30));
		} else {
			body = argb(Math.min(255, a + (hover ? 40 : 0)), 0x000000);
		}
		rounded(g, p.x(), y, p.w(), h, 0, h, body, p.roundLeft(), p.roundRight());
		int bar = c.layout() == Config.Layout.STANDARD ? 2 : 1;
		int barAlpha = open ? 255 : textOnly ? 110 : 150;
		rounded(g, p.x(), y, p.w(), h, h - bar, h, argb(barAlpha, colour), p.roundLeft(), p.roundRight());
		if (open && !textOnly) {
			rounded(g, p.x(), y, p.w(), h, 0, 1, argb(200, colour), p.roundLeft(), p.roundRight());
		}
	}

	/**
	 * Fills rows [from, to) of a w x h box at (x, y), leaving its corner pixels clear where the ends are rounded: the
	 * design's 1 px corners. Nothing is drawn at alpha 0.
	 */
	static void rounded(Canvas g, int x, int y, int w, int h, int from, int to, int argb, boolean left, boolean right) {
		if ((argb >>> 24) == 0 || from >= to) {
			return;
		}
		for (int row : new int[] {0, h - 1}) {
			if (row >= from && row < to) {
				g.fill(x + (left ? 1 : 0), y + row, x + w - (right ? 1 : 0), y + row + 1, argb);
			}
		}
		int a = Math.max(from, 1);
		int b = Math.min(to, h - 1);
		if (a < b) {
			g.fill(x, y + a, x + w, y + b, argb);
		}
	}

	static int argb(int alpha, int rgb) {
		return (alpha & 0xff) << 24 | rgb & 0xffffff;
	}
}
