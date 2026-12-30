package nokiaemu.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import nokiaemu.util.RomFolder;
import nokiaemu.util.RomFolder.Found;

/** Makes a phone out of its firmware: engine/import.sh inside WSL, which also builds the engine the first time. */
public final class PhoneImport {
    private static final String STEP = "NOKIAEMU-SETUP:", ERROR = "NOKIAEMU-SETUP-ERROR:";

    private final Path root;
    private final String distro;
    private volatile boolean stopped;
    private volatile Process running;

    public PhoneImport(Path root, String distro) {
        this.root = root;
        this.distro = distro;
    }

    /** What the engine has. usable false: WSL or its Ubuntu does not answer, problem says why. */
    public record Status(boolean usable, boolean engine, Set<String> phones, String problem) { }

    // no double quotes in the command: Java does not hand them on to wsl.exe
    /** Asks WSL which phones are ready to be switched on. Takes some seconds when WSL has to start first. */
    public Status status() {
        Process p = null;
        try {
            p = new ProcessBuilder("wsl.exe", "-d", distro, "-u", "root", "--exec", "sh", "-c",
                    "cd ${NOKIAEMU_ENGINE:-$HOME/qembian} 2>/dev/null && { [ -x build/qemu-modern-ct/install/bin/qemu-system-arm ] && echo ENGINE; "
                            + "ls -d build/roms/*/*/hybrid.img 2>/dev/null; }; echo END").redirectErrorStream(true).start();
            p.getOutputStream().close();
            byte[] all = p.getInputStream().readAllBytes();
            if (!p.waitFor(30, TimeUnit.SECONDS)) return new Status(false, false, Set.of(), "WSL does not answer.");
            return read(EngineProcess.decode(all));
        } catch (IOException e) {
            return new Status(false, false, Set.of(), "Windows Subsystem for Linux (WSL) is not installed.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Status(false, false, Set.of(), "stopped");
        } finally {
            if (p != null) p.destroy();
        }
    }

    static Status read(String out) {
        if (!out.lines().anyMatch(l -> l.strip().equals("END"))) return new Status(false, false, Set.of(), "Ubuntu for WSL is not installed.");
        Set<String> phones = new LinkedHashSet<>();
        Matcher m = Pattern.compile("(?m)^build/roms/([^/]+)/[^/]+/hybrid\\.img\\s*$").matcher(out);
        while (m.find()) phones.add(m.group(1));
        return new Status(true, out.lines().anyMatch(l -> l.strip().equals("ENGINE")), phones, null);
    }

    public Path logFile(String type) { return root.resolve("out").resolve("import").resolve(type + ".log"); }

    /**
     * Imports one phone and waits for the end. step hears what is being done, in words for the user; line hears every
     * line of output. Throws with the reason when it does not work out.
     */
    public void run(Found f, Consumer<String> step, Consumer<String> line) throws IOException {
        stopped = false;
        String type = f.firmware().type();
        Path files = root.resolve("out").resolve("import").resolve(type);
        String script = EngineProcess.wslPath(root.resolve("engine").resolve("import.sh")), dir = EngineProcess.wslPath(files);
        if (script == null) throw new IOException("The program has to lie on a drive with a letter (such as C:), not on a network folder.");
        step.accept("copying the firmware files");
        String[] error = {null};
        try {
            collect(f, files, step, line);
            if (stopped) throw new IOException("Stopped.");
            try (PrintWriter log = new PrintWriter(Files.newBufferedWriter(logFile(type), StandardCharsets.UTF_8))) {
                Process p = new ProcessBuilder("wsl.exe", "-d", distro, "-u", "root", "--exec", "bash", script, f.firmware().setup(), dir).redirectErrorStream(true).start();
                running = p;
                p.getOutputStream().close();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    for (String l; (l = r.readLine()) != null; ) {
                        l = l.replace("\u0000", "").stripTrailing();
                        if (l.isEmpty()) continue;
                        log.println(l);
                        log.flush();
                        line.accept(l);
                        if (l.startsWith(ERROR)) error[0] = l.substring(ERROR.length()).strip();
                        else if (l.startsWith(STEP)) step.accept(l.substring(STEP.length()).strip());
                    }
                }
                int rc = p.waitFor();
                if (stopped) throw new IOException("Stopped.");
                if (rc != 0) throw new IOException(error[0] != null ? error[0] : "The import ended early (code " + rc + "). Details are in " + logFile(type) + ".");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Stopped.");
        } finally {
            running = null;
            try {
                RomFolder.deleteFolder(files);           // a copy: the user's own files stay where they are
            } catch (IOException ignored) {
                // it is written afresh next time
            }
        }
    }

    /** Collects the phone's files in this folder, out of archives too. */
    public void collect(Found f, Path files, Consumer<String> step, Consumer<String> line) throws IOException {
        var left = RomFolder.collect(f, files);
        for (var e : left.entrySet()) {
            step.accept("unpacking the archive");
            String archive = EngineProcess.wslPath(e.getKey()), script = EngineProcess.wslPath(root.resolve("engine").resolve("import.sh"));
            if (archive == null) throw new IOException(e.getKey().getFileName() + " lies on a network folder. Copy it to a drive with a letter, or unpack it.");
            List<String> cmd = new ArrayList<>(List.of("wsl.exe", "-d", distro, "-u", "root", "--exec", "bash", script, "--unpack", archive, EngineProcess.wslPath(files)));
            cmd.addAll(e.getValue());
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            running = p;
            p.getOutputStream().close();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String l; (l = r.readLine()) != null; ) if (!l.isBlank()) line.accept(l);
            }
        }
        if (!left.isEmpty()) RomFolder.finish(f, files);
    }

    /** Ends a running import. Finished steps stay done, so the next try goes on from there. */
    public void stop() {
        stopped = true;
        Process p = running;
        if (p == null) return;
        try {
            Process s = new ProcessBuilder("wsl.exe", "-d", distro, "-u", "root", "--exec", "bash",
                    EngineProcess.wslPath(root.resolve("engine").resolve("import.sh")), "--stop").redirectErrorStream(true).start();
            s.getOutputStream().close();
            s.getInputStream().readAllBytes();
            if (!p.waitFor(10, TimeUnit.SECONDS)) p.destroy();
        } catch (IOException e) {
            p.destroy();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
