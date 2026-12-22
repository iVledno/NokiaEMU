package nokiaemu.util;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * One webcam for everything in the app that wants its picture. Windows gives a webcam to one program at a
 * time, so two phones' live cameras, each starting its own ffmpeg, shut one another out. Here
 * ffmpeg runs once per camera (640x480, raw, see Webcam.ffmpegCommand) and every taker gets the pictures:
 * each on its own thread and always the newest one, so a slow taker holds nobody up. The camera goes off
 * with its last taker.
 */
public final class CameraHub {
    private CameraHub() { }

    /** Bytes of one raw picture (four a pixel). */
    public static final int FRAME = Webcam.WIDTH * Webcam.HEIGHT * 4;

    private static final class Taker {
        final Consumer<byte[]> picture;
        final Consumer<String> ended;
        byte[] newest;
        boolean gone;

        Taker(Consumer<byte[]> picture, Consumer<String> ended) {
            this.picture = picture;
            this.ended = ended;
        }

        synchronized void offer(byte[] frame) {
            newest = frame;
            notifyAll();
        }

        synchronized void leave() {
            gone = true;
            notifyAll();
        }

        void run() {
            while (true) {
                byte[] f;
                synchronized (this) {
                    while (newest == null && !gone) {
                        try {
                            wait();
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    if (gone) return;
                    f = newest;
                    newest = null;
                }
                try {
                    picture.accept(f);
                } catch (RuntimeException e) {
                    // this taker's trouble: the next picture is tried again
                }
            }
        }
    }

    private static final class Hub {
        Process process;
        final Map<Object, Taker> takers = new LinkedHashMap<>();
        boolean stopped;
    }

    private static final Map<String, Hub> HUBS = new HashMap<>();

    /**
     * who gets this camera's pictures from now on (raw, FRAME bytes each; not to be changed). source is the
     * ffmpeg command that is started when nobody had the camera yet. ended gets the reason when the pictures
     * stop by themselves; it is not called after {@link #leave}.
     */
    public static void join(String camera, List<String> source, Object who, Consumer<byte[]> picture, Consumer<String> ended) throws IOException {
        Taker t = new Taker(picture, ended);
        synchronized (HUBS) {
            leaveLocked(who);
            Hub h = HUBS.get(camera);
            if (h == null) {
                h = new Hub();
                try {
                    h.process = new ProcessBuilder(source).start();
                } catch (IOException e) {
                    throw new IOException("ffmpeg was not found on this PC. Install it (winget install Gyan.FFmpeg) and start the emulator again.");
                }
                HUBS.put(camera, h);
                pump(camera, h);
            }
            h.takers.put(who, t);
        }
        Thread th = new Thread(t::run, "camera-taker");
        th.setDaemon(true);
        th.start();
    }

    private static void pump(String camera, Hub h) {
        Process p = h.process;
        String[] said = {""};
        Thread err = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
                for (String line; (line = r.readLine()) != null; ) if (!line.isBlank() && said[0].isEmpty()) said[0] = line.trim();
            } catch (IOException ignored) {
                // nothing more to read
            }
        }, "camera-errors");
        err.setDaemon(true);
        err.start();
        Thread t = new Thread(() -> {
            int count = 0;
            try {
                DataInputStream in = new DataInputStream(p.getInputStream());
                while (true) {
                    byte[] frame = new byte[FRAME];
                    in.readFully(frame);
                    count++;
                    List<Taker> to;
                    synchronized (HUBS) {
                        to = new ArrayList<>(h.takers.values());
                    }
                    for (Taker k : to) k.offer(frame);
                }
            } catch (IOException e) {
                // the camera ended
            }
            p.destroy();
            try {
                err.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            List<Taker> to;
            synchronized (HUBS) {
                if (h.stopped) return;
                if (HUBS.get(camera) == h) HUBS.remove(camera);
                to = new ArrayList<>(h.takers.values());
                h.takers.clear();
            }
            String why = why(count, said[0]);
            for (Taker k : to) {
                k.leave();
                k.ended.accept(why);
            }
        }, "camera-hub");
        t.setDaemon(true);
        t.start();
    }

    /** What to tell the user when the pictures ended by themselves. */
    static String why(int pictures, String ffmpegSaid) {
        if (pictures > 0) return "The camera stopped.";
        String s = ffmpegSaid == null ? "" : ffmpegSaid.replaceAll("^\\[[^\\]]*\\]\\s*", "");
        if (s.length() > 110) s = s.substring(0, 109) + "…";
        return "The camera gave no picture. Is another program using it?" + (s.isEmpty() ? "" : " ffmpeg: " + s);
    }

    /** who wants no more pictures. Safe when who never joined. */
    public static void leave(Object who) {
        synchronized (HUBS) {
            leaveLocked(who);
        }
    }

    private static void leaveLocked(Object who) {
        for (var it = HUBS.entrySet().iterator(); it.hasNext(); ) {
            Hub h = it.next().getValue();
            Taker t = h.takers.remove(who);
            if (t == null) continue;
            t.leave();
            if (h.takers.isEmpty()) {
                h.stopped = true;
                h.process.destroy();
                try {                                   // the next ffmpeg can only open the camera once this one let go
                    if (!h.process.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) h.process.destroyForcibly();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    h.process.destroyForcibly();
                }
                it.remove();
            }
        }
    }

    /** True while who is getting pictures. */
    public static boolean has(Object who) {
        synchronized (HUBS) {
            for (Hub h : HUBS.values()) if (h.takers.containsKey(who)) return true;
            return false;
        }
    }

    /** How many take this camera's pictures. */
    public static int takers(String camera) {
        synchronized (HUBS) {
            Hub h = HUBS.get(camera);
            return h == null ? 0 : h.takers.size();
        }
    }
}
