package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import java.util.List;

import nokiaemu.util.PhoneExchange;
import nokiaemu.util.PhoneExchange.Action;
import nokiaemu.util.PhoneExchange.Phone;

final class PhoneExchangeTest {
    private static final String A = "0722000095", B = "0722005800";

    private static List<Phone> two(String a, String b) {
        return List.of(new Phone("n95", A, a), new Phone("5800", B, b));
    }

    static void testDiallingAnotherPhoneRingsItWithTheCallersNumber() {
        PhoneExchange x = new PhoneExchange();
        eq(List.of(), x.step(two("idle", "idle")));
        eq(List.of(new Action("n95", "wait"), new Action("5800", "incoming " + A)), x.step(two("dialing " + B, "idle")));
        check(x.linked("n95") && x.linked("5800"), "both are in the call");
        eq(List.of(), x.step(two("alerting " + B, "incoming " + A)));
    }

    static void testAnsweringConnectsTheCallerOnce() {
        PhoneExchange x = new PhoneExchange();
        x.step(two("dialing " + B, "idle"));
        x.step(two("alerting " + B, "incoming " + A));
        eq(List.of(new Action("n95", "answer")), x.step(two("alerting " + B, "active " + A)));
        eq(List.of(), x.step(two("active " + B, "active " + A)));
    }

    static void testEitherSideHangingUpEndsTheOthersCall() {
        PhoneExchange x = new PhoneExchange();
        x.step(two("dialing " + B, "idle"));
        x.step(two("alerting " + B, "active " + A));
        eq(List.of(new Action("5800", "hangup")), x.step(two("ending " + B, "active " + A)));
        check(!x.linked("n95") && !x.linked("5800"), "the call is over");

        x.step(two("dialing " + B, "idle"));
        x.step(two("alerting " + B, "active " + A));
        eq(List.of(new Action("n95", "hangup")), x.step(two("active " + B, "idle")));
        eq(List.of(), x.step(two("ending " + B, "idle")));
    }

    static void testRejectingAndGivingUp() {
        PhoneExchange x = new PhoneExchange();
        x.step(two("dialing " + B, "idle"));
        x.step(two("alerting " + B, "incoming " + A));
        eq(List.of(new Action("n95", "hangup")), x.step(two("alerting " + B, "ending " + A)));   // rejected
        eq(List.of(), x.step(two("alerting " + B, "idle")));       // the caller's call is still ending: no new call from it
        eq(List.of(), x.step(two("idle", "idle")));

        x.step(two("dialing " + B, "idle"));
        x.step(two("alerting " + B, "incoming " + A));
        eq(List.of(new Action("5800", "hangup")), x.step(two("idle", "incoming " + A)));          // the caller gave up
    }

    static void testTheCalledPhoneGetsTimeToStartRinging() {
        PhoneExchange x = new PhoneExchange();
        x.step(two("dialing " + B, "idle"));
        for (int i = 0; i < 8; i++) eq(List.of(), x.step(two("alerting " + B, "idle")));
        eq(List.of(new Action("n95", "hangup")), x.step(two("alerting " + B, "idle")));           // it never rang
    }

    static void testBusyUnknownAndSwitchedOff() {
        PhoneExchange x = new PhoneExchange();
        eq(List.of(new Action("n95", "hangup")), x.step(two("dialing " + B, "active +4012345")));  // busy
        eq(List.of(), x.step(two("dialing 0733111222", "idle")));                                  // not one of ours
        eq(List.of(), x.step(two("dialing " + B, null)));                                          // not running
        eq(List.of(), x.step(two("dialing " + A, "idle")));                                        // its own number

        x = new PhoneExchange();
        x.step(two("dialing " + B, "idle"));
        x.step(two("alerting " + B, "incoming " + A));
        eq(List.of(new Action("n95", "hangup")), x.step(two("alerting " + B, null)));              // switched off while ringing
    }

    static void testNumbersWrittenDifferently() {
        check(PhoneExchange.sameNumber("0722 000 095", "+40722000095"), "national and international");
        check(PhoneExchange.sameNumber("0040722000095", "0722000095"), "00 prefix");
        check(PhoneExchange.sameNumber("112", "112"), "short numbers");
        check(!PhoneExchange.sameNumber("0722000095", "0722000096"), "different");
        check(!PhoneExchange.sameNumber("", ""), "empty");
        check(!PhoneExchange.sameNumber("95", "0722000095"), "a short number is not a suffix match");
        eq("0722000095", PhoneExchange.defaultNumber("n95-8gb"));
        eq("0722005800", PhoneExchange.defaultNumber("5800-xm"));
        eq("0722000071", PhoneExchange.defaultNumber("e71"));
        eq("0722000079", PhoneExchange.defaultNumber("n79"));
        eq("0722000086", PhoneExchange.defaultNumber("n86"));
        eq("0722000001", PhoneExchange.defaultNumber("phone"));
        eq("0722000095", PhoneExchange.defaultNumber("n95-8gb", 1));
        eq("0722100095", PhoneExchange.defaultNumber("n95-8gb", 2));
        eq("0722205800", PhoneExchange.defaultNumber("5800-xm", 3));
        check(!PhoneExchange.sameNumber(PhoneExchange.defaultNumber("e71", 1), PhoneExchange.defaultNumber("e71", 2)), "copies have different numbers");
        eq("5800", PhoneExchange.find(two("idle", "idle"), "n95", "+40 722 005 800").id());
        eq(null, PhoneExchange.find(two("idle", "idle"), "5800", B));
    }
}
