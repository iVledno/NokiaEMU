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
    public record State(String name, String label, Path image, int rotation, String enterKey) { }

    public final Path dir;
    public final String id;
    public final String name;
    public final String engineDevice;
    public final String wslDistro;
    public final int vncDisplay;
    public final int qmpPort;
    public final int artWidth;
    public final int artHeight;
    public final Rectangle screen;
    public final List<State> states;
    public final List<KeyDef> keys;

    private PhoneProfile(Path dir, Map<String, Object> m) {
        this.dir = dir;
        id = str(m, "id");
        name = str(m, "name");
        Map<String, Object> eng = obj(m, "engine");
        engineDevice = str(eng, "device");
        wslDistro = str(eng, "wslDistro");
        vncDisplay = num(eng, "vncDisplay");
        qmpPort = num(eng, "qmpPort");
        if (vncDisplay < 0 || vncDisplay > 99) throw bad("engine.vncDisplay", "must be 0..99");
        if (qmpPort < 1024 || qmpPort > 65535) throw bad("engine.qmpPort", "must be 1024..65535");
        Map<String, Object> art = obj(m, "art");
        artWidth = num(art, "width");
        artHeight = num(art, "height");
        if (artWidth <= 0 || artHeight <= 0) throw bad("art", "width and height must be positive");
        Map<String, Object> sc = obj(m, "screen");
        screen = new Rectangle(num(sc, "x"), num(sc, "y"), num(sc, "w"), num(sc, "h"));
        if (screen.width <= 0 || screen.height <= 0) throw bad("screen", "w and h must be positive");

        List<State> st = new ArrayList<>();
        for (Object o : list(m, "states")) {
            Map<String, Object> s = asObj(o, "states[]");
            int rot = s.containsKey("rotation") ? num(s, "rotation") : 0;
            if (rot != 0 && rot != 90 && rot != 270) throw bad("states[].rotation", "must be 0, 90 or 270");
            String enter = s.get("enterKey") instanceof String e ? e : null;
            String sname = str(s, "name");
            st.add(new State(sname, s.get("label") instanceof String l ? l : sname, dir.resolve(str(s, "image")), rot, enter));
        }
        if (st.isEmpty()) throw bad("states", "needs at least one state");
        states = List.copyOf(st);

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
            double w = dbl(k, "w"), h = dbl(k, "h");
            if (w <= 0 || h <= 0) throw bad("keys[" + kname + "]", "w and h must be positive");
            ks.add(new KeyDef(kname, k.get("label") instanceof String l ? l : kname, str(k, "qcode"),
                    shape.equals("ellipse"), dbl(k, "x"), dbl(k, "y"), w, h, Set.copyOf(in), List.copyOf(pc)));
        }
        keys = List.copyOf(ks);
    }

    public static PhoneProfile load(Path dir) {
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
            return new PhoneProfile(dir, asObj(o, "phone.json"));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("phone profile " + f + ": " + e.getMessage());
        }
    }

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
