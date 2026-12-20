package chatrooms.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The recipient list's state, apart from drawing: whether it's open, and where the chip, the panel and its rows were put
 * in the strip build that's on screen. Each build starts with {@link #begin}; only a build that put the chip
 * ({@link #chip}) can open the list or take clicks, so a list left open as the player leaves Private (a tab key, a new
 * rooms message) closes, and its old place takes no clicks. Plain Java, so it's tested without the game.
 */
final class RecipientList {
	/** What a click with the list open did. */
	enum Click { NOT_MINE, TAKEN, PICKED }

	private boolean open;
	private boolean shown;
	private int[] chipAt = new int[4];
	private int[] panelAt = new int[4];
	private int rowHeight;
	private final List<Object[]> rows = new ArrayList<>();
	private String picked = "";

	boolean open() {
		return open && shown;
	}

	/** A strip build starts: nothing is placed yet. */
	void begin() {
		shown = false;
		chipAt = new int[4];
		panelAt = new int[4];
		rows.clear();
	}

	/** The chip was put at x, y (w by h) in this build. */
	void chip(int x, int y, int w, int h) {
		shown = true;
		chipAt = new int[] {x, y, w, h};
	}

	/** The open list's panel, and its rows' tops (rowHeight tall) and names (blank: nobody's on). */
	void panel(int x, int y, int w, int h, int rowHeight) {
		panelAt = new int[] {x, y, w, h};
		this.rowHeight = rowHeight;
	}

	void row(int top, String name) {
		rows.add(new Object[] {top, name});
	}

	/** A build ended: with no chip in it (typing no longer goes to Private), the list is closed. */
	void end() {
		if (!shown) {
			open = false;
		}
	}

	void toggle() {
		open = shown && !open;
	}

	void close() {
		open = false;
	}

	/**
	 * A click at x, y. With the list open and on screen: on the panel it's the list's (TAKEN, or PICKED on a named row,
	 * which closes it); elsewhere but the chip, it closes the list and isn't the list's (NOT_MINE). Closed, or not on
	 * screen: NOT_MINE.
	 */
	Click click(double x, double y) {
		if (!open()) {
			return Click.NOT_MINE;
		}
		if (inside(panelAt, x, y)) {
			for (Object[] row : rows) {
				int top = (int) row[0];
				String name = (String) row[1];
				if (y >= top && y < top + rowHeight && !name.isEmpty()) {
					picked = name;
					open = false;
					return Click.PICKED;
				}
			}
			return Click.TAKEN;
		}
		if (!inside(chipAt, x, y)) {
			open = false;
		}
		return Click.NOT_MINE;
	}

	/** The name the last PICKED click chose. */
	String picked() {
		return picked;
	}

	/** Whether x, y is on the open list (the wheel scrolls it there). */
	boolean over(double x, double y) {
		return open() && inside(panelAt, x, y);
	}

	/** The chip's place in this build, if it has one. */
	Optional<int[]> chipAt() {
		return shown ? Optional.of(chipAt.clone()) : Optional.empty();
	}

	private static boolean inside(int[] at, double x, double y) {
		return x >= at[0] && x < at[0] + at[2] && y >= at[1] && y < at[1] + at[3];
	}
}
