package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import nokiaemu.util.GpsPosition;

final class GpsPositionTest {
    static void testAsCopiedFromAMap() {
        eq("60.220600,24.757000", GpsPosition.parse("60.2206, 24.7570"));
        eq("-33.868800,151.209300", GpsPosition.parse(" -33.8688 ,151.2093 "));
        eq("44.426800,26.102500", GpsPosition.parse("44,4268; 26,1025"));
        eq("0.000000,0.000000", GpsPosition.parse("0 0"));
    }

    static void testRefusals() {
        for (String bad : new String[] {"", "60.2", "north, east", "91, 10", "10, 181", "-90.5, 0", "1, 2, 3", "NaN, 1"}) {
            try {
                GpsPosition.parse(bad);
                check(false, "accepted: " + bad);
            } catch (IllegalArgumentException e) {
                check(!e.getMessage().isBlank(), "a reason for: " + bad);
            }
        }
    }

    static void testShownToTheUser() {
        eq("60.2206, 24.757", GpsPosition.show("60.220600,24.757000"));
        eq("0, 0", GpsPosition.show("0.000000,0.000000"));
    }
}
