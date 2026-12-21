package nokiaemu.audio;

import java.util.function.Consumer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;

/**
 * The live sound of a call with a phone on another PC: this PC's microphone goes out in pieces of 20 ms and
 * the other side's pieces are played as they come. Sound is 16 kHz, one channel, packed to one byte a sample
 * (mu-law, as telephone lines do), 16 kB a second each way. Nothing removes echo: with loudspeakers the
 * other side hears itself, so headphones are the thing to use.
 */
public final class VoiceLink {
    public static final int RATE = 16000, FRAME = 320;
    private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 1, true, false);

    private final Consumer<byte[]> send;
    private volatile boolean running, micMuted, soundMuted;
    private volatile int micLevel, soundLevel;      // 0..100, of the last piece
    private volatile String problem;
    private TargetDataLine mic;
    private SourceDataLine speaker;
    private Thread capture;

    /** send gets every packed piece of microphone sound, on the capture thread. */
    public VoiceLink(Consumer<byte[]> send) { this.send = send; }

    /** One byte for a 16-bit sample (G.711 mu-law). */
    public static byte pack(short sample) {
        int s = sample, sign = 0;
        if (s < 0) {
            s = -s - 1;
            sign = 0x80;
        }
        if (s > 32635) s = 32635;
        s += 0x84;
        int exp = 7;
        for (int mask = 0x4000; (s & mask) == 0 && exp > 0; mask >>= 1) exp--;
        return (byte) ~(sign | exp << 4 | (s >> (exp + 3)) & 0x0f);
    }

    public static short unpack(byte packed) {
        int u = ~packed & 0xff, exp = (u >> 4) & 7;
        int s = (((u & 0x0f) << 3) + 0x84 << exp) - 0x84;
        return (short) ((u & 0x80) != 0 ? -s - 1 : s);
    }

    /** Little-endian 16-bit sound to packed. */
    public static byte[] pack(byte[] pcm, int length) {
        byte[] out = new byte[length / 2];
        for (int i = 0; i < out.length; i++) out[i] = pack((short) (pcm[2 * i] & 0xff | pcm[2 * i + 1] << 8));
        return out;
    }

    public static byte[] unpack(byte[] packed) {
        byte[] out = new byte[packed.length * 2];
        for (int i = 0; i < packed.length; i++) {
            short s = unpack(packed[i]);
            out[2 * i] = (byte) s;
            out[2 * i + 1] = (byte) (s >> 8);
        }
        return out;
    }

    /** How loud a piece of 16-bit sound is, 0..100 (of its loudest sample). */
    public static int level(byte[] pcm, int length) {
        int peak = 0;
        for (int i = 0; i + 1 < length; i += 2) peak = Math.max(peak, Math.abs((short) (pcm[i] & 0xff | pcm[i + 1] << 8)));
        return Math.min(100, peak * 100 / 20000);
    }

    /** Opens the loudspeaker and, when wanted, the microphone. What could not be opened is in {@link #problem}. */
    public synchronized void start(boolean useMicrophone) {
        if (running) return;
        running = true;
        problem = null;
        try {
            speaker = AudioSystem.getSourceDataLine(FORMAT);
            speaker.open(FORMAT, RATE * 2 / 4);          // a quarter of a second at most waits to be played
            speaker.start();
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            speaker = null;
            problem = "This PC's sound output could not be opened; you will not hear the call.";
        }
        if (!useMicrophone) {
            micMuted = true;
            return;
        }
        try {
            TargetDataLine line = AudioSystem.getTargetDataLine(FORMAT);
            line.open(FORMAT, FRAME * 2 * 8);
            line.start();
            mic = line;
            capture = new Thread(() -> {
                byte[] buf = new byte[FRAME * 2];
                while (running) {
                    int n = 0;
                    while (n < buf.length && running) {
                        int got = line.read(buf, n, buf.length - n);
                        if (got <= 0) return;
                        n += got;
                    }
                    if (!running) return;
                    if (micMuted) {
                        micLevel = 0;
                        continue;
                    }
                    micLevel = level(buf, n);
                    send.accept(pack(buf, n));
                }
            }, "call-microphone");
            capture.setDaemon(true);
            capture.start();
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            mic = null;
            problem = "No microphone could be opened; the other side will not hear you.";
        }
    }

    /** A packed piece from the other side. Dropped when too much is already waiting, so the sound never falls behind. */
    public void play(byte[] packed) {
        SourceDataLine line = speaker;
        if (!running || line == null) return;
        byte[] pcm = unpack(packed);
        soundLevel = level(pcm, pcm.length);
        if (soundMuted || line.available() < pcm.length) return;
        line.write(pcm, 0, pcm.length);
    }

    public synchronized void stop() {
        running = false;
        if (mic != null) {
            mic.stop();
            mic.close();
            mic = null;
        }
        if (speaker != null) {
            speaker.stop();
            speaker.close();
            speaker = null;
        }
        micLevel = soundLevel = 0;
    }

    public boolean hasMicrophone() { return mic != null; }
    public void muteMicrophone(boolean muted) { micMuted = muted; }
    public boolean microphoneMuted() { return micMuted; }
    public void muteSound(boolean muted) { soundMuted = muted; }
    public boolean soundMuted() { return soundMuted; }
    public int microphoneLevel() { return micLevel; }
    public int soundLevel() { return soundLevel; }
    public String problem() { return problem; }
}
