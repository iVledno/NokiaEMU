package nokiaemu.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;

import nokiaemu.profile.PhoneProfile;

/**
 * The phone engine: qembian's QEMU running inside WSL, started by engine/launch.sh. The engine
 * lives only as long as the wsl.exe child this class holds, so the child is kept for the phone's
 * whole run and killed on stop.
 */
public final class EngineProcess {
    private static final int LOG_LINES = 200;
    private static final String WSL_SCRIPT = "/root/.nokiaemu/launch.sh";
    private static final String WSL_CAMPICS = "/root/.nokiaemu/campics.py";
    private static final String WSL_CAMLIVE = "/root/.nokiaemu/camlive.py";

    private final PhoneProfile profile;
    private final Path launchScript;
    private final Deque<String> log = new ArrayDeque<>();
    private Process proc;
    private volatile String engineError;
    private volatile boolean launched;

    public EngineProcess(PhoneProfile profile, Path launchScript) {
        this.profile = profile;
        this.launchScript = launchScript;
    }

    /**
     * What the phone is started with. simOperator null = no SIM card in the phone; gps is "lat,lon"
     * (GpsPosition.parse), null = the GPS receiver sees no satellites.
     */
    public record Options(String simOperator, boolean sound, boolean microphone, boolean clockNow, Path filesDir, String gps) { }

    /**
     * The command that takes raw pictures (width x height, 4 bytes a pixel) on its standard input and puts them
     * into this running phone's camera: camlive.py inside WSL.
     */
    public List<String> liveCameraCommand(int width, int height) {
        List<String> cmd = new ArrayList<>(List.of("wsl.exe", "-d", profile.wslDistro, "-u", "root", "--",
                "python3", WSL_CAMLIVE, "--device", profile.engineDevice));
        if (profile.copy > 1) {
            cmd.add("--copy");
            cmd.add(String.valueOf(profile.copy));
        }
        cmd.add(String.valueOf(width));
        cmd.add(String.valueOf(height));
        return cmd;
    }

    /** A Windows path as WSL sees it (C:\\a\\b -> /mnt/c/a/b), or null when it is not on a drive letter. */
    public static String wslPath(Path p) {
        String s = p.toAbsolutePath().toString();
        if (s.length() < 3 || s.charAt(1) != ':' || !Character.isLetter(s.charAt(0))) return null;
        return "/mnt/" + Character.toLowerCase(s.charAt(0)) + s.substring(2).replace('\\', '/');
    }

