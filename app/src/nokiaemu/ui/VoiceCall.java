package nokiaemu.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.Timer;

import nokiaemu.audio.VoiceLink;

/**
 * The live voice of an answered call with a phone on another PC: the other side is heard and this PC's
 * microphone is sent. The call itself is made, shown and ended by the phone. The mute switches are in the
 * phone's right-click menu (Call: sound) and on Ctrl+M; a hint of a few seconds on the phone's screen says
 * whether the microphone is live.
 */
final class VoiceCall {
    final VoiceLink voice;
    private final String peer;
    private final PhoneFrame phone;                  // null in a test
    private volatile String note = "";
    private volatile long noteUntil;
    private final Timer fade;                        // takes the hint off the screen again

    VoiceCall(PhoneFrame phone, String peer, Consumer<byte[]> sendAudio) {
        this.phone = phone;
        this.peer = peer;
        this.voice = new VoiceLink(sendAudio);
        fade = new Timer(7100, e -> { if (phone != null) phone.repaintScreen(); });
        fade.setRepeats(false);
    }

    String peer() { return peer; }

    /** A line shown on the phone's screen for a few seconds. */
    void say(String text) {
        note = text;
        noteUntil = System.currentTimeMillis() + 7000;
        fade.restart();
        if (phone != null) {
            phone.notice(text);
            phone.repaintScreen();
        }
    }

    /** Opens the sound and attaches to the phone. */
    void begin(boolean useMicrophone) {
        voice.start(useMicrophone);
        if (phone != null) phone.attachCall(this);
        String p = voice.problem();
        say(p != null ? p : useMicrophone ? "Microphone live (Ctrl+M mutes)." : "Microphone off.");
    }

    void toggleMicrophone() {
        if (!voice.hasMicrophone()) return;
        voice.muteMicrophone(!voice.microphoneMuted());
        say(voice.microphoneMuted() ? "Microphone muted." : "Microphone live.");
    }

    void toggleSound() {
        voice.muteSound(!voice.soundMuted());
        say(voice.soundMuted() ? peer + " is muted." : "You hear " + peer + " again.");
    }

    /** The call is over. */
    void end() {
        fade.stop();
        voice.stop();
        if (phone != null) phone.detachCall(this);
    }

    /** Draws the hint on the phone's screen (sc, in the painter's units) while there is one, otherwise nothing. */
    void paintHint(Graphics2D g0, Rectangle sc) {
        if (System.currentTimeMillis() >= noteUntil || note.isBlank()) return;
        Graphics2D g = (Graphics2D) g0.create();
        try {
            g.clip(sc);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Font f = Theme.SMALL.deriveFont(9.5f * Math.max(1f, Math.min(sc.width / 240f, sc.height / 240f)));      // for a 240-wide screen
            g.setFont(f);
            FontMetrics fm = g.getFontMetrics();
            List<String> lines = lines(note, fm, sc.width - 8, 3);
            int lh = fm.getHeight(), y = sc.y + sc.height * 30 / 100;
            g.setColor(new Color(0, 0, 0, 185));
            g.fillRect(sc.x, y, sc.width, lh * lines.size() + 2);
            g.setColor(Color.WHITE);
            for (int i = 0; i < lines.size(); i++) g.drawString(lines.get(i), sc.x + 4, y + fm.getAscent() + 1 + i * lh);
        } finally {
            g.dispose();
        }
    }

    /** The text in at most max lines of this width, broken between words; what does not fit ends in dots. */
    static List<String> lines(String text, FontMetrics fm, int width, int max) {
        List<String> out = new ArrayList<>();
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
            out = new ArrayList<>(out.subList(0, max - 1));
            out.add(last);
        }
        return out;
    }
}
