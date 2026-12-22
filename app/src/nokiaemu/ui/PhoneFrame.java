package nokiaemu.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.KeyEventDispatcher;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.imageio.ImageIO;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.SwingUtilities;

import nokiaemu.engine.EngineProcess;
import nokiaemu.profile.KeyDef;
import nokiaemu.profile.PhoneProfile;
import nokiaemu.qmp.QmpClient;
import nokiaemu.util.TypedText;
import nokiaemu.rfb.RfbClient;
import nokiaemu.util.GpsPosition;
import nokiaemu.util.Settings;

/**
 * The phone window: a frameless, phone-shaped window with a small tool strip beside it. Left
 * mouse presses keys or drags the phone, the right mouse button opens the menu, and the PC
 * keyboard is mapped through the profile. Owns the engine's lifecycle: start, connect with
 * retries, report failures in words, shut down.
 */
public final class PhoneFrame extends JFrame {
    private static final long CONNECT_BUDGET_MS = 120_000;
    private static final double[] ZOOMS = {1.0, 1.5, 2.0, 3.0};
    private static final String MODEM = "/machine/modem";

    private final PhoneProfile profile;
    private final PhoneView view;
    private final EngineProcess engine;
    private final Settings settings;
    private final Runnable onPhoneList;
    private final Path screenshotDir;
    private final Path filesDir;
    private final nokiaemu.util.Webcam webcam = new nokiaemu.util.Webcam();
    private final ExecutorService keyQueue = Executors.newSingleThreadExecutor(r -> daemon(r, "phone-keys"));
    private final ExecutorService lifecycle = Executors.newSingleThreadExecutor(r -> daemon(r, "phone-lifecycle"));
    private final Map<Integer, KeyDef> heldPcKeys = new HashMap<>();
    private final Map<String, JRadioButtonMenuItem> stateItems = new HashMap<>();
    private final Map<PhoneProfile.Switch, JCheckBoxMenuItem> switchItems = new HashMap<>();
    /** A key that opened a switch instead of being sent: its release is not sent either. */
    private KeyDef swallowedKey;
    private final JPopupMenu menu = new JPopupMenu();
    private final KeyEventDispatcher keyDispatcher = this::onPcKey;
    private ControlPanel controls;
    private InstallWindow installer;

    private volatile QmpClient qmp;
    private volatile RfbClient rfb;
    private volatile TvOut tv;
    private volatile boolean shuttingDown;
    static final String DEFAULT_GREETING = "Hello, this is the other side of the call. I can hear you.";
    private final nokiaemu.audio.CallAudio callAudio;
    private volatile String lastCall;             // the call as the engine last reported it; null while the phone is off
    private volatile int sentSeen = -1;           // how many of the texts the phone sent have been passed on; -1 = ask first
    private volatile boolean sentKnown = true;    // false once the engine said it has no "sent" list
    private int pollCount;
    private volatile int session;                 // bumped on every (re)start so stale callbacks are ignored
    private Point dragFrom;

    /** onPhoneList: shown as "Phone list..." in the menu and run after this phone has shut down; null = no such item. */
    public PhoneFrame(PhoneProfile profile, Path root, Runnable onPhoneList) throws IOException {
        super(profile.name);
        this.profile = profile;
        this.onPhoneList = onPhoneList;
        this.settings = new Settings(root, profile.key);
        this.view = new PhoneView(profile);
        this.engine = new EngineProcess(profile, root.resolve("engine").resolve("launch.sh"));
        this.screenshotDir = root.resolve("screenshots");
        // the first phone keeps the folder it always had; every other phone has its own inside it
        this.filesDir = profile.key.equals(profile.id) && profile.id.startsWith("n95-8gb") ? root.resolve("phone-files") : root.resolve("phone-files").resolve(profile.key);
        this.callAudio = new nokiaemu.audio.CallAudio(filesDir.resolve("calls"),
                text -> SwingUtilities.invokeLater(() -> { if (controls != null) controls.notice(text); }));
        callAudio.setEnabled(settings.getBool("callVoice", true));
        callAudio.setMicrophone(settings.getBool("callMic", false));
        callAudio.setGreeting(settings.get("callSays", DEFAULT_GREETING));
        // the call as the network sees it, twice a second: its sound is played here (CallAudio)
        // and it is what the exchange between open phones works from (PhoneLink), like the texts the phone sent
        javax.swing.Timer callPoll = new javax.swing.Timer(500, e -> {
            if (qmp == null) {
                lastCall = null;
                callAudio.update("idle");
                return;
            }
            callState(s -> {
                lastCall = s;
                // a call with another open phone has that phone's user on the other side, not the spoken sentence
                callAudio.update(PhoneLink.linked(this) ? "idle" : s);
            });
            if (++pollCount % 2 == 0) pollSent();
        });
        callPoll.start();
        LobbyLink.init(root);
        PhoneLink.add(this);

        double zoom = settings.getDouble("zoom", 1.5);
        for (double z : ZOOMS) if (z == zoom) view.setZoom(z);

        setUndecorated(true);
        setBackground(new Color(0, 0, 0, 0));
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        JPanel content = new JPanel(new BorderLayout(6, 0));
        content.setOpaque(false);
        content.add(view, BorderLayout.CENTER);
        content.add(toolStrip(), BorderLayout.EAST);
        setContentPane(content);
        setIconImage(icon());
        buildMenu();
        view.setFrameSource(() -> {
            RfbClient r = rfb;
            return r == null ? null : r.frame();
        });
        view.setKeySink(new PhoneView.KeySink() {
            @Override
            public void keyDown(KeyDef key) { sendKey(key, true); }

            @Override
            public void keyUp(KeyDef key) { sendKey(key, false); }
        });
        view.setTouchSink(this::sendTouch);
        installMouse();
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(keyDispatcher);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) { exit(false); }

