package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The strip's layout and paint against the approved design's numbers, on a tiny compositing raster. */
class StripTest {
	/** A 6 px-per-character font, so widths are easy to check by hand. */
	private static int width(String s) {
		return s.length() * 6;
	}

	private static Config style(Config.Layout layout, int gap, Config.TabStyle tabStyle) {
		return Config.DEFAULTS.toBuilder().layout(layout).gap(gap).tabStyle(tabStyle).build();
	}

	private static final Config STANDARD = style(Config.Layout.STANDARD, 2, Config.TabStyle.TRANSLUCENT);
	private static final Config COMPACT = style(Config.Layout.COMPACT, 2, Config.TabStyle.TRANSLUCENT);

	/** Composites ARGB fills "over" each other, as the game's GUI does, and records text. */
	static final class Raster implements Strip.Canvas {
		final int w;
		final int h;
		final double[][] px;
		final List<String> texts = new ArrayList<>();

		Raster(int w, int h) {
			this.w = w;
			this.h = h;
			this.px = new double[w * h][4];
		}

		@Override
		public void fill(int x1, int y1, int x2, int y2, int argb) {
			double sa = (argb >>> 24) / 255.0;
			for (int y = Math.max(0, y1); y < Math.min(h, y2); y++) {
				for (int x = Math.max(0, x1); x < Math.min(w, x2); x++) {
					double[] d = px[y * w + x];
					double oa = sa + d[3] * (1 - sa);
					for (int i = 0; i < 3; i++) {
						double sc = (argb >> (16 - 8 * i)) & 0xff;
						d[i] = oa == 0 ? 0 : (sc * sa + d[i] * d[3] * (1 - sa)) / oa;
					}
					d[3] = oa;
				}
			}
		}

		@Override
		public void text(String s, int x, int y, int rgb, boolean shadow) {
			texts.add(s + "@" + x + "," + y + " " + String.format("%06x", rgb & 0xffffff) + (shadow ? "" : " flat"));
		}

		@Override
		public int width(String s) {
			return StripTest.width(s);
		}

		int alpha(int x, int y) {
			return (int) Math.round(px[y * w + x][3] * 255);
		}

		int rgb(int x, int y) {
			double[] d = px[y * w + x];
			return (int) Math.round(d[0]) << 16 | (int) Math.round(d[1]) << 8 | (int) Math.round(d[2]);
		}
	}

	@Test
	void widthsAreLabelPaddingAndBadge() {
		Strip.Tab network = new Strip.Tab("network", "Network", 0x60a5fa, 3);
		assertEquals(42 + 10 + (6 + 4) + 3, Strip.tabWidth(network, false, STANDARD, StripTest::width), "label, padding, badge and 3");
		assertEquals(42 + 10, Strip.tabWidth(network, true, STANDARD, StripTest::width), "the open tab shows no badge");
		assertEquals(42 + 6 + 6 + 3, Strip.tabWidth(network, false, COMPACT, StripTest::width), "compact: smaller padding, a bare number");
		assertEquals(12 + 10, Strip.moreWidth(2, STANDARD, StripTest::width));
	}

	@Test
	void withAGapEveryTabIsRoundedAndSpaced() {
		List<Strip.Placed> p = Strip.place(List.of(20, 30, 40), 0, true, STANDARD);
		assertEquals(4, p.size());
		assertEquals(List.of(2, 24, 56, 98), p.stream().map(Strip.Placed::x).toList());
		assertEquals(14, p.get(3).w(), "the gear is square");
		assertTrue(p.stream().allMatch(t -> t.roundLeft() && t.roundRight() && !t.divider()));
	}

