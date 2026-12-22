package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;
import static nokiaemu.TestMain.throwsMsg;

import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;
import java.nio.file.Files;
import java.nio.file.Path;

import nokiaemu.profile.KeyDef;
import nokiaemu.profile.PhoneProfile;

final class PhoneProfileTest {
    static final String GOOD = """
            {"id":"t","name":"Test phone",
             "engine":{"device":"dev@1","wslDistro":"Ubuntu","vncDisplay":7,"qmpPort":4447},
             "art":{"width":100,"height":200},
             "screen":{"x":10,"y":20,"w":80,"h":100},
             "states":[{"name":"closed","image":"a.png"},{"name":"open","label":"Open","image":"b.png","rotation":90,"enterKey":"f13"}],
             "keys":[
               {"name":"lsk","qcode":"f5","x":10,"y":130,"w":20,"h":10,"pc":["F5","OPEN_BRACKET"]},
               {"name":"ok","qcode":"f6","shape":"ellipse","x":40,"y":130,"w":20,"h":20},
               {"name":"one","qcode":"1","x":10,"y":170,"w":20,"h":10,"states":["open"],"pc":["1","NUMPAD1"]}
             ]}
            """;

    static Path fixture(String json) throws Exception {
        Path d = Files.createTempDirectory("nokiaemu-profile");
        Files.writeString(d.resolve("phone.json"), json);
        d.toFile().deleteOnExit();
        return d;
    }

    static void testLoadsFields() throws Exception {
        PhoneProfile p = PhoneProfile.load(fixture(GOOD));
        eq("dev@1", p.engineDevice);
        eq(7, p.vncDisplay);
        eq(4447, p.qmpPort);
        eq(80, p.screen.width);
        eq(2, p.states.size());
        eq(90, p.state("open").rotation());
        eq("f13", p.state("open").enterKey());
        eq(null, p.state("closed").enterKey());
        eq("closed", p.state("closed").label());
        eq(3, p.keys.size());
        eq(1, p.copy);
        eq(p.id, p.key);
    }

    static void testCopiesHaveTheirOwnPortsAndKey() throws Exception {
        PhoneProfile p = PhoneProfile.load(fixture(GOOD));
        PhoneProfile second = p.copy(2), third = PhoneProfile.load(p.dir, 3);
        eq(17, second.vncDisplay);
        eq(4457, second.qmpPort);
        eq(p.id, second.id);
        eq(p.id + "-2", second.key);
        eq(p.name + " (2)", second.name);
        eq(27, third.vncDisplay);
        eq(4467, third.qmpPort);
        check(p.copy(1) == p, "copy 1 is the phone itself");
        check(throwsMsg(IllegalArgumentException.class, () -> p.copy(10)).contains("copies"), "at most nine copies");
    }

    static void testKeyAtRespectsShapeEdgesAndState() throws Exception {
        PhoneProfile p = PhoneProfile.load(fixture(GOOD));
        eq("lsk", p.keyAt("closed", 15, 135).name());
        eq("lsk", p.keyAt("closed", 10, 130).name());           // edge counts
        eq("lsk", p.keyAt("closed", 30, 140).name());
        eq(null, p.keyAt("closed", 30.5, 135));
        eq("ok", p.keyAt("closed", 50, 140).name());            // ellipse centre
        eq(null, p.keyAt("closed", 41, 131));                   // ellipse corner is outside
        eq(null, p.keyAt("closed", 15, 175));                   // keypad key hidden when closed
        eq("one", p.keyAt("open", 15, 175).name());
    }

    static void testPcKeyLookup() throws Exception {
        PhoneProfile p = PhoneProfile.load(fixture(GOOD));
        eq("lsk", p.keyForPc(KeyEvent.VK_F5).name());
        eq("lsk", p.keyForPc(KeyEvent.VK_OPEN_BRACKET).name());
        eq("one", p.keyForPc(KeyEvent.VK_NUMPAD1).name());
        eq(null, p.keyForPc(KeyEvent.VK_Q));
    }

    static void testErrorsNameTheField() throws Exception {
        Path missing = Files.createTempDirectory("nokiaemu-none");
        missing.toFile().deleteOnExit();
        check(throwsMsg(IllegalArgumentException.class, () -> PhoneProfile.load(missing)).contains("phone.json"), "missing file names the file");
        check(throwsMsg(IllegalArgumentException.class, () -> PhoneProfile.load(fixture(GOOD.replace("\"qmpPort\":4447", "\"qmpPort\":\"x\"")))).contains("qmpPort"), "bad port names the field");
        check(throwsMsg(IllegalArgumentException.class, () -> PhoneProfile.load(fixture(GOOD.replace("\"device\":\"dev@1\",", "")))).contains("device"), "missing device names the field");
        check(throwsMsg(IllegalArgumentException.class, () -> PhoneProfile.load(fixture(GOOD.replace("\"OPEN_BRACKET\"", "\"NOPE\"")))).contains("NOPE"), "unknown PC key is named");
        check(throwsMsg(IllegalArgumentException.class, () -> PhoneProfile.load(fixture(GOOD.replace("[\"open\"]", "[\"sideways\"]")))).contains("sideways"), "unknown state is named");
        check(throwsMsg(IllegalArgumentException.class, () -> PhoneProfile.load(fixture(GOOD.replace("\"rotation\":90", "\"rotation\":45")))).contains("rotation"), "bad rotation is named");
        check(throwsMsg(IllegalArgumentException.class, () -> PhoneProfile.load(fixture("{not json"))).contains("phone.json"), "bad JSON names the file");
    }

