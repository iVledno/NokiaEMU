package nokiaemu.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import javax.imageio.ImageIO;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import nokiaemu.audio.VoiceLink;
import nokiaemu.util.Settings;
import nokiaemu.util.VideoFeed;
import nokiaemu.util.Webcam;

/**
 * An answered call with a phone on another PC (or another phone of this PC): the other side's voice is heard
 * and this PC's microphone is sent, live; each side can add its webcam's picture. Nothing of it is a window of
 * its own: the other side's picture is drawn on the phone's own screen, between the phone's title and its soft
 * key labels, with your own picture small in a corner, and the camera and mute switches are in the phone's
 * right-click menu (Call) and on Ctrl+K / Ctrl+M. The call itself is made and ended on the phone.
 * (The name is from when this was a separate window.)
 */
final class CallWindow {
    final VoiceLink voice;
    private final Consumer<byte[]> sendVideo;
    private final Settings settings;
    private final String peer;
    private final Frame owner;
    private final PhoneFrame phone;                  // null in a layout check
    private volatile BufferedImage theirs, mine;
    private volatile String note = "";
    private volatile long noteUntil;
    private final Timer meter;
    private boolean cameraOn, cameraStarting, ended, local;
    private final Object sending = new Object();     // pictures go out only while sendPictures, and none after "camera off"
    private boolean sendPictures;

    CallWindow(Frame owner, String peer, String peerPhone, String number, Consumer<byte[]> sendAudio, Consumer<byte[]> sendVideo, Settings settings) {
        this.owner = owner;
        this.phone = owner instanceof PhoneFrame f ? f : null;
        this.peer = peer;
        this.sendVideo = sendVideo;
        this.settings = settings;
        this.voice = new VoiceLink(sendAudio);
        meter = new Timer(100, e -> {
            if (phone != null && (theirs != null || mine != null || System.currentTimeMillis() < noteUntil + 200)) phone.repaintScreen();
        });
    }

    String peer() { return peer; }
    boolean cameraOn() { return cameraOn; }
    boolean local() { return local; }

    /** A line shown on the phone's screen for a few seconds. */
    private void say(String text) {
        note = text;
        noteUntil = System.currentTimeMillis() + 7000;
        if (phone != null) {
            phone.notice(text);
            phone.repaintScreen();
        }
    }

    /** A call between two phones of this PC: no sound is passed (it would only echo), the camera's picture is. */
    void beginLocal() {
        local = true;
        voice.muteMicrophone(true);
        start("Video: Ctrl+K shows your webcam on the other phone.");
    }

    /** Opens the sound and attaches to the phone. */
    void begin(boolean useMicrophone) {
        voice.start(useMicrophone);
        String p = voice.problem();
        start(p != null ? p : (useMicrophone ? "Microphone live (Ctrl+M mutes). " : "Microphone off. ") + "Ctrl+K: your camera.");
    }

    private void start(String hint) {
        if (phone != null) phone.attachCall(this);
        meter.start();
        say(hint);
    }

    boolean hasMicrophone() { return !local && voice.hasMicrophone(); }

    void toggleMicrophone() {
        if (!hasMicrophone()) return;
        voice.muteMicrophone(!voice.microphoneMuted());
        say(voice.microphoneMuted() ? "Microphone muted." : "Microphone live.");
    }

    void toggleSound() {
        if (local) return;
        voice.muteSound(!voice.soundMuted());
        say(voice.soundMuted() ? peer + " is muted." : "You hear " + peer + " again.");
    }

    void toggleCamera() {
        if (cameraStarting) return;
        if (cameraOn) stopCamera(null);
        else startCamera();
    }

    /** A picture from the other side (any thread); an empty one means their camera went off. */
    void remote(byte[] jpeg) {
        BufferedImage img = null;
        if (jpeg.length > 0) {
            try {
                img = ImageIO.read(new ByteArrayInputStream(jpeg));
            } catch (IOException e) {
                return;
            }
        }
        theirs = img;
        if (phone != null) phone.repaintScreen();
    }

