package nokiaemu.rfb;

import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * A minimal VNC (RFB 3.8) viewer for QEMU's built-in server: no authentication, raw pixels only.
 * A reader thread keeps {@link #frame()} current and calls onFrame after every update; onClosed is
 * called once when the link ends for any reason other than {@link #close()}.
 */
public final class RfbClient implements AutoCloseable {
    private static final int ENC_RAW = 0;
    private static final int ENC_DESKTOP_SIZE = -223;
    private static final int MAX_SIDE = 4096;

    private final String host;
    private final int port;
    private final Runnable onFrame;
    private final Consumer<String> onClosed;
    private final AtomicBoolean closedReported = new AtomicBoolean();
    private volatile boolean closing;
    private Socket sock;
    private DataInputStream in;
    private DataOutputStream out;
    private volatile BufferedImage frame;
    private Thread reader;

    public RfbClient(String host, int port, Runnable onFrame, Consumer<String> onClosed) {
        this.host = host;
        this.port = port;
        this.onFrame = onFrame;
        this.onClosed = onClosed;
    }

    public void connect() throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), 2000);
            s.setSoTimeout(5000);
            s.setTcpNoDelay(true);
            sock = s;
            in = new DataInputStream(new BufferedInputStream(s.getInputStream(), 1 << 16));
            out = new DataOutputStream(s.getOutputStream());

            byte[] ver = new byte[12];
            in.readFully(ver);
            String v = new String(ver, StandardCharsets.US_ASCII);
            if (!v.startsWith("RFB ")) throw new IOException("not a VNC server");
            out.write("RFB 003.008\n".getBytes(StandardCharsets.US_ASCII));
            out.flush();

            int n = in.readUnsignedByte();
            if (n == 0) throw new IOException("VNC server refused: " + readReason());
            byte[] types = new byte[n];
            in.readFully(types);
            boolean none = false;
            for (byte t : types) none |= t == 1;
            if (!none) throw new IOException("VNC server wants a password; nokiaemu expects none");
            out.writeByte(1);
            out.flush();
            if (in.readInt() != 0) throw new IOException("VNC handshake failed: " + readReason());

            out.writeByte(1);                       // shared
            out.flush();
            int w = in.readUnsignedShort();
            int h = in.readUnsignedShort();
            in.readFully(new byte[16]);             // server pixel format, replaced below
            int nameLen = in.readInt();
            if (nameLen < 0 || nameLen > 1 << 16) throw new IOException("VNC server sent a bad name length");
            in.readFully(new byte[nameLen]);
            checkSize(w, h);
            frame = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);

            // 32 bits per pixel, little-endian, blue in the low byte: matches TYPE_INT_RGB
            out.write(new byte[] {0, 0, 0, 0, 32, 24, 0, 1, 0, (byte) 255, 0, (byte) 255, 0, (byte) 255, 16, 8, 0, 0, 0, 0});
            out.writeByte(2);                       // SetEncodings
            out.writeByte(0);
            out.writeShort(2);
            out.writeInt(ENC_RAW);
            out.writeInt(ENC_DESKTOP_SIZE);
            requestUpdate(false);
            s.setSoTimeout(0);
        } catch (IOException e) {
            closing = true;
            closeSocket();
            throw e;
        }
        reader = new Thread(this::readLoop, "rfb-reader");
        reader.setDaemon(true);
        reader.start();
    }

    private String readReason() throws IOException {
        int len = in.readInt();
        if (len < 0 || len > 4096) return "(no reason given)";
        byte[] b = new byte[len];
        in.readFully(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    private static void checkSize(int w, int h) throws IOException {
        if (w <= 0 || h <= 0 || w > MAX_SIDE || h > MAX_SIDE) throw new IOException("VNC server sent a bad screen size " + w + "x" + h);
    }

    private synchronized void requestUpdate(boolean incremental) throws IOException {
        BufferedImage f = frame;
        out.writeByte(3);
        out.writeByte(incremental ? 1 : 0);
        out.writeShort(0);
        out.writeShort(0);
        out.writeShort(f.getWidth());
        out.writeShort(f.getHeight());
        out.flush();
    }

    private void readLoop() {
        String why = "the screen connection closed";
        try {
            while (!closing) {
                int type = in.readUnsignedByte();
                switch (type) {
                    case 0 -> framebufferUpdate();
                    case 1 -> skipColourMap();
                    case 2 -> { }                                  // bell
                    case 3 -> {                                    // server cut text
                        in.readFully(new byte[3]);
                        int len = in.readInt();
                        if (len < 0 || len > 1 << 20) throw new IOException("bad clipboard length");
                        in.skipNBytes(len);
                    }
                    default -> throw new IOException("unknown VNC message " + type);
                }
            }
        } catch (IOException | RuntimeException e) {
            why = e instanceof java.io.EOFException || e.getMessage() == null ? "the screen connection was closed by the engine" : "the screen connection broke (" + e.getMessage() + ")";
        }
        closeSocket();
        if (!closing && closedReported.compareAndSet(false, true)) onClosed.accept(why);
    }

    private void skipColourMap() throws IOException {
        in.readFully(new byte[3]);
        int n = in.readUnsignedShort();
        in.skipNBytes(n * 6L);
    }

    private void framebufferUpdate() throws IOException {
        in.readUnsignedByte();
        int rects = in.readUnsignedShort();
        boolean fullNext = false;
        for (int r = 0; r < rects; r++) {
            int x = in.readUnsignedShort();
            int y = in.readUnsignedShort();
            int w = in.readUnsignedShort();
            int h = in.readUnsignedShort();
            int enc = in.readInt();
            if (enc == ENC_DESKTOP_SIZE) {
                checkSize(w, h);
                frame = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                fullNext = true;
                continue;
            }
            if (enc != ENC_RAW) throw new IOException("unsupported VNC encoding " + enc);
            BufferedImage f = frame;
            if (x + w > f.getWidth() || y + h > f.getHeight()) throw new IOException("VNC update outside the screen");
            if (w == 0 || h == 0) continue;
            byte[] row = new byte[w * 4];
            int[] px = new int[w];
            for (int yy = 0; yy < h; yy++) {
                in.readFully(row);
                for (int xx = 0, k = 0; xx < w; xx++, k += 4) {
                    px[xx] = (row[k] & 0xff) | (row[k + 1] & 0xff) << 8 | (row[k + 2] & 0xff) << 16;
                }
                f.setRGB(x, y + yy, w, 1, px, 0, w);
            }
        }
        onFrame.run();
        requestUpdate(!fullNext);
    }

    /** The latest screen. Null only before a successful {@link #connect()}. */
    public BufferedImage frame() { return frame; }

    private void closeSocket() {
        try {
            if (sock != null) sock.close();
        } catch (IOException ignored) {
            // closing
        }
    }

    @Override
    public void close() {
        closing = true;
        closeSocket();
    }
}
