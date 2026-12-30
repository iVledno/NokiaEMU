package nokiaemu.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import nokiaemu.engine.PhoneImport;
import nokiaemu.util.RomFolder;
import nokiaemu.util.RomFolder.Firmware;
import nokiaemu.util.RomFolder.Found;
import nokiaemu.util.RomFolder.Part;
import nokiaemu.util.Settings;

/**
 * Knows for every phone in the list whether it can be switched on, whether its firmware lies in the roms folder, and
 * how its import is getting on. Watches the folder while the phone list is on the screen. Used on Swing's thread;
 * looking through the folder, asking WSL and importing happen on threads of its own.
 */
final class FirmwareDesk {
    enum State { CHECKING, READY, NONE, PARTLY, FOUND, WAITING, RUNNING, FAILED }

    private static final int LOG_LINES = 3000;

    private final Path root;
    private final Settings app;
    private final PhoneImport importer;
    private final Runnable changed;
    private RomFolder roms;
    private String problem;
    private RomFolder.Result inFolder = new RomFolder.Result(Map.of(), List.of());
    private PhoneImport.Status status;
    private final Set<String> ready = new LinkedHashSet<>();
    private final Set<String> waiting = new LinkedHashSet<>();
    private String running;
    private long runningSince;
    private final Map<String, String> step = new HashMap<>(), failed = new HashMap<>();
    private final Map<String, Deque<String>> logs = new HashMap<>();
    private final Map<String, LogWindow> windows = new HashMap<>();
    private final ExecutorService imports = Executors.newSingleThreadExecutor(r -> daemon(r, "import"));

