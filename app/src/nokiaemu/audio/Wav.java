package nokiaemu.audio;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

/** 16-bit mono WAV files: written from samples, read to samples at a wanted rate. */
public final class Wav {
    private Wav() {}

    /** A WAV file of 16-bit little-endian mono samples. */
    public static byte[] encode(byte[] pcm, int rate) {
        int n = pcm.length & ~1;
        ByteBuffer b = ByteBuffer.allocate(44 + n).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[] {'R', 'I', 'F', 'F'}).putInt(36 + n).put(new byte[] {'W', 'A', 'V', 'E'});
        b.put(new byte[] {'f', 'm', 't', ' '}).putInt(16).putShort((short) 1).putShort((short) 1);
        b.putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
        b.put(new byte[] {'d', 'a', 't', 'a'}).putInt(n).put(pcm, 0, n);
        return b.array();
    }

    /** The samples of a WAV file as 16-bit mono at {@code rate}. */
    public static short[] decode(byte[] file, int rate) throws IOException {
        AudioFormat want = new AudioFormat(rate, 16, 1, true, false);
        try (AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(file))) {
            AudioFormat have = in.getFormat();
            boolean same = have.getEncoding() == AudioFormat.Encoding.PCM_SIGNED && have.getSampleSizeInBits() == 16
                    && have.getChannels() == 1 && !have.isBigEndian() && Math.round(have.getSampleRate()) == rate;
            byte[] pcm;
            if (same) {
                pcm = in.readAllBytes();
            } else {
                if (!AudioSystem.isConversionSupported(want, have)) throw new IOException("a sound format this app cannot play");
                try (AudioInputStream converted = AudioSystem.getAudioInputStream(want, in)) {
                    pcm = converted.readAllBytes();
                }
            }
            short[] s = new short[pcm.length / 2];
            ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s);
            return s;
        } catch (UnsupportedAudioFileException e) {
            throw new IOException("not a sound file this app can read");
        }
    }
}
