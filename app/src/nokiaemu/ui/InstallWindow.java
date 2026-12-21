package nokiaemu.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.Timer;
import javax.swing.TransferHandler;
import javax.swing.filechooser.FileNameExtensionFilter;

import nokiaemu.profile.PhoneProfile;
import nokiaemu.util.AppPackage;
import nokiaemu.util.AppPackage.Edition;
import nokiaemu.util.AppPackage.Fit;
import nokiaemu.util.AppPackage.Info;
import nokiaemu.util.AppPackage.Kind;
import nokiaemu.util.InstallQueue;
import nokiaemu.util.InstallQueue.Item;
import nokiaemu.util.InstallQueue.Route;
import nokiaemu.util.InstallQueue.State;

/**
 * "Install apps": app files from the PC (.jar, .jad, .sis, .sisx) on their way to the phone. The window
 * only carries the files there; the installing is done by the phone's own installer, so it also says
 * where each file turns up on the phone and what to open. The queue is the folders themselves
 * ({@link InstallQueue}); the window looks at them once a second, because the engine empties them.
 */
final class InstallWindow extends JDialog {
    private static final long MAX_READ = 64L << 20;

    private final PhoneProfile profile;
    private final Edition edition;
    private final boolean bluetooth;
    private final BooleanSupplier running;
    private final Runnable restart;
    private final Path filesDir;
    private final InstallQueue queue;
    private final JPanel waitingRows = rows();
    private final JPanel sentRows = rows();
    private final JLabel status = Theme.muted(" ");
    private final JLabel btState = Theme.muted(" ");
    private final JButton restartButton = Theme.button("Restart phone now", true);
    private final JButton clearSent = Theme.button("Clear list", false);
    private final JRadioButton viaBluetooth = radio("Now, over Bluetooth (arrives in the phone's Messaging inbox)");
    private final JRadioButton atStart = radio("At the phone's next start (copied to its memory)");
    private final Map<String, Info> infos = new HashMap<>();
    private String shown = "";
    private boolean wasRunning;
    private Path lastFolder;

