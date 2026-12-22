package nokiaemu.profile;

import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import nokiaemu.util.Json;

/** Everything specific to one phone model, read from <dir>/phone.json. */
public final class PhoneProfile {

    /** One slide position: its artwork, how the whole phone is turned, and the key that tells the phone. */
    /** view is the part of the artwork shown in this state (art units). */
    /** accel: what the phone's accelerometer reads in this position ("x,y,z" in milli-g), or null when it has none. */
    /**
     * leaveKey: for a phone with more than one slide, the code that puts this position's slide back (null: the next
     * position's enterKey says it all, as on a phone with one slide switch).
     */
    public record State(String name, String label, Path image, Rectangle view, int rotation, String enterKey, String leaveKey, String accel) {
        /** The codes that take the phone from this position to another, in the order they are sent. */
        public List<String> codesTo(State to) {
            List<String> out = new ArrayList<>();
            if (leaveKey != null && !to.name.equals(name)) out.add(leaveKey);
            if (to.enterKey != null && !to.enterKey.equals(enterKey)) out.add(to.enterKey);
            return out;
        }
    }

    /**
     * Something on the phone that stays where it is put and does not change its picture, such as a lens cover: the
     * code that says it is open, and the one that says it is shut. opensWith names a key that is of no use while it
     * is shut (the camera key): pressed then, it opens the switch instead. May be null.
     */
    public record Switch(String name, String label, String on, String off, String opensWith) { }

    /** The most copies of one phone that can be on at once (each has its own engine ports). */
    public static final int MAX_COPIES = 9;

    public final Path dir;
    public final String id;
    /** 1 for the phone itself; 2 and up for a further copy of it, with its own memory, files, number and ports. */
    public final int copy;
    /** What this phone's own things are filed under: the id, and "-2", "-3" ... for a copy. */
    public final String key;
    public final String name;
    /** What this picture set is called in the phone list ("Photo"). */
    public final String skin;
    /** One short line about the phone for the phone list. */
    public final String about;
    public final String engineDevice;
    public final String wslDistro;
    public final int vncDisplay;
    public final int qmpPort;
    public final int artWidth;
    public final int artHeight;
    public final Rectangle screen;
    public final List<State> states;
    public final List<Switch> switches;
    public final List<KeyDef> keys;
    /** True for a phone with a touch screen: the mouse on the screen is a finger. */
    public final boolean touch;
    /** What the engine can do for this phone ("sms", "camera", "gps", "bluetooth", "wlan"); null when the file does not say: everything. */
    private final Set<String> features;
    private final String unlock;

