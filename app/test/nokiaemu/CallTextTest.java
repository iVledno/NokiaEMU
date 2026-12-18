package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import nokiaemu.util.CallText;

final class CallTextTest {
    static void testNumbers() {
        eq("+40722123456", CallText.tidyNumber(" +40 (722) 123-456 "));
        check(CallText.validNumber("+40722123456"), "international");
        check(CallText.validNumber("112"), "short");
        check(CallText.validNumber("*100#"), "star and hash");
        check(!CallText.validNumber(""), "empty");
        check(!CallText.validNumber("07+22"), "plus in the middle");
        check(!CallText.validNumber("Bank"), "letters");
        check(!CallText.validNumber("1".repeat(23)), "too long");
    }

    static void testStatesBecomeSentences() {
        eq("No call.", CallText.describe("idle"));
        eq("No call.", CallText.describe(""));
        eq("The phone is calling 123...", CallText.describe("dialing 123"));
        eq("In a call with +40722123456.", CallText.describe("active +40722123456"));
        eq("+40722123456 is calling the phone.", CallText.describe("incoming +40722123456"));
        eq("A hidden number is calling the phone.", CallText.describe("incoming "));
        eq("The call with 123 is on hold.", CallText.describe("held 123"));
    }

    static void testRefusals() {
        eq("A call is already in progress.",
                CallText.refusal("QMP refused the command: syborg-modem: call: a call is already in progress"));
        check(CallText.refusal("QMP refused the command: Property 'syborg-modem.call' not found").contains("setup.sh"), "old engine");
        eq("The phone refused.", CallText.refusal(null));
    }
}