	@Test
	void joinedTabsShareEdgesWithDividers() {
		Config joined = style(Config.Layout.STANDARD, 0, Config.TabStyle.TRANSLUCENT);
		List<Strip.Placed> p = Strip.place(List.of(20, 30), 22, false, joined);
		assertEquals(List.of(2, 22, 52), p.stream().map(Strip.Placed::x).toList());
		assertTrue(p.get(0).roundLeft() && !p.get(0).roundRight() && p.get(0).divider());
		assertTrue(!p.get(1).roundLeft() && !p.get(1).roundRight() && p.get(1).divider(), "+N follows, so the last room isn't the end");
		assertTrue(!p.get(2).roundLeft() && p.get(2).roundRight() && !p.get(2).divider(), "+N ends the strip");
		Config textOnly = style(Config.Layout.STANDARD, 0, Config.TabStyle.TEXT_ONLY);
		assertFalse(Strip.place(List.of(20, 30), 0, false, textOnly).get(0).divider(), "no dividers in text only");
	}

	@Test
	void anOpenTabIsWashedRimmedAndBarred() {
		Raster r = new Raster(30, 14);
		Strip.Placed p = new Strip.Placed(0, 30, true, true, false);
		Strip.paintTab(r, p, 0, new Strip.Tab("network", "Net", 0x60a5fa, 5), true, false, STANDARD);
		assertEquals(0, r.alpha(0, 0), "a clear corner");
		assertEquals(0, r.alpha(29, 13), "a clear corner");
		assertEquals(0x60a5fa, r.rgb(5, 13), "the bar is the room's colour, solid when open");
		assertEquals(255, r.alpha(5, 12), "and 2 px tall in standard");
		assertEquals(150, r.alpha(5, 6), "the body: at least 150 when open");
		assertEquals(Colours.mix(0x000000, 0x60a5fa, 0.30), r.rgb(5, 6), "black washed 0.30 toward the colour");
		assertTrue(r.alpha(5, 0) > 150, "the rim over the body on the top row");
		assertEquals(List.of("Net@5,3 ffffff"), r.texts, "white text, and no badge on the open tab");
	}

	@Test
	void aClosedTabWithUnreadHasAPill() {
		Raster r = new Raster(60, 14);
		Strip.Placed p = new Strip.Placed(0, 60, true, true, false);
		Strip.paintTab(r, p, 0, new Strip.Tab("events", "Ev", 0xf5c542, 7), false, false, STANDARD);
		assertEquals(128, r.alpha(5, 6), "translucent body");
		assertEquals(0x000000, r.rgb(5, 6));
		assertEquals(203, r.alpha(5, 13), "the bar at 150, over the 128 body");
		int bx = 5 + 12 + 3;
		assertEquals(0xf5c542, r.rgb(bx + 1, 2 + 4), "the pill in the room's colour");
		assertEquals(0x000000, r.rgb(bx, 2), "the pill's corner is clear, so the body shows there");
		assertEquals(128, r.alpha(bx, 2));
		assertEquals(List.of("Ev@5,3 c8ccd2", "7@" + (bx + 2) + ",3 141414 flat"), r.texts);
	}

	@Test
	void hoverLiftsTheBodyAndCompactUsesABareNumber() {
		Raster r = new Raster(60, 11);
		Strip.Placed p = new Strip.Placed(0, 60, true, true, false);
		Strip.paintTab(r, p, 0, new Strip.Tab("events", "Ev", 0xf5c542, 7), false, true, COMPACT);
		assertEquals(168, r.alpha(5, 5), "128 + 40 on hover");
		assertEquals(219, r.alpha(5, 10), "a 1 px bar in compact, at 150 over the 168 body");
		assertEquals(168, r.alpha(5, 9), "the row above it is body");
		assertEquals(List.of("Ev@3,1 e6e6e6", "7@18,1 f5c542"), r.texts);
	}