    private PhoneProfile(Path dir, Map<String, Object> m, int copy) {
        if (copy < 1 || copy > MAX_COPIES) throw new IllegalArgumentException("a phone can have copies 1 to " + MAX_COPIES);
        this.dir = dir;
        this.copy = copy;
        id = str(m, "id");
        key = copy == 1 ? id : id + "-" + copy;
        name = str(m, "name") + (copy == 1 ? "" : " (" + copy + ")");
        skin = m.get("skin") instanceof String s && !s.isBlank() ? s : dir.getFileName().toString();
        about = m.get("about") instanceof String s ? s : "";
        Map<String, Object> eng = obj(m, "engine");
        engineDevice = str(eng, "device");
        wslDistro = str(eng, "wslDistro");
        // a copy's engine listens ten ports further on, so every copy of every phone has its own
        vncDisplay = num(eng, "vncDisplay") + 10 * (copy - 1);
        qmpPort = num(eng, "qmpPort") + 10 * (copy - 1);
        if (vncDisplay < 0 || vncDisplay > 99) throw bad("engine.vncDisplay", "must be 0..99");
        if (qmpPort < 1024 || qmpPort > 65535) throw bad("engine.qmpPort", "must be 1024..65535");
        Map<String, Object> art = obj(m, "art");
        artWidth = num(art, "width");
        artHeight = num(art, "height");
        if (artWidth <= 0 || artHeight <= 0) throw bad("art", "width and height must be positive");
        Map<String, Object> sc = obj(m, "screen");
        screen = new Rectangle(num(sc, "x"), num(sc, "y"), num(sc, "w"), num(sc, "h"));
        if (screen.width <= 0 || screen.height <= 0) throw bad("screen", "w and h must be positive");
        touch = Boolean.TRUE.equals(m.get("touch"));
        unlock = m.get("unlock") instanceof String u ? u : "rsk";
        if (m.containsKey("features")) {
            Set<String> f = new LinkedHashSet<>();
            for (Object o : list(m, "features")) f.add(String.valueOf(o));
            features = Set.copyOf(f);
        } else {
            features = null;
        }

        List<State> st = new ArrayList<>();
        for (Object o : list(m, "states")) {
            Map<String, Object> s = asObj(o, "states[]");
            int rot = s.containsKey("rotation") ? num(s, "rotation") : 0;
            if (rot != 0 && rot != 90 && rot != 270) throw bad("states[].rotation", "must be 0, 90 or 270");
            String enter = s.get("enterKey") instanceof String e ? e : null, leave = s.get("leaveKey") instanceof String e ? e : null;
            String sname = str(s, "name");
            Rectangle view = new Rectangle(0, 0, artWidth, artHeight);
            if (s.containsKey("view")) {
                Map<String, Object> v = obj(s, "view");
                view = new Rectangle(num(v, "x"), num(v, "y"), num(v, "w"), num(v, "h"));
                if (view.width <= 0 || view.height <= 0 || !new Rectangle(0, 0, artWidth, artHeight).contains(view)) throw bad("states[" + sname + "].view", "must lie inside the artwork");
            }
            String accel = s.get("accel") instanceof String a ? a : null;
            if (accel != null && !accel.matches("-?\\d{1,5},-?\\d{1,5},-?\\d{1,5}")) throw bad("states[" + sname + "].accel", "must be \"x,y,z\" in milli-g");
            st.add(new State(sname, s.get("label") instanceof String l ? l : sname, dir.resolve(str(s, "image")), view, rot, enter, leave, accel));
        }
        if (st.isEmpty()) throw bad("states", "needs at least one state");
        states = List.copyOf(st);

        List<Switch> sw = new ArrayList<>();
        if (m.containsKey("switches")) for (Object o : list(m, "switches")) {
            Map<String, Object> s = asObj(o, "switches[]");
            sw.add(new Switch(str(s, "name"), str(s, "label"), str(s, "on"), str(s, "off"), s.get("opensWith") instanceof String k ? k : null));
        }
        switches = List.copyOf(sw);

        List<KeyDef> ks = new ArrayList<>();
        for (Object o : list(m, "keys")) {
            Map<String, Object> k = asObj(o, "keys[]");
            String kname = str(k, "name");
            String shape = k.get("shape") instanceof String sh ? sh : "rect";
            if (!shape.equals("rect") && !shape.equals("ellipse")) throw bad("keys[" + kname + "].shape", "must be rect or ellipse");
            Set<String> in = new LinkedHashSet<>();
            if (k.containsKey("states")) {
                for (Object so : list(k, "states")) {
                    String sn = String.valueOf(so);
                    if (st.stream().noneMatch(x -> x.name().equals(sn))) throw bad("keys[" + kname + "].states", "unknown state " + sn);
                    in.add(sn);
                }
            }
            List<Integer> pc = new ArrayList<>();
            if (k.containsKey("pc")) {
                for (Object po : list(k, "pc")) pc.add(vk(String.valueOf(po), kname));
            }
            // a key with no x/y/w/h is not on the picture: it can only be pressed from the PC keyboard
            boolean drawn = k.containsKey("x") || k.containsKey("y") || k.containsKey("w") || k.containsKey("h");
            double w = drawn ? dbl(k, "w") : 0, h = drawn ? dbl(k, "h") : 0;
            if (drawn && (w <= 0 || h <= 0)) throw bad("keys[" + kname + "]", "w and h must be positive");
            if (!drawn && pc.isEmpty()) throw bad("keys[" + kname + "]", "needs a position (x, y, w, h) or a pc key");
            double round = k.containsKey("round") ? dbl(k, "round") : 0, turn = k.containsKey("turn") ? dbl(k, "turn") : 0, reach = k.containsKey("reach") ? dbl(k, "reach") : 0;
            if (round < 0 || reach < 0) throw bad("keys[" + kname + "]", "round and reach must not be negative");
            ks.add(new KeyDef(kname, k.get("label") instanceof String l ? l : kname, str(k, "qcode"),
                    k.get("half") instanceof String half && !half.isBlank() ? half : null,
                    shape.equals("ellipse"), drawn ? dbl(k, "x") : 0, drawn ? dbl(k, "y") : 0, w, h, round, turn, reach, Set.copyOf(in), List.copyOf(pc)));
        }
        keys = List.copyOf(ks);
    }

