package nokiaemu.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.swing.SwingUtilities;

import nokiaemu.util.LobbyClient;
import nokiaemu.util.LobbyServer;
import nokiaemu.util.Settings;
import nokiaemu.util.SmsPdu;

/**
 * This emulator's place in a lobby: the connection to a lobby server (and the server itself when this PC
 * hosts one), what the open phones tell it, and what it tells them. While a lobby is joined its server is
 * the telephone exchange, for calls between this PC's own phones too (PhoneLink then stands back). An
 * answered call with a phone of the lobby gets a {@link CallWindow}: live sound and, when wanted, pictures.
 * Everything runs on the event thread, except sound and pictures arriving.
 */
final class LobbyLink {
    private LobbyLink() { }

    private static Settings settings;
    private static LobbyServer server;
    private static LobbyClient client;
    private static Object session;                      // the listener of the connection that counts
    private static String status = "Not connected.", lobby = "", address = "";
    private static int myId;
    private static List<Map<?, ?>> lobbies = List.of(), members = List.of();
    private static final List<String> chat = new ArrayList<>();
    private static final List<Runnable> watchers = new ArrayList<>();
    private static final Set<String> linked = new HashSet<>();
    private static final Map<String, CallWindow> calls = new ConcurrentHashMap<>();   // by the phone's link id
    private static String lastReport = "";
    private static long lastReportAt;
    private static volatile nokiaemu.util.RouterPort router;      // the router that let our port through, while it does
    private static volatile int routerPort;
    private static String routerNote = "";
    private static boolean hooked;
    private static nokiaemu.util.LobbyBeacon.Answerer beacon;      // while hosting: answers PCs that look for lobbies
    static boolean localOnly;                                      // checks: nothing is opened to the network
    static int beaconPort() { return beacon == null ? 0 : beacon.port(); }
    private static String wantLobby;                               // joined by itself once connected: a name, or "*" for the first one
    private static String hostedLobby = "", publicAddress = "";

    static void init(Path root) {
        if (settings == null) settings = new Settings(root, "lobby");
    }

    static Settings settings() { return settings; }
    static String status() { return status; }
    static String lobby() { return lobby; }
    static String address() { return address; }
    static int myId() { return myId; }
    static List<Map<?, ?>> lobbies() { return lobbies; }
    static List<Map<?, ?>> members() { return members; }
    static List<String> chat() { return chat; }
    static boolean hosting() { return server != null; }
    /** What became of asking the router for the port; "" when it was not asked. */
    static String routerNote() { return routerNote; }
    static boolean connected() { return client != null && client.open(); }
    static boolean connecting() { return session != null && client == null; }

    /** True while a lobby is joined: its server then connects the calls and passes on the texts. */
    static boolean active() { return connected() && !lobby.isEmpty(); }

    static boolean linked(String phoneId) { return linked.contains(phoneId); }

    static void watch(Runnable r) { watchers.add(r); }

    private static void changed() {
        for (Runnable r : new ArrayList<>(watchers)) r.run();
    }

    private static void say(String text) {
        status = text;
        changed();
    }

    /**
     * The one-step way to host: a lobby with this name and password is made on this PC (the usual port, or the
     * next free one), shows up on other PCs of the network by itself, and is joined at once.
     */
    static void create(String name, String lobbyName, String password, boolean askRouter) {
        disconnect();
        LobbyServer s = null;
        IOException why = null;
        for (int p = nokiaemu.util.LobbyWire.DEFAULT_PORT; p < nokiaemu.util.LobbyWire.DEFAULT_PORT + 6 && s == null; p++) {
            try {
                s = new LobbyServer(localOnly ? 0 : p, password, localOnly);
            } catch (IOException e) {
                why = e;
            }
        }
        if (s == null) {
            say("The lobby could not be started (" + (why == null ? "no free port" : why.getMessage()) + ").");
            return;
        }
        server = s;
        hostedLobby = lobbyName;
        announce(s, lobbyName, name, !password.isEmpty(), localOnly);
        if (askRouter) openRouter(s, s.port());
        wantLobby = lobbyName;
        connect("127.0.0.1", s.port(), name, password);
    }

