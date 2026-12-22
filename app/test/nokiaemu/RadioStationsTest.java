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

    static void testAStationWithASoundFileIsStillAStation() {
        eq(List.of(91300), RadioStations.parse(List.of("91.3 Rock | rock 101.5.mp3", "#   88.5 Rock | rock.mp3")));
    }

    static void testAnOldListLosesOnlyTheRemarkThatThereIsNoSound() throws Exception {
        Path f = TestMain.tempDir("radio-old").resolve("radio-stations.txt");
        Files.writeString(f, "# The phone reads this list when it starts (Restart phone). There is no sound: only tuning and saving stations.\n99.9 mine\n");
        RadioStations.ensure(f);
        String s = Files.readString(f);
        check(!s.contains("no sound") && s.contains("| rock.mp3") && s.endsWith("\n99.9 mine\n"), "only the remark changed: " + s);
        eq(List.of(99900), RadioStations.parse(Files.readAllLines(f)));
    }

    static void testWhatIsNotAStationIsLeftOut() {
        eq(List.of(100000), RadioStations.parse(List.of("75.9", "108.1", "hello", "100", "100.0 again", "-91.3")));
    }

    static void testTheFileIsMadeOnceAndThenLeftAlone() throws Exception {
        Path dir = TestMain.tempDir("radio");
        Path f = dir.resolve("radio-stations.txt");
        RadioStations.ensure(f);
        eq(RadioStations.DEFAULT, RadioStations.parse(Files.readAllLines(f)));
        check(Files.readString(f).startsWith("#"), "the file explains itself");
        Files.writeString(f, "99.9 mine\n");
        RadioStations.ensure(f);
        eq(List.of(99900), RadioStations.parse(Files.readAllLines(f)));
    }
}