    public static PhoneProfile load(Path dir) { return load(dir, 1); }

    /** This phone as its copy number n (1 = the phone itself). */
    public PhoneProfile copy(int n) { return n == copy ? this : load(dir, n); }

    public static PhoneProfile load(Path dir, int copy) {
        Path f = dir.resolve("phone.json");
        String text;
        try {
            text = Files.readString(f, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read the phone profile " + f + ": " + e.getMessage());
        }
        Object o;
        try {
            o = Json.parse(text);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("phone profile " + f + ": " + e.getMessage());
        }
        try {
            return new PhoneProfile(dir, asObj(o, "phone.json"), copy);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("phone profile " + f + ": " + e.getMessage());
        }
    }

    /** The key that opens the key lock after the left soft key ("Unlock"): the right soft key ("OK"), on many phones star. Null: no such lock. */
    public KeyDef unlockKey() { return key("lsk") == null ? null : key(unlock); }

    /** How the key lock is opened by hand, for the texts. */
    public String unlockText() {
        KeyDef k = unlockKey();
        String second = k == null ? "" : k.name().equals("rsk") ? "the right soft key" : k.name().equals("star") ? "the * key" : "the " + k.label() + " key";
        return "press the left soft key, then " + second + " at once";
    }

    /** True when the engine emulates this part of the phone. */
    public boolean has(String feature) { return features == null || features.contains(feature); }

    /** True only when the profile itself lists the feature (for hardware most phones do not have, like a proximity sensor). */
    public boolean names(String feature) { return features != null && features.contains(feature); }

    public State state(String name) {
        for (State s : states) if (s.name().equals(name)) return s;
        throw new IllegalArgumentException("unknown state " + name);
    }

    /** The key drawn at this artwork position in this state, or null. Later keys in the file win. */
    public KeyDef keyAt(String state, double artX, double artY) {
        for (int i = keys.size() - 1; i >= 0; i--) {
            KeyDef k = keys.get(i);
            if (k.visibleIn(state) && k.contains(artX, artY)) return k;
        }
        return null;
    }

    /** The phone key bound to this PC key code (KeyEvent.VK_*), or null. */
    public KeyDef keyForPc(int vk) {
        for (KeyDef k : keys) if (k.pcKeys().contains(vk)) return k;
        return null;
    }

    /** The key with this name that exists in this slide state, or null. */
    public KeyDef key(String name, String state) {
        for (KeyDef k : keys) if (k.name().equals(name) && k.visibleIn(state)) return k;
        return null;
    }

    public KeyDef key(String name) {
        for (KeyDef k : keys) if (k.name().equals(name)) return k;
        return null;
    }

    private static int vk(String name, String key) {
        try {
            Field f = KeyEvent.class.getField("VK_" + name);
            return f.getInt(null);
        } catch (ReflectiveOperationException e) {
            throw bad("keys[" + key + "].pc", "unknown PC key " + name + " (use java.awt.event.KeyEvent VK_ names without the prefix)");
        }
    }

    private static IllegalArgumentException bad(String field, String why) {
        return new IllegalArgumentException("field \"" + field + "\": " + why);
    }

    private static String str(Map<String, Object> m, String k) {
        if (m.get(k) instanceof String s && !s.isBlank()) return s;
        throw bad(k, "missing or not text");
    }

    private static double dbl(Map<String, Object> m, String k) {
        if (m.get(k) instanceof Double d) return d;
        throw bad(k, "missing or not a number");
    }

    private static int num(Map<String, Object> m, String k) {
        double d = dbl(m, k);
        if (d != Math.rint(d)) throw bad(k, "must be a whole number");
        return (int) d;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObj(Object o, String what) {
        if (o instanceof Map<?, ?>) return (Map<String, Object>) o;
        throw bad(what, "must be an object");
    }

    private static Map<String, Object> obj(Map<String, Object> m, String k) {
        if (!m.containsKey(k)) throw bad(k, "missing");
        return asObj(m.get(k), k);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Map<String, Object> m, String k) {
        if (m.get(k) instanceof List<?> l) return (List<Object>) l;
        throw bad(k, "missing or not a list");
    }
}
