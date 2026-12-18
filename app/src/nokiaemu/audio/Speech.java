package nokiaemu.audio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Text spoken by Windows' own speech synthesiser (System.Speech, on every Windows; nothing is sent anywhere). */
public final class Speech {
    private Speech() {}

    public static final int MAX_TEXT = 500;

    // the text and the file reach the script through the environment, never through the command line
    private static final String SCRIPT = "Add-Type -AssemblyName System.Speech; "
            + "$f = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(" + CallAudio.RATE
            + ", [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono); "
            + "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
            + "$s.SetOutputToWaveFile($env:NOKIAEMU_WAV, $f); $s.Speak($env:NOKIAEMU_SAY); $s.Dispose()";

    /** The sentence as telephone-quality samples. */
    public static short[] synthesize(String text) throws IOException {
        if (text.length() > MAX_TEXT) text = text.substring(0, MAX_TEXT);
        Path wav = Files.createTempFile("nokiaemu-say", ".wav");
        try {
            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", SCRIPT);
            pb.environment().put("NOKIAEMU_SAY", text);
            pb.environment().put("NOKIAEMU_WAV", wav.toString());
            pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
            Process p = pb.start();
            p.getOutputStream().close();
            try {
                if (!p.waitFor(30, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                    throw new IOException("Windows' speech took too long");
                }
            } catch (InterruptedException e) {
                p.destroyForcibly();
                Thread.currentThread().interrupt();
                throw new IOException("interrupted");
            }
            byte[] file = Files.readAllBytes(wav);
            if (p.exitValue() != 0 || file.length <= 44) throw new IOException("Windows' speech is not available");
            return Wav.decode(file, CallAudio.RATE);
        } finally {
            Files.deleteIfExists(wav);
        }
    }
}
