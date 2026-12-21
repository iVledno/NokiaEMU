package nokiaemu.util;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * This emulator's connection to a lobby server ({@link LobbyServer}). What the server says comes to the
 * {@link Listener}, on the connection's own thread.
 */
public final class LobbyClient {
    /** One phone as the lobby is told about it; call is the engine's call state, null while the phone is off. */
    public record Phone(String id, String number, String name, String call) { }

    public interface Listener {
        default void welcome(int id, String name) { }
        default void error(String text) { }
        /** Each entry: name, people, phones, locked. */
        default void lobbies(List<Map<?, ?>> list) { }
        /** The lobby this emulator is in now; "" for none. */
        default void joined(String lobby) { }
        /** Each member: id, name, phones (name, number, state). */
        default void room(String lobby, List<Map<?, ?>> members) { }
        /** For a phone's modem: "incoming NUMBER", "answer", "wait" or "hangup". */
        default void action(String phone, String command) { }
        /** A call with another phone of the lobby began (on), was answered, or ended (not on). */
        default void link(String phone, boolean on, boolean answered, String peer, String peerPhone, String number) { }
        /** A text for a phone: the sender's SMS-SUBMIT in hex, its number, and whose phone it was. */
        default void deliver(String phone, String submitHex, String number, String from) { }
        default void notice(String phone, String text) { }
        default void chat(String from, String text) { }
        default void audio(String phone, byte[] data) { }
        default void video(String phone, byte[] data) { }
        /** The connection ended; why is null when this side closed it. */
        default void closed(String why) { }
    }

    private final Socket socket;
    private final LobbyOutbox out;
    private final LobbySeal seal;
    private final DataInputStream in;
    private final String password;
    private final Listener listener;
    private volatile boolean closed;
    private volatile String lastError;

    /** Connects and says hello. Throws when the server cannot be reached; a refusal comes as error + closed. */
    public LobbyClient(String host, int port, String name, String password, Listener listener) throws IOException {
        this.listener = listener;
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 8000);
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(10000);
        in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        DataOutputStream raw = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        try {
            seal = LobbySeal.handshake(in, raw, false);
        } catch (IOException e) {
            socket.close();
            throw new IOException("what answered there is not a lobby server of this version");
        }
        socket.setSoTimeout(0);
        this.password = password == null ? "" : password;
        out = new LobbyOutbox(raw, seal, "lobby-client-send", () -> end("The connection to the lobby server was lost."));
        out.send(LobbyWire.msg("hello", "version", LobbyWire.VERSION, "name", name, "proof", seal.proof(this.password, "client")));
        Thread t = new Thread(this::read, "lobby-client");
        t.setDaemon(true);
        t.start();
    }

    public void join(String lobby, String key) { out.send(LobbyWire.msg("join", "lobby", lobby, "key", key == null ? "" : key)); }

    public void leave() { out.send(LobbyWire.msg("leave")); }

    public void phones(List<Phone> phones) {
        List<Object> list = new ArrayList<>();
        for (Phone p : phones) list.add(LobbyWire.msg("phone", "id", p.id(), "number", p.number(), "name", p.name(), "call", p.call()));
        out.send(LobbyWire.msg("phones", "list", list));
    }

    public void sms(String fromPhone, String submitHex) { out.send(LobbyWire.msg("sms", "from", fromPhone, "pdu", submitHex)); }

    public void chat(String text) { out.send(LobbyWire.msg("chat", "text", text)); }

    public void audio(String phone, byte[] data) { out.media(LobbyWire.AUDIO, LobbyWire.media(phone, data)); }

    public void video(String phone, byte[] data) { out.media(LobbyWire.VIDEO, LobbyWire.media(phone, data)); }

    public boolean open() { return !closed; }

    public void close() { end(null); }

    private void end(String why) {
        synchronized (this) {
            if (closed) return;
            closed = true;
        }
        out.close();
        try {
            socket.close();
        } catch (IOException ignored) {
            // closing anyway
        }
        listener.closed(why);
    }

    private void read() {
        String why = "The connection to the lobby server was lost.";
        try {
            while (!closed) {
                LobbyWire.Frame f = LobbyWire.read(in);
                f = new LobbyWire.Frame(f.kind(), seal.open(f.kind(), f.data()));
                if (f.kind() == LobbyWire.JSON) {
                    if (Json.parse(f.text()) instanceof Map<?, ?> m) message(m);
                } else {
                    LobbyWire.Media media = LobbyWire.media(f.data());
                    if (f.kind() == LobbyWire.AUDIO) listener.audio(media.phone(), media.data());
                    else listener.video(media.phone(), media.data());
                }
            }
        } catch (IOException | RuntimeException e) {
            if (lastError != null) why = lastError;
        }
        end(why);
    }

    private static List<Map<?, ?>> maps(Object list) {
        List<Map<?, ?>> out = new ArrayList<>();
        if (list instanceof List<?> l) for (Object o : l) if (o instanceof Map<?, ?> m) out.add(m);
        return out;
    }

    private void welcomed(Map<?, ?> m) {
        listener.welcome(m.get("id") instanceof Number n ? n.intValue() : 0, LobbyWire.str(m, "name"));
    }

    private void message(Map<?, ?> m) {
        String phone = LobbyWire.str(m, "phone");
        switch (LobbyWire.str(m, "type")) {
            case "welcome" -> {
                if (!LobbySeal.same(seal.proof(password, "server"), LobbyWire.str(m, "proof"))) {
                    lastError = "The server could not show that it knows the password: someone may be sitting in between. Not connected.";
                    listener.error(lastError);
                    throw new IllegalStateException("unproven server");
                }
                welcomed(m);
            }

            case "error" -> {
                lastError = LobbyWire.str(m, "text");
                listener.error(lastError);
            }
            case "lobbies" -> listener.lobbies(maps(m.get("list")));
            case "joined" -> listener.joined(LobbyWire.str(m, "lobby"));
            case "room" -> listener.room(LobbyWire.str(m, "lobby"), maps(m.get("members")));
            case "action" -> listener.action(phone, LobbyWire.str(m, "command"));
            case "link" -> listener.link(phone, Boolean.TRUE.equals(m.get("on")), Boolean.TRUE.equals(m.get("answered")),
                    LobbyWire.str(m, "peer"), LobbyWire.str(m, "peerPhone"), LobbyWire.str(m, "number"));
            case "deliver" -> listener.deliver(phone, LobbyWire.str(m, "pdu"), LobbyWire.str(m, "number"), LobbyWire.str(m, "from"));
            case "notice" -> listener.notice(phone, LobbyWire.str(m, "text"));
            case "chat" -> listener.chat(LobbyWire.str(m, "from"), LobbyWire.str(m, "text"));
            default -> { }
        }
    }
}
