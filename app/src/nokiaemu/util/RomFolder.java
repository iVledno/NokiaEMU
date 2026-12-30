package nokiaemu.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The roms folder: the user drops phone firmware in, as folders, loose files or archives, in any arrangement, and
 * this class says which phone each file belongs to. It goes by the files' own names, which carry the phone's type
 * code (RM-320) and the software version; which files a phone needs is in engine/firmware.json. Archives are looked
 * into with Windows' own tar.exe (zip, rar, 7z). An installer (.exe) is never run or opened.
 */
public final class RomFolder {
    private static final int MAX_DEPTH = 10, MAX_FILES = 50_000;
    private static final Set<String> ARCHIVES = Set.of("zip", "rar", "7z");

    /** One file a phone's firmware consists of. name: the one the phone was checked with. */
    public record Part(String role, String name, Pattern match, boolean optional) { }

    /** A phone's firmware: which files, and the engine script that builds the phone from them. */
    public record Firmware(String device, String phone, String type, String version, String setup, List<Part> parts) {
        /** Whether a file name says it is this phone's firmware, of whatever version. */
        boolean typeOf(String fileName) {
            String digits = type.replaceAll("\\D", "");
            return Pattern.compile("(?i)(^|[^a-z])rm-?0*" + digits + "(?!\\d)").matcher(fileName).find()
                    || type.equals("RM-133") && fileName.toLowerCase(Locale.ROOT).startsWith("n73_");
        }

        public List<String> required() {
            return parts.stream().filter(p -> !p.optional()).map(Part::name).toList();
        }
    }

    /** Where a file was found: on its own (entry null) or inside an archive. */
    public record Source(Path file, String entry) {
        String name() {
            String s = entry == null ? file.getFileName().toString() : entry;
            return s.substring(Math.max(s.lastIndexOf('/'), s.lastIndexOf('\\')) + 1);
        }

        /** The files of one firmware normally lie together: the folder, or the archive with its inner folder. */
        String place() {
            if (entry == null) return String.valueOf(file.getParent());
            int i = entry.lastIndexOf('/');
            return file + "|" + (i < 0 ? "" : entry.substring(0, i));
        }
    }

    /** What the folder holds for one phone. otherVersion: files of this phone, but of a version that cannot be used. */
    public record Found(Firmware firmware, Map<Part, Source> files, List<Part> missing, String otherVersion) {
        public boolean complete() { return missing.isEmpty(); }
    }

    /** found: per engine device, only phones with something there. notes: what the user should know about other files. */
    public record Result(Map<String, Found> found, List<String> notes) { }

    private final Path dir;
    private final List<Firmware> phones;
    /** What the archives hold, so that each is opened once. */
    private final Map<String, List<String>> archives = new HashMap<>();

    public RomFolder(Path dir, List<Firmware> phones) {
        this.dir = dir;
        this.phones = phones;
    }

    public Path dir() { return dir; }

    public List<Firmware> phones() { return phones; }

    /** The firmware the engine can use for this device, or null. */
    public Firmware firmware(String device) {
        for (Firmware f : phones) if (f.device().equals(device)) return f;
        return null;
    }

    public static List<Firmware> readPhones(Path json) throws IOException {
        List<Firmware> out = new ArrayList<>();
        try {
            Map<?, ?> top = (Map<?, ?>) Json.parse(Files.readString(json, StandardCharsets.UTF_8));
            for (Object o : (List<?>) top.get("phones")) {
                Map<?, ?> m = (Map<?, ?>) o;
                List<Part> parts = new ArrayList<>();
                for (Object po : (List<?>) m.get("files")) {
                    Map<?, ?> p = (Map<?, ?>) po;
                    String name = p.get("name").toString();
                    String re = p.get("match") instanceof String s ? s : Pattern.quote(name);
                    parts.add(new Part(p.get("role").toString(), name, Pattern.compile(re, Pattern.CASE_INSENSITIVE), Boolean.TRUE.equals(p.get("optional"))));
                }
                String setup = m.get("setup").toString();
                if (!setup.matches("setup-[a-z0-9]+\\.sh")) throw new IOException("not a setup script: " + setup);
                out.add(new Firmware(m.get("device").toString(), m.get("name").toString(), m.get("type").toString(), m.get("version").toString(), setup, List.copyOf(parts)));
            }
        } catch (RuntimeException e) {
            throw new IOException("cannot read " + json + ": " + e);
        }
        return List.copyOf(out);
    }