            @Override
            public void windowDeactivated(WindowEvent e) { releaseAllKeys(); }
        });
        Runtime.getRuntime().addShutdownHook(new Thread(engine::stop, "engine-stop"));
        pack();
        setLocationRelativeTo(null);
    }

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    static BufferedImage icon() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(190, 195, 202));
        g.fillRoundRect(17, 2, 30, 60, 9, 9);
        g.setColor(new Color(14, 15, 17));
        g.fillRoundRect(18, 3, 28, 58, 8, 8);
        g.setColor(new Color(70, 150, 230));
        g.fillRect(21, 9, 22, 30);
        g.setColor(new Color(170, 176, 184));
        g.fillRoundRect(21, 44, 22, 12, 5, 5);
        g.setColor(new Color(14, 15, 17));
        g.fillRoundRect(28, 46, 8, 8, 3, 3);
        g.dispose();
        return img;
    }

    // ---------------------------------------------------------------- tool strip and menu

    /** The dark strip beside the phone: close, minimise, controls, slide, screenshot, menu. */
    private JPanel toolStrip() {
        JPanel strip = new JPanel() {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(new Color(0x1b, 0x1d, 0x22, 245));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g.setColor(new Color(0x3a, 0x3f, 0x4b));
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g.dispose();
            }
        };
        strip.setOpaque(false);
        strip.setLayout(new BoxLayout(strip, BoxLayout.Y_AXIS));
        strip.setBorder(Theme.pad(6, 5, 6, 5));
        strip.add(tool("", "Close the phone", () -> exit(false)));
        strip.add(tool("", "Minimise", () -> setState(ICONIFIED)));
        strip.add(Box.createVerticalStrut(10));
        strip.add(tool("", "Controls: battery, SIM, messages, sound", this::showControls));
        strip.add(tool("", "Next slide position", this::nextState));
        strip.add(tool("", "Take a screenshot (Ctrl+S)", this::screenshot));
        strip.add(tool("", "Menu", () -> menu.show(strip, -6, 150)));
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(strip, BorderLayout.NORTH);
        holder.setBorder(Theme.pad(12, 0, 0, 0));
        return holder;
    }

    private static JButton tool(String glyph, String tip, Runnable action) {
        JButton b = new JButton(glyph) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                if (getModel().isRollover()) {
                    g.setColor(getModel().isPressed() ? new Color(0x4a, 0x50, 0x5e) : new Color(0x34, 0x39, 0x45));
                    g.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                }
                g.setFont(getFont());
                g.setColor(Theme.TEXT);
                java.awt.FontMetrics fm = g.getFontMetrics();
                g.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                g.dispose();
            }
        };
        b.setFont(Theme.ICONS);
        b.setToolTipText(tip);
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusable(false);
        b.setRolloverEnabled(true);
        Dimension d = new Dimension(32, 32);
        b.setPreferredSize(d);
        b.setMinimumSize(d);
        b.setMaximumSize(d);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e -> action.run());
        return b;
    }

    private volatile CallWindow call;                // the answered lobby (or same-PC) call of this phone, if any
    private JMenu callMenu;
    private int heldCallKey;                         // Ctrl+K or Ctrl+M while it is held down

    /** A call's pictures are drawn on this phone's screen from now on; its switches are in the menu. */
    void attachCall(CallWindow c) {
        call = c;
        view.setOverlay(c::paintInPhone);
    }

    void detachCall(CallWindow c) {
        if (call != c) return;
        call = null;
        view.setOverlay(null);
    }

    void repaintScreen() { view.repaintScreen(); }

    /** The webcam this phone's live camera uses, or "" (a call then shares it without asking). */
    String liveCameraName() { return settings.getBool("webcam", false) ? settings.get("webcamName", "") : ""; }

    private void fillCallMenu() {
        callMenu.removeAll();
        CallWindow c = call;
        if (c == null) {
            JMenuItem none = new JMenuItem("No call with another PC's phone right now");
            none.setEnabled(false);
            callMenu.add(none);
            return;
        }
        callMenu.add(item((c.cameraOn() ? "Stop my camera" : "Show my camera to " + c.peer()) + "   (Ctrl+K)", c::toggleCamera));
        if (!c.local()) {
            JMenuItem mic = item((c.voice.microphoneMuted() ? "Unmute my microphone" : "Mute my microphone") + "   (Ctrl+M)", c::toggleMicrophone);
            mic.setEnabled(c.hasMicrophone());
            callMenu.add(mic);
            callMenu.add(item(c.voice.soundMuted() ? "Hear " + c.peer() + " again" : "Mute " + c.peer(), c::toggleSound));
        }
    }

    private void buildMenu() {
        menu.add(item("Controls...", this::showControls));
        menu.addSeparator();
        JMenu slide = new JMenu("Slide");
        ButtonGroup sg = new ButtonGroup();
        for (PhoneProfile.State s : profile.states) {
            JRadioButtonMenuItem it = new JRadioButtonMenuItem(s.label(), s == view.state());
            it.addActionListener(e -> setState(s));
            sg.add(it);
            slide.add(it);
            stateItems.put(s.name(), it);
        }
        menu.add(slide);
        for (PhoneProfile.Switch s : profile.switches) {
            JCheckBoxMenuItem it = new JCheckBoxMenuItem(s.label());
            it.addActionListener(e -> tap(it.isSelected() ? s.on() : s.off()));
            switchItems.put(s, it);
            menu.add(it);
        }

        JMenu zoom = new JMenu("Size");
        ButtonGroup zg = new ButtonGroup();
        for (double z : ZOOMS) {
            String label = (z == Math.rint(z) ? String.valueOf((int) z) : String.valueOf(z)) + "x";
            JRadioButtonMenuItem it = new JRadioButtonMenuItem(label, z == view.zoom());
            it.addActionListener(e -> {
                view.setZoom(z);
                settings.set("zoom", z);
                repack();
            });
            zg.add(it);
            zoom.add(it);
        }
        menu.add(zoom);

        JCheckBoxMenuItem top = new JCheckBoxMenuItem("Always on top");
        top.addActionListener(e -> setAlwaysOnTop(top.isSelected()));
        menu.add(top);
        menu.addSeparator();

        menu.add(item("Take screenshot   (Ctrl+S)", this::screenshot));
        menu.add(item("Open screenshots folder", this::openScreenshots));
        menu.add(item("TV-out window", this::showTv));
        menu.add(item("Files for the phone...", this::openFiles));
        menu.add(item("Install apps...", this::showInstaller));
        menu.add(item("Play together (lobbies)...", () -> LobbyWindow.open(this)));
        callMenu = new JMenu("Call: camera and sound");
        callMenu.addMenuListener(new javax.swing.event.MenuListener() {
            public void menuSelected(javax.swing.event.MenuEvent e) { fillCallMenu(); }
            public void menuDeselected(javax.swing.event.MenuEvent e) { }
            public void menuCanceled(javax.swing.event.MenuEvent e) { }
        });
        fillCallMenu();
        menu.add(callMenu);
        menu.add(item("Keyboard keys...", this::showKeys));
        if (profile.unlockKey() != null) menu.add(item("Unlock keys", this::unlockKeys));
        menu.addSeparator();
        menu.add(item("Restart phone", this::restartPhone));
        menu.add(item("Save phone state...", this::saveState));
        menu.add(item("Go back to saved state...", this::restoreState));
        menu.add(item("Reset phone to factory...", this::confirmReset));
        menu.addSeparator();
        if (onPhoneList != null) {
            menu.add(item("Open another phone...", onPhoneList));
            menu.add(item("Close this phone...", () -> exit(true)));
        }
        menu.add(item("Minimise", () -> setState(ICONIFIED)));
        menu.add(item("Exit", () -> exit(false)));
    }

    private static JMenuItem item(String label, Runnable action) {
        JMenuItem it = new JMenuItem(label);
        it.addActionListener(e -> action.run());
        return it;
    }

    void showControls() {
        if (controls == null) controls = new ControlPanel(this, profile, settings);
        if (!controls.isVisible()) {
            int x = getX() + getWidth() + 8;
            int screenW = getGraphicsConfiguration().getBounds().x + getGraphicsConfiguration().getBounds().width;
            if (x + controls.getWidth() > screenW) x = Math.max(0, getX() - controls.getWidth() - 8);
            controls.setLocation(x, Math.max(0, getY()));
        }
        controls.setVisible(true);
        controls.toFront();
    }

    /** The window that takes app files from the PC to the phone. */
    void showInstaller() {
        if (installer == null) installer = new InstallWindow(this, profile, filesDir, () -> qmp != null, this::restartPhone);
        if (!installer.isVisible()) {
            int x = getX() + getWidth() + 8;
            int screenW = getGraphicsConfiguration().getBounds().x + getGraphicsConfiguration().getBounds().width;
            if (x + installer.getWidth() > screenW) x = Math.max(0, getX() - installer.getWidth() - 8);
            installer.setLocation(x, Math.max(0, getY()));
        }
        installer.setVisible(true);
        installer.toFront();
    }

    /** Opens the control panel and paints it into a picture file (see SelfCheck). */
    void snapshotControls(Path file) throws IOException, InterruptedException {
        BufferedImage[] img = new BufferedImage[1];
        try {
            SwingUtilities.invokeAndWait(this::showControls);
            Thread.sleep(600);
            SwingUtilities.invokeAndWait(() -> {
                java.awt.Container c = controls.getContentPane();
                img[0] = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img[0].createGraphics();
                c.paint(g);
                g.dispose();
            });
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new IllegalStateException(e.getCause());
        }
        ImageIO.write(img[0], "png", file.toFile());
    }

    private void repack() {
        Point centre = new Point(getX() + getWidth() / 2, getY() + getHeight() / 2);
        pack();
        setLocation(Math.max(0, centre.x - getWidth() / 2), Math.max(0, centre.y - getHeight() / 2));
    }

    public boolean isPhoneConnected() { return qmp != null && rfb != null; }

    public PhoneProfile profile() { return profile; }

    PhoneProfile.State currentState() { return view.state(); }

    /** See SelfCheck. */
    public void selfCheck(Path dir, String[] keys) { SelfCheck.start(this, view, dir, keys); }

    /** Opens the window in the named slide state (an unknown name is ignored). */
    public void showState(String name) {
        for (PhoneProfile.State s : profile.states) if (s.name().equals(name)) setState(s);
    }

    private void nextState() {
        int i = profile.states.indexOf(view.state());
        setState(profile.states.get((i + 1) % profile.states.size()));
    }

    private void setState(PhoneProfile.State s) {
        PhoneProfile.State before = view.state();
        if (s == before) return;
        releaseAllKeys();
        view.setState(s);
        stateItems.get(s.name()).setSelected(true);
        repack();
        for (String code : before.codesTo(s)) tap(code);
        sendAccel(s);
    }

    /** For SelfCheck: the slide menu, and the PC keyboard's side of a key. */
    void selectState(String name) { setState(profile.state(name)); }
    void pressKey(KeyDef key, boolean down) { SwingUtilities.invokeLater(() -> sendKey(key, down)); }

    private void showKeys() {
        boolean typing = profile.has("typing");
        StringBuilder b = new StringBuilder("<html><b>" + profile.name + " keys on the PC keyboard</b><br><br><table cellpadding=2>");
        for (KeyDef k : profile.keys) {
            if (k.pcKeys().isEmpty()) continue;
            List<String> names = new ArrayList<>();
            for (int vk : k.pcKeys()) names.add((typing && vk >= KeyEvent.VK_A && vk <= KeyEvent.VK_Z ? "Ctrl+" : "") + KeyEvent.getKeyText(vk));
            b.append("<tr><td>").append(k.label()).append("</td><td>&nbsp;&nbsp;").append(String.join("  or  ", names)).append("</td></tr>");
        }
        b.append("</table>");
        if (typing) b.append("<br>Letters, space and punctuation are typed into the phone's open text box; Ctrl+V types the clipboard's text.<br>"
                + (keypad() ? "For a digit inside text hold its key down, as on the phone.<br>" : ""));
        b.append("<br>Left mouse button: press a key, or drag the phone by its body.<br>Right mouse button: the menu.</html>");
        JOptionPane.showMessageDialog(this, b.toString(), "Keys", JOptionPane.PLAIN_MESSAGE);
    }

    // ---------------------------------------------------------------- input

    private void installMouse() {
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (e.isPopupTrigger()) { popup(e); return; }
                if (SwingUtilities.isLeftMouseButton(e) && view.keyAt(e.getPoint()) == null && view.screenPoint(e.getPoint()) == null && view.onBody(e.getPoint())) {
                    dragFrom = SwingUtilities.convertPoint(view, e.getPoint(), PhoneFrame.this);
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                dragFrom = null;
                if (e.isPopupTrigger()) popup(e);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragFrom == null) return;
                Point p = e.getLocationOnScreen();
                setLocation(p.x - dragFrom.x, p.y - dragFrom.y);
            }
        };
        view.addMouseListener(m);
        view.addMouseMotionListener(m);
    }

    private void popup(MouseEvent e) {
        releaseAllKeys();
        menu.show(view, e.getX(), e.getY());
    }

    /** PC keyboard to phone keys, only while the phone window itself is the active one. */
    private boolean onPcKey(KeyEvent e) {
        if (!isActive() || menu.isVisible() || shuttingDown) return false;
        int vk = e.getKeyCode();
        if (e.getID() == KeyEvent.KEY_PRESSED) {
            if (vk == KeyEvent.VK_S && e.isControlDown()) { screenshot(); return true; }
            CallWindow inCall = call;
            if (heldCallKey == vk) return true;            // repeated by Windows while held
            if (inCall != null && e.isControlDown() && (vk == KeyEvent.VK_K || vk == KeyEvent.VK_M)) {
                heldCallKey = vk;
                if (vk == KeyEvent.VK_K) inCall.toggleCamera();
                else inCall.toggleMicrophone();
                return true;
            }
            if (vk == KeyEvent.VK_CONTEXT_MENU) { releaseAllKeys(); menu.show(view, view.getWidth() / 2, view.getHeight() / 3); return true; }
            // A phone that takes a keyboard: letters and punctuation are text for the open text box, and
            // the phone keys that had a letter (C for the camera) are pressed with Ctrl held.
            boolean typing = profile.has("typing"), letter = vk >= KeyEvent.VK_A && vk <= KeyEvent.VK_Z;
            if (e.isAltDown() || e.isMetaDown()) return false;
            if (typing && e.isControlDown() && vk == KeyEvent.VK_V) { pasteText(); return true; }
            if (e.isControlDown() && !(typing && letter)) return false;
            if (typing && !e.isControlDown()) {
                char c = e.getKeyChar();
                if (c != KeyEvent.CHAR_UNDEFINED && typedLive(c) && (letter || profile.keyForPc(vk) == null)) {
                    type(List.of(strokeFor(c)));
                    return true;
                }
            }
            KeyDef k = profile.keyForPc(vk);
            if (k == null) return false;
            if (!heldPcKeys.containsKey(vk)) {             // Windows repeats KEY_PRESSED while held
                heldPcKeys.put(vk, k);
                view.setPressed(k.name(), true);
                sendKey(k, true);
            }
            return true;
        }
        if (e.getID() == KeyEvent.KEY_RELEASED) {
            if (heldCallKey == vk) {
                heldCallKey = 0;
                return true;
            }
            KeyDef k = heldPcKeys.remove(vk);
            if (k == null) return false;
            view.setPressed(k.name(), false);
            sendKey(k, false);
            return true;
        }
        return false;
    }

    /** The clipboard's text, typed into the phone's open text box. */
    private void pasteText() {
        String text;
        try {
            text = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
        } catch (Exception e) {
            return;                                  // nothing on the clipboard that is text
        }
        if (text == null || text.isEmpty()) return;
        if (text.length() > MAX_PASTE) text = text.substring(0, MAX_PASTE);
        type(qwerty() ? TypedText.qwertyStrokesFor(text) : TypedText.strokesFor(text, keypad()));
    }

    /** True for a phone with number keys of its own. */
    private boolean keypad() { return profile.keyForPc(KeyEvent.VK_5) != null; }

    /** True for a phone with a letter keyboard of its own: its keys write other characters than a keyboard plugged into a phone. */
    private boolean qwerty() { return profile.has("qwerty"); }

    private TypedText.Stroke strokeFor(char c) { return qwerty() ? TypedText.qwertyStrokeFor(c) : TypedText.strokeFor(c, keypad()); }

    private boolean typedLive(char c) { return qwerty() ? c != '\n' && TypedText.qwertyStrokeFor(c) != null : TypedText.typedLive(c, keypad()); }

    /** A longer paste would keep the phone's keys busy for minutes. */
    private static final int MAX_PASTE = 500;

    /** Presses the keys of typed text, in order with all other key presses. Timings: see TypedText. */
    private void type(List<TypedText.Stroke> strokes) {
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            if (q == null) return;
            try {
                for (TypedText.Stroke s : strokes) {
                    switch (s.how()) {
                        case TAP -> press(q, s.qcode(), 60);
                        case CAPS -> { press(q, "caps_lock", 60); press(q, s.qcode(), 60); press(q, "caps_lock", 60); }
                        case HELD -> press(q, s.qcode(), 1100);
                        case SHIFT_TAP -> { press(q, "shift", 60); Thread.sleep(120); press(q, s.qcode(), 60); }
                        case FN_TAP -> { press(q, "alt_r", 60); Thread.sleep(120); press(q, s.qcode(), 60); }
                        case SHIFT_HELD -> {
                            q.keyDown("shift");
                            try {
                                Thread.sleep(1300);          // shorter, and the phone opens its edit menu when Shift comes up
                                press(q, s.qcode(), 60);
                                Thread.sleep(100);
                            } finally {
                                q.keyUp("shift");
                            }
                            Thread.sleep(150);
                        }
                    }
                }
            } catch (IOException e) {
                // see sendKey
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private static void press(QmpClient q, String qcode, int ms) throws IOException, InterruptedException {
        q.keyDown(qcode);
        try {
            Thread.sleep(ms);
        } finally {
            q.keyUp(qcode);
        }
        Thread.sleep(40);
    }

    /** Lets go of everything held, so no key stays down on the phone when focus moves away. */
    private void releaseAllKeys() {
        view.releaseMouseKey();
        heldCallKey = 0;
        for (KeyDef k : new ArrayList<>(heldPcKeys.values())) sendKey(k, false);
        heldPcKeys.clear();
        view.clearPressed();
    }

    /** How long a two-stage key rests on its first stage before the second goes down. */
    private static final int HALF_PRESS_MS = 500;

    private void sendKey(KeyDef key, boolean down) {
        if (!down && key == swallowedKey) { swallowedKey = null; return; }
        if (down && qmp != null) for (PhoneProfile.Switch s : profile.switches) {
            JCheckBoxMenuItem it = switchItems.get(s);
            if (!key.name().equals(s.opensWith()) || it.isSelected()) continue;
            it.setSelected(true);
            swallowedKey = key;
            tap(s.on());
            return;
        }
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            if (q == null) return;
            try {
                String half = key.halfQcode();
                if (down) {
                    if (half != null) {             // a two-stage key: the phone focuses on the first stage
                        q.keyDown(half);
                        Thread.sleep(HALF_PRESS_MS);
                    }
                    q.keyDown(key.qcode());
                } else {
                    q.keyUp(key.qcode());
                    if (half != null) q.keyUp(half);
                }
            } catch (IOException e) {
                // a dead link is reported by the screen connection; a refused key is not worth a dialog
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    /**
     * Opens the phone's key lock as its owner would: left soft key ("Unlock"), then the phone's second key. A dark screen
     * takes the first press only to light up, so an arrow key goes first: it does nothing on locked keys.
     */
    void unlockKeys() {
        KeyDef wake = profile.key("up"), unlock = profile.key("lsk"), second = profile.unlockKey();
        if (unlock == null || second == null) return;
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            if (q == null) return;
            try {
                for (KeyDef k : wake == null ? List.of(unlock, second) : List.of(wake, unlock, second)) {
                    q.keyDown(k.qcode());
                    Thread.sleep(150);
                    q.keyUp(k.qcode());
                    Thread.sleep(k == wake ? 1500 : 600);          // the phone asks "Unlock keypad?" before it takes the second key
                }
            } catch (IOException e) {
                // see sendKey
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    /** The mouse as a finger on the touch screen. */
    private void sendTouch(int x, int y, Boolean down) {
        int ax = Math.round(x * 32767f / Math.max(1, profile.screen.width - 1)), ay = Math.round(y * 32767f / Math.max(1, profile.screen.height - 1));
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            if (q == null) return;
            try {
                q.pointer(ax, ay, down);
            } catch (IOException e) {
                // see sendKey
            }
        });
    }

    /** Tells the phone's accelerometer how the phone is held in this position. */
    private void sendAccel(PhoneProfile.State s) {
        if (s.accel() == null) return;
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            if (q == null) return;
            try {
                q.qomSet("/machine/sensor", "accel", s.accel());
            } catch (IOException e) {
                // an engine without the sensor, or a dead link
            }
        });
    }

    private void tap(String qcode) {
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            if (q == null) return;
            try {
                q.keyDown(qcode);
                Thread.sleep(150);
                q.keyUp(qcode);
            } catch (IOException e) {
                // see sendKey
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    // ---------------------------------------------------------------- the phone's surroundings

    /** Covers or uncovers the phone's proximity sensor (the engine's sensor switch 1). Returns null, or why it could not. */
    String setProximity(boolean covered) {
        if (qmp == null) return "The phone is not running yet.";
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            if (q == null) return;
            try {
                q.qomSetInt("/machine/sensor", "switches", covered ? 2 : 0);
            } catch (IOException e) {
                // an engine without the sensor, or a dead link
            }
        });
        return null;
    }

    /** Tells the phone its battery level and whether the charger is in. Returns null, or why it could not. */
    String setBattery(int percent, boolean charger) {
        int pct = Math.max(0, Math.min(100, percent));
        String state = charger ? (pct >= 100 ? "full" : "charging") : "discharging";
        return modemSet("battery", pct + "," + (charger ? 1 : 0) + "," + state);
    }

    /**
     * Full signal bars, for the phones that show none by themselves (profile feature "signal"): the engine's
     * modem never reports a strength. NET_RSSI_IND of the network service (0x0A 0x1E): 100 percent, -60 dBm,
     * to the telephony module's channel 7.
     */
    private void sendSignal() {
        if (profile.has("signal")) modemSet("isi", "07 0A 1E 64 3C");
    }

    /** Hands the phone an incoming text message (an SMS-DELIVER as hex). Returns null, or why it could not. */
    String deliverSms(String pduHex) {
        return modemSet("sms", pduHex);
    }

    /**
     * Plays the network's side of a voice call: "incoming NUMBER" rings the phone, "answer" picks up the
     * phone's outgoing call, "hangup" ends or rejects the call. {@code done} gets null, or why the phone
     * refused, on the event thread.
     */
    void callCommand(String command, java.util.function.Consumer<String> done) {
        if (qmp == null) {
            done.accept("The phone is not running yet.");
            return;
        }
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            String error = null;
            try {
                if (q == null) error = "The phone is not running yet.";
                else q.qomSet(MODEM, "call", command);
            } catch (QmpClient.QmpCommandException e) {
                error = nokiaemu.util.CallText.refusal(e.getMessage());
            } catch (IOException e) {
                error = "The link to the phone broke.";
            }
            String result = error;
            SwingUtilities.invokeLater(() -> done.accept(result));
        });
    }

    private void screenChanged() {
        view.repaint();
        TvOut t = tv;
        if (t != null) t.repaint();
    }

    /** The television on the TV-out cable: the phone's screen, large, in a window of its own. */
    private void showTv() {
        TvOut t = tv;
        if (t != null && t.isDisplayable()) {
            t.toFront();
            return;
        }
        tv = t = new TvOut(profile.name, () -> {
            RfbClient r = rfb;
            return r == null ? null : r.frame();
        }, () -> view.state().rotation(), icon());
        t.setVisible(true);
    }

    /** The folder shared with the phone: phone-files. */
    Path filesDir() { return filesDir; }

    /** The sound of calls, played by this PC. */
    nokiaemu.audio.CallAudio callAudio() { return callAudio; }

    /** Reads the call as the network sees it: "idle", or "dialing|alerting|incoming|active|held|ending NUMBER". */
    void callState(java.util.function.Consumer<String> result) {
        if (qmp == null) return;
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            if (q == null) return;
            try {
                String state = q.qomGet(MODEM, "call");
                SwingUtilities.invokeLater(() -> result.accept(state));
            } catch (IOException e) {
                // an engine without call support, or a dead link: nothing to show
            }
        });
    }

    /** This phone's own telephone number: what another open phone dials to reach it, and what that phone sees. */
    String number() { return settings.get("myNumber", nokiaemu.util.PhoneExchange.defaultNumber(profile.id, profile.copy)); }

    String phoneName() { return profile.name; }

    /** The engine this phone runs on, as a name for the exchange (two skins of one phone share it). */
    String linkId() { return String.valueOf(profile.qmpPort); }

    String lastCall() { return qmp == null ? null : lastCall; }

    /** A line for the controls window's status row, if that window is open. */
    /**
     * The PC's webcam as the phone's camera, on or off (Controls – Camera). On: started now when the phone is up,
     * and again after every start of the phone. Returns what went wrong, or null.
     */
    String setWebcam(boolean on, String camera) {
        settings.set("webcam", on);
        if (camera != null) settings.set("webcamName", camera);
        webcam.stop();
        if (!on || qmp == null) return null;
        return startWebcam();
    }

    boolean webcamRunning() { return webcam.running(); }

    private String startWebcam() {
        String camera = settings.get("webcamName", "");
        try {
            if (camera.isBlank()) {
                List<String> found = nokiaemu.util.Webcam.cameras();
                if (found.isEmpty()) return "No webcam was found on this PC.";
                camera = found.get(0);
            }
            webcam.start(camera, nokiaemu.util.Webcam.ffmpegCommand(camera), engine.liveCameraCommand(nokiaemu.util.Webcam.WIDTH, nokiaemu.util.Webcam.HEIGHT),
                    line -> SwingUtilities.invokeLater(() -> notice(webcamSays(line))));
            return null;
        } catch (IOException | IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    private static String webcamSays(String line) {
        if (line.equals("ended")) return "The webcam picture stopped. Is another program using the camera? Tick the box again to retry.";
        if (line.startsWith("the first picture")) return "The phone's camera now shows the webcam. Open Camera on the phone.";
        if (line.startsWith("live picture into")) return "Webcam started...";
        return capitalFirst(line);
    }

    private static String capitalFirst(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    void notice(String text) {
        if (controls != null) controls.notice(text);
    }

    /** Asks the modem for the texts the phone sent ("COUNT TPDU..") and passes new ones to the exchange. */
    private void pollSent() {
        if (!sentKnown) return;
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            if (q == null) return;
            try {
                String s = q.qomGet(MODEM, "sent");
                SwingUtilities.invokeLater(() -> sentChanged(s));
            } catch (QmpClient.QmpCommandException e) {
                sentKnown = false;      // an older engine: texts go nowhere, as before
            } catch (IOException e) {
                // a dead link is reported by the screen connection
            }
        });
    }

    private void sentChanged(String answer) {
        String[] parts = answer.strip().split("\\s+");
        int count;
        try {
            count = Integer.parseInt(parts[0]);
        } catch (NumberFormatException e) {
            return;
        }
        if (sentSeen < 0 || count < sentSeen) sentSeen = count;      // just started: what was sent before is history
        int fresh = Math.min(count - sentSeen, parts.length - 1);
        sentSeen = count;
        for (int i = parts.length - fresh; i < parts.length; i++) PhoneLink.sent(this, parts[i]);
    }

    private String modemSet(String property, String value) {
        if (qmp == null) return "The phone is not running yet.";
        keyQueue.execute(() -> {
            QmpClient q = qmp;
            if (q == null) return;
            try {
                q.qomSet(MODEM, property, value);
            } catch (IOException e) {
                // a dead link is reported by the screen connection
            }
        });
        return null;
    }

    // ---------------------------------------------------------------- lifecycle

    /** Starts the phone. Call once after the window is shown. */
    public void startPhone() { restart(null); }

    /** Restarts the phone with the current settings (SIM, sound, clock, GPS position). */
    public void restartPhone() { restart(null); }

    private void confirmReset() {
        int a = JOptionPane.showConfirmDialog(this,
                "Reset the phone to factory state?\n\nThis deletes everything stored on the phone (both its drives):\ninstalled apps, settings, messages and files."
                + (profile.unlockKey() == null ? "" : "\n\nA factory-new phone locks its keys after an idle minute. To open the lock\n" + profile.unlockText() + ",\nor use \"Unlock keys\" in the menu."),
                "Reset phone", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (a == JOptionPane.OK_OPTION) restart("--reset");
    }

    private void saveState() {
        int a = JOptionPane.showConfirmDialog(this,
                "Save the phone as it is now?\n\nThe phone restarts. Later, \"Go back to saved state\" returns it to this moment,\nfor example after trying out settings. An earlier saved state is replaced.",
                "Save phone state", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (a == JOptionPane.OK_OPTION) restart("--save");
    }

    private void restoreState() {
        int a = JOptionPane.showConfirmDialog(this,
                "Go back to the saved phone state?\n\nEverything done on the phone since it was saved is lost.",
                "Go back to saved state", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (a == JOptionPane.OK_OPTION) restart("--restore");
    }

    private void restart(String drives) {
        boolean reset = "--reset".equals(drives);
        if (shuttingDown) return;
        int my = ++session;
        sentSeen = -1;
        sentKnown = true;
        releaseAllKeys();
        view.setShowScreen(false);
        view.setStatus(reset ? "Resetting phone..." : drives != null ? "Copying the phone's drives..." : "Starting phone...", List.of("This takes up to a minute.", "Right-click the phone for the menu."));
        boolean clockNow = settings.getBool("clockNow", false) || reset;
        EngineProcess.Options o = new EngineProcess.Options(
                settings.getBool("sim", true) ? settings.get("operator", "Nokia") : null, settings.getBool("sound", true), clockNow, filesDir,
                settings.getBool("gps", true) ? settings.get("gpsPosition", GpsPosition.DEFAULT) : null);
        if (profile.has("wlan") && settings.getBool("wlanNearby", false)) {
            // the phone reads the list at every search: bring it up to date while it starts
            Thread t = new Thread(() -> nokiaemu.util.WlanNetworks.update(filesDir.resolve("wlan-networks.json"), true,
                    settings.get("wlanKey", nokiaemu.util.WlanNetworks.DEFAULT_KEY)), "wlan-networks");
            t.setDaemon(true);
            t.start();
        }
        if (profile.has("radio")) {
            try {
                nokiaemu.util.RadioStations.ensure(filesDir.resolve("radio-stations.txt"));
            } catch (IOException e) {
                // without the list the phone's tuner uses its built-in stations
            }
        }
        lifecycle.execute(() -> run(my, drives, o));
    }

    private void run(int my, String drives, EngineProcess.Options o) {
        disconnect(true);
        try {
            engine.start(drives, o);
        } catch (IOException e) {
            fail(my, "The phone could not start", List.of(e.getMessage()));
            return;
        }
        if (o.clockNow()) settings.set("clockNow", false);          // a one-off request, now carried out
        long deadline = System.currentTimeMillis() + CONNECT_BUDGET_MS;
        while (my == session && !shuttingDown) {
            String err = engine.engineError();
            if (err != null) { fail(my, "The phone could not start", List.of(err)); return; }
            if (!engine.isAlive()) { fail(my, "The phone engine stopped while starting", explainLog()); return; }
            if (System.currentTimeMillis() > deadline) {
                fail(my, "The phone did not answer in time", explainLog());
                engine.stop();
                return;
            }
            if (!engine.launched()) { sleep(200); continue; }   // never connect to a left-over engine that is being stopped
            QmpClient q = new QmpClient("127.0.0.1", profile.qmpPort);
            RfbClient r = new RfbClient("127.0.0.1", 5900 + profile.vncDisplay, this::screenChanged, why -> onScreenLost(my, why));
            try {
                q.connect();
                r.connect();
            } catch (IOException e) {
                q.close();
                r.close();
                sleep(400);
                continue;
            }
            if (my != session || shuttingDown) { q.close(); r.close(); return; }
            qmp = q;
            rfb = r;
            SwingUtilities.invokeLater(() -> {
                if (my != session) return;
                view.setShowScreen(true);
                for (JCheckBoxMenuItem it : switchItems.values()) it.setSelected(false);     // as the phone's software starts out
            });
            if (profile.has("camera") && settings.getBool("webcam", false)) {
                String why = startWebcam();
                if (why != null) SwingUtilities.invokeLater(() -> notice(why));
            }
            // the battery the user last chose, once the phone's software is up far enough to listen
            sleep(30_000);
            if (my == session && !shuttingDown) setBattery(settings.getInt("battery", 80), settings.getBool("charger", false));
            if (my == session && !shuttingDown) sendSignal();
            // The phone starts in the first state's position; a slide signal sent while it is still
            // starting is lost, so the window's position is sent now that the phone is up.
            // The phone only acts on a change, so the first position is sent before the wanted one.
            sleep(15_000);
            if (my == session && !shuttingDown) sendAccel(view.state());
            if (my == session && !shuttingDown) sendSignal();   // again, for a phone that was slow to start
            PhoneProfile.State now = view.state(), start = profile.states.get(0);
            String first = now.leaveKey() != null ? now.leaveKey() : start.enterKey(), enter = now.enterKey();
            if (my == session && !shuttingDown && enter != null && first != null && !enter.equals(first)) {
                tap(first);
                sleep(2_000);
                if (my == session && !shuttingDown && enter.equals(view.state().enterKey())) tap(enter);
            }
            return;
        }
    }

    /** The log lines worth showing, with the failures we can name put into words. */
    private List<String> explainLog() {
        List<String> lines = new ArrayList<>(engine.lastLogLines(8));
        String all = String.join("\n", engine.lastLogLines(60));
        if (all.contains("Address already in use") || all.contains("Failed to find an available port")) {
            lines.add(0, "Port " + (5900 + profile.vncDisplay) + " or " + profile.qmpPort + " is already in use by another program. Close it, or change the ports in phone.json.");
        }
        if (all.contains("PulseAudio") || all.contains("pulseaudio")) {
            lines.add(0, "The sound connection to Windows failed. Open Controls, switch the phone's sound off and restart the phone.");
        }
        if (lines.isEmpty()) lines.add("The engine printed nothing. Is the WSL distribution \"" + profile.wslDistro + "\" installed?");
        return lines;
    }

    private void onScreenLost(int my, String why) {
        if (my != session || shuttingDown) return;
        lifecycle.execute(() -> {
            if (my != session || shuttingDown) return;
            disconnect(false);
            sleep(600);                                  // let the engine's last lines arrive
            List<String> lines = new ArrayList<>();
            lines.add(engine.isAlive() ? "The engine is still running but " + why + "." : "The phone engine exited (the phone was switched off, or the engine stopped).");
            lines.addAll(engine.lastLogLines(6));
            lines.add("Right-click and choose Restart phone.");
            fail(my, "The phone stopped", lines);
            engine.stop();
        });
    }

    private void fail(int my, String title, List<String> lines) {
        SwingUtilities.invokeLater(() -> {
            if (my != session) return;
            releaseAllKeys();
            view.setShowScreen(false);
            view.setStatus(title, lines);
        });
    }

    /** Drops both links; with quit, asks the engine to exit first and stops it. */
    private void disconnect(boolean quit) {
        webcam.stop();                              // it writes into the phone's memory: never while the phone is off
        QmpClient q = qmp;
        RfbClient r = rfb;
        qmp = null;
        rfb = null;
        if (r != null) r.close();
        if (q != null) {
            if (quit) q.quit();
            q.close();
        }
        if (quit) {
            if (q != null) engine.waitForExit(3000);
            engine.stop();
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Shuts the phone down (a power cut, like pulling the battery), then ends the app or goes back to the phone list. */
    private void exit(boolean toPhoneList) {
        if (shuttingDown) return;
        shuttingDown = true;
        session++;
        releaseAllKeys();
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(keyDispatcher);
        if (controls != null) controls.dispose();
        if (tv != null) tv.dispose();
        callAudio.close();
        setVisible(false);
        PhoneLink.remove(this);
        boolean last = !PhoneLink.any();
        Thread t = new Thread(() -> {
            disconnect(true);
            if (toPhoneList && onPhoneList != null) {
                SwingUtilities.invokeLater(() -> {
                    dispose();
                    onPhoneList.run();
                });
            } else if (!last) {
                SwingUtilities.invokeLater(this::dispose);      // other phones are still on: only this one goes
            } else {
                System.exit(0);
            }
        }, "phone-exit");
        t.start();
    }

    // ---------------------------------------------------------------- screenshots

    private void screenshot() {
        RfbClient r = rfb;
        BufferedImage f = r == null ? null : r.frame();
        if (f == null) {
            JOptionPane.showMessageDialog(this, "The phone screen is not on yet.", "Screenshot", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        BufferedImage copy = new BufferedImage(f.getWidth(), f.getHeight(), BufferedImage.TYPE_INT_RGB);
        copy.getGraphics().drawImage(f, 0, 0, null);
        try {
            Files.createDirectories(screenshotDir);
            Path out = screenshotDir.resolve(profile.key + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")) + ".png");
            if (!ImageIO.write(copy, "png", out.toFile())) throw new IOException("no PNG writer");
            view.setToolTipText("Saved " + out.getFileName());
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "The screenshot could not be saved in\n" + screenshotDir + "\n\n" + e.getMessage(), "Screenshot", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** The PC folder exchanged with the phone's memory at each start (engine/launch.sh --files). */
    private void openFiles() {
        Path in = filesDir.resolve("to-phone");
        try {
            Files.createDirectories(in);
            Files.createDirectories(filesDir.resolve("from-phone"));
            if (profile.has("camera")) {
                Files.createDirectories(filesDir.resolve("camera"));
                Files.createDirectories(filesDir.resolve("camera-front"));
            }
            if (profile.has("bluetooth")) {
                Files.createDirectories(filesDir.resolve("bluetooth"));
                Files.createDirectories(filesDir.resolve("bluetooth-send"));
            }
            Desktop.getDesktop().open(filesDir.toFile());
        } catch (IOException | UnsupportedOperationException e) {
            // the folder's place is in the message below either way
        }
        JOptionPane.showMessageDialog(this, "Put pictures, music, videos or other files in\n" + in
                + "\n\nAt the next start of the phone (Restart phone) they are copied to its mass memory (E:):\n"
                + "pictures to Images, music to Sounds, videos to Videos, the rest to Others.\n"
                + "Copied files move to the \"sent\" folder. The phone's own folders (your photos too) are copied out to \"from-phone\"."
                + (!profile.has("camera") ? "" : "\n\n"
                + "A picture put in the \"camera\" folder is what the phone's camera sees and photographs;\n"
                + "one in \"camera-front\" is what its front camera sees (Camera > Options > Use secondary camera).")
                + (!profile.has("bluetooth") ? "" : "\n"
                + "What the phone sends over Bluetooth to \"My PC\" appears in the \"bluetooth\" folder straight away.\n"
                + "A file put in \"bluetooth-send\" is sent to the phone while its Bluetooth is on: the phone asks whether to receive it.")
                + (!profile.has("radio") ? "" : "\n"
                + "\"radio-stations.txt\" lists the FM stations the phone's Radio finds (read when the phone starts; there is no sound)."),
                "Files for the phone", JOptionPane.INFORMATION_MESSAGE);
    }

    private void openScreenshots() {
        try {
            Files.createDirectories(screenshotDir);
            Desktop.getDesktop().open(screenshotDir.toFile());
        } catch (IOException | UnsupportedOperationException e) {
            JOptionPane.showMessageDialog(this, "Screenshots are saved in\n" + screenshotDir, "Screenshots", JOptionPane.INFORMATION_MESSAGE);
        }
    }
}
