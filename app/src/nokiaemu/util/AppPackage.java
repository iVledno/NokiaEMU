package nokiaemu.util;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * What an app file from the PC is, read from the file itself: a Java app (a MIDlet .jar, or its .jad
 * description) or a Symbian install file (.sis/.sisx), with the name and version it carries and, for a
 * Symbian file, the S60 editions it says it was made for. Nothing here is checked against a phone: the
 * phone's own installer decides, so what {@link #fit} returns is a hint.
 * <p>
 * A Symbian 9 install file starts with the UID 0x10201A7A, then the package's own UID; its "controller"
 * (name, version, the phones it lists) follows as a deflate-compressed block. Install files of the older
 * Symbian versions (before S60 3rd Edition) carry 0x10000419 as their third UID instead.
 */
public final class AppPackage {
    private AppPackage() { }

    public enum Kind {
        /** A .jar with a MIDlet-Name in its manifest. */
        JAVA_APP,
        /** A .jad: the text description that goes with a MIDlet .jar. */
        JAVA_DESCRIPTION,
        /** A .jar that is not a phone app. */
        JAVA_NOT_AN_APP,
        /** A Symbian 9 install file (S60 3rd Edition and later). */
        SYMBIAN,
        /** An install file of the older Symbian versions; S60 3rd Edition and later refuse these. */
        SYMBIAN_OLD,
        UNKNOWN
    }

    /** The S60 editions a Symbian file can name, and the phones here. The number orders them. */
    public enum Edition {
        S60_3RD(30, "S60 3rd Edition", 0x101F7961),
        S60_3RD_FP1(31, "S60 3rd Edition FP1", 0x102032BE),
        S60_3RD_FP2(32, "S60 3rd Edition FP2", 0x102752AE),
        S60_5TH(50, "S60 5th Edition", 0x1028315F),
        SYMBIAN_3(53, "Symbian^3", 0x20022E6D);

        public final int level;
        public final String label;
        final int uid;

        Edition(int level, String label, int uid) {
            this.level = level;
            this.label = label;
            this.uid = uid;
        }

        public boolean touch() { return level >= 50; }

        /** The edition of a phone here, from its profile id ("n95-8gb", "5800-xm", "n73"). */
        public static Edition ofPhone(String profileId) {
            String id = profileId.toLowerCase(Locale.ROOT);
            if (id.startsWith("5800")) return S60_5TH;
            if (id.startsWith("n95")) return S60_3RD_FP1;
            if (id.startsWith("n79") || id.startsWith("n86") || id.startsWith("6210")) return S60_3RD_FP2;
            return S60_3RD;
        }
    }

    /**
     * What was read. name/version/vendor are null when the file does not give them; uid is a Symbian
     * package's own UID ("0xE002AF5F"); editions are the S60 editions a Symbian file lists (empty: it
     * lists none); otherTargets: it also lists single phone models or platforms unknown here.
     */
    public record Info(Kind kind, String name, String version, String vendor, String uid, List<Edition> editions, boolean otherTargets) {
        Info(Kind kind) { this(kind, null, null, null, null, List.of(), false); }

        /** The app's own name with its version, or null when the file names none. */
        public String title() {
            if (name == null) return null;
            return version == null ? name : name + " " + version;
        }
    }

    public enum Verdict { FITS, UNSURE, UNLIKELY }

    public record Fit(Verdict verdict, String text) { }

    /** The lower-case extension of a file name, without the dot ("" when it has none). */
    public static String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** True for a file name this installer takes at all. */
    public static boolean accepted(String fileName) {
        return switch (extension(fileName)) {
            case "jar", "jad", "sis", "sisx" -> true;
            default -> false;
        };
    }

    /** Reads what the file is. The content decides; the name only says what a text file is meant to be. */
    public static Info inspect(String fileName, byte[] data) {
        String ext = extension(fileName);
        if (data.length >= 4 && data[0] == 'P' && data[1] == 'K' && data[2] == 3 && data[3] == 4) {
            if (!ext.equals("jar")) return new Info(Kind.UNKNOWN);
            return jar(data);
        }
        if (data.length >= 16 && u32(data, 0) == 0x10201A7AL) return sis(data);
        if (data.length >= 16 && u32(data, 8) == 0x10000419L) {
            return new Info(Kind.SYMBIAN_OLD, null, null, null, hex(u32(data, 0)), List.of(), false);
        }
        if (ext.equals("jad")) {
            Map<String, String> a = attributes(new String(data, 0, Math.min(data.length, 1 << 20), StandardCharsets.UTF_8));
            if (a.containsKey("midlet-name") || a.containsKey("midlet-jar-url")) {
                return new Info(Kind.JAVA_DESCRIPTION, a.get("midlet-name"), a.get("midlet-version"), a.get("midlet-vendor"), null, List.of(), false);
            }
        }
        return new Info(Kind.UNKNOWN);
    }

