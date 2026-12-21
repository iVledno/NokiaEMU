package nokiaemu.util;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What travels between a lobby server and the emulators joined to it: frames of a length, a kind and a
 * payload. Kind 'J' is a message (JSON text, an object with a "type"); 'A' is call sound and 'V' a call
 * picture, both with the phone they belong to in front of the data (see {@link #media}).
 */
public final class LobbyWire {
    private LobbyWire() { }

    public static final int DEFAULT_PORT = 6120;
    public static final byte JSON = 'J', AUDIO = 'A', VIDEO = 'V';
    /** No frame is longer: a call picture is a few tens of kilobytes. */
    public static final int MAX_FRAME = 1 << 20;
    /** What encrypting adds to a frame. */
    public static final int SEALED_EXTRA = 16;
    /** Protocol version, said in "hello": a server refuses a client of another version. */
    public static final int VERSION = 2;

    public record Frame(byte kind, byte[] data) {
        public String text() { return new String(data, StandardCharsets.UTF_8); }
    }

    /** A phone's media: which phone it is for, and the sound or picture. */
    public record Media(String phone, byte[] data) { }

    public static void write(DataOutputStream out, byte kind, byte[] data) throws IOException {
        if (data.length > MAX_FRAME + SEALED_EXTRA) throw new IOException("frame too long");
        synchronized (out) {
            out.writeInt(data.length);
            out.writeByte(kind);
            out.write(data);
            out.flush();
        }
    }

    public static Frame read(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > MAX_FRAME + SEALED_EXTRA) throw new IOException("bad frame length " + n);
        byte kind = in.readByte();
        if (kind != JSON && kind != AUDIO && kind != VIDEO) throw new IOException("bad frame kind " + kind);
        byte[] data = new byte[n];
        in.readFully(data);
        return new Frame(kind, data);
    }

    /** A message: type and then key, value, key, value... */
    public static Map<String, Object> msg(String type, Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    public static byte[] json(Map<String, Object> m) {
        return Json.write(m).getBytes(StandardCharsets.UTF_8);
    }

    /** The payload of an 'A' or 'V' frame. */
    public static byte[] media(String phone, byte[] data) {
        byte[] id = phone.getBytes(StandardCharsets.UTF_8);
        if (id.length > 255) throw new IllegalArgumentException("phone id too long");
        byte[] out = new byte[1 + id.length + data.length];
        out[0] = (byte) id.length;
        System.arraycopy(id, 0, out, 1, id.length);
        System.arraycopy(data, 0, out, 1 + id.length, data.length);
        return out;
    }

    public static Media media(byte[] payload) throws IOException {
        if (payload.length < 1 || payload.length < 1 + (payload[0] & 255)) throw new IOException("bad media frame");
        int n = payload[0] & 255;
        return new Media(new String(payload, 1, n, StandardCharsets.UTF_8), java.util.Arrays.copyOfRange(payload, 1 + n, payload.length));
    }

    /** A name as it may be shown and stored: no control characters, trimmed, at most max characters. */
    public static String tidy(Object name, int max) {
        String s = name == null ? "" : String.valueOf(name).replaceAll("\\p{Cntrl}", " ").strip();
        return s.length() > max ? s.substring(0, max).strip() : s;
    }

    public static String str(Map<?, ?> m, String key) {
        Object v = m.get(key);
        return v == null ? "" : String.valueOf(v);
    }
}
