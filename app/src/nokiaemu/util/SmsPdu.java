package nokiaemu.util;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;

/**
 * Builds the SMS-DELIVER message (3GPP TS 23.040) a network hands to a phone for an incoming
 * text, as hex. Plain texts use the GSM 7-bit alphabet (up to 160 characters); anything else is
 * sent as UCS-2 (up to 70).
 */
public final class SmsPdu {
    private static final String GSM =
            "@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\u001bÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?"
            + "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà";

    private SmsPdu() { }

    /** sender: a phone number ("+40722123456", "0722 123 456") or a short name ("Bank"). */
    public static String deliver(String sender, String text, ZonedDateTime when) {
        if (sender == null || sender.isBlank()) throw new IllegalArgumentException("the sender is empty");
        if (text == null || text.isEmpty()) throw new IllegalArgumentException("the message is empty");
        StringBuilder pdu = new StringBuilder("04");                 // SMS-DELIVER, no more messages waiting
        String s = sender.strip();
        String digits = s.replaceAll("[\\s()./-]", "");
        if (digits.matches("\\+?[0-9]{1,20}")) {
            boolean intl = digits.startsWith("+");
            if (intl) digits = digits.substring(1);
            pdu.append(hex(digits.length())).append(intl ? "91" : "81").append(swapDigits(digits));
        } else {                                                     // a name: alphanumeric address
            if (s.length() > 11) throw new IllegalArgumentException("a sender name can have at most 11 characters");
            byte[] packed = pack7(septets(s, "the sender name"));
            pdu.append(hex((s.length() * 7 + 3) / 4)).append("D0").append(hex(packed));
        }
        pdu.append("00");                                            // protocol: plain text message
        int[] sept = isGsm(text) ? septets(text, "the message") : null;
        pdu.append(sept != null ? "00" : "08");
        ZonedDateTime t = when;
        int quarters = t.getOffset().getTotalSeconds() / 900;
        int tz = Math.abs(quarters);
        pdu.append(swap2(t.getYear() % 100)).append(swap2(t.getMonthValue())).append(swap2(t.getDayOfMonth()))
           .append(swap2(t.getHour())).append(swap2(t.getMinute())).append(swap2(t.getSecond()));
        int tzByte = (tz % 10) << 4 | (tz / 10);                     // swapped digits, sign in bit 3 of the first octet
        if (quarters < 0) tzByte |= 0x08;
        pdu.append(hex(tzByte));
        if (sept != null) {
            if (sept.length > 160) throw new IllegalArgumentException("the message is longer than 160 characters");
            pdu.append(hex(sept.length)).append(hex(pack7(sept)));
        } else {
            if (text.length() > 70) throw new IllegalArgumentException("a message with special characters can have at most 70 characters");
            pdu.append(hex(text.length() * 2));
            for (char c : text.toCharArray()) pdu.append(hex(c >> 8)).append(hex(c & 0xff));
        }
        return pdu.toString();
    }

    /**
     * What the other phone receives when a phone sends a text: the SMS-SUBMIT the sender's modem took
     * (hex, as the engine's "sent" property gives it) becomes the SMS-DELIVER for the receiver, with the
     * sender's own number, the same coding and user data (so long messages in parts, pictures and
     * special alphabets pass unchanged) and the time the "network" handled it.
     */
    public static String deliverFromSubmit(String submitHex, String sender, ZonedDateTime when) {
        int[] t = bytes(submitHex);
        int[] at = submitParts(t);
        String digits = sender == null ? "" : sender.replaceAll("[\\s()./-]", "");
        if (!digits.matches("\\+?[0-9]{1,20}")) throw new IllegalArgumentException("the sending phone's number is not a phone number");
        boolean intl = digits.startsWith("+");
        if (intl) digits = digits.substring(1);
        StringBuilder pdu = new StringBuilder(hex(0x04 | (t[0] & 0x40)));     // SMS-DELIVER; user data header as sent
        pdu.append(hex(digits.length())).append(intl ? "91" : "81").append(swapDigits(digits));
        pdu.append(hex(t[at[0]])).append(hex(t[at[0] + 1]));                    // protocol and coding as sent
        int quarters = when.getOffset().getTotalSeconds() / 900, tz = Math.abs(quarters);
        pdu.append(swap2(when.getYear() % 100)).append(swap2(when.getMonthValue())).append(swap2(when.getDayOfMonth()))
           .append(swap2(when.getHour())).append(swap2(when.getMinute())).append(swap2(when.getSecond()));
        int tzByte = (tz % 10) << 4 | (tz / 10);
        if (quarters < 0) tzByte |= 0x08;
        pdu.append(hex(tzByte));
        for (int i = at[1]; i < t.length; i++) pdu.append(hex(t[i]));           // length and user data
        return pdu.toString();
    }