	@Test
	void numbersModeDrawsABareNumberInStandardToo() {
		Config numbers = Config.DEFAULTS.toBuilder().unread(Config.Unread.NUMBERS).build();
		Strip.Tab t = new Strip.Tab("events", "Ev", 0xf5c542, 7);
		assertEquals(12 + 10 + 6 + 3, Strip.tabWidth(t, false, numbers, StripTest::width), "no pill padding");
		Raster r = new Raster(60, 14);
		Strip.paintTab(r, new Strip.Placed(0, 60, true, true, false), 0, t, false, false, numbers);
		assertEquals(List.of("Ev@5,3 c8ccd2", "7@20,3 f5c542"), r.texts);
		Config off = Config.DEFAULTS.toBuilder().unread(Config.Unread.OFF).build();
		assertEquals(12 + 10, Strip.tabWidth(t, false, off, StripTest::width), "off: no count at all");
	}

	@Test
	void eachHidingModeShowsTheCornerStripItsWay() {
		Config d = Config.DEFAULTS;
		assertEquals(0.0, Strip.hudAlpha(d, true, 0), "chat open: never on the HUD");
		assertEquals(1.0, Strip.hudAlpha(d.toBuilder().hiding(Config.Hiding.ALWAYS).build(), false, 99999));
		Config toggle = d.toBuilder().hiding(Config.Hiding.TOGGLE).build();
		assertEquals(1.0, Strip.hudAlpha(toggle, true, 99999));
		assertEquals(0.0, Strip.hudAlpha(toggle, false, 0));
		Config auto = d.toBuilder().hiding(Config.Hiding.AUTO_HIDE).autoHideSeconds(5).build();
		assertEquals(1.0, Strip.hudAlpha(auto, false, 100), "5 s after activity: still full");
		assertEquals(0.5, Strip.hudAlpha(auto, false, 110), 1e-9, "then fading over a second");
		assertEquals(0.0, Strip.hudAlpha(auto, false, 121), "then gone");
	}

	@Test
	void aFadedCanvasScalesAlphaAndDropsWhatVanishes() {
		Raster r = new Raster(4, 1);
		Strip.Canvas half = Strip.faded(r, 0.5);
		half.fill(0, 0, 1, 1, 0xff112233);
		Strip.faded(r, 0.3).fill(1, 0, 2, 1, 0x01112233);
		half.text("x", 0, 0, 0xffffff, true);
		assertEquals(128, r.alpha(0, 0));
		assertEquals(0, r.alpha(1, 0), "alpha 1 faded to 0.3 rounds to 0: nothing drawn");
		assertEquals(List.of("x@0,0 ffffff"), r.texts);
	}

	private static final Strip.Tab NETWORK = new Strip.Tab("network", "Network", 0x60a5fa, 0);
	private static final List<Strip.Tab> UNREAD = List.of(new Strip.Tab("events", "Events", 0xf5c542, 5),
			new Strip.Tab("world", "This World", 0x4ade80, 2), new Strip.Tab("private", "Private", 0xc084fc, 1));

	@Test
	void theCornerStripFitsItsRoom() {
		Raster r = new Raster(300, 100);
		// Wide: "Network" (42) + 6 = 48 wide, then three pills of 6 + 3 = 9 each, 2 apart.
		int end = Strip.paintHud(r, 100, 200, NETWORK, UNREAD, Config.DEFAULTS);
		assertEquals(2 + 48 + 3 + 3 * (9 + 2), end);
		assertEquals(List.of("Network@5,87 ffffff", "5@55,88 141414 flat", "2@66,88 141414 flat", "1@77,88 141414 flat"), r.texts);
		assertEquals(0x60a5fa, r.rgb(10, 86 + 10), "the compact open tab's 1 px bar, in its colour");
		// Narrow: room for the label and one pill plus "+2".
		r = new Raster(300, 100);
		end = Strip.paintHud(r, 100, 2 + 48 + 3 + 9 + 2 + 15, NETWORK, UNREAD, Config.DEFAULTS);
		assertEquals(List.of("Network@5,87 ffffff", "5@55,88 141414 flat", "+2@66,88 141414 flat"), r.texts);
		// Too narrow for the label beside a pill: a 6 px colour block.
		r = new Raster(300, 100);
		Strip.paintHud(r, 100, 40, NETWORK, UNREAD, Config.DEFAULTS);
		assertEquals(0x60a5fa, r.rgb(4, 90), "the block in the open room's colour");
		assertEquals(0, r.alpha(2, 86), "with clear corners");
		assertFalse(r.texts.contains("Network@5,87 ffffff"));
		// Corner badges off: the open tab alone.
		r = new Raster(300, 100);
		Strip.paintHud(r, 100, 200, NETWORK, UNREAD, Config.DEFAULTS.toBuilder().cornerBadges(false).build());
		assertEquals(List.of("Network@5,87 ffffff"), r.texts);
	}

