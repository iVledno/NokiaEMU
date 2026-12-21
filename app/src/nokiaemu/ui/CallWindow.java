package nokiaemu.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import nokiaemu.audio.VoiceLink;
import nokiaemu.util.Settings;
import nokiaemu.util.VideoFeed;
import nokiaemu.util.Webcam;

/**
 * The window of an answered call with a phone on another PC: the other side's voice is heard and this PC's
 * microphone is sent, live; each side can add its webcam's picture. The call itself is made and ended on the
 * phones; closing this window only mutes the microphone and stops the camera.
 */
final class CallWindow extends JDialog {
    final VoiceLink voice;
    private final Consumer<byte[]> sendVideo;
    private final Settings settings;
    private final String peer;
    private volatile BufferedImage theirs, mine;
    private final JComponent screen;
    private final JButton micButton = Theme.button("Mute microphone", false), soundButton = Theme.button("Mute sound", false),
            camButton = Theme.button("Start my camera", true);
    private final JLabel note = Theme.muted(" ");
    private final Timer meter;
    private boolean cameraOn, ended, local;

    CallWindow(Frame owner, String peer, String peerPhone, String number, Consumer<byte[]> sendAudio, Consumer<byte[]> sendVideo, Settings settings) {
        super(owner, "Lobby call – " + peer, false);
        this.peer = peer;
        this.sendVideo = sendVideo;
        this.settings = settings;
        this.voice = new VoiceLink(sendAudio);

        JPanel page = new JPanel(new BorderLayout(0, 10));
        page.setBorder(Theme.pad(16, 18, 14, 18));
        Theme.opaqueBackground(page);

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(Theme.heading("In a call with " + peer), BorderLayout.NORTH);
        head.add(Theme.muted(peerPhone + (number.isEmpty() ? "" : "  ·  " + number) + "  ·  end the call on the phone"), BorderLayout.SOUTH);
        page.add(head, BorderLayout.NORTH);

        screen = new JComponent() {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setColor(Color.BLACK);
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                BufferedImage t = theirs, m = mine;
                if (t != null) g.drawImage(t, 0, 0, getWidth(), getHeight(), null);
                else {
                    g.setFont(Theme.BODY);
                    g.setColor(Theme.MUTED);
                    String s = CallWindow.this.peer + "'s camera is off";
                    g.drawString(s, (getWidth() - g.getFontMetrics().stringWidth(s)) / 2, getHeight() / 2);
                }
                if (m != null) {
                    int w = getWidth() / 4, h = getHeight() / 4, x = getWidth() - w - 10, y = getHeight() - h - 10;
                    g.drawImage(m, x, y, w, h, null);
                    g.setColor(Theme.LINE);
                    g.drawRect(x, y, w, h);
                }
                bar(g, 10, getHeight() - 30, voice.microphoneMuted() ? -1 : voice.microphoneLevel(), "You");
                bar(g, 10, getHeight() - 16, voice.soundMuted() ? -1 : voice.soundLevel(), CallWindow.this.peer);
                g.dispose();
            }

            private void bar(Graphics2D g, int x, int y, int level, String who) {
                g.setFont(Theme.SMALL.deriveFont(10f));
                g.setColor(new Color(0, 0, 0, 150));
                g.fillRect(x - 3, y - 2, 150, 12);
                g.setColor(Theme.MUTED);
                String name = who.length() > 9 ? who.substring(0, 8) + "…" : who;
                g.drawString(level < 0 ? name + " (muted)" : name, x, y + 8);
                if (level < 0) return;
                g.setColor(Theme.LINE);
                g.fillRect(x + 60, y + 2, 80, 4);
                g.setColor(Theme.OK);
                g.fillRect(x + 60, y + 2, 80 * level / 100, 4);
            }
        };
        screen.setPreferredSize(new Dimension(VideoFeed.WIDTH * 3 / 2, VideoFeed.HEIGHT * 3 / 2));
        page.add(screen, BorderLayout.CENTER);

