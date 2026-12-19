package nokiaemu.qmp;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import nokiaemu.util.Json;

/**
 * QEMU's control channel (QMP) over TCP: key presses, status, quit. One command at a time; every
 * method throws IOException when the link is dead.
 */
public final class QmpClient implements AutoCloseable {
    private final String host;
    private final int port;
    private Socket sock;
    private BufferedReader in;
    private OutputStream out;

    public QmpClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public synchronized void connect() throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), 2000);
            s.setSoTimeout(5000);
            s.setTcpNoDelay(true);
            sock = s;
            in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            out = s.getOutputStream();
            Map<String, Object> hello = readObject();
            if (!hello.containsKey("QMP")) throw new IOException("not a QMP server: no greeting");
            command("{\"execute\":\"qmp_capabilities\"}");
        } catch (IOException e) {
            close();
            throw e;
        }
    }

    public void keyDown(String qcode) throws IOException { key(qcode, true); }

    public void keyUp(String qcode) throws IOException { key(qcode, false); }

    private void key(String qcode, boolean down) throws IOException {
        command("{\"execute\":\"input-send-event\",\"arguments\":{\"events\":[{\"type\":\"key\",\"data\":{\"down\":"
                + down + ",\"key\":{\"type\":\"qcode\",\"data\":" + Json.quote(qcode) + "}}}]}}");
    }

    /**
     * The finger on a touch screen: x and y are 0..32767 across the screen's width and height; down is true
     * to touch, false to lift, null to move without changing that.
     */
    public void pointer(int x, int y, Boolean down) throws IOException {
        String at = "{\"type\":\"abs\",\"data\":{\"axis\":\"x\",\"value\":" + x + "}},{\"type\":\"abs\",\"data\":{\"axis\":\"y\",\"value\":" + y + "}}";
        String button = down == null ? "" : ",{\"type\":\"btn\",\"data\":{\"down\":" + down + ",\"button\":\"left\"}}";
        command("{\"execute\":\"input-send-event\",\"arguments\":{\"events\":[" + at + button + "]}}");
    }

    /** Sets a text property of an engine device (for example the modem's "battery"). */
    public void qomSet(String path, String property, String value) throws IOException {
        command("{\"execute\":\"qom-set\",\"arguments\":{\"path\":" + Json.quote(path) + ",\"property\":"
                + Json.quote(property) + ",\"value\":" + Json.quote(value) + "}}");
    }

    /** Sets a number property of an engine device (for example the sensor's "switches"). */
    public void qomSetInt(String path, String property, long value) throws IOException {
        command("{\"execute\":\"qom-set\",\"arguments\":{\"path\":" + Json.quote(path) + ",\"property\":"
                + Json.quote(property) + ",\"value\":" + value + "}}");
    }

    /** Reads a property of an engine device as text. */
    public String qomGet(String path, String property) throws IOException {
        Object r = command("{\"execute\":\"qom-get\",\"arguments\":{\"path\":" + Json.quote(path) + ",\"property\":"
                + Json.quote(property) + "}}").get("return");
        return r == null ? "" : String.valueOf(r);
    }

    /** True while the machine is running (not paused, not shut down). */
    public boolean isRunning() throws IOException {
        Object r = command("{\"execute\":\"query-status\"}").get("return");
        return r instanceof Map<?, ?> m && Boolean.TRUE.equals(m.get("running"));
    }

    /** Asks QEMU to exit. The link closes afterwards; a dead link here is not an error. */
    public synchronized void quit() {
        try {
            if (out != null) {
                out.write("{\"execute\":\"quit\"}\n".getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
        } catch (IOException ignored) {
            // already gone
        }
    }

    private synchronized Map<String, Object> command(String json) throws IOException {
        if (out == null) throw new IOException("QMP is not connected");
        try {
            out.write((json + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            while (true) {
                Map<String, Object> m = readObject();
                if (m.containsKey("event")) continue;           // asynchronous notices
                if (m.containsKey("error")) {
                    Object e = m.get("error");
                    String desc = e instanceof Map<?, ?> em ? String.valueOf(em.get("desc")) : String.valueOf(e);
                    throw new QmpCommandException(desc);
                }
                return m;
            }
        } catch (QmpCommandException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            close();
            throw e instanceof IOException io ? io : new IOException("QMP link broke: " + e.getMessage(), e);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readObject() throws IOException {
        while (true) {
            String line = in.readLine();
            if (line == null) throw new IOException("QMP connection closed");
            if (line.isBlank()) continue;
            Object o;
            try {
                o = Json.parse(line);
            } catch (IllegalArgumentException e) {
                throw new IOException("QMP sent something that is not JSON", e);
            }
            if (o instanceof Map<?, ?>) return (Map<String, Object>) o;
            throw new IOException("QMP sent an unexpected value");
        }
    }

    public synchronized boolean isConnected() { return out != null; }

    @Override
    public synchronized void close() {
        try {
            if (sock != null) sock.close();
        } catch (IOException ignored) {
            // closing
        }
        sock = null;
        in = null;
        out = null;
    }

    /** The server understood the link but refused the command (the link stays usable). */
    public static final class QmpCommandException extends IOException {
        public QmpCommandException(String desc) { super("QMP refused the command: " + desc); }
    }
}
