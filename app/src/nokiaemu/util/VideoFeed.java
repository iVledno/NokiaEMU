package nokiaemu.util;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * The picture of a video call: ffmpeg reads the webcam and hands over raw pictures, which are packed as JPEG
 * here, ten a second at 320x240 (about 100 kB a second). The other side shows them as they come.
 */
public final class VideoFeed {
    public static final int WIDTH = 320, HEIGHT = 240, FPS = 10;

    private Process process;
    private AtomicBoolean stopped = new AtomicBoolean();      // of the run that is going: a new run gets a new one

    /** ffmpeg's command line for this webcam: cropped to 4:3, raw BGR to standard output, nothing kept waiting. */
    public static List<String> cameraCommand(String camera) {
        if (camera == null || camera.isBlank() || camera.indexOf('"') >= 0) throw new IllegalArgumentException("no camera chosen");
        return List.of("ffmpeg", "-hide_banner", "-loglevel", "error", "-fflags", "nobuffer", "-flags", "low_delay",
                "-f", "dshow", "-rtbufsize", "16M", "-i", "video=" + camera,
                "-vf", "fps=" + FPS + ",scale=" + WIDTH + ":" + HEIGHT + ":force_original_aspect_ratio=increase,crop=" + WIDTH + ":" + HEIGHT,
                "-pix_fmt", "bgr24", "-f", "rawvideo", "-");
    }

    /** The same from ffmpeg's moving test picture instead of a webcam (for checks: no camera is switched on). */
    public static List<String> testCommand() {
        return List.of("ffmpeg", "-hide_banner", "-loglevel", "error", "-re", "-f", "lavfi", "-i",
                "testsrc2=size=" + WIDTH + "x" + HEIGHT + ":rate=" + FPS, "-pix_fmt", "bgr24", "-f", "rawvideo", "-");
    }

    /** One raw BGR picture as a JPEG. */
    public static byte[] jpeg(byte[] bgr) throws IOException {
        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_3BYTE_BGR);
        System.arraycopy(bgr, 0, ((DataBufferByte) img.getRaster().getDataBuffer()).getData(), 0, WIDTH * HEIGHT * 3);
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream(16384);
        try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(out)) {
            ImageWriteParam p = w.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(0.6f);
            w.setOutput(ios);
            w.write(null, new IIOImage(img, null, null), p);
        } finally {
            w.dispose();
        }
        return out.toByteArray();
    }

    /** Reads raw pictures until the stream ends, handing each on as a JPEG. */
    public static void pump(InputStream raw, Consumer<byte[]> picture) throws IOException {
        DataInputStream in = new DataInputStream(raw);
        byte[] frame = new byte[WIDTH * HEIGHT * 3];
        try {
            while (true) {
                in.readFully(frame);
                picture.accept(jpeg(frame));
            }
        } catch (EOFException e) {
            // the source ended
        }
    }

    /** Starts the pictures flowing. ended gets null when {@link #stop} ended it, otherwise why it stopped. */
    public synchronized void start(List<String> command, Consumer<byte[]> picture, Consumer<String> ended) throws IOException {
        stop();
        AtomicBoolean mine = new AtomicBoolean();
        stopped = mine;
        Process p;
        try {
            p = new ProcessBuilder(command).start();
        } catch (IOException e) {
            throw new IOException("ffmpeg was not found on this PC. Install it (winget install Gyan.FFmpeg) and start the emulator again.");
        }
        process = p;
        String[] said = {""};                                 // the first thing ffmpeg complains of: why a camera would not open
        Thread err = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
                for (String line; (line = r.readLine()) != null; ) if (!line.isBlank() && said[0].isEmpty()) said[0] = line.trim();
            } catch (IOException ignored) {
                // nothing more to read
            }
        }, "call-camera-errors");
        err.setDaemon(true);
        err.start();
        Thread t = new Thread(() -> {
            int[] count = {0};
            try {
                pump(p.getInputStream(), jpeg -> {
                    count[0]++;
                    picture.accept(jpeg);
                });
            } catch (IOException | RuntimeException e) {
                // ended below
            }
            p.destroy();
            try {
                err.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (mine.get()) ended.accept(null);
            else ended.accept(why(count[0], said[0]));
        }, "call-camera");
        t.setDaemon(true);
        t.start();
    }

    /** What to tell the user when the pictures ended by themselves. */
    static String why(int pictures, String ffmpegSaid) {
        if (pictures > 0) return "The camera stopped.";
        String s = ffmpegSaid == null ? "" : ffmpegSaid.replaceAll("^\\[[^\\]]*\\]\\s*", "");
        if (s.length() > 110) s = s.substring(0, 109) + "…";
        return "The camera gave no picture. Is another program (or a phone's live camera) using it?" + (s.isEmpty() ? "" : " ffmpeg: " + s);
    }

    /** A raw 640x480 picture of the hub (four bytes a pixel) as a 320x240 one (three a pixel): 2x2 pixels averaged. */
    static byte[] half(byte[] frame) {
        byte[] out = new byte[WIDTH * HEIGHT * 3];
        int w = Webcam.WIDTH * 4;
        for (int y = 0, o = 0; y < HEIGHT; y++) {
            int a = 2 * y * w, b = a + w;
            for (int x = 0; x < WIDTH; x++, a += 8, b += 8) {
                for (int c = 0; c < 3; c++) {
                    out[o++] = (byte) (((frame[a + c] & 255) + (frame[a + 4 + c] & 255) + (frame[b + c] & 255) + (frame[b + 4 + c] & 255) + 2) >> 2);
                }
            }
        }
        return out;
    }

    /**
     * Gives who this camera's pictures as JPEGs, ten a second. The camera is the app's shared one (CameraHub):
     * a phone's live camera and other call windows can have it at the same time. source starts it when nobody
     * had it yet.
     */
    public static void join(Object who, String camera, List<String> source, Consumer<byte[]> picture, Consumer<String> ended) throws IOException {
        long[] last = {0};
        CameraHub.join(camera, source, who, frame -> {
            long now = System.nanoTime();
            if (now - last[0] < 1_000_000_000L / FPS * 9 / 10) return;
            last[0] = now;
            try {
                picture.accept(jpeg(half(frame)));
            } catch (IOException e) {
                // this picture is skipped
            }
        }, ended);
    }

    /** who wants no more pictures; the camera goes off with its last taker. Safe when who never joined. */
    public static void leave(Object who) { CameraHub.leave(who); }

    public synchronized boolean running() { return process != null && process.isAlive(); }

    /** Stops the pictures (the webcam's light goes out). Safe when nothing runs. */
    public synchronized void stop() {
        stopped.set(true);
        if (process == null) return;
        process.destroy();
        try {
            if (!process.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
        process = null;
    }
}
