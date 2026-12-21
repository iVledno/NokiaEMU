package nokiaemu.util;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * A lobby server: emulators on other PCs connect to it and join a lobby (a room with a name). The phones of
 * everyone in a lobby are one telephone network: the server runs the exchange for them ({@link PhoneExchange}),
 * passes texts on, and during an answered call carries the two sides' sound and pictures to each other.
 * One person runs it ("hosts"); nothing is kept when it stops. Wire format: {@link LobbyWire}.
 *
 * Every connection is encrypted ({@link LobbySeal}); the password is proved, not sent.
 *
 * Messages from an emulator: hello {version, name, proof}; join {lobby, key}; leave; phones {list of
 * {id, number, name, call}}; sms {from, pdu}; chat {text}. To an emulator: welcome {id, name}; error {text};
 * lobbies {list}; joined {lobby}; room {lobby, members}; action {phone, command}; link {phone, on, answered,
 * peer, peerPhone, number}; deliver {phone, pdu, number, from}; notice {phone, text}; chat {from, text}.
 */
public final class LobbyServer {
    public static final int MAX_PEOPLE = 64, MAX_ROOM = 16, MAX_PHONES = 16;
    private static final int TICK_MS = 400;

    private record PhoneInfo(String number, String name, String call) { }

    private final class Conn {
        final int id;
        final Socket socket;
        LobbyOutbox out;
        LobbySeal seal;
        String name;                                  // null until "hello" was accepted
        Room room;
        Map<String, PhoneInfo> phones = new LinkedHashMap<>();

        Conn(int id, Socket socket) { this.id = id; this.socket = socket; }

        String gid(String phone) { return id + "/" + phone; }
    }

    private static final class Room {
        final String name, key;
        final List<Conn> members = new ArrayList<>();
        final PhoneExchange exchange = new PhoneExchange();
        Map<String, PhoneExchange.Call> calls = new HashMap<>();
        String view = "";

        Room(String name, String key) { this.name = name; this.key = key; }
    }