        JPanel foot = new JPanel(new BorderLayout(0, 8));
        foot.setOpaque(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        buttons.setOpaque(false);
        buttons.add(micButton);
        buttons.add(soundButton);
        buttons.add(camButton);
        foot.add(buttons, BorderLayout.NORTH);
        foot.add(note, BorderLayout.SOUTH);
        page.add(foot, BorderLayout.SOUTH);
        setContentPane(page);

        micButton.addActionListener(e -> {
            voice.muteMicrophone(!voice.microphoneMuted());
            labels();
        });
        soundButton.addActionListener(e -> {
            voice.muteSound(!voice.soundMuted());
            labels();
        });
        camButton.addActionListener(e -> {
            if (cameraOn) stopCamera(null);
            else startCamera();
        });
        meter = new Timer(100, e -> screen.repaint());
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {      // out of sight: nothing of this PC goes out any more
                if (!local) voice.muteMicrophone(true);
                stopCamera(null);
                labels();
            }
        });
        setResizable(false);
        pack();
        if (owner != null) setLocation(owner.getX() + owner.getWidth() + 12, Math.max(0, owner.getY()));
    }

    /** A call between two phones of this PC: no sound is passed (it would only echo), the camera's picture is. */
    void beginLocal() {
        local = true;
        setTitle("Call – " + peer);
        voice.muteMicrophone(true);
        note.setText("Both phones are on this PC: \"Start my camera\" shows your webcam in the other phone's call window.");
        labels();
        soundButton.setEnabled(false);
        meter.start();
        setVisible(true);
    }

    /** Opens the sound and shows the window. */
    void begin(boolean useMicrophone) {
        voice.start(useMicrophone);
        String p = voice.problem();
        note.setText(p != null ? p : useMicrophone ? "Your microphone is live. Use headphones: nothing removes the echo of loudspeakers."
                : "Your microphone is off (Play together – \"Use my microphone\"). You hear the other side.");
        if (p != null) note.setForeground(Theme.WARN);
        labels();
        meter.start();
        setVisible(true);
    }

    private void labels() {
        micButton.setEnabled(voice.hasMicrophone());
        micButton.setText(!voice.hasMicrophone() ? "No microphone" : voice.microphoneMuted() ? "Unmute microphone" : "Mute microphone");
        soundButton.setText(voice.soundMuted() ? "Unmute sound" : "Mute sound");
        camButton.setText(cameraOn ? "Stop my camera" : "Start my camera");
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
        screen.repaint();
    }

    private void startCamera() {
        camButton.setEnabled(false);
        note.setForeground(Theme.MUTED);
        note.setText("Looking for a webcam...");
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
                if (!cameras.contains(camera)) {
                    camera = cameras.size() == 1 ? cameras.get(0) : (String) JOptionPane.showInputDialog(this, "Which camera?", "Video call",
                            JOptionPane.QUESTION_MESSAGE, null, cameras.toArray(), cameras.get(0));
                    if (camera == null) {
                        cameraFailed(" ");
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
        try {
            VideoFeed.join(this, camera, source, jpeg -> {
                sendVideo.accept(jpeg);
                try {
                    mine = ImageIO.read(new ByteArrayInputStream(jpeg));
                } catch (IOException ignored) {
                    // no preview of this picture
                }
            }, why -> SwingUtilities.invokeLater(() -> stopCamera(why)));
            cameraOn = true;
            camButton.setEnabled(true);
            note.setForeground(Theme.MUTED);
            note.setText(peer + " sees your camera now.");
            labels();
        } catch (IOException e) {
            cameraFailed(e.getMessage());
        }
    }

    private void cameraFailed(String why) {
        cameraOn = false;
        camButton.setEnabled(true);
        note.setForeground(Theme.WARN);
        note.setText(why);
        labels();
    }

    private void stopCamera(String why) {
        if (!cameraOn) return;
        cameraOn = false;
        VideoFeed.leave(this);
        mine = null;
        sendVideo.accept(new byte[0]);
        if (why != null) {
            if (why.contains("no picture")) settings.set("camera", "");      // the next try asks which camera again
            note.setForeground(Theme.WARN);
            note.setText(why);
        }
        labels();
        screen.repaint();
    }

    /** The call is over. */
    void end() {
        ended = true;
        meter.stop();
        VideoFeed.leave(this);
        voice.stop();
        dispose();
    }

    /** Paints the window's content into a picture file (layout check). */
    void snapshot(Path file) throws IOException {
        JComponent c = (JComponent) getContentPane();
        BufferedImage img = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        c.paint(g);
        g.dispose();
        ImageIO.write(img, "png", file.toFile());
    }
}
