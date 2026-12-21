package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import nokiaemu.util.RadioStations;

final class RadioStationsTest {
    static void testLinesBecomeFrequenciesInKilohertz() {
        eq(List.of(88500, 91300, 106700), RadioStations.parse(List.of(
                "# my stations", "", "91.3 Radio One", "88,5", "106.7MHz rock", "  ")));
    }

    static void testWhatIsNotAStationIsLeftOut() {
        eq(List.of(100000), RadioStations.parse(List.of("75.9", "108.1", "hello", "100", "100.0 again", "-91.3")));
    }

    static void testTheFileIsMadeOnceAndThenLeftAlone() throws Exception {
        Path dir = Files.createTempDirectory("radio");
        Path f = dir.resolve("radio-stations.txt");
        RadioStations.ensure(f);
        eq(RadioStations.DEFAULT, RadioStations.parse(Files.readAllLines(f)));
        check(Files.readString(f).startsWith("#"), "the file explains itself");
        Files.writeString(f, "99.9 mine\n");
        RadioStations.ensure(f);
        eq(List.of(99900), RadioStations.parse(Files.readAllLines(f)));
    }
}
