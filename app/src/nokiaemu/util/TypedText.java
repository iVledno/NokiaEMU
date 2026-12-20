package nokiaemu.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Text typed on the PC as key presses of a hardware keyboard attached to the phone. The engine's key
 * map gives the phone letter and punctuation keys (qembian's keymap.toml, engine patch 0020), and the
 * firmware writes them into whatever text box is open. What was found on the phones:
 * <ul>
 * <li>a letter key writes its small letter;</li>
 * <li>Shift is the phone's edit ("pencil") key: after a short Shift press the phone opens its edit
 * menu, so a capital letter is typed with Caps Lock on, and a symbol from a key's upper row with
 * Shift held for over a second, which the phone takes as a plain held Shift;</li>
 * <li>on a phone with a number keypad a digit key is the keypad's own key and multi-taps letters; held
 * down it writes the digit. A phone without one (a touch phone) takes a digit key as the digit.</li>
 * </ul>
 * The key layout is the British one the firmware carries (Shift + ' is @).
 */
public final class TypedText {
    private TypedText() { }

    public enum How { TAP, CAPS, SHIFT_HELD, HELD }

    /** One key to press: its engine key name and how. */
    public record Stroke(String qcode, How how) { }

    private static final String[][] TABLE_PLAIN = {
        {" ", "spc"}, {".", "dot"}, {",", "comma"}, {"/", "slash"}, {"-", "minus"}, {";", "semicolon"},
        {"'", "apostrophe"}, {"=", "equal"}, {"\n", "kp_enter"},
    };
    private static final String[][] TABLE_SHIFT = {
        {"?", "slash"}, {":", "semicolon"}, {"@", "apostrophe"}, {"<", "comma"}, {">", "dot"}, {"_", "minus"}, {"+", "equal"},
    };

    /**
     * The key for this character, or null when the phone's keyboard has none for it.
     * keypad: the phone has number keys of its own, so a digit has to be held.
     */
    public static Stroke strokeFor(char c, boolean keypad) {
        if (c >= 'a' && c <= 'z') return new Stroke(String.valueOf(c), How.TAP);
        if (c >= 'A' && c <= 'Z') return new Stroke(String.valueOf((char) (c + 32)), How.CAPS);
        if (c >= '0' && c <= '9') return new Stroke(String.valueOf(c), keypad ? How.HELD : How.TAP);
        for (String[] e : TABLE_PLAIN) if (e[0].charAt(0) == c) return new Stroke(e[1], How.TAP);
        for (String[] e : TABLE_SHIFT) if (e[0].charAt(0) == c) return new Stroke(e[1], How.SHIFT_HELD);
        return null;
    }

    /** True for a character the PC keyboard sends to the phone as text while a key is typed (a keypad phone's digits stay phone keys). */
    public static boolean typedLive(char c, boolean keypad) {
        return strokeFor(c, keypad) != null && !(keypad && c >= '0' && c <= '9') && c != '\n';
    }

    /** The keys for a whole text (a paste). Line ends become one Enter; characters without a key are left out. */
    public static List<Stroke> strokesFor(String text, boolean keypad) {
        List<Stroke> out = new ArrayList<>();
        for (char c : text.replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ').toCharArray()) {
            Stroke s = strokeFor(c, keypad);
            if (s != null) out.add(s);
        }
        return out;
    }

    /** How many characters of this text have no key. */
    public static int untypable(String text) {
        String t = text.replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ');
        return t.length() - strokesFor(t, true).size();
    }
}