    /**
     * The "Name: value" lines of a .jad or a manifest's main section, keys in lower case. A line that
     * starts with a space continues the one before (manifests wrap long lines that way).
     */
    public static Map<String, String> attributes(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        String key = null;
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        for (String line : text.split("\r\n|\r|\n", -1)) {
            if (line.isEmpty()) {
                if (!out.isEmpty()) break;          // the main section ends at the first empty line
                continue;
            }
            if (line.charAt(0) == ' ' && key != null) {
                out.put(key, out.get(key) + line.substring(1));
                continue;
            }
            int colon = line.indexOf(':');
            if (colon <= 0) { key = null; continue; }
            key = line.substring(0, colon).strip().toLowerCase(Locale.ROOT);
            out.put(key, line.substring(colon + 1).strip());
        }
        out.replaceAll((k, v) -> v.strip());
        return out;
    }

    private static Info jar(byte[] data) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (!e.getName().equalsIgnoreCase("META-INF/MANIFEST.MF")) continue;
                Map<String, String> a = attributes(new String(zip.readNBytes(1 << 20), StandardCharsets.UTF_8));
                if (!a.containsKey("midlet-name") && !a.containsKey("midlet-1")) break;
                return new Info(Kind.JAVA_APP, a.get("midlet-name"), a.get("midlet-version"), a.get("midlet-vendor"), null, List.of(), false);
            }
        } catch (IOException | IllegalArgumentException e) {
            // a damaged archive: not an app
        }
        return new Info(Kind.JAVA_NOT_AN_APP);
    }

    // ------------------------------------------------------------------ Symbian 9 install files

    private static final int F_STRING = 1, F_ARRAY = 2, F_COMPRESSED = 3, F_VERSION = 4, F_UID = 9, F_CONTENTS = 12,
            F_CONTROLLER = 13, F_INFO = 14, F_PREREQUISITES = 17, F_DEPENDENCY = 18;

    /** One field of an install file: its type and where its content lies. */
    private record Field(int type, int start, int end) { }

    /** The fields that lie one after the other in data[from, to). Each is type, length, content, padded to 4 bytes. */
    private static List<Field> fields(byte[] d, int from, int to) {
        List<Field> out = new ArrayList<>();
        int p = from;
        while (p + 8 <= to) {
            long type = u32(d, p), len = u32(d, p + 4);
            if (type == 0 || type > 64 || len > to - p - 8) break;   // not a field: stop, keep what was read
            out.add(new Field((int) type, p + 8, p + 8 + (int) len));
            p += 8 + (int) ((len + 3) & ~3L);
        }
        return out;
    }

    /** The elements of an array field: one element type for all, then each as length and content. */
    private static List<Field> elements(byte[] d, Field array) {
        List<Field> out = new ArrayList<>();
        if (array.end - array.start < 4) return out;
        long type = u32(d, array.start);
        int p = array.start + 4;
        while (p + 4 <= array.end) {
            long len = u32(d, p);
            if (len > array.end - p - 4) break;
            out.add(new Field((int) type, p + 4, p + 4 + (int) len));
            p += 4 + (int) ((len + 3) & ~3L);
        }
        return out;
    }

    private static Field first(List<Field> fields, int type) {
        for (Field f : fields) if (f.type == type) return f;
        return null;
    }

    private static Info sis(byte[] d) {
        String uid = hex(u32(d, 8));
        Info bare = new Info(Kind.SYMBIAN, null, null, null, uid, List.of(), false);
        Field contents = first(fields(d, 16, d.length), F_CONTENTS);
        if (contents == null) return bare;
        Field packed = first(fields(d, contents.start, contents.end), F_COMPRESSED);
        if (packed == null || packed.end - packed.start < 12) return bare;
        byte[] c;
        if (u32(d, packed.start) == 0) {
            c = java.util.Arrays.copyOfRange(d, packed.start + 12, packed.end);
        } else {
            c = inflate(d, packed.start + 12, packed.end, u32(d, packed.start + 4));
        }
        if (c == null) return bare;
        Field controller = first(fields(c, 0, c.length), F_CONTROLLER);
        if (controller == null) return bare;
        List<Field> parts = fields(c, controller.start, controller.end);

        String name = null, vendor = null, version = null;
        Field info = first(parts, F_INFO);
        if (info != null) {
            int arrays = 0;
            for (Field f : fields(c, info.start, info.end)) {
                if (f.type == F_ARRAY) {            // the names in each language, then the vendor's names
                    List<Field> names = elements(c, f);
                    String s = names.isEmpty() ? null : text(c, names.get(0));
                    if (arrays == 0) name = s;
                    else if (arrays == 1) vendor = s;
                    arrays++;
                } else if (f.type == F_VERSION && f.end - f.start >= 12 && version == null) {
                    version = u32(c, f.start) + "." + u32(c, f.start + 4) + "." + u32(c, f.start + 8);
                }
            }
        }
        TreeSet<Edition> editions = new TreeSet<>();
        boolean other = false;
        Field pre = first(parts, F_PREREQUISITES);
        if (pre != null) {
            Field devices = first(fields(c, pre.start, pre.end), F_ARRAY);   // the first list: the phones it is for
            if (devices != null) {
                for (Field dep : elements(c, devices)) {
                    Field u = first(fields(c, dep.start, dep.end), F_UID);
                    if (u == null || u.end - u.start < 4) continue;
                    Edition e = editionOf((int) u32(c, u.start));
                    if (e != null) editions.add(e);
                    else other = true;
                }
            }
        }
        return new Info(Kind.SYMBIAN, blankToNull(name), version, blankToNull(vendor), uid, List.copyOf(editions), other);
    }

    private static Edition editionOf(int uid) {
        for (Edition e : Edition.values()) if (e.uid == uid) return e;
        return null;
    }

    private static String text(byte[] d, Field f) {
        return new String(d, f.start, (f.end - f.start) & ~1, StandardCharsets.UTF_16LE);
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.strip(); }

    private static byte[] inflate(byte[] d, int from, int to, long size) {
        if (size < 0 || size > (8 << 20)) return null;     // a controller is a few kilobytes
        Inflater inf = new Inflater();
        try {
            inf.setInput(d, from, to - from);
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) size);
            byte[] buf = new byte[8192];
            while (!inf.finished() && out.size() <= (8 << 20)) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (DataFormatException e) {
            return null;
        } finally {
            inf.end();
        }
    }

    private static long u32(byte[] d, int p) {
        return (d[p] & 0xFFL) | (d[p + 1] & 0xFFL) << 8 | (d[p + 2] & 0xFFL) << 16 | (d[p + 3] & 0xFFL) << 24;
    }

    private static String hex(long v) { return String.format("0x%08X", v); }

    // ------------------------------------------------------------------ does it suit the phone

    /** One short line for the kind of file. */
    public static String kindLabel(Kind kind) {
        return switch (kind) {
            case JAVA_APP -> "Java app";
            case JAVA_DESCRIPTION -> "Java app description (.jad)";
            case JAVA_NOT_AN_APP -> "Java archive, not a phone app";
            case SYMBIAN -> "Symbian app";
            case SYMBIAN_OLD -> "Symbian app for older phones";
            case UNKNOWN -> "Not an app file";
        };
    }

    /** Whether the file suits a phone of this edition, as far as the file itself says. A hint, not a promise. */
    public static Fit fit(Info info, Edition phone) {
        switch (info.kind()) {
            case JAVA_APP:
                return new Fit(Verdict.FITS, "Java apps suit every phone here");
            case JAVA_DESCRIPTION:
                return new Fit(Verdict.UNSURE, "only a description: the phone also needs the .jar it names, in the same folder");
            case JAVA_NOT_AN_APP:
                return new Fit(Verdict.UNLIKELY, "a Java archive without a MIDlet-Name: the phone will not install it");
            case SYMBIAN_OLD:
                return new Fit(Verdict.UNLIKELY, "made for phones before S60 3rd Edition, this phone refuses those");
            case SYMBIAN:
                break;
            default:
                return new Fit(Verdict.UNLIKELY, "not a .jar, .jad, .sis or .sisx app file");
        }
        List<Edition> eds = info.editions();
        if (eds.isEmpty()) {
            if (info.otherTargets()) return new Fit(Verdict.UNSURE, "lists phones this window does not know: the phone decides");
            return new Fit(Verdict.UNSURE, "does not say which S60 edition it is for (3rd Edition suits the N95 8GB and N73, 5th Edition the 5800)");
        }
        String listed = String.join(", ", eds.stream().map(e -> e.label).toList());
        if (phone.touch()) {
            if (eds.contains(phone)) return new Fit(Verdict.FITS, "says it is for " + phone.label);
            if (eds.get(eds.size() - 1).level < phone.level) {
                return new Fit(Verdict.UNSURE, "made for " + listed + " (keypad phones): many of those run on this touch phone, some do not");
            }
            return new Fit(Verdict.UNLIKELY, "says it is for " + listed + ", newer than this phone (" + phone.label + ")");
        }
        boolean third = false, older = false;
        for (Edition e : eds) {
            if (!e.touch()) third = true;
            if (e.level <= phone.level) older = true;
        }
        if (older) return new Fit(Verdict.FITS, "says it is for " + listed);
        if (third) return new Fit(Verdict.UNSURE, "says it is for " + listed + ", newer than this phone (" + phone.label + "): the phone may warn or refuse");
        return new Fit(Verdict.UNLIKELY, "says it is for " + listed + ", this phone is " + phone.label);
    }
}
