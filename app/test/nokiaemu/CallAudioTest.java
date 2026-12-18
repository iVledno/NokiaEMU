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
        eq(CallAudio.Program.SILENT, CallAudio.programFor("alerting +40722123456"));
        eq(CallAudio.Program.TALK, CallAudio.programFor("active +40722123456"));
        eq(CallAudio.Program.SILENT, CallAudio.programFor("incoming +40722123456"));
        eq(CallAudio.Program.SILENT, CallAudio.programFor("held +40722123456"));
        eq(CallAudio.Program.SILENT, CallAudio.programFor("ending +40722123456"));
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
