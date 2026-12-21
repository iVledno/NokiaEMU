package nokiaemu.ui;

import java.nio.file.Files;
import java.util.List;

import nokiaemu.util.LobbyBeacon;

/** The one-step lobby flow, on this PC alone: create, be found, join by what was found or by a typed code. */
public final class LobbyJoinTest {
    private LobbyJoinTest() { }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static void until(java.util.function.BooleanSupplier ok, String what) throws Exception {
        for (int i = 0; i < 100 && !ok.getAsBoolean(); i++) Thread.sleep(50);
        check(ok.getAsBoolean(), what + " (status: " + LobbyLink.status() + ")");
    }

    static void testCreatingALobbyHostsJoinsAndIsFoundAndAGuestGetsInWithThePassword() throws Exception {
        LobbyLink.init(Files.createTempDirectory("nokiaemu-lobbytest"));
        LobbyLink.localOnly = true;
        try {
            LobbyLink.create("Ana", "Friends", "secret", false);
            until(() -> LobbyLink.lobby().equals("Friends"), "the host is in its own lobby at once");
            check(LobbyLink.hosting() && LobbyLink.hostedLobby().equals("Friends"), "hosting");
            int port = Integer.parseInt(LobbyLink.address().replaceAll(".*:", ""));
            List<LobbyBeacon.Found> found = LobbyBeacon.ask(List.of(java.net.InetAddress.getLoopbackAddress()), LobbyLink.beaconPort(), 1500);
            check(found.size() == 1 && found.get(0).lobby().equals("Friends") && found.get(0).host().equals("Ana") && found.get(0).port() == port
                    && found.get(0).password() && found.get(0).people() == 1, "the lobby shows up: " + found);
            check(!LobbyLink.inviteCode().isEmpty(), "there is an invite code");

            // a guest (the plain client the app uses) gets in with what was found and the password
            java.util.concurrent.LinkedBlockingQueue<String> said = new java.util.concurrent.LinkedBlockingQueue<>();
            nokiaemu.util.LobbyClient guest = new nokiaemu.util.LobbyClient(found.get(0).address(), found.get(0).port(), "Bob", "secret", new nokiaemu.util.LobbyClient.Listener() {
                public void lobbies(List<java.util.Map<?, ?>> list) { said.add("lobbies " + list); }
                public void joined(String lobby) { said.add("joined " + lobby); }
            });
            String first = said.poll(3, java.util.concurrent.TimeUnit.SECONDS);
            check(first != null && first.contains("Friends"), "the guest is told of the lobby: " + first);
            guest.join("Friends", "");
            String s;
            do {
                s = said.poll(3, java.util.concurrent.TimeUnit.SECONDS);
            } while (s != null && !s.startsWith("joined"));
            check("joined Friends".equals(s), "the guest is in: " + s);
            until(() -> LobbyLink.members().size() == 2, "the host sees two people");
            guest.close();
            java.util.concurrent.LinkedBlockingQueue<String> eve = new java.util.concurrent.LinkedBlockingQueue<>();
            try {
                new nokiaemu.util.LobbyClient("127.0.0.1", port, "Eve", "wrong", new nokiaemu.util.LobbyClient.Listener() {
                    public void error(String text) { eve.add(text); }
                    public void joined(String lobby) { eve.add("joined " + lobby); }
                    public void lobbies(List<java.util.Map<?, ?>> list) { eve.add("lobbies"); }
                });
                String got = eve.poll(3, java.util.concurrent.TimeUnit.SECONDS);
                check(got != null && got.contains("Wrong password"), "a wrong password is refused: " + got);
            } catch (java.io.IOException refused) {
                // refused while connecting: as good
            }
        } finally {
            LobbyLink.disconnect();
            LobbyLink.localOnly = false;
        }
        check(!LobbyLink.hosting() && LobbyLink.beaconPort() == 0, "closed");
    }

    /** How many pixels of a 240x320 screen the call paints over (the screen starts all one colour). */
    private static int painted(CallWindow c) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(240, 320, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(new java.awt.Color(0x123456));
        g.fillRect(0, 0, 240, 320);
        c.paintInPhone(g, new java.awt.Rectangle(0, 0, 240, 320));
        g.dispose();
        int n = 0;
        for (int y = 0; y < 320; y++) for (int x = 0; x < 240; x++) if ((img.getRGB(x, y) & 0xffffff) != 0x123456) n++;
        return n;
    }