    /** The shipped N95 8GB profile loads and has every key of the phone (its pictures are built locally). */
    static void testShippedN95Profile() {
        Path dir = Path.of("phones", "n95-8gb-photo");
        if (!Files.exists(dir.resolve("phone.json"))) throw new AssertionError("run the tests from the repository root (phones/n95-8gb-photo/phone.json not found)");
        PhoneProfile p = PhoneProfile.load(dir);
        eq("nokia-n95-8gb-rm320@35.0.001-v05", p.engineDevice);
        eq(240, p.screen.width);
        eq(320, p.screen.height);
        for (String must : new String[] {"lsk", "rsk", "ok", "up", "down", "left", "right", "menu", "call", "end", "clear", "1", "0", "star", "hash"}) {
            check(p.key(must) != null && p.key(must).drawn(), "key " + must + " is drawn");
        }
    }

    static void testTouchAccelAndFeatures() throws Exception {
        PhoneProfile plain = PhoneProfile.load(fixture(GOOD));
        eq(false, plain.touch);
        check(plain.has("camera") && plain.has("wlan"), "a profile that lists no features has them all");
        eq(null, plain.states.get(0).accel());
        PhoneProfile p = PhoneProfile.load(fixture(GOOD.replace("\"states\":[{\"name\":\"closed\",", "\"touch\":true,\"features\":[\"gps\"],\"states\":[{\"name\":\"closed\",\"accel\":\"0,1000,0\",")));
        eq(true, p.touch);
        check(p.has("gps") && !p.has("camera"), "only the listed features");
        eq("0,1000,0", p.states.get(0).accel());
        check(throwsMsg(IllegalArgumentException.class, () -> PhoneProfile.load(fixture(GOOD.replace("{\"name\":\"closed\",", "{\"name\":\"closed\",\"accel\":\"up\",")))).contains("accel"), "bad accel is named");
    }

    static void testShipped5800Profile() {
        check5800(PhoneProfile.load(Path.of("phones", "5800-xm-photo")), false);   // its picture is built locally
    }

    static void check5800(PhoneProfile p, boolean built) {
        eq("5800-xm", p.id);
        eq("nokia-5800-rm356", p.engineDevice);
        eq(360, p.screen.width);
        eq(640, p.screen.height);
        eq(true, p.touch);
        PhoneProfile n95 = PhoneProfile.load(Path.of("phones", "n95-8gb-photo"));
        check(p.vncDisplay != n95.vncDisplay && p.qmpPort != n95.qmpPort, "the two phones use different engine ports");
        for (PhoneProfile.State s : p.states) {
            check(!built || Files.exists(s.image()), "artwork exists: " + s.image());
            check(s.accel() != null, "state " + s.name() + " tells the accelerometer how the phone is held");
        }
        Rectangle2D art = new Rectangle2D.Double(0, 0, p.artWidth, p.artHeight);
        for (String must : new String[] {"call", "menu", "end"}) {
            KeyDef k = p.key(must);
            check(k != null && k.drawn() && art.contains(k.x(), k.y(), k.w(), k.h()), "key " + must + " is drawn on the picture");
            check(!new Rectangle2D.Double(k.x(), k.y(), k.w(), k.h()).intersects(p.screen), "key " + must + " does not cover the screen");
        }
        for (String side : new String[] {"power", "volup", "voldown", "camera", "lock"}) check(p.key(side) != null, "key " + side);
    }

