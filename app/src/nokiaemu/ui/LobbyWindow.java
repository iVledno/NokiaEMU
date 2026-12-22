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
    private final JTextField newLobby = Theme.field(settings.get("lobby", "Friends"), 12);
    private final JPasswordField hostPassword = new JPasswordField(10);
    private final JCheckBox askRouter = Theme.check("Friends outside my home network can join (asks my router)");
    private final JButton hostButton = Theme.button("Create lobby", true);
    private final JLabel hostNote = Theme.muted(" ");
    private final JTextField inviteShown = Theme.field("", 14);
    private final JButton copyInvite = Theme.button("Copy", false);
    private final DefaultListModel<String> foundModel = new DefaultListModel<>();
    private final JList<String> foundList = list(foundModel);
    private final JTextField address = Theme.field(settings.get("address", ""), 16);
    private final JPasswordField password = new JPasswordField(10);
    private final JButton connectButton = Theme.button("Join", true);
    private List<nokiaemu.util.LobbyBeacon.Found> found = List.of();
    private nokiaemu.util.LobbyBeacon.Finder finder;
    private boolean filling;
    private String chosen = "";                     // the found lobby that was clicked, by address: the list's order can change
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

        status.putClientProperty("html.disable", Boolean.TRUE);
        inLobby.putClientProperty("html.disable", Boolean.TRUE);
        JPanel head = column();
        JLabel title = new JLabel("Play together");
        title.setFont(Theme.TITLE);
        title.setForeground(Theme.TEXT);
        head.add(title);
        head.add(Box.createVerticalStrut(2));
        head.add(Theme.muted("Phones on different PCs call and text each other, with live voice and video. One person makes a lobby; the others see it in their list, or type its invite code."));
        page.add(head, BorderLayout.NORTH);

        JPanel left = column();
        JPanel you = card("You");
        you.add(row(Theme.label("Name"), name));
        microphone.setSelected(settings.getBool("microphone", true));
        microphone.setToolTipText("<html>In an answered call with a phone on another PC your microphone is sent live.<br>Ctrl+M mutes it. Your camera is only sent when you start it (Ctrl+K in the phone window).</html>");
        you.add(row(microphone));
        left.add(you);
        left.add(Box.createVerticalStrut(12));

        JPanel host = card("Create a lobby");
        Theme.style(hostPassword);
        host.add(row(Theme.label("Lobby name"), newLobby));
        host.add(row(Theme.label("Password"), hostPassword));
        askRouter.setSelected(settings.getBool("router", false));
        askRouter.setToolTipText("<html>The emulator asks your router to pass the lobby's port on to this PC while the lobby is open,<br>and takes that back when you close it. Works if UPnP is switched on in the router.<br>Without it friends on other networks cannot reach the lobby unless you forward the port by hand<br>or share a VPN.</html>");
        host.add(row(askRouter));
        host.add(row(hostButton));
        inviteShown.setEditable(false);
        inviteShown.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.BOLD, 13));
        host.add(row(Theme.label("Invite code"), inviteShown, copyInvite));
        host.add(row(hostNote));
        left.add(host);
        left.add(Box.createVerticalStrut(12));

        JPanel join = card("Join a lobby");
        Theme.style(password);
        join.add(row(Theme.muted("Lobbies on your network show up here by themselves:")));
        join.add(scroll(foundList, 330, 62));
        join.add(Box.createVerticalStrut(6));
        join.add(row(Theme.label("or invite code / address"), address));
        join.add(row(Theme.label("Password"), password, connectButton));
        left.add(join);
        left.add(Box.createVerticalGlue());

        JPanel right = column();
        JPanel lobbies = card("Lobbies on this server");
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
            String lobby = newLobby.getText().strip();
            if (lobby.isEmpty()) {
                status.setText("Give the lobby a name.");
                return;
            }
            settings.set("name", name.getText().strip());
            settings.set("lobby", lobby);
            settings.set("router", askRouter.isSelected());
            LobbyLink.create(name.getText().strip(), lobby, new String(hostPassword.getPassword()), askRouter.isSelected());
        });
        copyInvite.addActionListener(e -> {
            if (inviteShown.getText().isBlank()) return;
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(inviteShown.getText()), null);
            status.setText("The invite code is copied. Send it to your friend, with the password.");
        });
        foundList.addListSelectionListener(e -> {
            int i = foundList.getSelectedIndex();
            if (!filling && i >= 0 && i < found.size()) {
                chosen = found.get(i).key();
                address.setText(found.get(i).key());
                status.setText(found.get(i).password() ? "Type the lobby's password and press Join." : "Press Join.");
                password.requestFocusInWindow();
            }
        });
        foundList.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                int i = foundList.locationToIndex(e.getPoint());
                if (foundList.isEnabled() && e.getClickCount() == 2 && i >= 0 && i < found.size() && !found.get(i).password()) connectButton.doClick();
            }
        });
        password.addActionListener(e -> connectButton.doClick());
        connectButton.addActionListener(e -> {
            if (LobbyLink.connected() || LobbyLink.connecting()) {
                LobbyLink.disconnect();
                return;
            }
            String a = address.getText().strip();
            if (a.isEmpty()) {
                status.setText("Click a lobby in the list, or type the invite code your friend sent you.");
                return;
            }
            String[] where = target(a);
            if (where == null) {
                status.setText("That is not an invite code (twelve letters and digits, like 7K2M-Q0FA-9XTB) or an address.");
                return;
            }
            settings.set("name", name.getText().strip());
            settings.set("address", a);
            LobbyLink.joinAt(where[0], Integer.parseInt(where[1]), name.getText().strip(), new String(password.getPassword()));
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
        addWindowListener(new java.awt.event.WindowAdapter() {      // looking for lobbies only while the window is on screen
            @Override
            public void windowOpened(java.awt.event.WindowEvent e) { look(true); }
            @Override
            public void windowActivated(java.awt.event.WindowEvent e) { look(true); }
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) { look(false); }
        });
        pack();
        setMinimumSize(getSize());
        setDefaultCloseOperation(HIDE_ON_CLOSE);      // the lobby stays joined while the window is closed
    }

    private void look(boolean on) {
        if (on && finder == null) {
            finder = new nokiaemu.util.LobbyBeacon.Finder(list -> javax.swing.SwingUtilities.invokeLater(() -> {
                found = list;
                refresh();
            }));
        } else if (!on && finder != null) {
            finder.stop();
            finder = null;
        }
    }

    /** Host and port from what was typed: an invite code, "address:port" or an address (then the usual port). */
    static String[] target(String typed) {
        String t = typed.strip();
        nokiaemu.util.InviteCode.Target code = nokiaemu.util.InviteCode.parse(t);
        if (code != null) return new String[] {code.host(), String.valueOf(code.port())};
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([A-Za-z0-9._-]+)(?::(\\d{2,5}))?$").matcher(t);
        if (!m.matches() || t.replace("-", "").matches("[0-9A-Za-z]{12}") && !t.contains(".")) return null;
        int p = m.group(2) == null ? LobbyWire.DEFAULT_PORT : Integer.parseInt(m.group(2));
        return p >= 1 && p <= 65535 ? new String[] {m.group(1), String.valueOf(p)} : null;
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
        hostButton.setText(hosting ? "Close my lobby" : "Create lobby");
        hostButton.setEnabled(hosting || (!connected && !busy));
        String code = hosting ? LobbyLink.inviteCode() : "";
        inviteShown.setText(code);
        copyInvite.setEnabled(!code.isEmpty());
        hostNote.setText(!hosting ? "<html>The lobby shows up on the other PCs of your network.<br>Windows may ask once whether to let Java through its firewall: allow it.</html>"
                : "<html>PCs on your network see the lobby in their list.<br>" + (LobbyLink.inviteIsPublic() ? "The invite code works from anywhere on the internet."
                        : LobbyLink.routerNote().isEmpty() ? "The invite code works on your network (or a VPN you share).<br>For friends elsewhere tick the box above before creating."
                                : wrap(LobbyLink.routerNote().replace("&", "&amp;").replace("<", "&lt;"))) + "</html>");
        connectButton.setText(connected && !hosting ? "Leave" : busy ? "Cancel" : "Join");
        connectButton.setEnabled(!hosting);
        for (JComponent c : new JComponent[] {name, newLobby, hostPassword, askRouter}) c.setEnabled(!connected && !busy);
        for (JComponent c : new JComponent[] {address, password, foundList}) c.setEnabled(!connected && !busy);
        filling = true;
        foundModel.clear();
        for (nokiaemu.util.LobbyBeacon.Found x : found) {
            foundModel.addElement(x.lobby() + "   –   hosted by " + x.host() + ", " + count(x.people(), "person", "people") + (x.password() ? "   (password)" : ""));
        }
        if (found.isEmpty()) foundModel.addElement(finder == null ? "Not looking." : "Looking... no lobby on this network yet.");
        for (int i = 0; i < found.size(); i++) if (found.get(i).key().equals(chosen)) foundList.setSelectedIndex(i);
        filling = false;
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

    /**
     * This PC's addresses on its networks (not the public one: only the router knows that). First the one on the
     * network that leads to the internet: a PC also has addresses on networks inside itself (WSL, VMware...).
     */
    static List<String> addresses() {
        List<String> out = new ArrayList<>();
        try (java.net.DatagramSocket s = new java.net.DatagramSocket()) {
            s.connect(InetAddress.getByAddress(new byte[] {(byte) 192, 0, 2, 1}), 9);       // asks the routing table; nothing is sent
            if (s.getLocalAddress() instanceof Inet4Address a && !a.isAnyLocalAddress() && !a.isLoopbackAddress()) out.add(a.getHostAddress());
        } catch (IOException | RuntimeException e) {
            // no way out: the networks below, then
        }
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback() || n.isVirtual()) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLinkLocalAddress() && out.size() < 3 && !out.contains(a.getHostAddress())) out.add(a.getHostAddress());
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
        // names and chat come from other people's PCs: Swing would show text that starts with <html> as a web page
        if (l.getCellRenderer() instanceof JComponent r) r.putClientProperty("html.disable", Boolean.TRUE);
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
        Theme.style(s);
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
        c.snapshot(callFile);
    }
}
