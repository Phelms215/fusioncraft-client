package chatrooms.client.screen;

import chatrooms.client.Colours;
import chatrooms.client.Config;
import chatrooms.protocol.Protocol;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The Tabs section's rows and what each reads and writes in the settings, free of Minecraft so it's tested alone.
 * Connected to a server that lists rooms, the rows are All and its rooms: a tick hides or shows that room, and a colour
 * is that room's own. Otherwise they're All and the sample rooms, one of each kind: a colour is the kind's, and the
 * ticks only show which kinds a server usually hides, since there's no room to hide yet.
 */
final class TabRows {
	/** A row: its label, the room id ("" for All), its kind, whether it's a server's room, and hidden by default. */
	record Target(String label, String id, String kind, boolean room, boolean serverHidden) {
	}

	/** A sample room, one per kind; Near You and Party are the kinds a server usually hides. */
	record Sample(String label, String id, String kind, boolean serverHidden, int unread) {
	}

	static final List<Sample> SAMPLES = List.of(
			new Sample("Events", "events", "events", false, 0),
			new Sample("This World", "world", "world", false, 0),
			new Sample("Near You", "near", "near", true, 0),
			new Sample("Network", "network", "network", false, 0),
			new Sample("Private", "private", "private", false, 1),
			new Sample("Party", "party", "party", true, 0),
			new Sample("Stonemasons", "group.stonemasons", "group", false, 3));

	private TabRows() {
	}

	/** All, then the server's rooms in its order, or the samples when it lists none. */
	static List<Target> targets(Optional<Protocol.Rooms> rooms) {
		List<Target> out = new ArrayList<>();
		out.add(new Target("All", "", "all", false, false));
		if (rooms.isPresent() && !rooms.get().rooms().isEmpty()) {
			for (Protocol.Room r : rooms.get().rooms()) {
				out.add(new Target(Protocol.displayLabel(r.label()), r.id(), r.knownKind(), true, r.hiddenByDefault()));
			}
		} else {
			for (Sample s : SAMPLES) {
				out.add(new Target(s.label(), s.id(), s.kind(), false, s.serverHidden()));
			}
		}
		return out;
	}

	private static boolean ownColour(Target t) {
		return t.room() && !t.id().isEmpty();
	}

	/** The colour a row shows: All's, a room's own (or its kind's), or a sample's kind's. */
	static int colourOf(Config c, Target t) {
		if (ownColour(t)) {
			return c.colourOf(t.id(), t.kind());
		}
		Integer k = c.colours().get(t.kind());
		return k != null ? k : Colours.PALETTE.get(Colours.PALETTE.containsKey(t.kind()) ? t.kind() : "other");
	}

	/** Whether the row's colour is the player's own, so Reset (and the picker's Default) has something to undo. */
	static boolean custom(Config c, Target t) {
		if (ownColour(t)) {
			return c.roomColours().containsKey(t.id());
		}
		Integer palette = Colours.PALETTE.get(t.kind());
		return palette != null && colourOf(c, t) != palette;
	}

	/** The row's colour set, or (null) back to its default: a room's own colour, or All's or the kind's. */
	static Config withColour(Config c, Target t, Integer colour) {
		if (ownColour(t)) {
			Map<String, Integer> rc = new TreeMap<>(c.roomColours());
			if (colour == null) {
				rc.remove(t.id());
			} else {
				rc.put(t.id(), colour & 0xffffff);
			}
			return c.toBuilder().roomColours(rc).build();
		}
		Integer palette = Colours.PALETTE.get(t.kind());
		if (palette == null) {
			return c; // an unknown kind's colour is "other"'s, which no row edits
		}
		Map<String, Integer> kc = new TreeMap<>(c.colours());
		kc.put(t.kind(), colour == null ? palette : colour & 0xffffff);
		return c.toBuilder().colours(kc).build();
	}

	/** Whether the row's room is on the strip: not one the player hid, and not the server's unless brought out. */
	static boolean shown(Config c, Target t) {
		if (t.id().isEmpty()) {
			return true;
		}
		if (!t.room()) {
			return !t.serverHidden();
		}
		return !c.hiddenRooms().contains(t.id()) && (!t.serverHidden() || c.shownRooms().contains(t.id()));
	}

	/** A tick on a server's room: off puts it behind "more"; on brings it out, a server-hidden one included. */
	static Config withShown(Config c, Target t, boolean on) {
		if (!t.room()) {
			return c; // All and the samples have no tick to change
		}
		Set<String> hidden = new TreeSet<>(c.hiddenRooms());
		Set<String> shown = new TreeSet<>(c.shownRooms());
		if (on) {
			hidden.remove(t.id());
			if (t.serverHidden()) {
				shown.add(t.id());
			}
		} else {
			hidden.add(t.id());
			shown.remove(t.id());
		}
		return c.toBuilder().hiddenRooms(hidden).shownRooms(shown).build();
	}

	/** A slider's whole value at a position (0 to 1): min to max in steps, the ends always reachable. */
	static int step(double position, int min, int max, int step) {
		int v = min + (int) Math.round(position * (max - min) / step) * step;
		return Math.clamp(v, min, max);
	}

	/** Where a value sits on its slider. */
	static double position(int value, int min, int max) {
		return Math.clamp((value - min) / (double) (max - min), 0.0, 1.0);
	}
}
