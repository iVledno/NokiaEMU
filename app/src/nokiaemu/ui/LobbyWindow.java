package nokiaemu.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;

import nokiaemu.util.LobbyWire;
import nokiaemu.util.Settings;

/**
 * "Play together": phones on different PCs in one lobby. One person hosts a lobby server on their PC, the
 * others connect to its address; everyone then picks or makes a lobby. The open phones of the people in a
 * lobby can call and text each other's numbers, and an answered call carries live voice and, when wanted,
 * the webcams' pictures (CallWindow).
 */
public final class LobbyWindow extends JFrame {
    private static LobbyWindow window;

    private final Settings settings = LobbyLink.settings();
    private final JTextField name = Theme.field(settings.get("name", System.getProperty("user.name", "Me")), 14);
    private final JCheckBox microphone = Theme.check("Use my microphone in lobby calls");
    private final JTextField hostPort = Theme.field(settings.get("hostPort", String.valueOf(LobbyWire.DEFAULT_PORT)), 5);
    private final JPasswordField hostPassword = new JPasswordField(10);
    private final JCheckBox askRouter = Theme.check("Ask my router to open the port (UPnP)");
    private final JButton hostButton = Theme.button("Start hosting", true);
    private final JLabel hostNote = Theme.muted(" ");
    private final JTextField address = Theme.field(settings.get("address", ""), 16);
    private final JTextField port = Theme.field(settings.get("port", String.valueOf(LobbyWire.DEFAULT_PORT)), 5);
    private final JPasswordField password = new JPasswordField(10);
    private final JButton connectButton = Theme.button("Connect", true);
    private final DefaultListModel<String> lobbyModel = new DefaultListModel<>(), memberModel = new DefaultListModel<>(), chatModel = new DefaultListModel<>();
    private final JList<String> lobbyList = list(lobbyModel), memberList = list(memberModel), chatList = list(chatModel);
    private final JTextField lobbyName = Theme.field(settings.get("lobby", "Friends"), 12);
    private final JPasswordField lobbyKey = new JPasswordField(8);
    private final JButton joinButton = Theme.button("Join or create", true), leaveButton = Theme.button("Leave", false);
    private final JLabel inLobby = Theme.heading("Nobody yet");
    private final JTextField chatLine = Theme.field("", 20);
    private final JLabel status = Theme.muted(" ");
    private List<String> lobbyNames = List.of();

    /** Shows the one window of this kind. */
    static void open(Component near) {
        if (window == null) {
            window = new LobbyWindow();
            window.setLocationRelativeTo(near);
        }
        window.setVisible(true);
        window.toFront();
    }

