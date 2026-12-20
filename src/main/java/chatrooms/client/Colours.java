package chatrooms.client;

import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;

/**
 * The tab colours and the chat tint's maths, exactly as the approved design mockups draw them (their palette, tints,
 * mix and line alpha). Plain Java with no Minecraft classes. Colours are 0xRRGGBB ints.
 */
public final class Colours {
	private Colours() {
	}

	/** A colour per room kind. "all" is the All tab's (it never tints); an unknown kind reads as "other". */
	public static final Map<String, Integer> PALETTE = Map.of(
			"all", 0xc9ced6,
			"events", 0xf5c542,
			"world", 0x4ade80,
			"near", 0x2dd4bf,
			"network", 0x60a5fa,
			"private", 0xc084fc,
			"party", 0xfb923c,
			"group", 0xf472b6,
			"other", 0xc9ced6);

	/** Vanilla's line fill alpha at its default "Text Background Opacity" (50%). */
	public static final int BASE_ALPHA = 128;
	/** A bright midday sky: the worst case behind the chat. */
	private static final int[] SKY = {189, 212, 247};
	/** White text against the tinted fill over that sky (vanilla's untinted fill gives about 5.5). */
	private static final double MIN_CONTRAST = 5.0;

	/** "#rrggbb" or "rrggbb", any case. */
	public static OptionalInt parse(String s) {
		if (s == null) {
			return OptionalInt.empty();
		}
		String h = s.startsWith("#") ? s.substring(1) : s;
		if (!h.matches("[0-9a-fA-F]{6}")) {
			return OptionalInt.empty();
		}
		return OptionalInt.of(Integer.parseInt(h, 16));
	}

	public static String hex(int rgb) {
		return String.format(Locale.ROOT, "#%06x", rgb & 0xffffff);
	}

	/** a to b by t (0..1), per channel, rounded half to even as the mockups' Python does. */
	public static int mix(int a, int b, double t) {
		int r = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			int x = (a >> shift) & 0xff;
			int y = (b >> shift) & 0xff;
			r |= ((int) Math.rint(x + (y - x) * t)) << shift;
		}
		return r;
	}

	/** The line fill's colour for a tint fraction: black mixed toward the room's colour. */
	public static int fill(int colour, double tint) {
		return mix(0x000000, colour, tint);
	}

	/**
	 * The line fill's alpha for a tint: vanilla's 128 untinted; tinted, the least alpha that keeps white text at 5:1
	 * over a bright sky, so a stronger tint gets a slightly darker fill and the lines stay as readable.
	 */
	public static int lineAlpha(int colour, double tint) {
		if (tint <= 0) {
			return BASE_ALPHA;
		}
		int c = fill(colour, tint);
		double[] ch = {(c >> 16) & 0xff, (c >> 8) & 0xff, c & 0xff};
		for (int a = BASE_ALPHA; a < 256; a++) {
			double[] over = new double[3];
			for (int i = 0; i < 3; i++) {
				over[i] = ch[i] * a / 255.0 + SKY[i] * (1 - a / 255.0);
			}
			if (1.05 / (luminance(over) + 0.05) >= MIN_CONTRAST) {
				return a;
			}
		}
		return 255;
	}

	private static int cachedColour = -1;
	private static double cachedTint = -1;
	private static int cachedAlpha;

	/**
	 * A chat fill under the open tab: vanilla's black at alpha a becomes black washed toward the colour, its alpha scaled
	 * from vanilla's by the design's line alpha over vanilla's 128 (so the player's opacity setting and the lines' fade
	 * still apply, and at the default opacity it's exactly the design's). Tint 0 is vanilla's.
	 */
	public static int tinted(int vanillaArgb, int colour, double tint) {
		if (tint <= 0) {
			return vanillaArgb;
		}
		int target;
		if (colour == cachedColour && tint == cachedTint) {
			target = cachedAlpha;
		} else {
			target = lineAlpha(colour, tint);
			cachedColour = colour;
			cachedTint = tint;
			cachedAlpha = target;
		}
		int a = vanillaArgb >>> 24;
		int alpha = (int) Math.min(255, Math.round(a * (double) target / BASE_ALPHA));
		return alpha << 24 | fill(colour, tint);
	}

	/** WCAG relative luminance of an sRGB colour given as 0..255 channels. */
	static double luminance(double[] rgb) {
		double[] w = {0.2126, 0.7152, 0.0722};
		double l = 0;
		for (int i = 0; i < 3; i++) {
			double v = rgb[i] / 255.0;
			l += w[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
		}
		return l;
	}
}