    /** Answers PCs that look for lobbies, while s runs. Not being able to is no reason not to host. */
    static void announce(LobbyServer s, String lobbyName, String host, boolean password, boolean localOnly) {
        if (beacon != null) beacon.stop();
        beacon = null;
        try {
            beacon = new nokiaemu.util.LobbyBeacon.Answerer(localOnly ? 0 : nokiaemu.util.LobbyBeacon.PORT, localOnly, () -> {
                Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("lobby", lobbyName);
                m.put("host", host);
                m.put("port", s.port());
                m.put("people", s.people());
                m.put("password", password);
                return m;
            });
        } catch (IOException e) {
            // it does not show up by itself then: its invite code still leads to it
        }
    }

    /** Connects to a lobby someone hosts and joins its (first) lobby without further questions. */
    static void joinAt(String host, int port, String name, String password) {
        wantLobby = "*";
        connect(host, port, name, password);
    }

    /** The lobby hosted here as a code for a friend, and whether that code works from the internet. */
    static String inviteCode() {
        if (server == null) return "";
        String a = publicAddress.isEmpty() ? LobbyWindow.addresses().get(0) : publicAddress;
        try {
            return nokiaemu.util.InviteCode.make(a, server.port());
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    /** Joins the lobby that was asked for with the connection, as soon as that can be done. */
    private static void autoJoin() {
        if (wantLobby == null || client == null || !client.open() || !lobby.isEmpty()) return;
        if (!wantLobby.equals("*")) {
            client.join(wantLobby, "");
            wantLobby = null;
            return;
        }
        for (Map<?, ?> l : lobbies) {
            if (Boolean.TRUE.equals(l.get("locked"))) continue;
            client.join(nokiaemu.util.LobbyWire.str(l, "name"), "");
            wantLobby = null;
            return;
        }
    }

    static boolean inviteIsPublic() { return !publicAddress.isEmpty(); }
    static String hostedLobby() { return hostedLobby; }

    /** Starts a lobby server on this PC and joins it. */
    static void host(int port, String name, String password, boolean askRouter) {
        disconnect();
        wantLobby = null;
        try {
            server = new LobbyServer(port, password);
        } catch (IOException e) {
            say("The server could not be started on port " + port + " (" + e.getMessage() + "). Is the port in use?");
            return;
        }
        if (askRouter) openRouter(server, server.port());
        connect("127.0.0.1", server.port(), name, password);
    }

    static void connect(String host, int port, String name, String password) {
        if (session != null) disconnect();
        LobbyClient.Listener l = listener();
        session = l;
        address = host + ":" + port;
        say("Connecting to " + address + "...");
        Thread t = new Thread(() -> {
            try {
                LobbyClient c = new LobbyClient(host, port, name, password, l);
                SwingUtilities.invokeLater(() -> {
                    if (session == l) client = c;
                    else c.close();
                    autoJoin();
                    changed();
                });
            } catch (IOException e) {
                SwingUtilities.invokeLater(() -> {
                    if (session != l) return;
                    session = null;
                    stopServer();
                    say("No lobby server answered at " + address + " (" + e.getMessage() + ").");
                });
            }
        }, "lobby-connect");
        t.setDaemon(true);
        t.start();
    }

    static void join(String name, String key) {
        if (connected()) client.join(name, key);
    }

    static void leave() {
        if (connected()) client.leave();
    }

    static void say(String text, boolean toLobby) {
        if (toLobby && active()) client.chat(text);
    }

    /** Leaves the server; a server hosted here stops, which ends it for everyone. */
    static void disconnect() {
        LobbyClient c = client;
        session = null;
        client = null;
        if (c != null) c.close();
        stopServer();
        cleared("Not connected.");
    }

    private static void stopServer() {
        if (server != null) server.stop();
        server = null;
        if (beacon != null) beacon.stop();
        beacon = null;
        hostedLobby = "";
        publicAddress = "";
        routerNote = "";
        Thread t = new Thread(LobbyLink::closeRouter, "lobby-router-close");
        t.setDaemon(true);
        t.start();
    }

    /** Asks the router to let the port through (the user ticked it); the answer goes into the note. */
    private static void openRouter(LobbyServer forServer, int port) {
        routerNote = "Asking the router to open port " + port + "...";
        if (!hooked) {
            hooked = true;
            Runtime.getRuntime().addShutdownHook(new Thread(LobbyLink::closeRouter, "lobby-router-close"));
        }
        Thread t = new Thread(() -> {
            String note;
            String[] pubFound = {""};
            nokiaemu.util.RouterPort r = null;
            try {
                r = nokiaemu.util.RouterPort.find();
                r.open(port, "Nokia Emulator lobby");
                String pub = r.publicAddress();
                if (onInternet(pub)) pubFound[0] = pub;
                note = pub.isEmpty() || onInternet(pub) ? "The router lets port " + port + " through. From the internet others connect to " + (pub.isEmpty() ? "your public address" : pub) + ", port " + port + "."
                        : "The router lets port " + port + " through, but it has no address on the internet itself (" + pub + "): there is a second router or your provider's own network in front of it. Friends elsewhere cannot get in this way; a VPN you share works.";
            } catch (IOException | RuntimeException e) {
                r = null;
                note = "The router was not opened: " + e.getMessage() + " Forward port " + port + " (TCP) to this PC by hand.";
            }
            nokiaemu.util.RouterPort opened = r;
            String said = note;
            SwingUtilities.invokeLater(() -> {
                if (server != forServer) {            // hosting stopped meanwhile: take the mapping away again
                    if (opened != null) {
                        Thread c = new Thread(() -> {
                            try {
                                opened.close(port);
                            } catch (IOException ignored) {
                                // the router keeps it until it restarts
                            }
                        }, "lobby-router-close");
                        c.setDaemon(true);
                        c.start();
                    }
                    return;
                }
                router = opened;
                routerPort = port;
                publicAddress = opened == null ? "" : pubFound[0];
                routerNote = said;
                changed();
            });
        }, "lobby-router");
        t.setDaemon(true);
        t.start();
    }

    /** False for addresses that only exist inside a network (a router behind another router, or a provider's shared address). */
    static boolean onInternet(String address) {
        if (!address.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return false;
        String[] p = address.split("\\.");
        int a = Integer.parseInt(p[0]), b = Integer.parseInt(p[1]);
        return !(a == 0 || a == 10 || a == 127 || a >= 224 || a == 172 && b >= 16 && b <= 31 || a == 192 && b == 168 || a == 169 && b == 254 || a == 100 && b >= 64 && b <= 127);
    }

    private static void closeRouter() {
        nokiaemu.util.RouterPort r = router;
        router = null;
        if (r == null) return;
        try {
            r.close(routerPort);
        } catch (IOException ignored) {
            // the router keeps the mapping until it restarts or the lease ends
        }
    }

    private static void cleared(String text) {
        lobby = "";
        lobbies = List.of();
        members = List.of();
        lastReport = "";
        endCalls();
        say(text);
    }

    private static void endCalls() {
        linked.clear();
        for (CallWindow w : new ArrayList<>(calls.values())) w.end();
        calls.clear();
    }

    /** Tells the lobby how this PC's phones stand; called a few times a second, sends when something changed. */
    static void report(List<PhoneFrame> phones) {
        List<LobbyClient.Phone> list = new ArrayList<>();
        for (PhoneFrame f : phones) list.add(new LobbyClient.Phone(f.linkId(), f.number(), f.phoneName(), f.lastCall()));
        String now = list.toString();
        long t = System.currentTimeMillis();
        if (now.equals(lastReport) && t - lastReportAt < 5000) return;
        lastReport = now;
        lastReportAt = t;
        client.phones(list);
    }

    /** A text one of this PC's phones sent: the lobby finds the phone it is for. */
    static void sent(PhoneFrame from, String submitHex) {
        client.sms(from.linkId(), submitHex);
    }

    private static void later(Object l, Runnable r) {
        SwingUtilities.invokeLater(() -> {
            if (session == l) r.run();
        });
    }

    private static LobbyClient.Listener listener() {
        return new LobbyClient.Listener() {
            public void welcome(int id, String name) {
                later(this, () -> {
                    myId = id;
                    say(hosting() ? "Hosting – you are " + name + ". Others connect to this PC's address." : "Connected to " + address + " as " + name + ".");
                    autoJoin();
                });
            }

            public void error(String text) { later(this, () -> say(text)); }

            public void lobbies(List<Map<?, ?>> list) {
                later(this, () -> {
                    lobbies = list;
                    autoJoin();
                    changed();
                });
            }

            public void joined(String name) {
                later(this, () -> {
                    if (!name.equals(lobby)) endCalls();      // the server does not report the end of calls of a lobby that was left
                    lobby = name;
                    lastReport = "";
                    if (name.isEmpty()) members = List.of();
                    say(name.isEmpty() ? "Left the lobby." : "In the lobby \"" + name + "\". Open phones can call and text the numbers listed.");
                });
            }

            public void room(String name, List<Map<?, ?>> list) {
                later(this, () -> {
                    members = list;
                    changed();
                });
            }

            public void action(String phone, String command) {
                later(this, () -> {
                    PhoneFrame f = PhoneLink.byId(phone);
                    if (f == null) return;
                    f.callCommand(command, error -> { });
                    if (command.startsWith("incoming")) f.notice("A phone of the lobby is calling this one.");
                });
            }

            public void link(String phone, boolean on, boolean answered, String peer, String peerPhone, String number) {
                later(this, () -> {
                    if (on) linked.add(phone);
                    else linked.remove(phone);
                    CallWindow w = calls.get(phone);
                    if (on && answered && w != null && !w.peer().equals(peer)) {      // another call than the one that is shown
                        calls.remove(phone);
                        w.end();
                        w = null;
                    }
                    if (on && answered && w == null) {
                        PhoneFrame f = PhoneLink.byId(phone);
                        LobbyClient c = client;
                        if (f == null || c == null) return;
                        w = new CallWindow(f, peer, peerPhone, number, data -> c.audio(phone, data), data -> c.video(phone, data), settings);
                        calls.put(phone, w);
                        w.begin(settings.getBool("microphone", true));
                    } else if (!on && w != null) {
                        calls.remove(phone);
                        w.end();
                    }
                });
            }

            public void deliver(String phone, String submitHex, String number, String from) {
                later(this, () -> {
                    PhoneFrame f = PhoneLink.byId(phone);
                    if (f == null) return;
                    try {
                        String why = f.deliverSms(SmsPdu.deliverFromSubmit(submitHex, number, ZonedDateTime.now(ZoneOffset.systemDefault())));
                        f.notice(why == null ? "A text arrived from " + from + " in the lobby." : "A text from " + from + " could not be delivered: " + why);
                    } catch (IllegalArgumentException e) {
                        f.notice("A text from " + from + " could not be read (" + e.getMessage() + ").");
                    }
                });
            }

            public void notice(String phone, String text) {
                later(this, () -> {
                    PhoneFrame f = PhoneLink.byId(phone);
                    if (f != null) f.notice(text);
                });
            }

            public void chat(String from, String text) {
                later(this, () -> {
                    chat.add(from + ": " + text);
                    if (chat.size() > 200) chat.remove(0);
                    changed();
                });
            }

            public void audio(String phone, byte[] data) {
                CallWindow w = calls.get(phone);
                if (w != null) w.voice.play(data);
            }

            public void video(String phone, byte[] data) {
                CallWindow w = calls.get(phone);
                if (w != null) w.remote(data);
            }

            public void closed(String why) {
                later(this, () -> {
                    session = null;
                    client = null;
                    stopServer();
                    cleared(why == null ? "Not connected." : why);
                });
            }
        };
    }

    /** For a layout check: the state of a joined lobby, without any connection. */
    static void demo() {
        status = "In the lobby \"Friends\". Open phones can call and text the numbers listed.";
        lobby = "Friends";
        address = "127.0.0.1:6120";
        myId = 1;
        lobbies = List.of(Map.of("name", "Friends", "people", 2.0, "phones", 3.0, "locked", false),
                Map.of("name", "Night shift", "people", 1.0, "phones", 1.0, "locked", true));
        members = List.of(
                Map.of("id", 1.0, "name", "Ana", "phones", List.of(Map.of("name", "Nokia N95 8GB", "number", "0722000095", "state", "free"),
                        Map.of("name", "Nokia E71", "number", "0722000071", "state", "in a call"))),
                Map.of("id", 2.0, "name", "Bob", "phones", List.of(Map.of("name", "Nokia 5800 XpressMusic", "number", "0722005800", "state", "in a call"))));
        chat.add("Bob: call me on the 5800");
        chat.add("Ana: ringing you now");
    }
}
