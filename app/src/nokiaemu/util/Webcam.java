package nokiaemu.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The PC's webcam as the phone's camera. Java cannot read a camera itself, so ffmpeg (which must be installed
 * and on the PATH) takes the pictures and hands them, through a pipe, to engine/camlive.py inside WSL, which
 * puts them into the running phone's memory where its camera looks (see that file).
 */
public final class Webcam {
    /** The picture handed over: enough for the viewfinder and a fair photo, small enough to move ten times a second. */
    public static final int WIDTH = 640, HEIGHT = 480;

    private static final Pattern DEVICE = Pattern.compile("\"([^\"]+)\"\\s+\\((video|audio)\\)");

    private Process[] chain;
    private volatile boolean stopped;

    /** The names in ffmpeg's device list ("... "USB2.0 HD UVC WebCam" (video)") of this kind, "video" or "audio". */
    public static List<String> parseDevices(String ffmpegOutput, String kind) {
        List<String> out = new ArrayList<>();
        Matcher m = DEVICE.matcher(ffmpegOutput == null ? "" : ffmpegOutput);
        while (m.find()) if (m.group(2).equals(kind) && !out.contains(m.group(1))) out.add(m.group(1));
        return out;
    }

    /** The cameras ffmpeg sees. Throws with a message for the user when ffmpeg is not there. */
    public static List<String> cameras() throws IOException {
        Process p;
        try {
            p = new ProcessBuilder("ffmpeg", "-hide_banner", "-list_devices", "true", "-f", "dshow", "-i", "dummy")
                    .redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new IOException("ffmpeg was not found on this PC. Install it (winget install Gyan.FFmpeg) and start the emulator again.");
        }
        p.getOutputStream().close();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            p.waitFor(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        p.destroyForcibly();
        return parseDevices(out, "video");
    }

    /** ffmpeg's command line: this camera's picture, cropped to 4:3, fifteen times a second (what the phone's
     * camera can take), raw to standard output. Nothing is kept waiting: a small capture buffer and no buffering,
     * so a picture that cannot go on at once is dropped and the phone always shows what the camera sees now.
     */
    public static List<String> ffmpegCommand(String camera) {
        if (camera == null || camera.isBlank() || camera.indexOf('"') >= 0) throw new IllegalArgumentException("no camera chosen");
        return List.of("ffmpeg", "-hide_banner", "-loglevel", "error", "-fflags", "nobuffer", "-flags", "low_delay",
                "-f", "dshow", "-rtbufsize", "16M", "-i", "video=" + camera,
                "-vf", "fps=15,scale=" + WIDTH + ":" + HEIGHT + ":force_original_aspect_ratio=increase,crop=" + WIDTH + ":" + HEIGHT,
                "-pix_fmt", "bgr0", "-f", "rawvideo", "-");
    }

    /** The same picture from ffmpeg's moving test pattern instead of a webcam (for checks: no camera is switched on). */
    public static List<String> testCommand() {
        return List.of("ffmpeg", "-hide_banner", "-loglevel", "error", "-re", "-f", "lavfi", "-i",
                "testsrc2=size=" + WIDTH + "x" + HEIGHT + ":rate=15", "-pix_fmt", "bgr0", "-f", "rawvideo", "-");
    }

    /**
     * Starts the picture flowing: this camera's pictures (CameraHub: source is started only when nobody has the
     * camera yet, so several phones and a call share one webcam) into sink (camlive.py in WSL). What the sink
     * says goes to says, a line at a time, and "ended" follows when the flow stops by itself.
     */
    public synchronized void start(String camera, List<String> source, List<String> sink, Consumer<String> says) throws IOException {
        stop();
        stopped = false;
        Process p;
        try {
            p = new ProcessBuilder(sink).redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new IOException("The webcam could not be started (" + e.getMessage() + ").");
        }
        Process[] mine = {p};
        chain = mine;
        java.io.OutputStream to = p.getOutputStream();
        try {
            CameraHub.join(camera, source, this, frame -> {
                try {
                    to.write(frame);
                    to.flush();
                } catch (IOException e) {
                    CameraHub.leave(this);              // the sink is gone: its reader below says so
                }
            }, why -> {
                p.destroy();                            // the camera stopped: the reader below reports "ended"
            });
        } catch (IOException e) {
            p.destroy();
            chain = null;
            throw e;
        }
        Thread t = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.replace("\u0000", "").strip();
                    if (line.startsWith("camlive: ")) says.accept(line.substring(9));
                }
            } catch (IOException ignored) {
                // the flow ended
            }
            p.destroy();
            if (chain == mine) CameraHub.leave(this);
            if (!stopped && chain == mine) says.accept("ended");
        }, "webcam");
        t.setDaemon(true);
        t.start();
    }

    public synchronized boolean running() {
        return chain != null && chain[0].isAlive() && CameraHub.has(this);
    }

    /** Stops the flow (the webcam's light goes out). Safe when nothing runs. */
    public synchronized void stop() {
        stopped = true;
        CameraHub.leave(this);
        if (chain == null) return;
        for (Process p : chain) p.destroy();
        for (Process p : chain) {
            try {
                if (!p.waitFor(2, TimeUnit.SECONDS)) p.destroyForcibly();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                p.destroyForcibly();
            }
        }
        chain = null;
    }
}