    /** The number an SMS-SUBMIT is addressed to: "+40722005800", or "0722005800" for a national number. */
    public static String submitDestination(String submitHex) {
        int[] t = bytes(submitHex);
        submitParts(t);
        int n = t[2];
        StringBuilder d = new StringBuilder((t[3] & 0x70) == 0x10 ? "+" : "");
        for (int i = 0; i < n; i++) {
            int b = t[4 + i / 2], v = i % 2 == 0 ? b & 0x0f : b >> 4;
            d.append(v < 10 ? (char) ('0' + v) : v == 10 ? '*' : v == 11 ? '#' : '?');
        }
        return d.toString();
    }

    /** Checks an SMS-SUBMIT and returns where its protocol byte and its user-data length byte are. */
    private static int[] submitParts(int[] t) {
        if (t.length < 7 || (t[0] & 0x03) != 0x01) throw new IllegalArgumentException("not a sent text message (SMS-SUBMIT)");
        int pid = 4 + (t[2] + 1) / 2;
        int vpf = (t[0] >> 3) & 3, udl = pid + 2 + (vpf == 2 ? 1 : vpf == 0 ? 0 : 7);
        if (t[2] > 20 || udl >= t.length) throw new IllegalArgumentException("the sent text message is cut short");
        return new int[] {pid, udl};
    }

    private static int[] bytes(String hexText) {
        String h = hexText == null ? "" : hexText.strip();
        if (h.length() % 2 != 0 || !h.matches("[0-9a-fA-F]*")) throw new IllegalArgumentException("not hex");
        int[] b = new int[h.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16);
        return b;
    }

    public static String deliver(String sender, String text) {
        return deliver(sender, text, ZonedDateTime.now(ZoneOffset.systemDefault()));
    }

    static boolean isGsm(String text) {
        for (char c : text.toCharArray()) if (GSM.indexOf(c) < 0) return false;
        return true;
    }

    private static int[] septets(String s, String what) {
        int[] out = new int[s.length()];
        for (int i = 0; i < out.length; i++) {
            out[i] = GSM.indexOf(s.charAt(i));
            if (out[i] < 0) throw new IllegalArgumentException(what + " has a character that cannot be sent: " + s.charAt(i));
        }
        return out;
    }

    /** GSM 7-bit packing: septets written low bits first into a stream of octets. */
    static byte[] pack7(int[] septets) {
        byte[] out = new byte[(septets.length * 7 + 7) / 8];
        for (int i = 0; i < septets.length; i++) {
            int bit = i * 7;
            int v = septets[i] << (bit % 8);
            out[bit / 8] |= (byte) v;
            if (bit / 8 + 1 < out.length) out[bit / 8 + 1] |= (byte) (v >> 8);
        }
        return out;
    }

    private static String swapDigits(String digits) {
        StringBuilder b = new StringBuilder();
        String d = digits.length() % 2 == 0 ? digits : digits + "F";
        for (int i = 0; i < d.length(); i += 2) b.append(d.charAt(i + 1)).append(d.charAt(i));
        return b.toString();
    }

    private static String swap2(int twoDigits) {
        return "" + (twoDigits % 10) + (twoDigits / 10);
    }

    private static String hex(int v) {
        return String.format("%02X", v & 0xff);
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(hex(x));
        return s.toString();
    }
}