    /** The N73: one skin, cut from a photograph (the picture is built locally), every key of the phone's front on it. */
    static void testShippedN73Profile() {
        PhoneProfile p = PhoneProfile.load(Path.of("phones", "n73-photo"));
        eq("n73", p.id);
        eq("nokia-n73-rm133", p.engineDevice);
        eq(240, p.screen.width);
        eq(320, p.screen.height);
        eq(false, p.touch);
        check(p.has("camera") && p.has("bluetooth") && p.has("radio"), "the engine's N73 has these since 2026-12-22");
        check(!p.has("gps") && !p.has("wlan"), "the real N73 has neither");
        eq("f14", p.states.get(0).enterKey());   // lens cover: F14 closes it, F13 opens it and starts Camera
        check(p.has("typing") && p.has("sms") && p.has("install"), "the N73 types from the PC keyboard, receives text messages and installs apps");
        for (String other : new String[] {"n95-8gb-photo", "5800-xm-photo"}) {
            PhoneProfile o = PhoneProfile.load(Path.of("phones", other));
            check(p.vncDisplay != o.vncDisplay && p.qmpPort != o.qmpPort, "own engine ports, not those of " + other);
        }
        check(p.vncDisplay != 8 && p.qmpPort != 4448, "not the ports of the development engine");
        Rectangle2D art = new Rectangle2D.Double(0, 0, p.artWidth, p.artHeight);
        String[] front = {"lsk", "rsk", "call", "end", "up", "down", "left", "right", "ok", "menu", "edit", "multimedia", "clear",
            "1", "2", "3", "4", "5", "6", "7", "8", "9", "star", "0", "hash"};
        String state = p.states.get(0).name();
        for (String name : front) {
            KeyDef k = p.key(name);
            check(k != null && k.drawn() && art.contains(k.x(), k.y(), k.w(), k.h()), "key " + name + " is on the picture");
            check(!new Rectangle2D.Double(k.x(), k.y(), k.w(), k.h()).intersects(p.screen), "key " + name + " does not cover the screen");
            eq(name, p.keyAt(state, k.x() + k.w() / 2, k.y() + k.h() / 2).name());   // no other key lies over its middle
        }
        for (String side : new String[] {"power", "volup", "voldown", "camera"}) check(p.key(side) != null && !p.key(side).pcKeys().isEmpty(), "key " + side);
        eq("f1", p.key("edit").qcode());         // the engine's N73 key map: the pencil key is F1, Multimedia F20
        eq("f20", p.key("multimedia").qcode());
    }

    static void testShippedN79Profile() {
        PhoneProfile p = PhoneProfile.load(Path.of("phones", "n79-photo"));
        eq("n79", p.id);
        eq("nokia-n79-rm348", p.engineDevice);
        checkFront(p, "upright", "multimedia");
        eq("f20", p.key("multimedia").qcode());
        // the lens cover: the camera key opens it while it is shut
        eq(1, p.switches.size());
        eq("f23", p.switches.get(0).on());
        eq("f24", p.switches.get(0).off());
        check(p.key(p.switches.get(0).opensWith()) != null, "the key that opens the cover is one of the phone's");
    }

    /** A phone whose accelerometer is told about one position has to be told about all of them, or it stays turned. */
    static void testEveryPositionTellsTheAccelerometer() throws Exception {
        try (var dirs = java.nio.file.Files.list(Path.of("phones"))) {
            for (Path d : dirs.filter(x -> java.nio.file.Files.exists(x.resolve("phone.json"))).toList()) {
                PhoneProfile p = PhoneProfile.load(d);
                long told = p.states.stream().filter(x -> x.accel() != null).count();
                check(told == 0 || told == p.states.size(), p.id + ": " + told + " of " + p.states.size() + " positions have an accel value");
            }
        }
    }

    /** The N86 8MP: the number keys only with the phone slid open, and two slides that report themselves separately. */
    static void testShippedN86Profile() {
        PhoneProfile p = PhoneProfile.load(Path.of("phones", "n86-photo"));
        eq("n86", p.id);
        eq("nokia-n86-rm484", p.engineDevice);
        checkFront(p, "keypad");
        KeyDef five = p.key("5"), menu = p.key("menu");
        eq(null, p.keyAt("closed", five.x() + five.w() / 2, five.y() + five.h() / 2));
        // two slides, each with its own switch: f21/f22 the number keys', f13/f14 the media keys'
        eq(java.util.List.of("f21"), p.state("closed").codesTo(p.state("keypad")));
        eq(java.util.List.of("f22"), p.state("keypad").codesTo(p.state("closed")));
        eq(java.util.List.of("f22", "f13"), p.state("keypad").codesTo(p.state("landscape")));
        eq(java.util.List.of("f14", "f21"), p.state("landscape").codesTo(p.state("keypad")));
        eq(java.util.List.of("f14"), p.state("landscape").codesTo(p.state("closed")));
        PhoneProfile n95 = PhoneProfile.load(Path.of("phones", "n95-8gb-photo"));
        eq(java.util.List.of(), n95.state("closed").codesTo(n95.state("keypad")));
        eq(java.util.List.of("f13"), n95.state("keypad").codesTo(n95.state("landscape")));
        eq(java.util.List.of("f14"), n95.state("landscape").codesTo(n95.state("closed")));
        eq(270, p.state("landscape").rotation());
        // the menu key lies askew: its ends are at the lower left and the upper right
        double cx = menu.x() + menu.w() / 2, cy = menu.y() + menu.h() / 2;
        eq("menu", p.keyAt("closed", cx + 14, cy - 13).name());
        eq("menu", p.keyAt("closed", cx - 14, cy + 13).name());
        eq(null, p.keyAt("closed", cx + 14, cy + 13));
    }