    LobbyWindow() {
        super("Play together – Nokia Emulator");
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setBorder(Theme.pad(20, 24, 16, 24));
        Theme.opaqueBackground(page);

        JPanel head = column();
        JLabel title = new JLabel("Play together");
        title.setFont(Theme.TITLE);
        title.setForeground(Theme.TEXT);
        head.add(title);
        head.add(Box.createVerticalStrut(2));
        head.add(Theme.muted("Phones on different PCs call and text each other, with live voice and video. One person hosts; the others connect."));
        page.add(head, BorderLayout.NORTH);

        JPanel left = column();
        JPanel you = card("You");
        you.add(row(Theme.label("Name"), name));
        microphone.setSelected(settings.getBool("microphone", true));
        microphone.setToolTipText("<html>In an answered call with a phone on another PC your microphone is sent live.<br>The call window has a mute button. Your camera is only sent when you start it there.</html>");
        you.add(row(microphone));
        left.add(you);
        left.add(Box.createVerticalStrut(12));

        JPanel host = card("Host a server on this PC");
        Theme.style(hostPassword);
        host.add(row(Theme.label("Port"), hostPort, Theme.label("Password"), hostPassword));
        askRouter.setSelected(settings.getBool("router", false));
        askRouter.setToolTipText("<html>For friends on other networks: the emulator asks your router to pass this port<br>on to this PC while you host, and takes that back when you stop.<br>Works only if UPnP is switched on in the router. Without it, forward the port by hand.</html>");
        host.add(row(askRouter));
        host.add(row(hostButton));
        host.add(row(hostNote));
        left.add(host);
        left.add(Box.createVerticalStrut(12));

        JPanel join = card("Or connect to someone's server");
        Theme.style(password);
        join.add(row(Theme.label("Address"), address, Theme.label("Port"), port));
        join.add(row(Theme.label("Password"), password, connectButton));
        left.add(join);
        left.add(Box.createVerticalGlue());

        JPanel right = column();
        JPanel lobbies = card("Lobbies on the server");
        lobbies.add(scroll(lobbyList, 330, 74));
        Theme.style(lobbyKey);
        lobbies.add(Box.createVerticalStrut(6));
        lobbies.add(row(Theme.label("Lobby"), lobbyName, Theme.label("Key"), lobbyKey));
        lobbies.add(row(joinButton, leaveButton));
        right.add(lobbies);
        right.add(Box.createVerticalStrut(12));

        JPanel room = Theme.card();
        room.setLayout(new BoxLayout(room, BoxLayout.Y_AXIS));
        room.add(row(inLobby));
        room.add(Box.createVerticalStrut(4));
        room.add(scroll(memberList, 330, 104));
        room.add(Box.createVerticalStrut(8));
        room.add(scroll(chatList, 330, 62));
        room.add(Box.createVerticalStrut(6));
        JButton send = Theme.button("Send", false);
        room.add(row(chatLine, send));
        right.add(room);

        JPanel columns = new JPanel(new GridLayout(1, 2, 16, 0));
        columns.setOpaque(false);
        columns.add(left);
        columns.add(right);
        page.add(columns, BorderLayout.CENTER);
        page.add(status, BorderLayout.SOUTH);
        setContentPane(page);

        lobbyList.addListSelectionListener(e -> {
            int i = lobbyList.getSelectedIndex();
            if (i >= 0 && i < lobbyNames.size()) lobbyName.setText(lobbyNames.get(i));
        });
        microphone.addActionListener(e -> settings.set("microphone", microphone.isSelected()));
        hostButton.addActionListener(e -> {
            if (LobbyLink.hosting()) {
                LobbyLink.disconnect();
                return;
            }
            Integer p = portOf(hostPort);
            if (p == null) return;
            settings.set("name", name.getText().strip());
            settings.set("hostPort", p);
            settings.set("router", askRouter.isSelected());
            LobbyLink.host(p, name.getText().strip(), new String(hostPassword.getPassword()), askRouter.isSelected());
        });
        connectButton.addActionListener(e -> {
            if (LobbyLink.connected() || LobbyLink.connecting()) {
                LobbyLink.disconnect();
                return;
            }
            Integer p = portOf(port);
            String a = address.getText().strip();
            if (p == null) return;
            if (a.isEmpty()) {
                status.setText("Type the address of the PC that hosts (its name or its numbers, like 203.0.113.7).");
                return;
            }
            settings.set("name", name.getText().strip());
            settings.set("address", a);
            settings.set("port", p);
            LobbyLink.connect(a, p, name.getText().strip(), new String(password.getPassword()));
        });
        joinButton.addActionListener(e -> {
            settings.set("lobby", lobbyName.getText().strip());
            LobbyLink.join(lobbyName.getText().strip(), new String(lobbyKey.getPassword()));
        });
        leaveButton.addActionListener(e -> LobbyLink.leave());
        Runnable say = () -> {
            String t = chatLine.getText().strip();
            if (t.isEmpty()) return;
            LobbyLink.say(t, true);
            chatLine.setText("");
        };
        send.addActionListener(e -> say.run());
        chatLine.addActionListener(e -> say.run());

        LobbyLink.watch(this::refresh);
        refresh();
        pack();
        setMinimumSize(getSize());
        setDefaultCloseOperation(HIDE_ON_CLOSE);      // the lobby stays joined while the window is closed
    }

    private Integer portOf(JTextField f) {
        try {
            int p = Integer.parseInt(f.getText().strip());
            if (p >= 1024 && p <= 65535) return p;
        } catch (NumberFormatException e) {
            // said below
        }
        status.setText("A port is a number from 1024 to 65535 (" + LobbyWire.DEFAULT_PORT + " is the usual one).");
        return null;
    }