	@Test
	void theSlimStripIsTheOpenTabThenTicks() {
		Raster r = new Raster(200, 14);
		int end = Strip.paintSlim(r, 0, NETWORK, UNREAD.subList(0, 2), STANDARD);
		int x = 2 + 42 + 10 + 4;
		assertEquals(x + 2 * 13, end);
		assertEquals(0xf5c542, r.rgb(x + 1, 11), "a tick in the room's colour on the strip's bottom");
		assertEquals(255, r.alpha(x + 1, 11), "unread: full");
		assertEquals(0, r.alpha(x + 1, 13), "3 px tall, ending a pixel above the bottom");
		Raster quiet = new Raster(200, 14);
		Strip.paintSlim(quiet, 0, NETWORK, List.of(new Strip.Tab("near", "Near", 0x2dd4bf, 0)), STANDARD);
		assertEquals(120, quiet.alpha(x + 1, 11), "no unread: dimmer");
	}

	@Test
	void anOverflowingStripWithAllOpenScrollsToTheLastTab() {
		// Ten tabs of 40 in a 200 wide room, with "+N" (20) and the gear (14), gap 2: it overflows, so arrows (12 each).
		List<Integer> widths = java.util.Collections.nCopies(10, 40);
		Strip.Fit start = Strip.fit(widths, 20, true, STANDARD, 200, 0, 0);
		assertEquals(0, start.offset(), "All open: the view starts at the left");
		assertFalse(start.leftLive());
		assertTrue(start.rightLive(), "more beyond on the right");
		assertTrue(start.maxOffset() > 0, "the wheel and the arrows can go right");
		int pinnedAt = start.left().x();
		assertTrue(start.tabs().stream().allMatch(t -> t.x() + t.w() <= pinnedAt), "no tab under the arrows");
		// The player scrolls all the way: the last tab shows, and the open tab (All) isn't pulled back.
		Strip.Fit end = Strip.fit(widths, 20, true, STANDARD, 200, 99, -1);
		assertEquals(start.maxOffset(), end.offset(), "clamped to the most");
		assertEquals(9, (int) end.shown().get(end.shown().size() - 1), "the last tab is reachable");
		assertTrue(end.leftLive() && !end.rightLive());
		// Picking a tab pulls the least way that shows it.
		Strip.Fit picked = Strip.fit(widths, 20, true, STANDARD, 200, 0, 7);
		assertTrue(picked.shown().contains(7));
		assertTrue(picked.offset() > 0 && !Strip.fit(widths, 20, true, STANDARD, 200, picked.offset() - 1, -1).shown().contains(7)
				|| picked.shown().get(0) == 7, "the least offset that shows it");
		// The pinned order after the window: "<", ">", "+N", the gear.
		assertTrue(start.left().x() < start.right().x() && start.right().x() < start.more().x() && start.more().x() < start.gear().x());
	}

	@Test
	void aStripThatFitsHasNoArrowsAndThePinnedFollowTheTabs() {
		Strip.Fit f = Strip.fit(List.of(20, 30), 22, true, STANDARD, 400, 5, -1);
		assertEquals(0, f.offset());
		assertEquals(List.of(0, 1), f.shown());
		assertEquals(null, f.left());
		assertEquals(2 + 20 + 2 + 30 + 2, f.more().x(), "\"+N\" right after the tabs");
		assertEquals(f.more().x() + 22 + 2, f.gear().x());
	}

