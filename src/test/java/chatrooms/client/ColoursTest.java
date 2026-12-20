package chatrooms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** The colour maths against the approved mockups' own numbers (an independent Python port of their functions). */
class ColoursTest {
	@Test
	void hexBothWays() {
		assertEquals(0x60a5fa, Colours.parse("#60a5fa").getAsInt());
		assertEquals(0x60a5fa, Colours.parse("60A5FA").getAsInt());
		assertTrue(Colours.parse("#60a5f").isEmpty());
		assertTrue(Colours.parse("blue").isEmpty());
		assertTrue(Colours.parse(null).isEmpty());
		assertEquals("#00a5fa", Colours.hex(0x00a5fa));
	}

	@Test
	void mixRoundsHalfToEvenAsTheMockupsDo() {
		// Python's round(0.5) is 0, round(1.5) is 2, round(2.5) is 2: half to even.
		assertEquals(0x000202, Colours.mix(0x000000, 0x010305, 0.5));
		assertEquals(0xf5c542, Colours.mix(0x000000, 0xf5c542, 1.0));
		assertEquals(0x000000, Colours.mix(0x000000, 0xf5c542, 0.0));
	}

	/** Each kind's fill and line alpha at light, medium and strong, from the mockups' maths. */
	private static final Map<String, int[]> EXPECTED = Map.of(
			// fill light, alpha light, fill medium, alpha medium, fill strong, alpha strong
			"events", new int[] {0x2c230c, 144, 0x4a3b14, 167, 0x6e591e, 211},
			"world", new int[] {0x0d2817, 143, 0x164326, 165, 0x21643a, 204},
			"near", new int[] {0x082622, 142, 0x0e4039, 163, 0x145f56, 199},
			"network", new int[] {0x111e2d, 140, 0x1d324b, 156, 0x2b4a70, 183},
			"private", new int[] {0x23182d, 139, 0x3a284c, 155, 0x563b71, 180},
			"party", new int[] {0x2d1a0b, 139, 0x4b2c12, 156, 0x71421b, 186},
			"group", new int[] {0x2c1521, 138, 0x492237, 152, 0x6e3352, 177});

	@Test
	void tintFillsAndAlphasMatchTheMockups() {
		Config.Tint[] tints = {Config.Tint.LIGHT, Config.Tint.MEDIUM, Config.Tint.STRONG};
		EXPECTED.forEach((kind, want) -> {
			int colour = Colours.PALETTE.get(kind);
			for (int i = 0; i < 3; i++) {
				double t = tints[i].fraction;
				assertEquals(want[2 * i], Colours.fill(colour, t), kind + " fill at " + tints[i].key);
				assertEquals(want[2 * i + 1], Colours.lineAlpha(colour, t), kind + " alpha at " + tints[i].key);
			}
		});
	}

	@Test
	void aTintedFillScalesVanillasAlpha() {
		int network = Colours.PALETTE.get("network");
		assertEquals(156 << 24 | 0x1d324b, Colours.tinted(128 << 24, network, 0.30), "vanilla's default 128: exactly the design's");
		assertEquals(78 << 24 | 0x1d324b, Colours.tinted(64 << 24, network, 0.30), "a fading or fainter line keeps its share");
		assertEquals(255 << 24 | 0x1d324b, Colours.tinted(255 << 24, network, 0.30), "never past opaque");
		assertEquals(128 << 24, Colours.tinted(128 << 24, network, 0.0), "tint off: vanilla's black");
	}

	@Test
	void noTintIsVanillasFill() {
		assertEquals(Colours.BASE_ALPHA, Colours.lineAlpha(0x60a5fa, 0.0));
		assertEquals(0x000000, Colours.fill(0x60a5fa, 0.0));
	}
}
