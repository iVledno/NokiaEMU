package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;
import static nokiaemu.TestMain.throwsMsg;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import nokiaemu.qmp.QmpClient;

final class QmpClientTest {

    /** A scripted QMP server: sends the greeting, then answers each received line with the next reply. */
    static final class Fake implements AutoCloseable {
        final ServerSocket ss;
        final List<String> received = new CopyOnWriteArrayList<>();
        final Thread t;

        Fake(String greeting, String... replies) throws IOException {
            ss = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
            t = new Thread(() -> {
                try (Socket s = ss.accept()) {
                    OutputStream out = s.getOutputStream();
                    out.write((greeting + "\r\n").getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                    for (String r : replies) {
                        String line = in.readLine();
                        if (line == null) return;
                        received.add(line);
                        if (r == null) return;                      // cut the link instead of answering
                        out.write((r + "\r\n").getBytes(StandardCharsets.UTF_8));
                        out.flush();
                    }
                    String last = in.readLine();
                    if (last != null) received.add(last);
                } catch (IOException ignored) {
                    // test ended
                }
            });
            t.setDaemon(true);
            t.start();
        }

        int port() { return ss.getLocalPort(); }

        @Override
        public void close() throws IOException { ss.close(); }
    }

    static final String HELLO = "{\"QMP\": {\"version\": {}, \"capabilities\": []}}";
    static final String OK = "{\"return\": {}}";

    static void testKeyDownSendsExactEvent() throws Exception {
        try (Fake f = new Fake(HELLO, OK, OK, OK); QmpClient q = new QmpClient("127.0.0.1", f.port())) {
            q.connect();
            q.keyDown("f5");
            q.keyUp("f5");
            eq("{\"execute\":\"qmp_capabilities\"}", f.received.get(0));
            eq("{\"execute\":\"input-send-event\",\"arguments\":{\"events\":[{\"type\":\"key\",\"data\":{\"down\":true,\"key\":{\"type\":\"qcode\",\"data\":\"f5\"}}}]}}", f.received.get(1));
            check(f.received.get(2).contains("\"down\":false"), "key up must send down:false");
        }
    }

    static void testPointerSendsPositionAndButton() throws Exception {
        try (Fake f = new Fake(HELLO, OK, OK, OK, OK); QmpClient q = new QmpClient("127.0.0.1", f.port())) {
            q.connect();
            q.pointer(100, 32767, Boolean.TRUE);
            q.pointer(200, 300, null);
            q.pointer(200, 300, Boolean.FALSE);
            eq("{\"execute\":\"input-send-event\",\"arguments\":{\"events\":[{\"type\":\"abs\",\"data\":{\"axis\":\"x\",\"value\":100}},{\"type\":\"abs\",\"data\":{\"axis\":\"y\",\"value\":32767}},{\"type\":\"btn\",\"data\":{\"down\":true,\"button\":\"left\"}}]}}", f.received.get(1));
            check(!f.received.get(2).contains("btn"), "a move sends no button");
            check(f.received.get(3).contains("\"down\":false"), "lifting the finger sends down:false");
        }
    }

    static void testSkipsEventsAndReadsStatus() throws Exception {
        String status = "{\"timestamp\": {}, \"event\": \"RESUME\"}\r\n{\"return\": {\"status\": \"running\", \"running\": true}}";
        try (Fake f = new Fake(HELLO, OK, status); QmpClient q = new QmpClient("127.0.0.1", f.port())) {
            q.connect();
            eq(true, q.isRunning());
        }
    }

    static void testCommandErrorKeepsLinkUsable() throws Exception {
        String err = "{\"error\": {\"class\": \"GenericError\", \"desc\": \"no such key\"}}";
        try (Fake f = new Fake(HELLO, OK, err, OK); QmpClient q = new QmpClient("127.0.0.1", f.port())) {
            q.connect();
            String msg = throwsMsg(QmpClient.QmpCommandException.class, () -> q.keyDown("nonsense"));
            check(msg.contains("no such key"), "the server's reason is reported: " + msg);
            q.keyDown("f5");
            eq(true, q.isConnected());
        }
    }

    static void testCutLinkIsAnIOExceptionAndDisconnects() throws Exception {
        try (Fake f = new Fake(HELLO, OK, (String) null); QmpClient q = new QmpClient("127.0.0.1", f.port())) {
            q.connect();
            throwsMsg(IOException.class, () -> q.keyDown("f5"));
            eq(false, q.isConnected());
            throwsMsg(IOException.class, () -> q.keyDown("f5"));
        }
    }

    static void testGarbageReplyIsAnIOException() throws Exception {
        try (Fake f = new Fake(HELLO, OK, "<<not json>>"); QmpClient q = new QmpClient("127.0.0.1", f.port())) {
            q.connect();
            throwsMsg(IOException.class, () -> q.isRunning());
            eq(false, q.isConnected());
        }
    }

    static void testNotQmpServerIsRejected() throws Exception {
        try (Fake f = new Fake("{\"hello\": 1}"); QmpClient q = new QmpClient("127.0.0.1", f.port())) {
            throwsMsg(IOException.class, q::connect);
            eq(false, q.isConnected());
        }
    }

    static void testNothingListening() throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = s.getLocalPort();
        }
        try (QmpClient q = new QmpClient("127.0.0.1", port)) {
            throwsMsg(IOException.class, q::connect);
        }
    }
}
