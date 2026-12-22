package nokiaemu.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The FM stations the phone's radio finds: phone-files/radio-stations.txt, one station a line as
 * "frequency in MHz, then anything" (a name, for you: the phone shows only the frequency until you save
 * the station on it). The engine copies the frequencies to the phone when it starts. A station can end in
 * "| file.mp3", a sound file of the folder "radio" beside the list: the engine plays it while the radio is on
 * that station (launch.sh reads that part).
 */
public final class RadioStations {
    private RadioStations() {}

    /** The stations of a phone with no list, in kHz: the ones the engine's tuner has built in. */
    public static final List<Integer> DEFAULT = List.of(88500, 91300, 94800, 98300, 101100, 103800, 106700);

    private static final Pattern LINE = Pattern.compile("^\\s*(\\d{2,3})(?:[.,](\\d{1,2}))?(?![\\d.,]).*");

    /** The frequencies in kHz, rising, each once; lines that are not a station on the FM band are left out. */
    public static List<Integer> parse(List<String> lines) {
        TreeSet<Integer> out = new TreeSet<>();
        for (String line : lines) {
            Matcher m = LINE.matcher(line);
            if (!m.matches()) continue;
            String frac = m.group(2) == null ? "0" : m.group(2);
            int khz = Integer.parseInt(m.group(1)) * 1000 + Integer.parseInt(frac) * (frac.length() == 1 ? 100 : 10);
            if (khz >= 76000 && khz <= 108000) out.add(khz);
        }
        return new ArrayList<>(out);
    }

    private static final String NO_SOUND = "There is no sound: only tuning and saving stations.";
    private static final String SOUND = "A station is silent until you give it a\n"
            + "# sound file: put an .mp3, .aac or .wav file in the folder \"radio\" beside this list and add its name, like this:\n"
            + "#   91.3 Rock | rock.mp3";

    /** Writes the list with the built-in stations if there is none yet. In a list of an older version only our own remark is put right. */
    public static void ensure(Path file) throws IOException {
        if (Files.exists(file)) {
            byte[] raw = Files.readAllBytes(file);
            String old = new String(raw, java.nio.charset.StandardCharsets.UTF_8);
            if (old.contains("# The phone reads this list when it starts (Restart phone). " + NO_SOUND)
                    && java.util.Arrays.equals(raw, old.getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
                Files.writeString(file, old.replace(NO_SOUND, SOUND));
            }
            return;
        }
        StringBuilder s = new StringBuilder("# The FM stations the phone's radio finds: one a line, the frequency in MHz, then a name if you like.\n"
                + "# The phone reads this list when it starts (Restart phone). " + SOUND + "\n");
        String[] names = {"Morning", "News", "Classic", "Rock", "Pop", "Jazz", "Talk"};
        for (int i = 0; i < DEFAULT.size(); i++) {
            s.append(String.format(Locale.ROOT, "%.1f %s%n", DEFAULT.get(i) / 1000.0, names[i % names.length]).replace("\r", ""));
        }
        Files.createDirectories(file.getParent());
        Files.writeString(file, s.toString());
    }
}