	@Test
	void theMoreListWrapsIntoColumnsBeforeTheTop() {
		// A strip at y 50 with 14-tall rows: (50 - 2) / 15 = 3 rows a column.
		assertEquals(List.of(2, 35), java.util.Arrays.stream(Strip.listRow(0, 50, 60, STANDARD)).boxed().toList());
		assertEquals(List.of(2, 5), java.util.Arrays.stream(Strip.listRow(2, 50, 60, STANDARD)).boxed().toList());
		assertEquals(List.of(64, 35), java.util.Arrays.stream(Strip.listRow(3, 50, 60, STANDARD)).boxed().toList(), "the next column");
	}

	@Test
	void theGearIsSevenBySeven() {
		Raster r = new Raster(14, 14);
		Strip.paintGear(r, new Strip.Placed(0, 14, true, true, false), 0, STANDARD);
		assertEquals(0xd8d8d8, r.rgb(3 + 2, 2 + 0), "the glyph's top tooth");
		assertEquals(0x000000, r.rgb(3 + 3, 2 + 3), "the hole in the middle shows the body");
	}

	@Test
	void aTabCollapsesToItsLetter() {
		assertEquals("T", Strip.letter(new Strip.Tab("world.survival", "This World", 0x4ade80, 3)).label());
		assertEquals(3, Strip.letter(new Strip.Tab("network", "Network", 0x60a5fa, 3)).unread(), "the count stays");
		assertEquals("?", Strip.letter(new Strip.Tab("x", "", 0, 0)).label());
	}

	/** The hotbar-shown strip: six tabs don't fit whole in 225, so all but one become letters, with no arrows. */
	@Test
	void theStripCollapsesInsteadOfScrolling() {
		List<Strip.Tab> tabs = List.of(new Strip.Tab("", "All", 0xc9ced6, 0), new Strip.Tab("events", "Events", 0xf5c542, 0),
				new Strip.Tab("world.s", "This World", 0x4ade80, 0), new Strip.Tab("network", "Network", 0x60a5fa, 2),
				new Strip.Tab("private", "Private", 0xc084fc, 0), new Strip.Tab("group.stonemasons", "Stonemasons", 0xf472b6, 3));
		List<Integer> whole = tabs.stream().map(t -> Strip.tabWidth(t, t.id().isEmpty(), STANDARD, StripTest::width)).toList();
		assertFalse(Strip.fitsWhole(whole, 0, true, STANDARD, 225));
		assertTrue(Strip.fitsWhole(whole, 0, true, STANDARD, 640), "with the hotbar hidden they fit, and nothing changes");
		List<Integer> c = Strip.collapsedWidths(tabs, 0, 0, STANDARD, StripTest::width);
		assertEquals(whole.get(0), c.get(0), "the whole tab keeps its width");
		assertEquals(6 + 6, c.get(1), "a letter: 6 px for the letter and 3 a side");
		assertEquals(6 + 6 + width("2") + 4 + 3, c.get(3), "a letter with its badge, as a whole tab has it");
		assertTrue(Strip.fitsWhole(c, 0, true, STANDARD, 225), "the letters fit, so no arrows");
	}

