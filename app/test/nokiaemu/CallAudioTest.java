package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import nokiaemu.audio.CallAudio;
import nokiaemu.audio.Wav;

final class CallAudioTest {
    static void testWhatIsOnTheLine() {
        eq(CallAudio.Program.SILENT, CallAudio.programFor("idle"));
        eq(CallAudio.Program.SILENT, CallAudio.programFor(null));
        eq(CallAudio.Program.SILENT, CallAudio.programFor("dialing +40722123456"));
        eq(CallAudio.Program.RINGBACK, CallAudio.programFor("alerting +40722123456"));
        eq(CallAudio.Program.TALK, CallAudio.programFor("active +40722123456"));
        eq(CallAudio.Program.SILENT, CallAudio.programFor("incoming +40722123456"));
        eq(CallAudio.Program.SILENT, CallAudio.programFor("held +40722123456"));
        eq(CallAudio.Program.SILENT, CallAudio.programFor("ending +40722123456"));
    }

    static void testRingingTone() {
        short[] s = CallAudio.ringback();
        eq(5 * CallAudio.RATE, s.length);
        int crossings = 0, peak = 0;
        for (int i = 1; i < CallAudio.RATE; i++) {
            if ((s[i - 1] < 0) != (s[i] < 0)) crossings++;
            peak = Math.max(peak, Math.abs(s[i]));
        }
        check(Math.abs(crossings - 850) <= 2, "425 Hz for a second: " + crossings + " zero crossings");
        check(peak > 8000 && peak <= 9000, "level " + peak);
        eq((short) 0, s[0]);
        for (int i = CallAudio.RATE; i < s.length; i++) check(s[i] == 0, "silence after the first second");
    }

    static void testWavRoundTrip() throws Exception {
        byte[] pcm = new byte[1600];
        for (int i = 0; i < 800; i++) {
            short v = (short) (i * 37 - 12000);
            pcm[2 * i] = (byte) v;
            pcm[2 * i + 1] = (byte) (v >> 8);
        }
        byte[] file = Wav.encode(pcm, 8000);
        eq(44 + 1600, file.length);
        eq("RIFF", new String(file, 0, 4, "US-ASCII"));
        short[] back = Wav.decode(file, 8000);
        eq(800, back.length);
        eq((short) -12000, back[0]);
        eq((short) (799 * 37 - 12000), back[799]);
    }

    static void testNotASoundFile() {
        try {
            Wav.decode("hello".getBytes(), 8000);
            check(false, "accepted text as sound");
        } catch (java.io.IOException e) {
            check(!e.getMessage().isBlank(), "a reason");
        }
    }
}
