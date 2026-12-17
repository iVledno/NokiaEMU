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

    /** The shipped N95 8GB profile: loads, artwork exists, keys sit on the art and do not overlap. */
    static void testShippedN95Profile() {
        Path dir = Path.of("phones", "n95-8gb");
        if (!Files.exists(dir.resolve("phone.json"))) throw new AssertionError("run the tests from the repository root (phones/n95-8gb/phone.json not found)");
        PhoneProfile p = PhoneProfile.load(dir);
        eq("nokia-n95-8gb-rm320@35.0.001-v05", p.engineDevice);
        eq(240, p.screen.width);
        eq(320, p.screen.height);
        for (PhoneProfile.State s : p.states) check(Files.exists(s.image()), "artwork exists: " + s.image());
        Rectangle2D art = new Rectangle2D.Double(0, 0, p.artWidth, p.artHeight);
        for (KeyDef k : p.keys) {
            check(art.contains(k.x(), k.y(), k.w(), k.h()), "key " + k.name() + " lies on the artwork");
            check(!new Rectangle2D.Double(k.x(), k.y(), k.w(), k.h()).intersects(p.screen), "key " + k.name() + " does not cover the screen");
        }
        for (PhoneProfile.State s : p.states) {
            for (int a = 0; a < p.keys.size(); a++) {
                for (int b = a + 1; b < p.keys.size(); b++) {
                    KeyDef ka = p.keys.get(a), kb = p.keys.get(b);
                    if (!ka.visibleIn(s.name()) || !kb.visibleIn(s.name())) continue;
                    if (ka.ellipse() || kb.ellipse()) continue;      // the navigation ring legitimately nests
                    boolean hit = new Rectangle2D.Double(ka.x(), ka.y(), ka.w(), ka.h()).intersects(kb.x(), kb.y(), kb.w(), kb.h());
                    check(!hit, "keys " + ka.name() + " and " + kb.name() + " overlap in state " + s.name());
                }
            }
        }
        for (String must : new String[] {"lsk", "rsk", "ok", "up", "down", "left", "right", "menu", "call", "end", "clear", "1", "0", "star", "hash"}) {
            check(p.key(must) != null, "key " + must + " is defined");
        }
    }
}