	@Test
	void theTabUnderThePointerIsWholeAndStaysSo() {
		List<Strip.Tab> tabs = List.of(new Strip.Tab("", "All", 0xc9ced6, 0), new Strip.Tab("events", "Events", 0xf5c542, 0),
				new Strip.Tab("world.s", "This World", 0x4ade80, 0), new Strip.Tab("network", "Network", 0x60a5fa, 0));
		int open = 2;
		assertEquals(open, Strip.hover(tabs, open, 0, true, STANDARD, StripTest::width, 640, -1, null).whole(), "off the strip: the open tab");
		// As drawn with This World whole, Network's letter is right of it. Point at it: Network becomes whole.
		Strip.Placed letterN = Strip.place(Strip.collapsedWidths(tabs, open, open, STANDARD, StripTest::width), 0, true, STANDARD).get(3);
		int x = letterN.x() + letterN.w() - 2;
		Strip.Hover h = Strip.hover(tabs, open, 0, true, STANDARD, StripTest::width, 640, x, null);
		assertEquals(3, h.whole());
		// Laid out naturally, Network would move left (This World shrank) out from under x; anchored, it stays.
		Strip.Placed naturalN = Strip.place(Strip.collapsedWidths(tabs, 3, open, STANDARD, StripTest::width), 0, true, STANDARD).get(3);
		assertTrue(x >= naturalN.x() + naturalN.w(), "the move this guards against");
		assertEquals(3, Strip.hover(tabs, open, 0, true, STANDARD, StripTest::width, 640, x, h).whole(), "no flip back");
		// Leaving the zone to the left: what's under the pointer as drawn (Network anchored) is This World's letter.
		List<Strip.Placed> drawn = Strip.collapsedPlace(tabs, 3, open, 0, true, STANDARD, StripTest::width, 640, h.anchor());
		assertEquals(2, Strip.hover(tabs, open, 0, true, STANDARD, StripTest::width, 640, drawn.get(2).x() + 1, h).whole());
		assertEquals(open, Strip.hover(tabs, open, 0, true, STANDARD, StripTest::width, 640, -1, h).whole(), "off the row again");
	}

	/** The pointed-at tab is drawn where its letter was, so the pointer, and a click, stay on it. */
	@Test
	void thePointedAtTabStaysUnderThePointer() {
		List<Strip.Tab> tabs = List.of(new Strip.Tab("", "All", 0xc9ced6, 0), new Strip.Tab("events", "Events", 0xf5c542, 0),
				new Strip.Tab("world.s", "This World", 0x4ade80, 0), new Strip.Tab("network", "Network", 0x60a5fa, 0),
				new Strip.Tab("private", "Private", 0xc084fc, 0));
		int open = 2;
		Strip.Placed letterN = Strip.collapsedPlace(tabs, open, open, 0, true, STANDARD, StripTest::width, 640, -1).get(3);
		int x = letterN.x() + letterN.w() - 2;
		Strip.Hover h = Strip.hover(tabs, open, 0, true, STANDARD, StripTest::width, 640, x, null);
		assertEquals(3, h.whole());
		assertEquals(letterN.x(), h.anchor());
		List<Strip.Placed> drawn = Strip.collapsedPlace(tabs, 3, open, 0, true, STANDARD, StripTest::width, 640, h.anchor());
		Strip.Placed wholeN = drawn.get(3);
		assertEquals(letterN.x(), wholeN.x(), "whole, Network starts where its letter was");
		assertTrue(x >= wholeN.x() && x < wholeN.x() + wholeN.w(), "so the pointer is on it, and a click opens it");
		assertTrue(drawn.get(4).x() >= wholeN.x() + wholeN.w(), "the tabs after it move right, still in order");
		// No room to spare: the move is cut so the strip still ends within its limit.
		List<Strip.Placed> natural = Strip.collapsedPlace(tabs, 3, open, 0, true, STANDARD, StripTest::width, 640, -1);
		Strip.Placed lastNatural = natural.get(natural.size() - 1);
		int tight = lastNatural.x() + lastNatural.w() + 3;
		List<Strip.Placed> cut = Strip.collapsedPlace(tabs, 3, open, 0, true, STANDARD, StripTest::width, tight, h.anchor());
		Strip.Placed last = cut.get(cut.size() - 1);
		assertTrue(last.x() + last.w() <= tight, "within the limit");
		assertEquals(natural.get(3).x() + 3, cut.get(3).x(), "moved only as far as fits");
	}
}
