package nokiaemu.util;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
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
    private volatile boolean stopped;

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
        stopped = false;
        Process p;
        try {
            p = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException e) {
            throw new IOException("ffmpeg was not found on this PC. Install it (winget install Gyan.FFmpeg) and start the emulator again.");
        }
        process = p;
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
            if (stopped) ended.accept(null);
            else ended.accept(count[0] == 0 ? "The camera gave no picture. Is another program (or a phone's live camera) using it?" : "The camera stopped.");
        }, "call-camera");
        t.setDaemon(true);
        t.start();
    }

    public synchronized boolean running() { return process != null && process.isAlive(); }

    /** Stops the pictures (the webcam's light goes out). Safe when nothing runs. */
    public synchronized void stop() {
        stopped = true;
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