    /**
     * running: whether the phone is on right now; restart: restarts it (used when files wait for the next start).
     */
    InstallWindow(Frame owner, PhoneProfile profile, Path filesDir, BooleanSupplier running, Runnable restart) {
        super(owner, "Install apps – " + profile.name, false);
        this.profile = profile;
        this.edition = Edition.ofPhone(profile.id);
        this.bluetooth = profile.has("bluetooth");
        this.running = running;
        this.restart = restart;
        this.filesDir = filesDir;
        this.queue = new InstallQueue(filesDir);

        JPanel root = new WidthTracking();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBorder(Theme.pad(16, 16, 12, 16));
        Theme.opaqueBackground(root);

        JLabel title = new JLabel("Install apps");
        title.setFont(Theme.TITLE);
        title.setForeground(Theme.TEXT);
        root.add(left(title));
        root.add(left(Theme.muted(profile.name + "  ·  " + edition.label + "  ·  Java apps (.jar, .jad) and Symbian apps (.sis, .sisx)")));
        root.add(Box.createVerticalStrut(12));

        root.add(card(addCard()));
        root.add(Box.createVerticalStrut(10));
        root.add(card(listCard("Waiting to go to the phone", waitingRows, null)));
        root.add(Box.createVerticalStrut(10));
        root.add(card(listCard("Sent to the phone", sentRows, clearSent)));
        root.add(Box.createVerticalStrut(10));
        root.add(card(howCard()));

        JPanel foot = new JPanel(new BorderLayout(10, 0));
        Theme.opaqueBackground(foot);
        foot.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.LINE), Theme.pad(10, 16, 10, 16)));
        foot.add(status, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        JButton folder = Theme.button("Open folder", false);
        folder.setToolTipText("The PC folder the waiting files lie in");
        folder.addActionListener(e -> openFolder());
        buttons.add(folder);
        restartButton.setToolTipText("Files that wait for the next start are copied to the phone when it starts");
        restartButton.addActionListener(e -> {
            restartButton.setEnabled(false);
            say("The phone restarts: the waiting files are copied to its memory first.", Theme.OK);
            restart.run();
        });
        buttons.add(restartButton);
        foot.add(buttons, BorderLayout.EAST);

        clearSent.setToolTipText("Forgets the sent files here (the PC's copies). What is on the phone stays.");
        clearSent.addActionListener(e -> {
            try {
                queue.clearSent();
            } catch (IOException ex) {
                say("The list could not be cleared: " + ex.getMessage(), Theme.WARN);
            }
            refresh(true);
        });

        root.setTransferHandler(new Drop());
        JScrollPane scroll = new JScrollPane(root, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.getViewport().setBackground(Theme.BG);
        JPanel all = new JPanel(new BorderLayout());
        Theme.opaqueBackground(all);
        all.add(scroll, BorderLayout.CENTER);
        all.add(foot, BorderLayout.SOUTH);
        setContentPane(all);

        wasRunning = running.getAsBoolean();
        (bluetooth && wasRunning ? viaBluetooth : atStart).setSelected(true);
        refresh(true);
        pack();
        int maxH = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().height - 40;
        setSize(Math.max(getWidth(), 600) + 18, Math.min(Math.max(getHeight(), 620), maxH));

        Timer timer = new Timer(1000, e -> { if (isShowing()) refresh(false); });
        timer.start();
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) { timer.stop(); }
        });
    }

    // ------------------------------------------------------------------ the cards

    private JPanel addCard() {
        JPanel p = column();
        p.add(left(Theme.heading("Add apps from this PC")));
        p.add(Box.createVerticalStrut(4));
        p.add(left(Theme.muted("Drop app files anywhere in this window, or choose them.")));
        p.add(Box.createVerticalStrut(8));
        JButton choose = Theme.button("Choose files...", true);
        choose.addActionListener(e -> chooseFiles());
        JPanel line = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        line.setOpaque(false);
        line.add(choose);
        p.add(left(line));
        if (bluetooth) {
            p.add(Box.createVerticalStrut(10));
            p.add(left(Theme.label("Send them")));
            ButtonGroup g = new ButtonGroup();
            g.add(viaBluetooth);
            g.add(atStart);
            p.add(left(viaBluetooth));
            p.add(left(atStart));
            p.add(left(btState));
        } else {
            p.add(Box.createVerticalStrut(8));
            p.add(left(Theme.muted("<html>This phone takes files when it starts: they are copied to its memory then.<br>"
                    + "(There is no Bluetooth for it in the engine yet, so nothing can be sent while it runs.)</html>")));
        }
        String limit = installLimit();
        if (limit != null) {
            p.add(Box.createVerticalStrut(8));
            JLabel l = Theme.muted("<html>" + limit + "</html>");
            l.setForeground(Theme.WARN);
            p.add(left(l));
        }
        return p;
    }

    /**
     * What is known about installing on this phone when its profile does not list the feature "install"
     * (the phone's own installer was seen to take an app in the emulator); null when it does.
     */
    private String installLimit() {
        if (profile.has("install")) return null;
        if (profile.id.startsWith("5800")) {
            return "<b>Not working on this phone yet.</b> The files do reach its memory card, but when they were tried<br>"
                    + "the 5800 answered \"Unable to open. File type not supported\" for a .jar and for a .sis, and its<br>"
                    + "Application manager listed no installation files. Sent over Bluetooth, a .jar opened the installer<br>"
                    + "from the Inbox, which then stopped after its security question. The engine has to learn this first.";
        }
        if (profile.id.startsWith("n73")) {
            return "<b>Not working on this phone yet.</b> The files do reach its memory card and the phone's installer<br>"
                    + "starts and asks its questions, but when a Java app was tried the installer stopped while<br>"
                    + "\"Installing\" and the app was not there afterwards. A Symbian app was not tried.";
        }
        return "Installing was not tried on this phone in the emulator yet: the files are carried to it,<br>what its installer does with them is not known.";
    }

    private JPanel listCard(String heading, JPanel rows, JButton extra) {
        JPanel p = column();
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(Theme.heading(heading), BorderLayout.WEST);
        if (extra != null) head.add(extra, BorderLayout.EAST);
        p.add(left(head));
        p.add(Box.createVerticalStrut(6));
        p.add(left(rows));
        return p;
    }

    private JPanel howCard() {
        JPanel p = column();
        p.add(left(Theme.heading("Then, on the phone")));
        p.add(Box.createVerticalStrut(4));
        StringBuilder t = new StringBuilder("<html>");
        if (bluetooth) {
            t.append("<b>Over Bluetooth:</b> switch Bluetooth on in the phone (Tools – Bluetooth). The phone asks<br>"
                    + "\"Receive message via Bluetooth from My PC?\" – answer Yes. The file is then in<br>"
                    + "Messaging – Inbox: open it there and the phone's installer starts.<br><br>");
        }
        t.append("<b>").append(bluetooth ? "At the next start:" : "After the restart:").append("</b> the file is in the folder <b>").append(folderOnPhone())
                .append("</b> of the phone's ").append(memoryName()).append(".<br>Open ").append(fileManager())
                .append(", go to that folder and open the file: the installer starts.<br><br>");
t.append("The phone's installer asks its own questions: \"Install …?\", a warning that the app is<br>"
                + "untrusted (Continue), and where to install it. The app is then in Applications.<br><br>"
                + "If it refuses an unsigned app: App. manager – Options – Settings –<br>Software installation – All, then open the file again.<br>"
                + "<b>\"Expired certificate\"</b> is the phone's answer to an old app: its signature was valid for<br>"
                + "a limited time. Set the phone's date back to a year when the app was new (Clock –<br>"
                + "Options – Settings – Date), install it, then set the date right again.<br>"
                + "\"Certificate error\" is also the phone's own answer about how the app was signed.");
        t.append("</html>");
        p.add(left(Theme.muted(t.toString())));
        return p;
    }

    /** What the phone's File manager calls the folder Installs. */
    private String folderOnPhone() {
        return profile.id.startsWith("n95") ? InstallQueue.PHONE_FOLDER : "Installed files";
    }

    private String memoryName() {
        return profile.id.startsWith("n95") ? "mass memory (E:)" : "memory card (E:)";
    }

    private String fileManager() {
        if (profile.id.startsWith("5800")) return "Menu – Applications – File mgr. – E: Memory card";
        if (profile.id.startsWith("n73")) return "Menu – Tools – File mgr. and press right for the memory card tab";
        return "Menu – Tools – File mgr. and press right for the mass memory tab";
    }

    // ------------------------------------------------------------------ adding

    private void chooseFiles() {
        JFileChooser fc = new JFileChooser(lastFolder == null ? null : lastFolder.toFile());
        fc.setDialogTitle("Apps for the " + profile.name);
        fc.setMultiSelectionEnabled(true);
        fc.setAcceptAllFileFilterUsed(false);
        fc.setFileFilter(new FileNameExtensionFilter("Phone apps (.jar, .jad, .sis, .sisx)", "jar", "jad", "sis", "sisx"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        List<Path> files = new ArrayList<>();
        for (File f : fc.getSelectedFiles()) files.add(f.toPath());
        if (!files.isEmpty()) lastFolder = files.get(0).getParent();
        addFiles(files);
    }

    /** Puts the files into the queue and says in one line what happened to them. */
    void addFiles(List<Path> files) {
        int added = 0, viaBt = 0;
        List<String> refused = new ArrayList<>();
        for (Path f : files) {
            String name = f.getFileName().toString();
            if (!Files.isRegularFile(f) || !AppPackage.accepted(name)) {
                refused.add(name + " (not a .jar, .jad, .sis or .sisx file)");
                continue;
            }
            Info info = read(f);
            if (info == null) { refused.add(name + " (could not be read)"); continue; }
            if (info.kind() == Kind.UNKNOWN) { refused.add(name + " (the file is not what its name says, or it is damaged)"); continue; }
            Route route = bluetooth && viaBluetooth.isSelected() ? InstallQueue.route(info.kind(), true, running.getAsBoolean()) : Route.NEXT_START;
            try {
                Item item = queue.add(f, route);
                infos.put(key(item), info);
                added++;
                if (route == Route.BLUETOOTH) viaBt++;
            } catch (IOException e) {
                refused.add(name + " (" + e.getMessage() + ")");
            }
        }
        refresh(true);
        String text = added == 0 ? "" : added == 1 ? "1 app added" : added + " apps added";
        if (added > 0) {
            text += viaBt == added ? ": the phone will ask whether to receive " + (added == 1 ? "it" : "them") + "."
                    : viaBt == 0 ? ": " + (added == 1 ? "it goes" : "they go") + " to the phone at its next start."
                    : ": " + viaBt + " over Bluetooth, the rest at the next start.";
        }
        if (!refused.isEmpty()) text += (text.isEmpty() ? "" : "  ") + "Not taken: " + String.join("; ", refused) + ".";
        say(text, refused.isEmpty() ? Theme.OK : Theme.WARN);
    }

    private static Info read(Path f) {
        try {
            long size = Files.size(f);
            byte[] data;
            if (size <= MAX_READ) {
                data = Files.readAllBytes(f);
            } else {                                    // a very large file: its start says what it is
                try (var in = Files.newInputStream(f)) {
                    data = in.readNBytes(4 << 20);
                }
            }
            return AppPackage.inspect(f.getFileName().toString(), data);
        } catch (IOException | OutOfMemoryError e) {
            return null;
        }
    }

    private final class Drop extends TransferHandler {
        @Override
        public boolean canImport(TransferSupport s) {
            return s.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
        }

        @Override
        public boolean importData(TransferSupport s) {
            if (!canImport(s)) return false;
            try {
                List<Path> files = new ArrayList<>();
                for (Object o : (List<?>) s.getTransferable().getTransferData(DataFlavor.javaFileListFlavor)) files.add(((File) o).toPath());
                addFiles(files);
                return true;
            } catch (UnsupportedFlavorException | IOException e) {
                return false;
            }
        }
    }

    // ------------------------------------------------------------------ the lists

    private static String key(Item i) { return i.file() + "|" + i.size() + "|" + i.modified(); }

    /** Shows the folders as they are now. Rebuilds the rows only when something changed. */
    private void refresh(boolean force) {
        boolean on = running.getAsBoolean();
        List<Item> items = queue.list();
        StringBuilder sig = new StringBuilder(on ? "on" : "off");
        for (Item i : items) sig.append('\n').append(i.state()).append(key(i));
        if (bluetooth) {
            viaBluetooth.setEnabled(on);
            if (!on && viaBluetooth.isSelected()) atStart.setSelected(true);
            if (on && !wasRunning) viaBluetooth.setSelected(true);
            btState.setText(on ? " " : "The phone is not running: Bluetooth can only reach a running phone.");
        }
        wasRunning = on;
        if (!force && sig.toString().equals(shown)) return;
        shown = sig.toString();

        waitingRows.removeAll();
        sentRows.removeAll();
        int waitStart = 0, sent = 0;
        for (Item i : items) {
            if (i.state().waiting()) {
                if (i.state() == State.WAITING_START) waitStart++;
                waitingRows.add(row(i, on));
            } else if (sent++ < 30) {
                sentRows.add(row(i, on));
            }
        }
        if (waitingRows.getComponentCount() == 0) waitingRows.add(left(Theme.muted("Nothing is waiting.")));
        if (sent == 0) sentRows.add(left(Theme.muted("Nothing was sent yet.")));
        if (sent > 30) sentRows.add(left(Theme.muted("and " + (sent - 30) + " older ones")));
        clearSent.setVisible(sent > 0);
        restartButton.setEnabled(waitStart > 0);
        restartButton.setText(on ? "Restart phone now" : "Start phone now");
        infos.keySet().retainAll(items.stream().map(InstallWindow::key).toList());
        waitingRows.revalidate();
        sentRows.revalidate();
        getContentPane().repaint();
    }

    private JPanel row(Item item, boolean on) {
        Info info = infos.computeIfAbsent(key(item), k -> read(item.file()));
        if (info == null) info = AppPackage.inspect("", new byte[0]);
        Fit fit = AppPackage.fit(info, edition);

        JPanel text = column();
        String title = info.title();
        JLabel name = Theme.label(title == null ? item.name() : title + "   (" + item.name() + ")");
        name.setFont(Theme.BOLD);
        text.add(left(name));
        String kind = AppPackage.kindLabel(info.kind()) + (info.vendor() == null ? "" : " by " + info.vendor()) + ", " + size(item.size());
        text.add(left(Theme.muted(kind)));
        if (item.state().waiting()) {
            JLabel f = Theme.muted(switch (fit.verdict()) { case FITS -> "Fits: "; case UNSURE -> "Not sure: "; default -> "Unlikely to install: "; } + fit.text());
            f.setForeground(switch (fit.verdict()) { case FITS -> Theme.OK; case UNSURE -> Theme.WARN; default -> new Color(0xf07a6a); });
            text.add(left(f));
        }
        text.add(left(Theme.muted(where(item, on))));

        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        row.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.LINE), Theme.pad(7, 0, 7, 0)));
        row.add(text, BorderLayout.CENTER);
        if (item.state().waiting()) {
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            buttons.setOpaque(false);
            JButton remove = Theme.button("Remove", false);
            remove.addActionListener(e -> act(() -> {
                if (!queue.remove(item)) say(item.name() + " is no longer waiting: it went to the phone.", Theme.WARN);
            }));
            buttons.add(remove);
            if (item.state() == State.WAITING_BLUETOOTH) {
                JButton again = Theme.button("Offer again", false);
                again.setToolTipText("After answering No on the phone: makes the phone ask once more");
                again.addActionListener(e -> act(() -> {
                    queue.offerAgain(item);
                    say("The phone will be asked again within a few seconds.", Theme.OK);
                }));
                JButton later = Theme.button("At next start", false);
                later.setToolTipText("Stop sending over Bluetooth; copy it to the phone's memory at the next start instead");
                later.addActionListener(e -> act(() -> queue.reroute(item, Route.NEXT_START)));
                buttons.add(Box.createHorizontalStrut(6));
                buttons.add(again);
                buttons.add(Box.createHorizontalStrut(6));
                buttons.add(later);
            } else if (bluetooth && on && info.kind() != Kind.JAVA_DESCRIPTION) {
                JButton now = Theme.button("Send now", false);
                now.setToolTipText("Send it over Bluetooth to the running phone instead of waiting for the next start");
                now.addActionListener(e -> act(() -> queue.reroute(item, Route.BLUETOOTH)));
                buttons.add(Box.createHorizontalStrut(6));
                buttons.add(now);
            }
            for (Component x : buttons.getComponents()) {
                if (x instanceof JButton jb) { jb.setFont(Theme.SMALL); jb.setBorder(Theme.pad(5, 12, 5, 12)); }
            }
            text.add(Box.createVerticalStrut(5));
            text.add(left(buttons));
        }
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }

    /** Where the file is going or went, in the phone's terms. */
    private String where(Item item, boolean on) {
        String when = new SimpleDateFormat("d MMM HH:mm").format(new Date(item.modified()));
        return switch (item.state()) {
            case WAITING_BLUETOOTH -> on
                    ? "→ Bluetooth: goes when the phone's Bluetooth is on and you answer Yes there"
                    : "→ Bluetooth: goes when the phone runs with its Bluetooth on";
            case WAITING_START -> "→ copied to " + folderOnPhone() + " on the phone's " + memoryName() + " at its next start";
            case SENT_BLUETOOTH -> "Received by the phone over Bluetooth (added " + when + "): Messaging – Inbox";
            case SENT_START -> "Copied to the phone (added " + when + "): " + fileManagerShort() + " – " + folderOnPhone() + " – " + item.name();
        };
    }

    private String fileManagerShort() {
        return profile.id.startsWith("n95") ? "File manager – Mass memory" : "File manager – memory card";
    }

    private interface Action { void run() throws IOException; }

    private void act(Action a) {
        try {
            a.run();
        } catch (IOException e) {
            say("That did not work: " + e.getMessage(), Theme.WARN);
        }
        refresh(true);
    }

    private void openFolder() {
        try {
            Path folder = queue.folder(State.WAITING_START);
            Files.createDirectories(folder);
            Desktop.getDesktop().open(folder.toFile());
        } catch (IOException | UnsupportedOperationException e) {
            say("The files are in " + filesDir, Theme.MUTED);
        }
    }

    // ------------------------------------------------------------------ small things

    private void say(String text, Color colour) {
        status.setForeground(colour);
        status.setText(text.isEmpty() ? " " : "<html>" + text.replace("&", "&amp;").replace("<", "&lt;") + "</html>");
    }

    private static String size(long bytes) {
        if (bytes < 1024) return bytes + " bytes";
        if (bytes < 1024 * 1024) return (bytes + 512) / 1024 + " KB";
        return String.format("%.1f MB", bytes / 1048576.0);
    }

    private static JRadioButton radio(String text) {
        JRadioButton r = new JRadioButton(text);
        r.setFont(Theme.BODY);
        r.setForeground(Theme.TEXT);
        r.setOpaque(false);
        r.setFocusPainted(false);
        return r;
    }

    private static JPanel rows() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        return p;
    }

    private static JPanel column() { return rows(); }

    /** The window's content: as wide as the window, scrolling only up and down. */
    private static final class WidthTracking extends JPanel implements javax.swing.Scrollable {
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) { return 16; }
        @Override public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) { return 200; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    private static <T extends javax.swing.JComponent> T left(T c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    private static JPanel card(JPanel content) {
        JPanel card = Theme.card();
        card.setLayout(new BorderLayout());
        card.add(content, BorderLayout.CENTER);
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        return card;
    }
}
