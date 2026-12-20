package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import java.util.List;

import nokiaemu.util.TypedText;
import nokiaemu.util.TypedText.How;
import nokiaemu.util.TypedText.Stroke;

final class TypedTextTest {
    static void testSmallLetterIsOneTap() {
        eq(new Stroke("h", How.TAP), TypedText.strokeFor('h', true));
    }

    static void testCapitalGoesThroughCapsLockNotShift() {
        eq(new Stroke("w", How.CAPS), TypedText.strokeFor('W', true));
    }

    static void testUpperRowSymbolsHoldShift() {
        eq(new Stroke("slash", How.SHIFT_HELD), TypedText.strokeFor('?', true));
        eq(new Stroke("apostrophe", How.SHIFT_HELD), TypedText.strokeFor('@', true));
    }

    static void testDigitIsHeldAndNotTypedLive() {
        eq(new Stroke("5", How.HELD), TypedText.strokeFor('5', true));
        check(!TypedText.typedLive('5', true), "digits stay phone keys");
        check(TypedText.typedLive('a', true) && TypedText.typedLive('Q', true) && TypedText.typedLive(' ', true) && TypedText.typedLive('@', true), "letters and symbols are typed");
    }

    static void testTouchPhoneTakesDigitsAsTheyAre() {
        eq(new Stroke("5", How.TAP), TypedText.strokeFor('5', false));
        check(TypedText.typedLive('5', false), "no keypad: a digit is text");
    }

    static void testLetterKeyboardPhoneUsesItsOwnKeys() {
        eq(new Stroke("w", How.SHIFT_TAP), TypedText.qwertyStrokeFor('W'));
        eq(new Stroke("5", How.TAP), TypedText.qwertyStrokeFor('5'));
        eq(new Stroke("slash", How.TAP), TypedText.qwertyStrokeFor('@'));
        eq(new Stroke("i", How.FN_TAP), TypedText.qwertyStrokeFor('?'));
        eq(new Stroke("dot", How.FN_TAP), TypedText.qwertyStrokeFor(':'));
        eq(null, TypedText.qwertyStrokeFor('/'));
        eq(List.of(new Stroke("h", How.SHIFT_TAP), new Stroke("i", How.TAP), new Stroke("q", How.FN_TAP), new Stroke("kp_enter", How.TAP)),
                TypedText.qwertyStrokesFor("Hi!\r\n"));
    }

    static void testCharacterWithoutAKey() {
        eq(null, TypedText.strokeFor('é', true));
        check(!TypedText.typedLive('!', true), "no key for !");
    }

    static void testPasteKeepsOrderAndDropsWhatHasNoKey() {
        List<Stroke> s = TypedText.strokesFor("Hi é!\r\n2", true);
        eq(List.of(new Stroke("h", How.CAPS), new Stroke("i", How.TAP), new Stroke("spc", How.TAP),
                new Stroke("kp_enter", How.TAP), new Stroke("2", How.HELD)), s);
        eq(2, TypedText.untypable("Hi é!\r\n2"));
    }
}
