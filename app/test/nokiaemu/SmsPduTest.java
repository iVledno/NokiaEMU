package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;
import static nokiaemu.TestMain.throwsMsg;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;

import nokiaemu.util.SmsPdu;

final class SmsPduTest {
    static final ZonedDateTime T = ZonedDateTime.of(2026, 12, 18, 9, 5, 7, 0, ZoneOffset.ofHours(2));

    /** The well-known reference packing: "hellohello" is E8329BFD4697D9EC37. */
    static void testATextOnePhoneSendsArrivesOnAnotherAsSent() {
        // what the N95's modem took when "Hi" was sent to 0722005800 (engine log, 2026-12-21)
        String submit = "15000a8170220085000000ff02c834";
        eq("0722005800", SmsPdu.submitDestination(submit));
        java.time.ZonedDateTime when = java.time.ZonedDateTime.of(2026, 12, 21, 6, 30, 5, 0, java.time.ZoneOffset.ofHours(2));
        eq("040A817022000059" + "0000" + "62211260035080" + "02C834", SmsPdu.deliverFromSubmit(submit, "0722 000 095", when));
        // an international sender; a part of a long message keeps its header flag and coding
        String part = "5501" + "0B910427025008F0" + "0008" + "A7" + "0A" + "0500030102010041";
        eq("+40722005800", SmsPdu.submitDestination(part));
        eq("440B910427020090F5" + "0008" + "62211260035080" + "0A0500030102010041", SmsPdu.deliverFromSubmit(part, "+40722000095", when));
        for (String bad : new String[] {"", "04", "040A81702200905900006221126003508002C834", "15000a81702200", "xyz"}) {
            try {
                SmsPdu.deliverFromSubmit(bad, "0722000095", when);
                check(false, "accepted: " + bad);
            } catch (IllegalArgumentException e) {
                check(!e.getMessage().isBlank(), "a reason");
            }
        }
    }

    static void testSevenBitTextFromInternationalNumber() {
        eq("04" + "0B" + "91" + "0427123254F6" + "00" + "00" + "62218190507080" + "0A" + "E8329BFD4697D9EC37",
                SmsPdu.deliver("+40722123456", "hellohello", T));
    }

    static void testNationalNumberWithSpaces() {
        String p = SmsPdu.deliver("0722 123 456", "Hi", T);
        check(p.startsWith("04" + "0A" + "81" + "7022214365"), p);
    }

    static void testNegativeTimeZoneSetsTheSignBit() {
        String p = SmsPdu.deliver("123", "Hi", T.withZoneSameLocal(ZoneOffset.ofHours(-5)));
        eq("0A", p.substring(p.length() - 2 - 4 - 2, p.length() - 4 - 2));     // 20 quarters -> "02" swapped, | 0x08
    }

    static void testNameSender() {
        String p = SmsPdu.deliver("Bank", "Hi", T);
        check(p.startsWith("04" + "07" + "D0" + "C2B07B0D"), p);                 // 4 septets = 28 bits = 7 semi-octets
    }

    static void testSpecialCharactersUseUcs2() {
        String p = SmsPdu.deliver("123", "ș€", T);
        check(p.endsWith("08" + "62218190507080" + "04" + "021920AC"), p);
    }

    static void testLimits() {
        SmsPdu.deliver("123", "a".repeat(160), T);
        check(throwsMsg(IllegalArgumentException.class, () -> SmsPdu.deliver("123", "a".repeat(161), T)).contains("160"), "long text");
        check(throwsMsg(IllegalArgumentException.class, () -> SmsPdu.deliver("123", "ș".repeat(71), T)).contains("70"), "long UCS-2 text");
        throwsMsg(IllegalArgumentException.class, () -> SmsPdu.deliver("", "x", T));
        throwsMsg(IllegalArgumentException.class, () -> SmsPdu.deliver("123", "", T));
        throwsMsg(IllegalArgumentException.class, () -> SmsPdu.deliver("A very long name", "x", T));
    }
}