    /** Starts the engine (reset = wipe the phone's drives first). Throws with a message meant for the user. */
    public synchronized void start(String drives, Options o) throws IOException {
        stop();
        engineError = null;
        launched = false;
        synchronized (log) {
            log.clear();
        }
        installScript();
        List<String> cmd = new ArrayList<>(List.of("wsl.exe", "-d", profile.wslDistro, "-u", "root", "--exec",   // no shell: folder names may hold $ and the like
                WSL_SCRIPT, profile.engineDevice, String.valueOf(profile.vncDisplay), String.valueOf(profile.qmpPort)));
        if (profile.copy > 1) {                       // a further copy of this phone: its own memory inside the engine
            cmd.add("--copy");
            cmd.add(String.valueOf(profile.copy));
        }
        if (drives != null) cmd.add(drives);          // --reset, --save or --restore
        if (o.simOperator() != null) {
            cmd.add("--sim");
            // letters, digits and spaces only: the name travels through a command line
            String name = o.simOperator().replaceAll("[^A-Za-z0-9 ]", "").strip();
            cmd.add(name.isEmpty() ? "Nokia" : name);
        }
        if (o.sound()) cmd.add("--sound");
        if (o.sound() && o.microphone()) {            // only when the user switched it on: otherwise the engine never opens it
            cmd.add("--mic");
            cmd.add("host");
        }
        if (o.clockNow()) cmd.add("--clock-now");
        String files = o.filesDir() == null ? null : wslPath(o.filesDir());
        if (files != null) {
            cmd.add("--files");
            cmd.add(files);
        }
        if (o.gps() != null && o.gps().matches("-?[0-9.]+,-?[0-9.]+")) {
            cmd.add("--gps");
            cmd.add(o.gps());
        }
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        try {
            proc = pb.start();
        } catch (IOException e) {
            throw new IOException("Windows Subsystem for Linux (wsl.exe) could not be started. Is WSL installed? (" + e.getMessage() + ")");
        }
        proc.getOutputStream().close();
        Process p = proc;
        Thread t = new Thread(() -> pump(p.getInputStream()), "engine-log");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Copies launch.sh and its helper (campics.py: the pictures the phone's camera sees) into WSL, line
     * endings fixed, so the repository can live on the Windows side.
     */
    private void installScript() throws IOException {
        installFile(launchScript, WSL_SCRIPT);
        Path helper = launchScript.resolveSibling("campics.py");
        if (Files.isRegularFile(helper)) installFile(helper, WSL_CAMPICS);
        Path live = launchScript.resolveSibling("camlive.py");
        if (Files.isRegularFile(live)) installFile(live, WSL_CAMLIVE);
    }

    private void installFile(Path source, String wslFile) throws IOException {
        byte[] script;
        try {
            script = Files.readString(source, StandardCharsets.UTF_8).replace("\r", "").getBytes(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IOException("An engine script is missing: " + source);
        }
        ProcessBuilder pb = new ProcessBuilder("wsl.exe", "-d", profile.wslDistro, "-u", "root", "--", "sh", "-c",
                "mkdir -p /root/.nokiaemu && cat > " + wslFile + " && chmod +x " + wslFile);
        pb.redirectErrorStream(true);
        Process p;
        try {
            p = pb.start();
        } catch (IOException e) {
            throw new IOException("Windows Subsystem for Linux (wsl.exe) was not found. Install it first: wsl --install -d Ubuntu");
        }
        String out;
        try (OutputStream os = p.getOutputStream()) {
            os.write(script);
        }
        try (InputStream is = p.getInputStream()) {
            out = decode(is.readAllBytes()).strip();
        }
        try {
            if (!p.waitFor(30, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new IOException("WSL did not answer within 30 seconds.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted while starting WSL");
        }
        if (p.exitValue() != 0) {
            throw new IOException("WSL distribution \"" + profile.wslDistro + "\" is not usable"
                    + (out.isEmpty() ? "." : ": " + out) + " Install it (wsl --install -d Ubuntu), then import the phone's firmware in the phone list.");
        }
    }

    /** wsl.exe's own messages are UTF-16; everything from inside Linux is UTF-8. */
    static String decode(byte[] b) {
        int zeros = 0;
        for (int i = 1; i < b.length; i += 2) if (b[i] == 0) zeros++;
        boolean utf16 = b.length >= 4 && zeros > b.length / 4;
        return new String(b, utf16 ? StandardCharsets.UTF_16LE : StandardCharsets.UTF_8);
    }

    private void pump(InputStream in) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.replace("\u0000", "").stripTrailing();
                if (line.isEmpty()) continue;
                int at = line.indexOf("NOKIAEMU-ERROR:");
                if (line.contains("NOKIAEMU: starting")) launched = true;
                if (at >= 0 && engineError == null) engineError = line.substring(at + 15).strip();
                synchronized (log) {
                    log.addLast(line.length() > 300 ? line.substring(0, 300) + "..." : line);
                    while (log.size() > LOG_LINES) log.removeFirst();
                }
            }
        } catch (IOException ignored) {
            // the process ended
        }
    }

    public synchronized boolean isAlive() { return proc != null && proc.isAlive(); }

    /** True once the launch script has cleared any left-over engine and is starting this one. */
    public boolean launched() { return launched; }

    /** The engine's own explanation of why it could not start, or null. */
    public String engineError() { return engineError; }

    public List<String> lastLogLines(int n) {
        synchronized (log) {
            List<String> all = new ArrayList<>(log);
            return all.subList(Math.max(0, all.size() - n), all.size());
        }
    }

    /** Kills the engine. Safe to call when it is not running. */
    public synchronized void stop() {
        if (proc == null) return;
        Process p = proc;
        proc = null;
        p.destroy();
        try {
            if (!p.waitFor(3, TimeUnit.SECONDS)) p.destroyForcibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            p.destroyForcibly();
        }
    }

    /** Waits up to the given time for the engine to exit by itself (after a QMP quit). */
    public boolean waitForExit(long millis) {
        Process p;
        synchronized (this) {
            p = proc;
        }
        if (p == null) return true;
        try {
            return p.waitFor(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
