package nokiaemu;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import nokiaemu.profile.PhoneProfile;
import nokiaemu.ui.Launcher;
import nokiaemu.ui.PhoneFrame;

/**
 * Entry point. Run from the repository root (run.bat does that).
 *   nokiaemu                      the phone list
 *   nokiaemu PHONE-FOLDER         start that phone at once (a folder name under phones/)
 *   nokiaemu PHONE-FOLDER --copy N   start a further copy of it (2..9): its own memory, files and number
 * Options for checking a build: --state NAME (start in that slide state),
 * --selfcheck DIR key,key,... (see ui.SelfCheck), --snapshot-launcher FILE, --snapshot-lobby FILE.
 */
public final class Main {
    /** The version of the whole program, shown at the foot of the phone list. The git tag is "v" + this. */
    public static final String VERSION = "1.0";

    private static FileLock instanceLock;          // held for the life of the process

    public static void main(String[] args) {
        String startState = null, checkDir = null, checkKeys = null, launcherShot = null, lobbyShot = null;
        int copy = 1;
        List<String> rest = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--state") && i + 1 < args.length) startState = args[++i];
            else if (args[i].equals("--selfcheck") && i + 2 < args.length) { checkDir = args[++i]; checkKeys = args[++i]; }
            else if (args[i].equals("--copy") && i + 1 < args.length) {
                try {
                    copy = Integer.parseInt(args[++i]);
                } catch (NumberFormatException e) {
                    copy = 0;                       // refused below, with the profile's own message
                }
            }
            else if (args[i].equals("--snapshot-launcher") && i + 1 < args.length) launcherShot = args[++i];
            else if (args[i].equals("--snapshot-lobby") && i + 1 < args.length) lobbyShot = args[++i];
            else rest.add(args[i]);
        }
        Path root = Path.of("").toAbsolutePath();
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // the default look is fine
        }
        if (!Files.isDirectory(root.resolve("phones"))) {
            die("The phones folder was not found in\n" + root + "\n\nStart the emulator with run.bat from its own folder.");
        }
        if (lobbyShot != null) {                    // layout check only: nothing is connected or heard
            String a = lobbyShot;
            SwingUtilities.invokeLater(() -> {
                try {
                    nokiaemu.ui.LobbyWindow.snapshots(root, Path.of(a));
                } catch (IOException | RuntimeException e) {
                    System.out.println("snapshot failed: " + e);
                }
                System.exit(0);
            });
            return;
        }
        if (launcherShot != null) {                 // layout check only: no phone is started
            String file = launcherShot;
            SwingUtilities.invokeLater(() -> {
                try {
                    Launcher l = new Launcher(root);
                    l.setVisible(true);
                    l.snapshot(Path.of(file));
                } catch (IOException | RuntimeException e) {
                    System.out.println("snapshot failed: " + e);
                }
                System.exit(0);
            });
            return;
        }
        if (!lockInstance(root)) {
            die("The Nokia emulator is already running.\n\nOnly one copy can use the phone's drives at a time.");
        }
        if (rest.isEmpty()) {
            SwingUtilities.invokeLater(() -> new Launcher(root).setVisible(true));
            return;
        }
        Path dir = root.resolve("phones").resolve(rest.get(0));
        if (!Files.isDirectory(dir)) die("There is no phone \"" + rest.get(0) + "\" in\n" + root.resolve("phones"));
        PhoneProfile profile;
        try {
            profile = PhoneProfile.load(dir, copy);
        } catch (IllegalArgumentException e) {
            die(e.getMessage());
            return;
        }
        String state = startState, cDir = checkDir, cKeys = checkKeys;
        SwingUtilities.invokeLater(() -> {
            try {
                PhoneFrame f = new PhoneFrame(profile, root, null);
                if (state != null) f.showState(state);
                f.setVisible(true);
                f.startPhone();
                if (cDir != null) f.selfCheck(Path.of(cDir), cKeys.split(","));
            } catch (IOException | RuntimeException e) {
                die("The phone window could not be opened:\n" + e.getMessage());
            }
        });
    }

    private static boolean lockInstance(Path root) {
        try {
            Path dir = root.resolve("out");
            Files.createDirectories(dir);
            RandomAccessFile f = new RandomAccessFile(dir.resolve("nokiaemu.lock").toFile(), "rw");
            instanceLock = f.getChannel().tryLock();
            return instanceLock != null;
        } catch (IOException e) {
            return true;                            // cannot lock here: do not block the user over it
        }
    }

    private static void die(String message) {
        JOptionPane.showMessageDialog(null, message, "Nokia emulator", JOptionPane.ERROR_MESSAGE);
        System.exit(1);
    }
}