    /** Every key of the front is on the picture, off the screen and under the mouse; the ports are the phone's own. */
    static void checkFront(PhoneProfile p, String state, String... more) {
        eq(240, p.screen.width);
        eq(320, p.screen.height);
        Rectangle2D art = new Rectangle2D.Double(0, 0, p.artWidth, p.artHeight);
        java.util.List<String> front = new java.util.ArrayList<>(java.util.List.of("lsk", "rsk", "call", "end", "menu", "clear", "up", "down", "left", "right", "ok",
            "1", "2", "3", "4", "5", "6", "7", "8", "9", "star", "0", "hash"));
        front.addAll(java.util.List.of(more));
        for (String name : front) {
            KeyDef k = p.key(name);
            check(k != null && k.drawn() && art.contains(k.x(), k.y(), k.w(), k.h()), "key " + name + " is on the picture");
            check(!new Rectangle2D.Double(k.x(), k.y(), k.w(), k.h()).intersects(p.screen), "key " + name + " does not cover the screen");
            eq(name, p.keyAt(state, k.x() + k.w() / 2, k.y() + k.h() / 2).name());
        }
        for (String side : new String[] {"power", "volup", "voldown", "camera"}) check(p.key(side) != null && !p.key(side).pcKeys().isEmpty(), "key " + side);
        eq("f15", p.key("camera").halfQcode());
        for (String other : new String[] {"n95-8gb", "5800-xm", "n73", "n82", "e71", "e61", "6124c", "6210n", "n79", "n86"}) {
            if (other.equals(p.id)) continue;
            PhoneProfile o = PhoneProfile.load(Path.of("phones", other + "-photo"));
            check(p.vncDisplay != o.vncDisplay && p.qmpPort != o.qmpPort, "own engine ports, not those of " + other);
        }
    }

    /** The key map of the N95 8GB photo skin (its pictures are built locally). */
    static void testKeyMapOfTheN95() {
        checkKeyMap(PhoneProfile.load(Path.of("phones", "n95-8gb-photo")));
    }

    static void checkKeyMap(PhoneProfile p) {
        eq("n95-8gb", p.id);
        Rectangle2D art = new Rectangle2D.Double(0, 0, p.artWidth, p.artHeight);
        for (KeyDef k : p.keys) {
            if (!k.drawn()) {
                check(!k.pcKeys().isEmpty(), "keyboard-only key " + k.name() + " has a PC key");
                continue;
            }
            check(art.contains(k.x(), k.y(), k.w(), k.h()), "key " + k.name() + " lies on the picture");
            check(!new Rectangle2D.Double(k.x(), k.y(), k.w(), k.h()).intersects(p.screen), "key " + k.name() + " does not cover the screen");
        }
        // the two skins place the keys differently, so the points are taken from the keys themselves
        KeyDef menu = p.key("menu"), lsk = p.key("lsk"), ok = p.key("ok"), five = p.key("5");
        eq("menu", p.keyAt("closed", menu.x() + menu.w() / 2, menu.y() + menu.h() / 2).name());   // the black key wins over the softkey under it
        eq("lsk", p.keyAt("closed", lsk.x() + lsk.w() * 0.15, lsk.y() + lsk.h() * 0.3).name());
        eq("ok", p.keyAt("closed", ok.x() + ok.w() / 2, ok.y() + ok.h() / 2).name());
        eq(null, p.keyAt("closed", five.x() + five.w() / 2, five.y() + five.h() / 2));              // keypad hidden when closed
        eq("5", p.keyAt("keypad", five.x() + five.w() / 2, five.y() + five.h() / 2).name());
        eq(null, p.keyAt("keypad", 0, 0));                        // keyboard-only keys are never under the mouse
        eq("camera", p.keyForPc(java.awt.event.KeyEvent.VK_C).name());
        eq("f15", p.key("camera").halfQcode());                 // two-stage: the focus stage goes down first
        eq(null, p.key("ok").halfQcode());
    }

    static void testKeyWithoutPositionOrPcKeyIsRejected() throws Exception {
        String bad = GOOD.replace("{\"name\":\"ok\",\"qcode\":\"f6\",\"shape\":\"ellipse\",\"x\":40,\"y\":130,\"w\":20,\"h\":20}", "{\"name\":\"ok\",\"qcode\":\"f6\"}");
        check(!bad.equals(GOOD), "fixture edited");
        check(throwsMsg(IllegalArgumentException.class, () -> PhoneProfile.load(fixture(bad))).contains("ok"), "the key is named");
    }
}
