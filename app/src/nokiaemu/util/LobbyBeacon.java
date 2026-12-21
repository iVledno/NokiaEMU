package nokiaemu.util;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * How lobbies show up by themselves on a home network. A PC that looks for lobbies calls out to everyone on
 * its network ("who hosts a lobby?", a UDP broadcast on port 6121) every few seconds; each hosting PC answers
 * the caller directly with its lobby's name, port, host and how many are in. Nothing leaves the local network
 * and no password is in it. Only the host listens: the one who looks needs no open port.
 */
public final class LobbyBeacon {
    private LobbyBeacon() { }

    public static final int PORT = 6121;
    private static final String ASK = "NOKIAEMU-LOBBY?", ANSWER = "NOKIAEMU-LOBBY!";

    /** A lobby that answered. */
    public record Found(String address, int port, String lobby, String host, int people, boolean password) {
        public String key() { return address + ":" + port; }
    }

    /** The hosting side: answers every call with what info gives ("lobby", "host", "port", "people", "password"). */
    public static final class Answerer {
        private final DatagramSocket socket;
        private volatile boolean stopped;

        /** localOnly: answers this PC alone (for checks). port 0 picks a free one (see {@link #port}). */
        public Answerer(int port, boolean localOnly, Supplier<Map<String, Object>> info) throws IOException {
            socket = new DatagramSocket(null);
            String id = Long.toHexString(new java.security.SecureRandom().nextLong());     // the same lobby over two networks is one
            socket.setReuseAddress(true);
            socket.bind(localOnly ? new InetSocketAddress(InetAddress.getLoopbackAddress(), port) : new InetSocketAddress(port));
            Thread t = new Thread(() -> {
                byte[] buf = new byte[256];
                while (!stopped) {
                    try {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        socket.receive(p);
                        if (!new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8).equals(ASK)) continue;
                        Map<String, Object> m = new LinkedHashMap<>(info.get());
                        m.put("id", id);
                        byte[] out = (ANSWER + Json.write(m)).getBytes(StandardCharsets.UTF_8);
                        socket.send(new DatagramPacket(out, out.length, p.getSocketAddress()));
                    } catch (IOException | RuntimeException e) {
                        if (stopped) return;
                    }
                }
            }, "lobby-beacon");
            t.setDaemon(true);
            t.start();
        }

        public int port() { return socket.getLocalPort(); }

        public void stop() {
            stopped = true;
            socket.close();
        }
    }

    /** One answer as it came, or null when it is not one. */
    static Found read(String text, String from) {
        if (!text.startsWith(ANSWER)) return null;
        try {
            if (!(Json.parse(text.substring(ANSWER.length())) instanceof Map<?, ?> m)) return null;
            int port = m.get("port") instanceof Number n ? n.intValue() : 0;
            if (port < 1 || port > 65535) return null;
            return new Found(from, port, LobbyWire.tidy(LobbyWire.str(m, "lobby"), 40), LobbyWire.tidy(LobbyWire.str(m, "host"), 40),
                    m.get("people") instanceof Number n ? n.intValue() : 0, Boolean.TRUE.equals(m.get("password")));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String idOf(String text, Found f) {
        String id = Json.parse(text.substring(ANSWER.length())) instanceof Map<?, ?> m ? LobbyWire.str(m, "id") : "";
        return id.isEmpty() ? f.key() : id + "/" + f.lobby() + "/" + f.port();
    }

    /** Where to call out: every network's broadcast address, and this PC itself. */
    static Set<InetAddress> everyone() {
        Set<InetAddress> out = new LinkedHashSet<>();
        out.add(InetAddress.getLoopbackAddress());
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getBroadcast() != null) out.add(a.getBroadcast());
            }
            out.add(InetAddress.getByName("255.255.255.255"));
        } catch (IOException e) {
            // this PC alone, then
        }
        return out;
    }

    /** One call and the answers that come within wait milliseconds. to: where to call (port PORT unless given). */
    public static List<Found> ask(Iterable<InetAddress> to, int port, int wait) {
        Map<String, Found> found = new LinkedHashMap<>();
        try (DatagramSocket s = new DatagramSocket()) {
            s.setBroadcast(true);
            byte[] q = ASK.getBytes(StandardCharsets.UTF_8);
            for (InetAddress a : to) {
                try {
                    s.send(new DatagramPacket(q, q.length, a, port));
                } catch (IOException e) {
                    // not reachable this way
                }
            }
            long end = System.currentTimeMillis() + wait;
            byte[] buf = new byte[1024];
            while (found.size() < 50) {
                int left = (int) (end - System.currentTimeMillis());
                if (left <= 0) break;
                s.setSoTimeout(left);
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try {
                    s.receive(p);
                } catch (SocketTimeoutException e) {
                    break;
                }
                String text = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                Found f = read(text, p.getAddress().getHostAddress());
                if (f != null) found.putIfAbsent(idOf(text, f), f);
            }
        } catch (IOException e) {
            // nothing found
        }
        List<Found> out = new ArrayList<>(found.values());
        out.sort(java.util.Comparator.comparing(Found::key));      // answers come in any order: the list stays still
        return out;
    }

    /** The looking side: calls out every few seconds while it runs and hands on the list whenever it changed. */
    public static final class Finder {
        private volatile boolean stopped;

        public Finder(Consumer<List<Found>> changed) {
            Thread t = new Thread(() -> {
                String last = null;
                int misses = 0;
                List<Found> shown = List.of();
                while (!stopped) {
                    List<Found> now = ask(everyone(), PORT, 900);
                    if (now.isEmpty() && !shown.isEmpty() && ++misses < 3) now = shown;      // one lost answer does not blink the list
                    else misses = 0;
                    String s = now.toString();
                    if (!s.equals(last) && !stopped) {
                        last = s;
                        shown = now;
                        changed.accept(now);
                    }
                    try {
                        Thread.sleep(1600);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }, "lobby-finder");
            t.setDaemon(true);
            t.start();
        }

        public void stop() { stopped = true; }
    }
}
