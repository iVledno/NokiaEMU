package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;
import static nokiaemu.TestMain.throwsMsg;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import nokiaemu.rfb.RfbClient;

final class RfbClientTest {

    interface Script { void run(DataInputStream in, DataOutputStream out) throws IOException; }

    static ServerSocket serve(Script script) throws IOException {
        ServerSocket ss = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        Thread t = new Thread(() -> {
            try (Socket s = ss.accept()) {
                script.run(new DataInputStream(s.getInputStream()), new DataOutputStream(s.getOutputStream()));
            } catch (IOException ignored) {
                // test ended
            }
        });
        t.setDaemon(true);
        t.start();
        return ss;
    }

    /** The server side of the handshake for a w x h screen, up to and including the first update request. */
    static void handshake(DataInputStream in, DataOutputStream out, int w, int h) throws IOException {
        out.write("RFB 003.008\n".getBytes(StandardCharsets.US_ASCII));
        in.readFully(new byte[12]);
        out.write(new byte[] {1, 1});               // one security type: None
        eq(1, in.readUnsignedByte());
        out.writeInt(0);                            // security OK
        in.readUnsignedByte();                      // shared flag
        out.writeShort(w);
        out.writeShort(h);
        out.write(new byte[16]);
        out.writeInt(4);
        out.write("test".getBytes(StandardCharsets.US_ASCII));
        out.flush();
        in.readFully(new byte[20]);                 // SetPixelFormat
        in.readFully(new byte[4 + 8]);              // SetEncodings with two encodings
        in.readFully(new byte[10]);                 // FramebufferUpdateRequest
    }

    static void rectHeader(DataOutputStream out, int x, int y, int w, int h, int enc) throws IOException {
        out.writeShort(x);
        out.writeShort(y);
        out.writeShort(w);
        out.writeShort(h);
        out.writeInt(enc);
    }

    static void testDecodesRawPixelsAndReportsCutOnce() throws Exception {
        CountDownLatch frames = new CountDownLatch(1);
        List<String> closed = new CopyOnWriteArrayList<>();
        CountDownLatch closedLatch = new CountDownLatch(1);
        try (ServerSocket ss = serve((in, out) -> {
            handshake(in, out, 4, 2);
            out.write(new byte[] {0, 0, 0, 1});
            rectHeader(out, 1, 0, 2, 2, 0);
            // little-endian B,G,R,x: red, green / blue, white
            out.write(new byte[] {0, 0, (byte) 255, 0, 0, (byte) 255, 0, 0, (byte) 255, 0, 0, 0, (byte) 255, (byte) 255, (byte) 255, 0});
            out.flush();
            in.readFully(new byte[10]);             // the client's next request
            out.write(new byte[] {0, 0, 0, 1});
            rectHeader(out, 0, 0, 4, 2, 0);
            out.write(new byte[5]);                 // then cut the link mid-rectangle
            out.flush();
        })) {
            RfbClient c = new RfbClient("127.0.0.1", ss.getLocalPort(), frames::countDown, why -> {
                closed.add(why);
                closedLatch.countDown();
            });
            c.connect();
            check(frames.await(3, TimeUnit.SECONDS), "a frame arrives");
            eq(4, c.frame().getWidth());
            eq(2, c.frame().getHeight());
            eq(0xff0000, c.frame().getRGB(1, 0) & 0xffffff);
            eq(0x00ff00, c.frame().getRGB(2, 0) & 0xffffff);
            eq(0x0000ff, c.frame().getRGB(1, 1) & 0xffffff);
            eq(0xffffff, c.frame().getRGB(2, 1) & 0xffffff);
            eq(0x000000, c.frame().getRGB(0, 0) & 0xffffff);
            check(closedLatch.await(3, TimeUnit.SECONDS), "the cut link is reported");
            Thread.sleep(100);
            eq(1, closed.size());
            c.close();
        }
    }

    static void testDesktopResizeReplacesTheFrame() throws Exception {
        CountDownLatch frames = new CountDownLatch(1);
        try (ServerSocket ss = serve((in, out) -> {
            handshake(in, out, 4, 2);
            out.write(new byte[] {0, 0, 0, 1});
            rectHeader(out, 0, 0, 3, 5, -223);
            out.flush();
            in.readFully(new byte[10]);
            try {
                Thread.sleep(500);
            } catch (InterruptedException ignored) {
                // test ended
            }
        })) {
            RfbClient c = new RfbClient("127.0.0.1", ss.getLocalPort(), frames::countDown, why -> { });
            c.connect();
            check(frames.await(3, TimeUnit.SECONDS), "the resize is delivered");
            eq(3, c.frame().getWidth());
            eq(5, c.frame().getHeight());
            c.close();
        }
    }

    static void testCloseDoesNotReportClosed() throws Exception {
        List<String> closed = new CopyOnWriteArrayList<>();
        try (ServerSocket ss = serve((in, out) -> {
            handshake(in, out, 2, 2);
            in.read();                              // wait until the client goes away
        })) {
            RfbClient c = new RfbClient("127.0.0.1", ss.getLocalPort(), () -> { }, closed::add);
            c.connect();
            c.close();
            Thread.sleep(200);
            eq(0, closed.size());
        }
    }

    static void testRejectsNonVncAndOversizedScreens() throws Exception {
        try (ServerSocket ss = serve((in, out) -> {
            out.write("HTTP/1.1 400\n".getBytes(StandardCharsets.US_ASCII));
            out.flush();
        })) {
            RfbClient c = new RfbClient("127.0.0.1", ss.getLocalPort(), () -> { }, why -> { });
            throwsMsg(IOException.class, c::connect);
        }
        try (ServerSocket ss = serve((in, out) -> handshake(in, out, 60000, 2))) {
            RfbClient c = new RfbClient("127.0.0.1", ss.getLocalPort(), () -> { }, why -> { });
            String msg = throwsMsg(IOException.class, c::connect);
            check(msg.contains("bad screen size"), msg);
        }
    }

    static void testUpdateOutsideScreenEndsTheLink() throws Exception {
        CountDownLatch closedLatch = new CountDownLatch(1);
        try (ServerSocket ss = serve((in, out) -> {
            handshake(in, out, 4, 2);
            out.write(new byte[] {0, 0, 0, 1});
            rectHeader(out, 3, 0, 2, 2, 0);
            out.write(new byte[16]);
            out.flush();
            in.read();
        })) {
            RfbClient c = new RfbClient("127.0.0.1", ss.getLocalPort(), () -> { }, why -> closedLatch.countDown());
            c.connect();
            check(closedLatch.await(3, TimeUnit.SECONDS), "an update outside the screen ends the link instead of crashing");
            c.close();
        }
    }
}