    /** Makes the folder if there is none, with a note in it that says what goes there. */
    public void create() throws IOException {
        if (!Files.isDirectory(dir)) Files.createDirectories(dir);
        StringBuilder s = new StringBuilder("Drop your phone firmware into this folder.\n\n"
                + "Any arrangement will do: loose files, folders, or .zip, .rar and .7z archives. The program looks at the\n"
                + "file names, works out which phone they belong to, and offers \"Import firmware\" at that phone.\n"
                + "Installers (.exe) are not opened: unpack them first.\n\n"
                + "The firmware is not part of this program. These are the files it can use:\n");
        for (Firmware f : phones) {
            s.append("\n").append(f.phone()).append("  (").append(f.type()).append(", version ").append(f.version()).append(")\n");
            for (Part p : f.parts()) s.append("    ").append(p.name()).append(p.optional() ? "   (if you have it)" : "").append("\n");
        }
        Path note = dir.resolve("DROP FIRMWARE HERE.txt");
        String text = s.toString().replace("\n", "\r\n");
        if (!Files.isRegularFile(note) || !Files.readString(note, StandardCharsets.UTF_8).equals(text)) Files.writeString(note, text, StandardCharsets.UTF_8);
    }

    /** Looks through the folder. Takes a moment the first time a large archive is seen. */
    public synchronized Result scan() {
        List<Source> all = new ArrayList<>();
        List<String> notes = new ArrayList<>(), installers = new ArrayList<>();
        try {
            if (Files.isDirectory(dir)) {
                Files.walkFileTree(dir.toRealPath(), Set.of(), MAX_DEPTH, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                        if (all.size() >= MAX_FILES) return FileVisitResult.TERMINATE;
                        if (!a.isRegularFile()) return FileVisitResult.CONTINUE;
                        String name = f.getFileName().toString(), ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
                        if (ARCHIVES.contains(ext)) {
                            List<String> in = contents(f, a);
                            if (in == null) notes.add(name + " cannot be opened here. Unpack it into the roms folder.");
                            else for (String e : in) all.add(new Source(f, e));
                        } else if (ext.equals("exe") || ext.equals("msi")) {
                            installers.add(name);
                        } else {
                            all.add(new Source(f, null));
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path f, IOException e) { return FileVisitResult.CONTINUE; }
                });
            }
        } catch (IOException e) {
            notes.add("The roms folder cannot be read: " + e.getMessage());
        }
        return match(all, notes, installers);
    }

    private Result match(List<Source> all, List<String> notes, List<String> installers) {
        Map<String, Found> out = new LinkedHashMap<>();
        for (Firmware fw : phones) {
            // all complete sets that lie together; else whatever there is, from anywhere
            Map<String, Map<Part, Source>> byPlace = new LinkedHashMap<>();
            Map<Part, Source> anywhere = new LinkedHashMap<>();
            Set<String> others = new TreeSet<>();
            for (Source s : all) {
                String name = s.name();
                boolean used = false;
                for (Part p : fw.parts()) {
                    if (!p.match().matcher(name).matches()) continue;
                    used = true;
                    prefer(byPlace.computeIfAbsent(s.place(), k -> new LinkedHashMap<>()), p, s);
                    prefer(anywhere, p, s);
                }
                if (!used && fw.typeOf(name)) {
                    String v = version(name);
                    if (v != null && !v.equals(fw.version())) others.add(v);
                }
            }
            Map<Part, Source> best = null;
            for (Map<Part, Source> m : byPlace.values()) {
                if (missing(fw, m).isEmpty() && (best == null || m.size() > best.size())) best = m;
            }
            if (best == null) best = anywhere;
            if (best.isEmpty() && others.isEmpty()) continue;
            out.put(fw.device(), new Found(fw, best, missing(fw, best), others.isEmpty() ? null : String.join(", ", others)));
        }
        for (String name : installers) {
            boolean wanted = phones.stream().anyMatch(f -> f.typeOf(name) && !(out.containsKey(f.device()) && out.get(f.device()).complete()));
            if (wanted) notes.add(name + " is an installer, which this program does not open. Unpack it into the roms folder.");
        }
        return new Result(out, notes);
    }

    /** The file named exactly as the checked one goes before another that would do as well. */
    private static void prefer(Map<Part, Source> m, Part p, Source s) {
        Source old = m.get(p);
        if (old == null || !old.name().equalsIgnoreCase(p.name()) && s.name().equalsIgnoreCase(p.name())) m.put(p, s);
    }

    private static List<Part> missing(Firmware fw, Map<Part, Source> have) {
        return fw.parts().stream().filter(p -> !p.optional() && !have.containsKey(p)).toList();
    }

    /** The software version in a flash file's name ("RM-320_31.0.002_PR.C0R": 31.0.002), or null. */
    static String version(String name) {
        Matcher m = Pattern.compile("(?i)^(?:rm-?\\d+|n73(?:_rofx)?)_v?(\\d+(?:\\.\\d+)+)(?=[_.])").matcher(name);
        return m.find() ? m.group(1) : null;
    }

    /** The files inside an archive, or null when it cannot be read. */
    private List<String> contents(Path f, BasicFileAttributes a) {
        String key = f + "|" + a.size() + "|" + a.lastModifiedTime().toMillis();
        if (archives.containsKey(key)) return archives.get(key);
        List<String> names = null;
        // a file still being copied in changes from one look to the next: wait until it has settled
        if (System.currentTimeMillis() - a.lastModifiedTime().toMillis() < 3000 && System.currentTimeMillis() >= a.lastModifiedTime().toMillis()) return List.of();
        try {
            Process p = new ProcessBuilder(tar(), "-tf", f.toString()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            p.getOutputStream().close();
            List<String> out = new ArrayList<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String line; (line = r.readLine()) != null && out.size() < MAX_FILES; ) if (!line.endsWith("/")) out.add(line);
            }
            if (!p.waitFor(60, TimeUnit.SECONDS)) p.destroyForcibly();
            else if (p.exitValue() == 0) names = out;
        } catch (IOException e) {
            names = null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        archives.put(key, names);
        return names;
    }

    private static String tar() {
        String win = System.getenv("SystemRoot");
        return (win == null ? "C:\\Windows" : win) + "\\System32\\tar.exe";
    }

    /**
     * Puts the firmware's files, and nothing else, into an empty folder under the names the engine's scripts look for.
     * Windows can list every .rar but not unpack every one: returns what is still missing, archive by archive (the
     * files' names), to be unpacked in Linux (PhoneImport).
     */
    public static Map<Path, List<String>> collect(Found f, Path to) throws IOException {
        deleteFolder(to);
        Files.createDirectories(to);
        Map<Path, List<String>> left = new LinkedHashMap<>();
        for (Map.Entry<Part, Source> e : f.files().entrySet()) {
            Source s = e.getValue();
            // the scripts run in Linux, where upper and lower case are different files
            String name = s.name().equalsIgnoreCase(e.getKey().name()) ? e.getKey().name() : s.name();
            Path out = to.resolve(name);
            if (s.entry() == null) {
                Files.copy(s.file(), out, StandardCopyOption.REPLACE_EXISTING);
                continue;
            }
            // tar takes the entry's name as a pattern; characters with a meaning there stand for "any one"
            Process p = new ProcessBuilder(tar(), "-xOf", s.file().toString(), s.entry().replaceAll("[\\[\\]*?\\\\]", "?"))
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            p.getOutputStream().close();
            try (InputStream in = p.getInputStream()) {
                Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                if (p.waitFor() != 0 || Files.size(out) == 0) {
                    Files.delete(out);
                    left.computeIfAbsent(s.file(), k -> new ArrayList<>()).add(s.name());
                }
            } catch (InterruptedException x) {
                Thread.currentThread().interrupt();
                throw new IOException("stopped");
            }
        }
        return left;
    }

    /** After unpacking elsewhere: gives the files the names the scripts look for, and says so when one is not there. */
    public static void finish(Found f, Path to) throws IOException {
        for (Map.Entry<Part, Source> e : f.files().entrySet()) {
            String name = e.getValue().name(), want = name.equalsIgnoreCase(e.getKey().name()) ? e.getKey().name() : name;
            Path is = to.resolve(name);
            if (!Files.isRegularFile(is) || Files.size(is) == 0) throw new IOException(name + " could not be unpacked. Is the archive damaged? Unpack it into the roms folder yourself.");
            if (!name.equals(want)) Files.move(is, to.resolve(want));
        }
    }

    /** Removes a folder of ours with the plain files in it. */
    public static void deleteFolder(Path d) throws IOException {
        if (!Files.isDirectory(d)) return;
        try (var files = Files.newDirectoryStream(d)) {
            for (Path f : files) Files.delete(f);
        }
        Files.delete(d);
    }
}
