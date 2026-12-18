package nokiaemu.audio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;

/**
 * The sound of a voice call, played by the PC in place of the network. The engine connects calls but carries no
 * voice (on the real phone the voice never passes the processor we emulate), so this plays the other side:
 * the ringing tone while the phone's own call rings there, and a spoken sentence once the call is connected.
 * It can also record the PC's microphone during the call: what the other side would have heard.
 *
 * The phone's own volume, loudspeaker and mute settings do not reach here.
 */
public final class CallAudio implements AutoCloseable {
    public static final int RATE = 8000;          // telephone quality, as a GSM call
    private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 1, true, false);
    private static final int FRAME = RATE / 50;   // 20 ms
    private static final int MAX_RECORDING = RATE * 2 * 60 * 30;   // half an hour

    /** What is on the line for a call state of the engine. */
    public enum Program { SILENT, RINGBACK, TALK }

    /** "alerting +40..." (ringing on the other side) and "active +40..." are the states with sound. */
    public static Program programFor(String state) {
        if (state == null) return Program.SILENT;
        if (state.startsWith("alerting")) return Program.RINGBACK;
        if (state.startsWith("active")) return Program.TALK;
        return Program.SILENT;
    }

    /** The European ringing tone: 425 Hz, one second on, four seconds off. One period, as samples. */
    public static short[] ringback() {
        short[] s = new short[RATE * 5];
        for (int i = 0; i < RATE; i++) {
            double fade = Math.min(1, Math.min(i, RATE - 1 - i) / 80.0);    // no click at the edges
            s[i] = (short) Math.round(Math.sin(2 * Math.PI * 425 * i / RATE) * 9000 * fade);
        }
        return s;
    }

    private final Path recordings;
    private final Consumer<String> notice;
    private final ExecutorService speech = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "call-speech");
        t.setDaemon(true);
        return t;
    });
    private final ConcurrentLinkedQueue<short[]> clips = new ConcurrentLinkedQueue<>();
    private final short[] ring = ringback();
    private volatile Program program = Program.SILENT;
    private volatile boolean enabled = true, microphone;
    private volatile String greeting = "";
    private volatile boolean closed;
    private Thread player, recorder;
    private boolean lineFailed, micFailed;

    /**
     * @param recordings where microphone recordings go (created when the first one is written)
     * @param notice     gets a sentence for the user when something could not be done (any thread)
     */
    public CallAudio(Path recordings, Consumer<String> notice) {
        this.recordings = recordings;
        this.notice = notice;
    }

    public void setEnabled(boolean on) {
        enabled = on;
        if (!on) update("idle");
    }

    public void setMicrophone(boolean on) { microphone = on; }

    /** What the other side says when the call connects; blank for nothing. */
    public void setGreeting(String text) { greeting = text == null ? "" : text.strip(); }

    public boolean inCall() { return program == Program.TALK; }

    /** The engine's call state, as often as it is read. */
    public synchronized void update(String state) {
        Program next = enabled && !closed ? programFor(state) : Program.SILENT;
        Program before = program;
        if (next == before) return;
        program = next;
        if (before == Program.TALK) clips.clear();
        if (next != Program.SILENT && (player == null || !player.isAlive())) {
            player = new Thread(this::play, "call-audio");
            player.setDaemon(true);
            player.start();
        }
        if (next == Program.TALK) {
            if (!greeting.isEmpty()) say(greeting);
            if (microphone && (recorder == null || !recorder.isAlive())) {
                recorder = new Thread(this::record, "call-microphone");
                recorder.setDaemon(true);
                recorder.start();
            }
        }
    }

    /** The other side says this now. Ignored outside a connected call. */
    public void say(String text) {
        if (text == null || text.isBlank() || program != Program.TALK) return;
        speech.execute(() -> {
            try {
                short[] clip = Speech.synthesize(text.strip());
                if (program == Program.TALK) clips.add(clip);
            } catch (IOException e) {
                notice.accept("The other side's voice could not be made: " + e.getMessage());
            }
        });
    }

    private void play() {
        SourceDataLine line;
        try {
            line = AudioSystem.getSourceDataLine(FORMAT);
            line.open(FORMAT, FRAME * 2 * 8);
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            if (!lineFailed) notice.accept("Call sound cannot be played: this PC has no sound output for it.");
            lineFailed = true;
            return;
        }
        line.start();
        byte[] out = new byte[FRAME * 2];
        short[] clip = null;
        int at = 0, ringAt = 0;
        Program last = Program.SILENT;
        try {
            while (true) {
                Program p = program;
                if (p == Program.SILENT) break;
                if (p != last) {
                    clip = null;
                    ringAt = 0;
                    last = p;
                }
                for (int i = 0; i < FRAME; i++) {
                    short v = 0;
                    if (p == Program.RINGBACK) {
                        v = ring[ringAt];
                        ringAt = (ringAt + 1) % ring.length;
                    } else {
                        if (clip == null) {
                            clip = clips.poll();
                            at = 0;
                        }
                        if (clip != null) {
                            v = clip[at++];
                            if (at >= clip.length) clip = null;
                        }
                    }
                    out[2 * i] = (byte) v;
                    out[2 * i + 1] = (byte) (v >> 8);
                }
                line.write(out, 0, out.length);
            }
        } finally {
            line.stop();
            line.close();
        }
    }

    private void record() {
        TargetDataLine line;
        try {
            line = AudioSystem.getTargetDataLine(FORMAT);
            line.open(FORMAT);
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            if (!micFailed) notice.accept("The microphone cannot be recorded: Windows gave no microphone to this app.");
            micFailed = true;
            return;
        }
        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        byte[] buf = new byte[FRAME * 2];
        line.start();
        try {
            while (program == Program.TALK && microphone && pcm.size() < MAX_RECORDING) {
                int n = line.read(buf, 0, buf.length);
                if (n <= 0) break;
                pcm.write(buf, 0, n);
            }
        } finally {
            line.stop();
            line.close();
        }
        if (pcm.size() < RATE) return;             // under half a second: nothing worth keeping
        try {
            Files.createDirectories(recordings);
            Path file = recordings.resolve("call-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".wav");
            Files.write(file, Wav.encode(pcm.toByteArray(), RATE));
            notice.accept("What you said in the call was saved as " + file.getFileName() + ".");
        } catch (IOException e) {
            notice.accept("The call's recording could not be saved: " + e.getMessage());
        }
    }

    @Override
    public void close() {
        closed = true;
        update("idle");
        speech.shutdownNow();
    }
}