    /** changed is called on Swing's thread whenever a phone's state may be another one. */
    FirmwareDesk(Path root, Settings app, String distro, Runnable changed) {
        this.root = root;
        this.app = app;
        this.changed = changed;
        importer = new PhoneImport(root, distro);
        // what was ready last time counts until WSL has answered, which takes some seconds after a PC start
        for (String d : app.get("ready", "").split(",")) if (!d.isBlank()) ready.add(d);
        try {
            roms = new RomFolder(root.resolve("roms"), RomFolder.readPhones(root.resolve("engine").resolve("firmware.json")));
        } catch (IOException e) {
            problem = e.getMessage();
            roms = new RomFolder(root.resolve("roms"), List.of());
        }
    }

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    /** Begins to watch; the folder is looked at only while active says yes. */
    void watch(BooleanSupplier active) {
        daemon(() -> {
            try {
                if (problem == null) roms.create();
            } catch (IOException e) {
                SwingUtilities.invokeLater(() -> problem = "The roms folder cannot be made: " + e.getMessage());
            }
            while (true) {
                if (active.getAsBoolean()) look();
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "roms-folder").start();
        daemon(this::ask, "engine-status").start();
    }

    /** Looks through the roms folder once (not on Swing's thread). */
    void look() {
        RomFolder.Result r = roms.scan();
        SwingUtilities.invokeLater(() -> {
            if (r.equals(inFolder)) return;
            inFolder = r;
            changed.run();
        });
    }

    /** Asks WSL once which phones are built (not on Swing's thread). */
    void ask() {
        PhoneImport.Status s = importer.status();
        SwingUtilities.invokeLater(() -> {
            status = s;
            if (s.usable()) {
                ready.clear();
                ready.addAll(s.phones());
                app.set("ready", String.join(",", ready));
            }
            changed.run();
        });
    }

    Path folder() { return roms.dir(); }

    /** Things in the folder the user should know about, or what is wrong with WSL. */
    List<String> notes() {
        if (problem != null) return List.of(problem);
        return inFolder.notes();
    }

    boolean busy() { return running != null || !waiting.isEmpty(); }

    State state(String device) {
        if (ready.contains(device)) return State.READY;
        if (device.equals(running)) return State.RUNNING;
        if (waiting.contains(device)) return State.WAITING;
        if (status == null) return State.CHECKING;
        Found f = inFolder.found().get(device);
        if (failed.containsKey(device) && f != null && f.complete()) return State.FAILED;
        return f == null ? State.NONE : f.complete() ? State.FOUND : State.PARTLY;
    }

    /** One or two short lines under the phone's name, or an empty text. */
    String line(String device) {
        Found f = inFolder.found().get(device);
        return switch (state(device)) {
            case READY -> "";
            case CHECKING -> "Checking...";
            case NONE -> "No firmware in the roms folder yet";
            case PARTLY -> f.files().isEmpty() ? "Version " + f.otherVersion() + " found, but it needs " + f.firmware().version()
                    : "Still missing: " + String.join(", ", f.missing().stream().map(Part::name).toList());
            case FOUND -> "Firmware found: version " + f.firmware().version();
            case WAITING -> "Waiting for the other import";
            case RUNNING -> sentence(step.getOrDefault(device, "starting")) + " (" + minutes() + ")";
            case FAILED -> "Not imported: " + failed.get(device);
        };
    }

    private String minutes() {
        long m = (System.currentTimeMillis() - runningSince) / 60_000;
        return m < 1 ? "just started" : m + " min";
    }

    private static String sentence(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    void openFolder(Component over) {
        try {
            roms.create();
            Desktop.getDesktop().open(roms.dir().toFile());
        } catch (IOException | RuntimeException e) {
            JOptionPane.showMessageDialog(over, "The folder could not be opened:\n" + roms.dir(), "Nokia Emulator", JOptionPane.WARNING_MESSAGE);
        }
    }

    /** What the button does while the firmware is not (all) there: says which files belong into the folder. */
    void explain(Component over, String device) {
        Firmware fw = roms.firmware(device);
        if (fw == null) {
            JOptionPane.showMessageDialog(over, problem != null ? problem : "This phone cannot be imported here: engine/firmware.json does not know it.", "Import firmware", JOptionPane.WARNING_MESSAGE);
            return;
        }
        Found f = inFolder.found().get(device);
        StringBuilder s = new StringBuilder("<html><div style='width:430px'>Drop the firmware of the <b>").append(fw.phone()).append("</b> into the roms folder: ")
                .append(fw.type()).append(", version ").append(fw.version()).append(".<br><br>");
        for (Part p : fw.parts()) {
            boolean here = f != null && f.files().containsKey(p);
            s.append(here ? "&#10003;&nbsp; " : "&bull;&nbsp; ").append(p.name()).append(here ? " (there)" : p.optional() ? " (if you have it)" : "").append("<br>");
        }
        if (f != null && f.otherVersion() != null) s.append((f.otherVersion().contains(",") ? "<br>In the folder are versions " : "<br>In the folder is version ")).append(f.otherVersion()).append(", which this program cannot use.<br>");
        s.append("<br>Folders, loose files and .zip, .rar or .7z archives will do. The program sees by itself which phone they are for. "
                + "It does not come with firmware: use your own.</div></html>");
        String open = "Open roms folder";
        int a = JOptionPane.showOptionDialog(over, s.toString(), "Import firmware", JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, new String[] {open, "Close"}, open);
        if (a == 0) openFolder(over);
    }

    /** Starts the import of a phone whose firmware is there, or puts it behind the running one. */
    void start(Component over, String device) {
        Found f = inFolder.found().get(device);
        if (f == null || !f.complete() || device.equals(running) || waiting.contains(device)) return;
        if (status != null && !status.usable()) {
            JOptionPane.showMessageDialog(over, "<html><div style='width:400px'>" + status.problem() + "<br><br>The phones run inside Ubuntu for WSL, a part of Windows. "
                    + "Open a terminal and run<br><br><b>wsl --install -d Ubuntu</b><br><br>Restart the PC when it asks for it, then start this program again.</div></html>",
                    "Import firmware", JOptionPane.WARNING_MESSAGE);
            daemon(this::ask, "engine-status").start();
            return;
        }
        if (status != null && !status.engine() && !busy()) {
            String go = "Import";
            int a = JOptionPane.showOptionDialog(over, "<html><div style='width:420px'>The first import also builds the phone engine on this PC, once for all phones.<br><br>"
                    + "It downloads about 4 GB of free software and needs about 16 GB of disk. After the download it works for half an hour or more. "
                    + "You can go on using the PC. Every further phone takes a few minutes.</div></html>",
                    "Import firmware", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, new String[] {go, "Not now"}, go);
            if (a != 0) return;
        }
        failed.remove(device);
        waiting.add(device);
        changed.run();
        imports.execute(() -> run(device, f));
    }

    private void run(String device, Found f) {
        boolean[] go = {false};
        try {
            SwingUtilities.invokeAndWait(() -> {
                go[0] = waiting.remove(device);              // taken back in the meantime?
                if (!go[0]) return;
                running = device;
                runningSince = System.currentTimeMillis();
                logs.put(device, new ArrayDeque<>());
                step.put(device, "starting");
                changed.run();
            });
        } catch (InterruptedException | java.lang.reflect.InvocationTargetException e) {
            return;
        }
        if (!go[0]) return;
        String error = null;
        try {
            importer.run(f, s -> SwingUtilities.invokeLater(() -> {
                step.put(device, s);
                changed.run();
            }), l -> SwingUtilities.invokeLater(() -> log(device, l)));
        } catch (IOException | RuntimeException e) {
            error = e.getMessage() == null ? e.toString() : e.getMessage();
        }
        String why = error;
        PhoneImport.Status s = importer.status();
        SwingUtilities.invokeLater(() -> {
            running = null;
            if (s.usable()) {
                status = s;
                ready.clear();
                ready.addAll(s.phones());
                app.set("ready", String.join(",", ready));
            }
            if (why != null) {
                failed.put(device, why);
                log(device, why);
            } else {
                log(device, "Finished. The phone can be switched on.");
            }
            changed.run();
        });
    }

    private void log(String device, String l) {
        Deque<String> d = logs.computeIfAbsent(device, k -> new ArrayDeque<>());
        d.addLast(l);
        if (d.size() > LOG_LINES) d.removeFirst();
        LogWindow w = windows.get(device);
        if (w != null) w.add(l);
    }

    /** Takes a waiting import back, or ends the running one. */
    void stop(String device) {
        if (waiting.remove(device)) changed.run();
        else if (device.equals(running)) daemon(importer::stop, "import-stop").start();
    }

    /** For the end of the program: nothing may go on in WSL without a window that shows it. */
    void stopAll() {
        waiting.clear();
        if (running != null) importer.stop();
    }

    void showLog(Component over, String device, String phone) {
        LogWindow w = windows.computeIfAbsent(device, k -> new LogWindow(device, phone));
        w.fill();
        w.setLocationRelativeTo(over);
        w.setVisible(true);
        w.toFront();
    }

    /** What the import says, line by line. */
    private final class LogWindow extends JFrame {
        private final String device;
        private final JTextArea text = new JTextArea(24, 96);
        private final JButton stop = Theme.button("Stop the import", false);

        LogWindow(String device, String phone) {
            super("Import – " + phone);
            this.device = device;
            setIconImage(PhoneFrame.icon());
            JPanel page = new JPanel(new BorderLayout(0, 12));
            page.setBorder(Theme.pad(16, 18, 14, 18));
            Theme.opaqueBackground(page);
            JLabel head = Theme.muted("All of it is kept in " + importer.logFile(roms.firmware(device).type()));
            page.add(head, BorderLayout.NORTH);
            Theme.style(text);
            text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            text.setEditable(false);
            JScrollPane scroll = new JScrollPane(text);
            scroll.setBorder(null);
            Theme.style(scroll);
            page.add(scroll, BorderLayout.CENTER);
            stop.addActionListener(e -> FirmwareDesk.this.stop(device));
            JButton close = Theme.button("Close", true);
            close.addActionListener(e -> setVisible(false));
            JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            foot.setOpaque(false);
            foot.add(stop);
            foot.add(close);
            page.add(foot, BorderLayout.SOUTH);
            setContentPane(page);
            pack();
            setMinimumSize(new Dimension(420, 260));
        }

        void fill() {
            stop.setVisible(device.equals(running));
            text.setText(String.join("\n", logs.getOrDefault(device, new ArrayDeque<>())));
            text.setCaretPosition(text.getDocument().getLength());
        }

        void add(String l) {
            stop.setVisible(device.equals(running));
            if (!isVisible()) return;                        // filled afresh when it is shown again
            text.append((text.getDocument().getLength() == 0 ? "" : "\n") + l);
            text.setCaretPosition(text.getDocument().getLength());
        }
    }
}