    private final String password;
    private final ServerSocket server;
    private final Map<Integer, Conn> conns = new LinkedHashMap<>();
    private final Map<String, Room> rooms = new LinkedHashMap<>();     // by lower-case name
    private final ScheduledExecutorService ticker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "lobby-exchange");
        t.setDaemon(true);
        return t;
    });
    private int nextId = 1;
    private String lobbiesView = "";
    private volatile boolean stopped;

    /** Starts listening at once. Port 0 takes any free port; password null or empty lets everyone in. */
    public LobbyServer(int port, String password) throws IOException { this(port, password, false); }

    /** localOnly: reachable from this PC alone (for checks; nothing is opened to the network). */
    public LobbyServer(int port, String password, boolean localOnly) throws IOException {
        this.password = password == null ? "" : password;
        this.server = localOnly ? new ServerSocket(port, 50, java.net.InetAddress.getLoopbackAddress()) : new ServerSocket(port);
        Thread t = new Thread(this::accept, "lobby-accept");
        t.setDaemon(true);
        t.start();
        ticker.scheduleAtFixedRate(() -> {
            try {
                tick();
            } catch (RuntimeException e) {
                // one bad round must not end the exchange
            }
        }, TICK_MS, TICK_MS, TimeUnit.MILLISECONDS);
    }

    public int port() { return server.getLocalPort(); }

    public synchronized int people() { return (int) conns.values().stream().filter(c -> c.name != null).count(); }

    public void stop() {
        stopped = true;
        ticker.shutdownNow();
        try {
            server.close();
        } catch (IOException ignored) {
            // closing anyway
        }
        List<Conn> all;
        synchronized (this) {
            all = new ArrayList<>(conns.values());
        }
        for (Conn c : all) drop(c, "The lobby server was stopped.");
    }

    private void accept() {
        while (!stopped) {
            try {
                Socket s = server.accept();
                s.setTcpNoDelay(true);
                Conn c;
                synchronized (this) {
                    if (conns.size() >= MAX_PEOPLE) {
                        s.close();
                        continue;
                    }
                    c = new Conn(nextId++, s);
                    conns.put(c.id, c);
                }
                Thread t = new Thread(() -> read(c), "lobby-read-" + c.id);
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                if (stopped) return;
            }
        }
    }

    private void read(Conn c) {
        try {                                         // the socket is closed in drop(), after the last word was sent
            DataInputStream in = new DataInputStream(new BufferedInputStream(c.socket.getInputStream()));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(c.socket.getOutputStream()));
            c.socket.setSoTimeout(10000);                 // for the key exchange; none after it
            c.seal = LobbySeal.handshake(in, out, true);
            c.socket.setSoTimeout(0);
            c.out = new LobbyOutbox(out, c.seal, "lobby-send-" + c.id, () -> drop(c, null));
            while (!stopped) {
                LobbyWire.Frame f = LobbyWire.read(in);
                f = new LobbyWire.Frame(f.kind(), c.seal.open(f.kind(), f.data()));
                if (f.kind() == LobbyWire.JSON) {
                    Object m = Json.parse(f.text());
                    if (!(m instanceof Map<?, ?> map)) throw new IOException("not a message");
                    if (!message(c, map)) break;
                } else relay(c, f);
            }
        } catch (IOException | RuntimeException e) {
            // gone, or talking nonsense
        }
        drop(c, null);
    }

    /** Ends a connection: with a last word when there is one. */
    private void drop(Conn c, String why) {
        synchronized (this) {
            if (conns.remove(c.id) == null) return;
            leave(c);
        }
        if (c.out != null) {
            if (why != null) c.out.send(LobbyWire.msg("error", "text", why));
            c.out.close();
        }
        try {
            c.socket.close();
        } catch (IOException ignored) {
            // closing anyway
        }
    }

    private void leave(Conn c) {
        Room r = c.room;
        if (r == null) return;
        r.members.remove(c);
        c.room = null;
        if (r.members.isEmpty()) rooms.remove(r.name.toLowerCase());
    }

    /** One message from an emulator. False ends the connection. */
    private synchronized boolean message(Conn c, Map<?, ?> m) {
        String type = LobbyWire.str(m, "type");
        if (c.name == null) {
            if (!type.equals("hello")) return false;
            if (!(m.get("version") instanceof Number v) || v.intValue() != LobbyWire.VERSION) {
                return refuse(c, "This lobby server is of another version of the emulator. Use the same version on both PCs.");
            }
            if (!LobbySeal.same(c.seal.proof(password, "client"), LobbyWire.str(m, "proof"))) {
                return refuse(c, "Wrong password for this lobby server.");
            }
            String name = LobbyWire.tidy(m.get("name"), 30);
            c.name = name.isEmpty() ? "Guest " + c.id : name;
            c.out.send(LobbyWire.msg("welcome", "id", c.id, "name", c.name, "proof", c.seal.proof(password, "server")));
            c.out.send(lobbies());
            return true;
        }
        switch (type) {
            case "join" -> {
                String name = LobbyWire.tidy(m.get("lobby"), 30), key = LobbyWire.str(m, "key");
                if (name.isEmpty()) {
                    c.out.send(LobbyWire.msg("error", "text", "Give the lobby a name."));
                    break;
                }
                Room r = rooms.get(name.toLowerCase());
                if (r != null && r == c.room) break;
                if (r != null && !MessageDigest.isEqual(r.key.getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8))) {
                    c.out.send(LobbyWire.msg("error", "text", "Wrong key for the lobby \"" + r.name + "\"."));
                    break;
                }
                if (r != null && r.members.size() >= MAX_ROOM) {
                    c.out.send(LobbyWire.msg("error", "text", "The lobby \"" + r.name + "\" is full."));
                    break;
                }
                leave(c);
                if (r == null || !rooms.containsValue(r)) {
                    r = new Room(name, key);
                    rooms.put(name.toLowerCase(), r);
                }
                r.members.add(c);
                c.room = r;
                c.out.send(LobbyWire.msg("joined", "lobby", r.name));
            }
            case "leave" -> {
                leave(c);
                c.out.send(LobbyWire.msg("joined", "lobby", ""));
            }
            case "phones" -> {
                Map<String, PhoneInfo> phones = new LinkedHashMap<>();
                if (m.get("list") instanceof List<?> list) {
                    for (Object o : list) {
                        if (!(o instanceof Map<?, ?> p) || phones.size() >= MAX_PHONES) continue;
                        String id = LobbyWire.tidy(p.get("id"), 40);
                        if (id.isEmpty() || id.indexOf('/') >= 0) continue;
                        String call = p.get("call") == null ? null : LobbyWire.tidy(p.get("call"), 60);
                        phones.put(id, new PhoneInfo(LobbyWire.tidy(p.get("number"), 20), LobbyWire.tidy(p.get("name"), 40), call));
                    }
                }
                c.phones = phones;
            }
            case "sms" -> sms(c, LobbyWire.str(m, "from"), LobbyWire.str(m, "pdu"));
            case "chat" -> {
                String text = LobbyWire.tidy(m.get("text"), 300);
                if (c.room != null && !text.isEmpty()) {
                    for (Conn o : c.room.members) o.out.send(LobbyWire.msg("chat", "from", c.name, "text", text));
                }
            }
            case "lobbies" -> c.out.send(lobbies());
            default -> { }
        }
        return true;
    }

    private boolean refuse(Conn c, String why) {
        c.out.send(LobbyWire.msg("error", "text", why));
        return false;
    }

    private void sms(Conn c, String from, String pdu) {
        PhoneInfo sender = c.phones.get(from);
        if (c.room == null || sender == null) return;
        String to;
        try {
            if (pdu.length() > 800 || !pdu.matches("[0-9A-Fa-f]+")) throw new IllegalArgumentException("not a message");
            to = SmsPdu.submitDestination(pdu);
        } catch (IllegalArgumentException e) {
            c.out.send(LobbyWire.msg("notice", "phone", from, "text", "The phone sent a text that could not be passed on (" + e.getMessage() + ")."));
            return;
        }
        for (Conn o : c.room.members) {
            for (Map.Entry<String, PhoneInfo> p : o.phones.entrySet()) {
                if (o == c && p.getKey().equals(from)) continue;
                if (p.getValue().call() == null || !PhoneExchange.sameNumber(p.getValue().number(), to)) continue;
                o.out.send(LobbyWire.msg("deliver", "phone", p.getKey(), "pdu", pdu, "number", sender.number(), "from", c.name));
                c.out.send(LobbyWire.msg("notice", "phone", from, "text", "The text was passed on to " + o.name + "'s " + p.getValue().name() + "."));
                return;
            }
        }
        c.out.send(LobbyWire.msg("notice", "phone", from, "text", "The phone sent a text to " + to + " – no phone in the lobby has that number."));
    }

    /** Call sound or a picture: on to the phone this one is talking to. */
    private void relay(Conn c, LobbyWire.Frame f) throws IOException {
        LobbyWire.Media media = LobbyWire.media(f.data());
        Conn to;
        String phone;
        synchronized (this) {
            if (c.room == null || !c.phones.containsKey(media.phone())) return;
            String peer = c.room.exchange.talkingTo(c.gid(media.phone()));
            if (peer == null) return;
            int slash = peer.indexOf('/');
            to = conns.get(Integer.parseInt(peer.substring(0, slash)));
            phone = peer.substring(slash + 1);
        }
        if (to != null) to.out.media(f.kind(), LobbyWire.media(phone, media.data()));
    }

    private Map<String, Object> lobbies() {
        List<Object> list = new ArrayList<>();
        for (Room r : rooms.values()) {
            int phones = 0;
            for (Conn c : r.members) phones += c.phones.size();
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("name", r.name);
            e.put("people", r.members.size());
            e.put("phones", phones);
            e.put("locked", !r.key.isEmpty());
            list.add(e);
        }
        return LobbyWire.msg("lobbies", "list", list);
    }

    private synchronized void tick() {
        for (Room r : new ArrayList<>(rooms.values())) {
            List<PhoneExchange.Phone> phones = new ArrayList<>();
            for (Conn c : r.members) {
                for (Map.Entry<String, PhoneInfo> p : c.phones.entrySet()) {
                    phones.add(new PhoneExchange.Phone(c.gid(p.getKey()), p.getValue().number(), p.getValue().call()));
                }
            }
            for (PhoneExchange.Action a : r.exchange.step(phones)) toPhone(a.id(), LobbyWire.msg("action", "command", a.command()));
            Map<String, PhoneExchange.Call> now = new HashMap<>();
            for (PhoneExchange.Call call : r.exchange.calls()) now.put(call.caller() + ">" + call.callee(), call);
            for (Map.Entry<String, PhoneExchange.Call> e : now.entrySet()) {
                if (e.getValue().equals(r.calls.get(e.getKey()))) continue;
                link(e.getValue().caller(), e.getValue().callee(), true, e.getValue().answered());
                link(e.getValue().callee(), e.getValue().caller(), true, e.getValue().answered());
            }
            for (Map.Entry<String, PhoneExchange.Call> e : r.calls.entrySet()) {
                if (now.containsKey(e.getKey())) continue;
                link(e.getValue().caller(), e.getValue().callee(), false, false);
                link(e.getValue().callee(), e.getValue().caller(), false, false);
            }
            r.calls = now;

            List<Object> members = new ArrayList<>();
            for (Conn c : r.members) {
                List<Object> ps = new ArrayList<>();
                for (PhoneInfo p : c.phones.values()) {
                    String state = p.call() == null ? "off" : p.call().equals("idle") ? "free" : "in a call";
                    ps.add(LobbyWire.msg("phone", "name", p.name(), "number", p.number(), "state", state));
                }
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("id", c.id);
                e.put("name", c.name);
                e.put("phones", ps);
                members.add(e);
            }
            Map<String, Object> room = LobbyWire.msg("room", "lobby", r.name, "members", members);
            String view = Json.write(room);
            if (!view.equals(r.view)) {
                r.view = view;
                for (Conn c : r.members) c.out.send(room);
            }
        }
        Map<String, Object> list = lobbies();
        String view = Json.write(list);
        if (!view.equals(lobbiesView)) {
            lobbiesView = view;
            for (Conn c : conns.values()) if (c.name != null) c.out.send(list);
        }
    }

    private void link(String gid, String peerGid, boolean on, boolean answered) {
        Map<String, Object> m = LobbyWire.msg("link", "on", on, "answered", answered);
        int slash = peerGid.indexOf('/');
        Conn peer = conns.get(Integer.parseInt(peerGid.substring(0, slash)));
        PhoneInfo info = peer == null ? null : peer.phones.get(peerGid.substring(slash + 1));
        m.put("peer", peer == null ? "" : peer.name);
        m.put("peerPhone", info == null ? "" : info.name());
        m.put("number", info == null ? "" : info.number());
        toPhone(gid, m);
    }

    private void toPhone(String gid, Map<String, Object> m) {
        int slash = gid.indexOf('/');
        Conn c = conns.get(Integer.parseInt(gid.substring(0, slash)));
        if (c == null) return;
        m.put("phone", gid.substring(slash + 1));
        c.out.send(m);
    }
}
