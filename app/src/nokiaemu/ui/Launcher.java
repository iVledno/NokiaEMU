package nokiaemu.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

import nokiaemu.profile.PhoneProfile;
import nokiaemu.util.Settings;

/**
 * The phone list: every phone found under phones/, one card each, with its skins. Starting a
 * phone hides this window; the phone's "Open another phone..." menu item brings it back, so several
 * phones can be on at once (they can call and text each other, see PhoneLink).
 */
public final class Launcher extends JFrame {
    private final Path root;
    private final Settings app;

    public Launcher(Path root) {
        super("Nokia Emulator");
        this.root = root;
        this.app = new Settings(root, "app");
        LobbyLink.init(root);
        setIconImage(PhoneFrame.icon());
        // closing the list ends the app, unless phones are open: then it only goes away
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                if (PhoneLink.any()) setVisible(false);
                else System.exit(0);
            }
        });

        JPanel page = new JPanel(new BorderLayout(0, 16));
        page.setBorder(Theme.pad(22, 26, 20, 26));
        Theme.opaqueBackground(page);

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Nokia Emulator");
        title.setFont(Theme.TITLE.deriveFont(26f));
        title.setForeground(Theme.TEXT);
        head.add(title);
        head.add(Box.createVerticalStrut(2));
        head.add(Theme.muted("Real phone software, running on this PC. Choose a phone to switch it on."));
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(head, BorderLayout.CENTER);
        JButton together = Theme.button("Play together...", false);
        together.setToolTipText("<html>Lobbies: phones on different PCs call and text each other,<br>with live voice.</html>");
        together.addActionListener(e -> LobbyWindow.open(this));
        JPanel side = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 4));
        side.setOpaque(false);
        side.add(together);
        top.add(side, BorderLayout.EAST);
        page.add(top, BorderLayout.NORTH);

        List<String> problems = new ArrayList<>();
        Map<String, List<PhoneProfile>> phones = scan(root, problems);
        List<JPanel> all = new ArrayList<>();
        for (List<PhoneProfile> skins : phones.values()) all.add(phoneCard(skins));
        all.add(moreCard(phones.isEmpty()));
        Rectangle desk = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        JScrollPane scroll = new JScrollPane(rows(all, desk.width - 120), JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        Theme.style(scroll);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(40);
        page.add(scroll, BorderLayout.CENTER);

        String foot = "Version " + nokiaemu.Main.VERSION + "  ·  " + (problems.isEmpty() ? "Phones are folders in " + root.resolve("phones")
                : "Skipped: " + String.join("; ", problems));
        JLabel footLabel = Theme.muted(foot);
        if (!problems.isEmpty()) footLabel.setForeground(Theme.WARN);
        page.add(footLabel, BorderLayout.SOUTH);

        setContentPane(page);
        pack();
        if (getHeight() > desk.height) setSize(Math.min(desk.width, getWidth() + scroll.getVerticalScrollBar().getPreferredSize().width), desk.height);
        setMinimumSize(new Dimension(getWidth(), Math.min(getHeight(), 640)));
        setLocationRelativeTo(null);
    }

    /** The cards side by side, in as many rows as it takes to stay within this width. */
    private static JPanel rows(List<JPanel> cards, int width) {
        JPanel out = new JPanel();
        out.setOpaque(false);
        out.setLayout(new BoxLayout(out, BoxLayout.Y_AXIS));
        int total = 0;
        for (JPanel c : cards) total += c.getPreferredSize().width + 14;
        int fair = total / (total / width + 1);          // rows of about the same length
        JPanel row = null;
        int used = 0;
        for (JPanel c : cards) {
            int w = c.getPreferredSize().width + 14;
            if (row == null || used + w > width || used + w / 2 > fair) {
                if (row != null) out.add(Box.createVerticalStrut(14));
                row = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
                row.setOpaque(false);
                row.setAlignmentX(Component.LEFT_ALIGNMENT);
                out.add(row);
                used = 0;
            }
            row.add(c);
            used += w;
        }
        return out;
    }

    /** Phones by id, each with its usable skins (a skin whose pictures are missing is left out). */
    static Map<String, List<PhoneProfile>> scan(Path root, List<String> problems) {
        Map<String, List<PhoneProfile>> out = new LinkedHashMap<>();
        List<Path> dirs = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(root.resolve("phones"))) {
            for (Path d : ds) if (Files.isRegularFile(d.resolve("phone.json"))) dirs.add(d);
        } catch (IOException e) {
            problems.add("the phones folder cannot be read");
            return out;
        }
        dirs.sort(null);
        for (Path d : dirs) {
            PhoneProfile p;
            try {
                p = PhoneProfile.load(d);
            } catch (IllegalArgumentException e) {
                problems.add(d.getFileName() + " (" + e.getMessage() + ")");
                continue;
            }
            if (p.states.stream().anyMatch(s -> !Files.isRegularFile(s.image()))) continue;   // skin not built
            out.computeIfAbsent(p.id, k -> new ArrayList<>()).add(p);
        }
        return out;
    }

    private JPanel phoneCard(List<PhoneProfile> skins) {
        PhoneProfile first = skins.get(0);
        String wanted = app.get("skin." + first.id, "");
        PhoneProfile[] chosen = {skins.stream().filter(s -> s.dir.getFileName().toString().equals(wanted)).findFirst()
                .orElse(skins.get(skins.size() - 1))};

        JPanel card = Theme.card();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        Thumb thumb = new Thumb();
        thumb.show(chosen[0]);
        thumb.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(thumb);
        card.add(Box.createVerticalStrut(10));
        JLabel name = Theme.heading(first.name);
        name.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(name);
        JLabel about = Theme.muted(first.about);
        about.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(about);
        card.add(Box.createVerticalStrut(10));
        if (skins.size() > 1) {
            JComboBox<String> skin = new JComboBox<>();
            for (PhoneProfile s : skins) skin.addItem(s.skin);
            skin.setSelectedIndex(skins.indexOf(chosen[0]));
            skin.setFont(Theme.SMALL);
            Theme.style(skin);
            skin.setMaximumSize(new Dimension(170, 28));
            skin.setAlignmentX(Component.CENTER_ALIGNMENT);
            skin.setFocusable(false);
            skin.addActionListener(e -> {
                chosen[0] = skins.get(skin.getSelectedIndex());
                app.set("skin." + first.id, chosen[0].dir.getFileName());
                thumb.show(chosen[0]);
            });
            card.add(skin);
            card.add(Box.createVerticalStrut(10));
        }
        JButton start = Theme.button("Switch on", true);
        start.setAlignmentX(Component.CENTER_ALIGNMENT);
        start.addActionListener(e -> open(chosen[0]));
        card.add(start);
        card.add(Box.createVerticalStrut(6));
        JButton more = Theme.button("Another one", false);
        more.setAlignmentX(Component.CENTER_ALIGNMENT);
        more.setToolTipText("<html>A further " + first.name + " beside the first: its own memory, files folder and phone number.<br>"
                + "Open phones can call and text each other (their numbers are in Controls).</html>");
        more.addActionListener(e -> openAnother(chosen[0]));
        card.add(more);
        return card;
    }

    private JPanel moreCard(boolean none) {
        JPanel card = Theme.card();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        JComponent gap = new JComponent() { };
        gap.setPreferredSize(new Dimension(170, 120));
        gap.setMaximumSize(new Dimension(170, 120));
        card.add(gap);
        JLabel plus = new JLabel("+");
        plus.setFont(Theme.TITLE.deriveFont(54f));
        plus.setForeground(Theme.LINE);
        plus.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(plus);
        card.add(Box.createVerticalStrut(46));
        JLabel h = Theme.heading(none ? "No phone found" : "More phones later");
        h.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(h);
        JLabel t = Theme.muted("<html><div style='text-align:center;width:150px'>The engine also knows the first N95, the N81 and the N8. "
                + "Each needs its own firmware and a picture.</div></html>");
        t.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(t);
        card.add(Box.createVerticalStrut(46));
        return card;
    }

    /** Switches on the next copy of this phone that is not on yet (the second, third ...). */
    private void openAnother(PhoneProfile p) {
        for (int n = 2; n <= PhoneProfile.MAX_COPIES; n++) {
            PhoneProfile c;
            try {
                c = p.copy(n);
            } catch (IllegalArgumentException e) {
                break;
            }
            if (PhoneLink.running(c) == null) {
                open(c);
                return;
            }
        }
        JOptionPane.showMessageDialog(this, "All " + PhoneProfile.MAX_COPIES + " copies of this phone are on already.", "Nokia Emulator", JOptionPane.INFORMATION_MESSAGE);
    }

    private void open(PhoneProfile p) {
        PhoneFrame open = PhoneLink.running(p);
        if (open != null) {                 // this phone is on already (perhaps in its other skin)
            setVisible(false);
            open.setState(NORMAL);
            open.toFront();
            return;
        }
        try {
            PhoneFrame f = new PhoneFrame(p, root, () -> setVisible(true));
            setVisible(false);
            f.setVisible(true);
            f.startPhone();
        } catch (IOException | RuntimeException e) {
            JOptionPane.showMessageDialog(this, "The phone window could not be opened:\n" + e.getMessage(), "Nokia Emulator", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Paints this window's content into a picture file (used to check the layout). */
    public void snapshot(Path file) throws IOException {
        JComponent c = (JComponent) getContentPane();
        BufferedImage img = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        c.paint(g);
        g.dispose();
        ImageIO.write(img, "png", file.toFile());
    }

    /** A small picture of the phone in its first state. */
    private static final class Thumb extends JComponent {
        private static final int W = 170, H = 300;
        private BufferedImage img;
        private Rectangle view;
        private PhoneProfile profile;

        Thumb() {
            Dimension d = new Dimension(W, H);
            setPreferredSize(d);
            setMaximumSize(d);
        }

        void show(PhoneProfile p) {
            profile = p;
            PhoneProfile.State s = p.states.get(0);
            view = s.view();
            try {
                img = ImageIO.read(s.image().toFile());
                // halved until it is near its size here: one big reduction leaves ragged outlines
                while (img != null && (long) img.getHeight() * view.height / p.artHeight > 4L * H) img = half(img);
            } catch (IOException e) {
                img = null;
            }
            repaint();
        }

        private static BufferedImage half(BufferedImage in) {
            BufferedImage out = new BufferedImage(in.getWidth() / 2, in.getHeight() / 2, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(in, 0, 0, out.getWidth(), out.getHeight(), null);
            g.dispose();
            return out;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            if (img == null) return;
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            double scale = Math.min((double) W / view.width, (double) H / view.height);
            g.translate((W - view.width * scale) / 2, (H - view.height * scale) / 2);
            g.scale(scale, scale);
            g.translate(-view.x, -view.y);
            g.clip(view);
            g.drawImage(img, 0, 0, profile.artWidth, profile.artHeight, null);
            // a hint of a lit screen
            Rectangle sc = profile.screen;
            g.setPaint(new java.awt.GradientPaint(sc.x, sc.y, new Color(0x2b3f66), sc.x, sc.y + sc.height, new Color(0x0d1524)));
            g.fillRect(sc.x, sc.y, sc.width, sc.height);
            g.dispose();
        }
    }
}