    private void startCamera() {
        cameraStarting = true;
        say("Looking for a webcam...");
        Thread t = new Thread(() -> {
            List<String> cameras;
            try {
                cameras = Webcam.cameras();
            } catch (IOException e) {
                SwingUtilities.invokeLater(() -> cameraFailed(e.getMessage()));
                return;
            }
            SwingUtilities.invokeLater(() -> {
                if (ended) return;
                if (cameras.isEmpty()) {
                    cameraFailed("No webcam was found on this PC.");
                    return;
                }
                String camera = settings.get("camera", "");
                if (!cameras.contains(camera) && phone != null) camera = phone.liveCameraName();      // the one the phone's camera already uses
                if (!cameras.contains(camera)) {
                    camera = cameras.size() == 1 ? cameras.get(0) : (String) JOptionPane.showInputDialog(owner, "Which camera?", "Video call",
                            JOptionPane.QUESTION_MESSAGE, null, cameras.toArray(), cameras.get(0));
                    if (camera == null) {
                        cameraFailed("No camera chosen.");
                        return;
                    }
                    settings.set("camera", camera);
                }
                showCamera(camera, Webcam.ffmpegCommand(camera));
            });
        }, "call-camera-list");
        t.setDaemon(true);
        t.start();
    }

    /** Starts sending this camera's pictures; source is its ffmpeg command (the webcam, or the test picture in a check). */
    void showCamera(String camera, List<String> source) {
        if (ended) return;                           // the call ended while the camera was being chosen
        try {
            synchronized (sending) {
                sendPictures = true;
            }
            VideoFeed.join(this, camera, source, jpeg -> {
                BufferedImage own = null;
                try {
                    own = ImageIO.read(new ByteArrayInputStream(jpeg));
                } catch (IOException ignored) {
                    // no preview of this picture
                }
                synchronized (sending) {
                    if (!sendPictures) return;
                    sendVideo.accept(jpeg);
                    if (own != null) mine = own;
                }
            }, why -> SwingUtilities.invokeLater(() -> stopCamera(why)));
            cameraOn = true;
            cameraStarting = false;
            say(peer + " sees your camera now.");
        } catch (IOException e) {
            cameraFailed(e.getMessage());
        }
    }

    private void cameraFailed(String why) {
        cameraOn = false;
        cameraStarting = false;
        say(why);
    }

    private void stopCamera(String why) {
        if (!cameraOn) return;
        cameraOn = false;
        VideoFeed.leave(this);
        synchronized (sending) {
            sendPictures = false;
            mine = null;
            sendVideo.accept(new byte[0]);
        }
        if (why != null && why.contains("no picture")) settings.set("camera", "");      // the next try asks which camera again
        say(why != null ? why : "Your camera is off.");
    }

    /** The call is over. */
    void end() {
        ended = true;
        cameraOn = false;
        meter.stop();
        VideoFeed.leave(this);
        synchronized (sending) {
            sendPictures = false;
        }
        voice.stop();
        if (phone != null) phone.detachCall(this);
    }