    /** Brings the window in line with the lobby link. */
    private void refresh() {
        boolean hosting = LobbyLink.hosting(), connected = LobbyLink.connected(), busy = LobbyLink.connecting();
        String lobby = LobbyLink.lobby();
        hostButton.setText(hosting ? "Stop hosting" : "Start hosting");
        hostButton.setEnabled(hosting || (!connected && !busy));
        hostNote.setText(hosting ? "<html>Others connect to " + String.join(" or ", addresses()) + ", port " + LobbyLink.address().replaceAll(".*:", "")
                + ".<br>" + (LobbyLink.routerNote().isEmpty() ? "From another network: your public address, with this port (TCP)<br>forwarded to this PC in your router, or a VPN you share."
                        : wrap(LobbyLink.routerNote())) + "</html>"
                : "<html>Opens a port on this PC. Windows may ask once whether<br>to let Java through its firewall.</html>");
        connectButton.setText(connected && !hosting ? "Disconnect" : busy ? "Cancel" : "Connect");
        connectButton.setEnabled(!hosting);
        for (JComponent c : new JComponent[] {name, hostPort, hostPassword, askRouter}) c.setEnabled(!connected && !busy);
        for (JComponent c : new JComponent[] {address, port, password}) c.setEnabled(!connected && !busy);
        joinButton.setEnabled(connected);
        leaveButton.setEnabled(!lobby.isEmpty());
        chatLine.setEnabled(!lobby.isEmpty());

        List<String> names = new ArrayList<>();
        lobbyModel.clear();
        for (Map<?, ?> l : LobbyLink.lobbies()) {
            String n = LobbyWire.str(l, "name");
            names.add(n);
            lobbyModel.addElement(n + "   –   " + count(l.get("people"), "person", "people") + ", " + count(l.get("phones"), "phone", "phones")
                    + (Boolean.TRUE.equals(l.get("locked")) ? "   (key needed)" : "") + (n.equals(lobby) ? "   ← you are here" : ""));
        }
        lobbyNames = names;
        if (connected && names.isEmpty()) lobbyModel.addElement("No lobby yet – type a name below and make the first one.");

        inLobby.setText(lobby.isEmpty() ? "Not in a lobby" : "In \"" + lobby + "\"");
        memberModel.clear();
        for (Map<?, ?> m : LobbyLink.members()) {
            boolean me = m.get("id") instanceof Number id && id.intValue() == LobbyLink.myId();
            memberModel.addElement(LobbyWire.str(m, "name") + (me ? "  (you)" : ""));
            int phones = 0;
            if (m.get("phones") instanceof List<?> ps) {
                for (Object o : ps) {
                    if (!(o instanceof Map<?, ?> p)) continue;
                    phones++;
                    memberModel.addElement("      " + LobbyWire.str(p, "number") + "   " + LobbyWire.str(p, "name") + "   –   " + LobbyWire.str(p, "state"));
                }
            }
            if (phones == 0) memberModel.addElement("      no phone open");
        }
        chatModel.clear();
        for (String line : LobbyLink.chat()) chatModel.addElement(line);
        if (!chatModel.isEmpty()) chatList.ensureIndexIsVisible(chatModel.size() - 1);
        status.setText(LobbyLink.status());
    }

    /** Line breaks for a label: about fifty characters a line. */
    private static String wrap(String text) {
        StringBuilder b = new StringBuilder();
        int line = 0;
        for (String word : text.split(" ")) {
            if (line + word.length() > 50 && line > 0) {
                b.append("<br>");
                line = 0;
            }
            b.append(word).append(" ");
            line += word.length() + 1;
        }
        return b.toString().strip();
    }

    private static String count(Object n, String one, String many) {
        int v = n instanceof Number x ? x.intValue() : 0;
        return v + " " + (v == 1 ? one : many);
    }

    /** This PC's addresses on its networks (not the public one: only the router knows that). */
    static List<String> addresses() {
        List<String> out = new ArrayList<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback() || n.isVirtual()) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLinkLocalAddress() && out.size() < 3) out.add(a.getHostAddress());
                }
            }
        } catch (SocketException e) {
            // said below
        }
        if (out.isEmpty()) out.add("this PC's address");
        return out;
    }

    private static JPanel column() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        return p;
    }

    private static JPanel card(String heading) {
        JPanel c = Theme.card();
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.add(row(Theme.heading(heading)));
        c.add(Box.createVerticalStrut(4));
        return c;
    }

    private static JPanel row(Component... parts) {
        JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3));
        r.setOpaque(false);
        for (Component c : parts) r.add(c);
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        return r;
    }

    private static JList<String> list(DefaultListModel<String> model) {
        JList<String> l = new JList<>(model);
        l.setFont(Theme.SMALL);
        l.setForeground(Theme.TEXT);
        l.setBackground(new java.awt.Color(0x14161a));
        l.setSelectionBackground(Theme.ACCENT);
        l.setSelectionForeground(java.awt.Color.WHITE);
        l.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        l.setFixedCellHeight(19);
        l.setBorder(Theme.pad(3, 6, 3, 6));
        return l;
    }

    private static JScrollPane scroll(JComponent c, int w, int h) {
        JScrollPane s = new JScrollPane(c);
        s.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        s.setPreferredSize(new Dimension(w, h));
        s.setAlignmentX(Component.LEFT_ALIGNMENT);
        s.getViewport().setBackground(new java.awt.Color(0x14161a));
        return s;
    }

    /** Paints this window's content into a picture file (layout check). */
    void snapshot(Path file) throws IOException {
        JComponent c = (JComponent) getContentPane();
        BufferedImage img = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        c.paint(g);
        g.dispose();
        ImageIO.write(img, "png", file.toFile());
    }

    /** Layout check: this window and a call window, with made-up lobby data and no connection, sound or camera. */
    public static void snapshots(Path root, Path lobbyFile, Path callFile) throws IOException {
        LobbyLink.init(root);
        LobbyLink.demo();
        LobbyWindow w = new LobbyWindow();
        w.setVisible(true);
        w.snapshot(lobbyFile);
        CallWindow c = new CallWindow(w, "Bob", "Nokia 5800 XpressMusic", "0722005800", data -> { }, data -> { }, LobbyLink.settings());
        c.setVisible(true);
        c.snapshot(callFile);
    }
}