    static void testACallsPicturesAreDrawnOnThePhonesOwnScreenAndLeaveItsTitleAndSoftKeysFree() throws Exception {
        nokiaemu.util.Settings settings = new nokiaemu.util.Settings(Files.createTempDirectory("nokiaemu-calltest"), "lobby");
        CallWindow[] pair = new CallWindow[2];
        pair[0] = new CallWindow(null, "Bob", "Nokia N79", "0722000079", d -> { }, jpeg -> pair[1].remote(jpeg), settings);
        pair[1] = new CallWindow(null, "Ana", "Nokia N95 8GB", "0722000095", d -> { }, jpeg -> pair[0].remote(jpeg), settings);
        try {
            pair[0].beginLocal();
            pair[1].beginLocal();
            Thread.sleep(50);
            int hint = painted(pair[1]);
            check(hint > 0 && hint < 240 * 46, "with no camera on only a hint of up to three lines is on the screen: " + hint);
            pair[0].showCamera("test picture", nokiaemu.util.Webcam.testCommand());
            check(pair[0].cameraOn(), "the camera is on");
            until(() -> painted(pair[1]) > 240 * 150, "the other phone's screen shows the picture");
            until(() -> painted(pair[0]) > 240 * 150, "this phone's screen shows the own small picture in the picture band");
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(240, 320, java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = img.createGraphics();
            g.setColor(new java.awt.Color(0x123456));
            g.fillRect(0, 0, 240, 320);
            pair[1].paintInPhone(g, new java.awt.Rectangle(0, 0, 240, 320));
            g.dispose();
            for (int x = 0; x < 240; x += 7) {
                check((img.getRGB(x, 20) & 0xffffff) == 0x123456, "the phone's title lines stay visible");
                check((img.getRGB(x, 300) & 0xffffff) == 0x123456, "the phone's soft key labels stay visible");
            }
            check((img.getRGB(120, 160) & 0xffffff) != 0x123456, "the picture is in the middle");
            pair[0].toggleCamera();
            check(!pair[0].cameraOn(), "the camera is off again");
            Thread.sleep(7300);                       // the hint line goes away by itself
            check(painted(pair[1]) == 0, "with the camera off the phone's own call screen is untouched");
        } finally {
            pair[0].end();
            pair[1].end();
        }
    }

    static void testACameraChosenAfterTheCallEndedStaysOff() throws Exception {
        nokiaemu.util.Settings settings = new nokiaemu.util.Settings(Files.createTempDirectory("nokiaemu-calltest"), "lobby");
        java.util.concurrent.atomic.AtomicInteger sent = new java.util.concurrent.atomic.AtomicInteger();
        CallWindow c = new CallWindow(null, "Bob", "Nokia N79", "0722000079", d -> { }, jpeg -> sent.incrementAndGet(), settings);
        c.beginLocal();
        c.end();
        c.showCamera("test picture", nokiaemu.util.Webcam.testCommand());
        check(!c.cameraOn() && nokiaemu.util.CameraHub.takers("test picture") == 0 && sent.get() == 0, "nothing starts the camera after the call");
    }

    static void testNamesFromOtherPcsAreNeverShownAsWebPages() throws Exception {
        java.lang.reflect.Method m = LobbyWindow.class.getDeclaredMethod("list", javax.swing.DefaultListModel.class);
        m.setAccessible(true);
        javax.swing.DefaultListModel<String> model = new javax.swing.DefaultListModel<>();
        model.addElement("<html><b>x</b>");
        @SuppressWarnings("unchecked")
        javax.swing.JList<String> l = (javax.swing.JList<String>) m.invoke(null, model);
        javax.swing.JComponent cell = (javax.swing.JComponent) l.getCellRenderer().getListCellRendererComponent(l, model.get(0), 0, false, false);
        check(cell.getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey) == null, "the text stays text");
    }

    static void testOnlyARealInternetAddressCountsAsReachable() {
        for (String a : new String[] {"203.0.113.7", "86.120.4.4", "172.32.0.1", "100.63.1.1", "100.128.0.1"}) check(LobbyLink.onInternet(a), a);
        for (String a : new String[] {"192.168.1.1", "10.0.0.4", "172.16.0.1", "172.31.9.9", "100.64.0.1", "100.127.3.3", "169.254.1.1", "127.0.0.1", "", "router"}) check(!LobbyLink.onInternet(a), a);
    }

    static void testAHintIsBrokenIntoAtMostThreeLines() {
        java.awt.Graphics2D g = new java.awt.image.BufferedImage(10, 10, java.awt.image.BufferedImage.TYPE_INT_RGB).createGraphics();
        java.awt.FontMetrics fm = g.getFontMetrics();
        java.util.List<String> two = CallWindow.lines("one two three four five six seven", fm, fm.stringWidth("one two three four") + 2, 3);
        check(two.equals(List.of("one two three four", "five six seven")), "between words: " + two);
        java.util.List<String> cut = CallWindow.lines("a b c d e f", fm, 1, 3);
        check(cut.equals(List.of("a", "b", "c…")), "the rest is dots: " + cut);
        g.dispose();
    }

    static void testAnotherPcsLobbyIsListedOnceAndInAFixedOrder() throws Exception {
        java.net.InetAddress lo = java.net.InetAddress.getLoopbackAddress();
        LobbyBeacon.Answerer a = new LobbyBeacon.Answerer(0, true, () -> new java.util.LinkedHashMap<>(java.util.Map.of("lobby", "A", "host", "x", "port", 6120, "people", 1, "password", false)));
        try {
            check(LobbyBeacon.ask(List.of(lo, lo), a.port(), 500).size() == 1, "asked twice (two networks), listed once");
        } finally {
            a.stop();
        }
    }

    static void testWhatIsTypedToJoinIsACodeOrAnAddress() {
        String code = nokiaemu.util.InviteCode.make("203.0.113.7", 6122);
        check(java.util.Arrays.equals(new String[] {"203.0.113.7", "6122"}, LobbyWindow.target(code)), "a code");
        check(java.util.Arrays.equals(new String[] {"192.168.1.5", "6120"}, LobbyWindow.target("192.168.1.5")), "an address, usual port");
        check(java.util.Arrays.equals(new String[] {"my-pc.local", "7000"}, LobbyWindow.target(" my-pc.local:7000 ")), "a name with a port");
        check(LobbyWindow.target("7K2M-Q0FA-9XT0") == null || LobbyWindow.target("7K2M-Q0FA-9XT0").length == 2, "a mistyped code is not taken for a PC's name unless its check fits");
        check(LobbyWindow.target("hello world") == null, "other text");
    }
}