    /**
     * Draws the call's pictures on the phone's screen (sc, in the painter's units): the other side's picture across
     * the width, 4:3, in the middle of the screen so the phone's own title and soft key labels stay readable; yours
     * small in its corner; sound levels and a hint line while there is something to say. Nothing is drawn while no
     * camera is on and there is nothing to say: then the screen is the phone's own call screen.
     */
    void paintInPhone(Graphics2D g0, Rectangle sc) {
        BufferedImage t = theirs, m = mine;
        boolean talk = System.currentTimeMillis() < noteUntil && !note.isBlank();
        if (t == null && m == null && !talk) return;
        Graphics2D g = (Graphics2D) g0.create();
        try {
            g.clip(sc);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = sc.width, h = Math.min(w * 3 / 4, sc.height * 64 / 100);
            w = h * 4 / 3;
            int x = sc.x + (sc.width - w) / 2, y = sc.y + (sc.height - h) / 2;
            float unit = sc.width / 240f;                 // sizes are for a 240-wide screen
            Font f = Theme.SMALL.deriveFont(9.5f * Math.max(1f, Math.min(unit, sc.height / 240f)));
            if (t != null || m != null) {
                g.setColor(Color.BLACK);
                g.fillRect(sc.x, y, sc.width, h);
                if (t != null) g.drawImage(t, x, y, w, h, null);
                else {
                    g.setFont(f);
                    g.setColor(new Color(0xb8c0cc));
                    String s = peer + "'s camera is off";
                    g.drawString(s, sc.x + (sc.width - g.getFontMetrics().stringWidth(s)) / 2, y + h / 2);
                }
                if (m != null) {
                    int mw = w * 28 / 100, mh = mw * 3 / 4, mx = x + w - mw - Math.round(4 * unit), my = y + h - mh - Math.round(4 * unit);
                    g.drawImage(m, mx, my, mw, mh, null);
                    g.setColor(new Color(255, 255, 255, 170));
                    g.drawRect(mx, my, mw, mh);
                }
                if (!local) {
                    bar(g, x + Math.round(4 * unit), y + h - Math.round(13 * unit), unit, voice.microphoneMuted() ? -1 : voice.microphoneLevel());
                    bar(g, x + Math.round(4 * unit), y + h - Math.round(7 * unit), unit, voice.soundMuted() ? -1 : voice.soundLevel());
                }
            }
            if (talk) {
                g.setFont(f);
                java.awt.FontMetrics fm = g.getFontMetrics();
                List<String> lines = lines(note, fm, sc.width - 8, 3);
                int lh = fm.getHeight(), ty = (t != null || m != null) ? y : sc.y + sc.height * 30 / 100;
                g.setColor(new Color(0, 0, 0, 185));
                g.fillRect(sc.x, ty, sc.width, lh * lines.size() + 2);
                g.setColor(Color.WHITE);
                for (int i = 0; i < lines.size(); i++) g.drawString(lines.get(i), sc.x + 4, ty + fm.getAscent() + 1 + i * lh);
            }
        } finally {
            g.dispose();
        }
    }

    /** The text in at most max lines of this width, broken between words; what does not fit ends in dots. */
    static List<String> lines(String text, java.awt.FontMetrics fm, int width, int max) {
        List<String> out = new java.util.ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String more = line.isEmpty() ? word : line + " " + word;
            if (line.isEmpty() || fm.stringWidth(more) <= width) line = more;
            else {
                out.add(line);
                line = word;
            }
        }
        out.add(line);
        if (out.size() > max) {
            String last = out.get(max - 1) + "…";
            out = new java.util.ArrayList<>(out.subList(0, max - 1));
            out.add(last);
        }
        return out;
    }

    private static void bar(Graphics2D g, int x, int y, float unit, int level) {
        int w = Math.round(44 * unit), h = Math.max(2, Math.round(3 * unit));
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRect(x - 1, y - 1, w + 2, h + 2);
        g.setColor(level < 0 ? new Color(0xc0392b) : new Color(0x3a4250));
        g.fillRect(x, y, w, h);
        if (level < 0) return;
        g.setColor(Theme.OK);
        g.fillRect(x, y, w * Math.min(100, level) / 100, h);
    }

    /** Paints a made-up call onto a blank 240x320 "screen" (layout check). */
    void snapshot(Path file) throws IOException {
        BufferedImage img = new BufferedImage(480, 640, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.scale(2, 2);
        g.setColor(new Color(0x1d3b4f));
        g.fillRect(0, 0, 240, 320);
        BufferedImage a = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB), b = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
        Graphics2D ga = a.createGraphics();
        ga.setPaint(new java.awt.GradientPaint(0, 0, new Color(0x6fa8dc), 320, 240, new Color(0x274e13)));
        ga.fillRect(0, 0, 320, 240);
        ga.dispose();
        Graphics2D gb = b.createGraphics();
        gb.setColor(new Color(0xb45f06));
        gb.fillRect(0, 0, 320, 240);
        gb.dispose();
        theirs = a;
        mine = b;
        note = peer + " sees your camera now.";
        noteUntil = System.currentTimeMillis() + 5000;
        paintInPhone(g, new Rectangle(0, 0, 240, 320));
        g.dispose();
        ImageIO.write(img, "png", file.toFile());
    }
}
