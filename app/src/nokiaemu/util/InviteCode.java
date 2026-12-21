package nokiaemu.util;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * A lobby's address as one short code to pass to a friend ("7K2M-Q0FA-9XTB"): the host's address (four numbers)
 * and port with a check figure, in letters and digits that are hard to mix up. It holds nothing secret: the
 * lobby's password is still needed.
 */
public final class InviteCode {
    private InviteCode() { }

    private static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";      // no I, L, O, U

    /** Where a code points. */
    public record Target(String host, int port) { }

    private static int check(byte[] b) {
        int c = 0x5a;
        for (int i = 0; i < 6; i++) c = (c * 31 + (b[i] & 255) + i) & 255;
        return c;
    }

    /** The code of this address (an IPv4 address in numbers) and port. */
    public static String make(String address, int port) {
        byte[] a;
        try {
            if (!address.matches("\\d{1,3}(\\.\\d{1,3}){3}")) throw new IllegalArgumentException("not an address in numbers: " + address);
            a = InetAddress.getByName(address).getAddress();
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("not an address in numbers: " + address);
        }
        if (port < 1 || port > 65535) throw new IllegalArgumentException("no such port: " + port);
        byte[] b = {a[0], a[1], a[2], a[3], (byte) (port >> 8), (byte) port, 0};
        b[6] = (byte) check(b);
        long v = 0;
        for (byte x : b) v = v << 8 | (x & 255);
        v <<= 4;                                       // 56 bits -> 60 bits = twelve characters of five bits
        StringBuilder s = new StringBuilder();
        for (int i = 11; i >= 0; i--) {
            s.append(ALPHABET.charAt((int) (v >> (5 * i)) & 31));
            if (i == 8 || i == 4) s.append('-');
        }
        return s.toString();
    }

    /** What the code says, or null when it is not one (a typing mistake fails the check figure). */
    public static Target parse(String code) {
        String c = code == null ? "" : code.toUpperCase().replaceAll("[\\s-]", "").replace('O', '0').replace('I', '1').replace('L', '1');
        if (c.length() != 12) return null;
        long v = 0;
        for (int i = 0; i < 12; i++) {
            int d = ALPHABET.indexOf(c.charAt(i));
            if (d < 0) return null;
            v = v << 5 | d;
        }
        if ((v & 15) != 0) return null;
        v >>= 4;
        byte[] b = new byte[7];
        for (int i = 6; i >= 0; i--, v >>= 8) b[i] = (byte) v;
        if ((b[6] & 255) != check(b)) return null;
        int port = (b[4] & 255) << 8 | (b[5] & 255);
        if (port == 0) return null;
        return new Target((b[0] & 255) + "." + (b[1] & 255) + "." + (b[2] & 255) + "." + (b[3] & 255), port);
    }
}
