package nokiaemu;

import static nokiaemu.TestMain.eq;

import java.awt.Rectangle;

import nokiaemu.ui.TvOut;

final class TvOutTest {
    static void testAnUprightPhoneStandsInTheMiddleOfTheTv() {
        eq(new Rectangle(175, 0, 450, 600), TvOut.fit(240, 320, 800, 600));
    }

    static void testALandscapePhoneFillsA4To3Tv() {
        eq(new Rectangle(0, 0, 800, 600), TvOut.fit(320, 240, 800, 600));
        eq(new Rectangle(240, 0, 1440, 1080), TvOut.fit(320, 240, 1920, 1080));
    }

    static void testNothingToDrawIsNotAnError() {
        eq(new Rectangle(0, 0, 0, 0), TvOut.fit(0, 320, 800, 600));
        eq(new Rectangle(0, 0, 0, 0), TvOut.fit(240, 320, 0, 0));
        eq(new Rectangle(0, 0, 1, 1), TvOut.fit(240, 320, 1, 1));
    }
}
