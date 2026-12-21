package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import nokiaemu.util.Json;
import nokiaemu.util.VideoFeed;
import nokiaemu.util.LobbyClient;
import nokiaemu.util.LobbyClient.Phone;
import nokiaemu.util.LobbyServer;
import nokiaemu.util.LobbyWire;

final class LobbyTest {
    private static final String A = "0722000095", B = "0722005800";

    /** Writes down everything the server says, one line each. */
    private static final class Log implements LobbyClient.Listener {
        final LinkedBlockingQueue<String> lines = new LinkedBlockingQueue<>();

        public void welcome(int id, String name) { lines.add("welcome " + name); }
        public void error(String text) { lines.add("error " + text); }
        public void lobbies(List<Map<?, ?>> list) { lines.add("lobbies " + Json.write(list)); }
        public void joined(String lobby) { lines.add("joined " + lobby); }
        public void room(String lobby, List<Map<?, ?>> members) { lines.add("room " + lobby + " " + members.size()); }
        public void action(String phone, String command) { lines.add("action " + phone + " " + command); }
        public void link(String phone, boolean on, boolean answered, String peer, String peerPhone, String number) {
            lines.add("link " + phone + " " + (on ? answered ? "talking" : "ringing" : "over") + " " + peer + "/" + peerPhone + "/" + number);
        }
        public void deliver(String phone, String submitHex, String number, String from) { lines.add("deliver " + phone + " " + submitHex + " " + number + " " + from); }
        public void notice(String phone, String text) { lines.add("notice " + phone + " " + text); }
        public void chat(String from, String text) { lines.add("chat " + from + ": " + text); }
        public void audio(String phone, byte[] data) { lines.add("audio " + phone + " " + data.length + " " + data[0]); }
        public void video(String phone, byte[] data) { lines.add("video " + phone + " " + data.length); }
        public void closed(String why) { lines.add("closed " + why); }

        /** The next line that starts like this; the ones before it are let go. */
        String next(String start) {
            try {
                for (long until = System.currentTimeMillis() + 4000; System.currentTimeMillis() < until;) {
                    String l = lines.poll(100, TimeUnit.MILLISECONDS);
                    if (l != null && l.startsWith(start)) return l;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            throw new AssertionError("the server never said: " + start);
        }

        boolean silent(String start, int ms) throws InterruptedException {
            for (long until = System.currentTimeMillis() + ms; System.currentTimeMillis() < until;) {
                String l = lines.poll(50, TimeUnit.MILLISECONDS);
                if (l != null && l.startsWith(start)) return false;
            }
            return true;
        }
    }

    private static LobbyClient join(LobbyServer s, Log log, String name, String lobby) throws IOException {
        LobbyClient c = new LobbyClient("127.0.0.1", s.port(), name, "", log);
        log.next("welcome");
        c.join(lobby, "");
        log.next("joined ");
        return c;
    }

    static void testAnInviteCodeCarriesAddressAndPortAndCatchesTypingMistakes() {
        String code = nokiaemu.util.InviteCode.make("203.0.113.7", 6120);
        check(code.matches("[0-9A-Z]{4}-[0-9A-Z]{4}-[0-9A-Z]{4}"), "three groups of four: " + code);
        eq(new nokiaemu.util.InviteCode.Target("203.0.113.7", 6120), nokiaemu.util.InviteCode.parse(code));
        eq(new nokiaemu.util.InviteCode.Target("203.0.113.7", 6120), nokiaemu.util.InviteCode.parse(" " + code.toLowerCase().replace("-", " ") + " "));
        eq(new nokiaemu.util.InviteCode.Target("192.168.1.20", 65535), nokiaemu.util.InviteCode.parse(nokiaemu.util.InviteCode.make("192.168.1.20", 65535)));
        int caught = 0;
        for (int i = 0; i < code.length(); i++) {
            if (code.charAt(i) == '-') continue;
            char other = code.charAt(i) == '7' ? '8' : '7';
            if (nokiaemu.util.InviteCode.parse(code.substring(0, i) + other + code.substring(i + 1)) == null) caught++;
        }
        check(caught >= 11, "a wrong character is noticed: " + caught + " of 12");
        check(nokiaemu.util.InviteCode.parse("hello") == null && nokiaemu.util.InviteCode.parse("") == null, "other text is no code");
    }

    static void testALobbyAnswersWhoeverLooksForIt() throws Exception {
        nokiaemu.util.LobbyBeacon.Answerer a = new nokiaemu.util.LobbyBeacon.Answerer(0, true,
                () -> new java.util.LinkedHashMap<>(Map.of("lobby", "Friends", "host", "Ana", "port", 6120, "people", 2, "password", true)));
        int port = a.port();
        try {
            List<nokiaemu.util.LobbyBeacon.Found> found = nokiaemu.util.LobbyBeacon.ask(List.of(java.net.InetAddress.getLoopbackAddress()), port, 1500);
            eq(1, found.size());
            eq(new nokiaemu.util.LobbyBeacon.Found("127.0.0.1", 6120, "Friends", "Ana", 2, true), found.get(0));
        } finally {
            a.stop();
        }
        check(nokiaemu.util.LobbyBeacon.ask(List.of(java.net.InetAddress.getLoopbackAddress()), port, 400).isEmpty(), "silent once the lobby is closed");
    }

    static void testJsonWritesWhatItReads() {
        String text = "{\"type\":\"room\",\"n\":3,\"half\":0.5,\"ok\":true,\"none\":null,\"list\":[\"a\\\"b\",{\"x\":-1}]}";
        eq(text, Json.write(Json.parse(text)));
    }

    static void testMediaFramesNameTheirPhone() throws IOException {
        LobbyWire.Media m = LobbyWire.media(LobbyWire.media("4441", new byte[] {1, 2, 3}));
        eq("4441", m.phone());
        eq(3, m.data().length);
        eq("Ana", LobbyWire.tidy("  Ana\n", 30));
        eq(30, LobbyWire.tidy("x".repeat(99), 30).length());
    }

    static void testCallSoundSurvivesPacking() {
        for (int v : new int[] {0, 1, -1, 100, -100, 1000, -1000, 12345, -12345, 32767, -32768}) {
            int back = nokiaemu.audio.VoiceLink.unpack(nokiaemu.audio.VoiceLink.pack((short) v));
            check(Math.abs(back - v) <= Math.max(16, Math.abs(v) / 16), v + " came back as " + back);
        }
        byte[] pcm = new byte[640];
        for (int i = 0; i < 320; i++) {
            short s = (short) (8000 * Math.sin(i * 2 * Math.PI * 440 / 16000));
            pcm[2 * i] = (byte) s;
            pcm[2 * i + 1] = (byte) (s >> 8);
        }
        byte[] packed = nokiaemu.audio.VoiceLink.pack(pcm, pcm.length);
        eq(320, packed.length);
        byte[] back = nokiaemu.audio.VoiceLink.unpack(packed);
        eq(640, back.length);
        eq(40, nokiaemu.audio.VoiceLink.level(pcm, pcm.length));
        check(Math.abs(nokiaemu.audio.VoiceLink.level(back, back.length) - 40) <= 2, "as loud as before");
    }

    static void testCallPicturesArePackedAsJpeg() throws IOException {
        int n = nokiaemu.util.VideoFeed.WIDTH * nokiaemu.util.VideoFeed.HEIGHT * 3;
        byte[] raw = new byte[2 * n + 100];                       // two pictures and a cut-off third
        for (int i = 0; i < n; i += 3) raw[i + 2] = (byte) 200;   // the first is red (BGR)
        java.util.List<byte[]> got = new java.util.ArrayList<>();
        nokiaemu.util.VideoFeed.pump(new java.io.ByteArrayInputStream(raw), got::add);
        eq(2, got.size());
        java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(got.get(0)));
        eq(320, img.getWidth());
        eq(240, img.getHeight());
        int rgb = img.getRGB(160, 120);
        check((rgb >> 16 & 255) > 180 && (rgb >> 8 & 255) < 30 && (rgb & 255) < 30, "the picture is red: " + Integer.toHexString(rgb));
        check(got.get(0).length < 20000, "a plain picture packs small");
    }

    static void testOneCameraServesAPhoneAndTwoCallWindowsAndSaysWhyItFailed() throws Exception {
        java.util.concurrent.atomic.AtomicInteger a = new java.util.concurrent.atomic.AtomicInteger(), b = new java.util.concurrent.atomic.AtomicInteger(),
                raw = new java.util.concurrent.atomic.AtomicInteger(), wrong = new java.util.concurrent.atomic.AtomicInteger();
        List<String> ended = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        Object phone = new Object(), one = new Object(), two = new Object();
        List<String> source = nokiaemu.util.Webcam.testCommand();
        try {                                         // a phone's live camera has the webcam first...
            nokiaemu.util.CameraHub.join("cam", source, phone, frame -> {
                raw.incrementAndGet();
                if (frame.length != nokiaemu.util.CameraHub.FRAME) wrong.incrementAndGet();
            }, ended::add);
        } catch (IOException e) {
            return;                                   // no ffmpeg on this PC: nothing to check
        }
        java.util.function.Consumer<byte[]> jpegA = jpeg -> {
            if (jpeg.length > 2 && (jpeg[0] & 255) == 0xff && (jpeg[1] & 255) == 0xd8) a.incrementAndGet();
        };
        VideoFeed.join(one, "cam", List.of("no-such-program"), jpegA, ended::add);                      // ...and the calls get it too
        VideoFeed.join(two, "cam", List.of("no-such-program"), jpeg -> b.incrementAndGet(), ended::add);
        check(nokiaemu.util.CameraHub.takers("cam") == 3, "three takers");
        for (int i = 0; i < 80 && (a.get() < 5 || b.get() < 5 || raw.get() < 5); i++) Thread.sleep(100);
        check(a.get() >= 5 && b.get() >= 5 && raw.get() >= 5, "all get the pictures: " + a + ", " + b + " and " + raw);
        check(wrong.get() == 0, "raw pictures are whole");
        nokiaemu.util.CameraHub.leave(phone);
        VideoFeed.leave(one);
        int was = b.get();
        Thread.sleep(600);
        check(b.get() > was, "the camera stays on for the one who is left");
        VideoFeed.leave(two);
        check(nokiaemu.util.CameraHub.takers("cam") == 0, "off with the last taker");
        VideoFeed.join(one, "cam", source, jpegA, ended::add);                                          // on again at once
        was = a.get();
        for (int i = 0; i < 80 && a.get() < was + 3; i++) Thread.sleep(100);
        check(a.get() >= was + 3, "pictures again after stopping and starting");
        VideoFeed.leave(one);
        Thread.sleep(300);
        check(ended.isEmpty(), "stopping is not reported as a failure: " + ended);

        VideoFeed.join(one, "cam", List.of("ffmpeg", "-hide_banner", "-loglevel", "error", "-i", "no-such-file.avi", "-f", "rawvideo", "-"), jpeg -> { }, ended::add);
        for (int i = 0; i < 80 && ended.isEmpty(); i++) Thread.sleep(100);
        check(ended.size() == 1 && ended.get(0).startsWith("The camera gave no picture") && ended.get(0).contains("ffmpeg: Error opening input"),
                "ffmpeg's reason is passed on: " + ended);
        check(nokiaemu.util.CameraHub.takers("cam") == 0, "nobody is left on a failed camera");
    }

    static void testACallAcrossTheLobbyRingsAnswersCarriesSoundAndEnds() throws Exception {
        LobbyServer s = new LobbyServer(0, "", true);
        Log la = new Log(), lb = new Log();
        try {
            LobbyClient a = join(s, la, "Ana", "Friends"), b = join(s, lb, "Bob", "friends");   // lobby names ignore case
            a.phones(List.of(new Phone("p1", A, "Nokia N95 8GB", "idle")));
            b.phones(List.of(new Phone("p9", B, "Nokia 5800", "idle")));
            eq("room Friends 2", la.next("room Friends 2"));
            a.phones(List.of(new Phone("p1", A, "Nokia N95 8GB", "dialing " + B)));
            eq("action p9 incoming " + A, lb.next("action"));
            eq("action p1 wait", la.next("action"));
            eq("link p1 ringing Bob/Nokia 5800/" + B, la.next("link"));
            eq("link p9 ringing Ana/Nokia N95 8GB/" + A, lb.next("link"));
            a.audio("p1", new byte[] {7, 7});
            check(lb.silent("audio", 300), "no sound before the call is answered");
            b.phones(List.of(new Phone("p9", B, "Nokia 5800", "active " + A)));
            eq("action p1 answer", la.next("action"));
            eq("link p1 talking Bob/Nokia 5800/" + B, la.next("link"));
            a.phones(List.of(new Phone("p1", A, "Nokia N95 8GB", "active " + B)));
            a.audio("p1", new byte[] {5, 6, 7});
            eq("audio p9 3 5", lb.next("audio"));
            b.video("p9", new byte[1000]);
            eq("video p1 1000", la.next("video"));
            a.phones(List.of(new Phone("p1", A, "Nokia N95 8GB", "idle")));
            eq("action p9 hangup", lb.next("action"));
            eq("link p9 over Ana/Nokia N95 8GB/" + A, lb.next("link"));
            a.audio("p1", new byte[] {9});
            check(lb.silent("audio", 300), "no sound after the call");
        } finally {
            s.stop();
        }
    }

    static void testATextGoesToThePhoneWithThatNumber() throws Exception {
        LobbyServer s = new LobbyServer(0, "", true);
        Log la = new Log(), lb = new Log();
        try {
            LobbyClient a = join(s, la, "Ana", "Friends"), b = join(s, lb, "Bob", "Friends");
            a.phones(List.of(new Phone("p1", A, "Nokia N95 8GB", "idle")));
            b.phones(List.of(new Phone("p9", B, "Nokia 5800", "idle")));
            la.next("room Friends 2");
            Thread.sleep(500);
            String submit = "15000a8170220085000000ff02c834";            // "Hi" to 0722005800
            a.sms("p1", submit);
            eq("deliver p9 " + submit + " " + A + " Ana", lb.next("deliver"));
            eq("notice p1 The text was passed on to Bob's Nokia 5800.", la.next("notice"));
            b.sms("p9", "15000a8170220011110000ff02c834");
            check(lb.next("notice").contains("no phone in the lobby has that number"), "nobody has 0722001111");
            a.chat("hello");
            eq("chat Ana: hello", lb.next("chat"));
        } finally {
            s.stop();
        }
    }

    static void testTheConnectionIsEncryptedAndThePasswordIsNotSent() throws Exception {
        LobbyServer s = new LobbyServer(0, "hunter2-secret", true);
        java.io.ByteArrayOutputStream seen = new java.io.ByteArrayOutputStream();
        // somebody in the middle who passes everything on and keeps a copy
        try (java.net.ServerSocket tap = new java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress())) {
            Thread t = new Thread(() -> {
                try {
                    java.net.Socket a = tap.accept(), b = new java.net.Socket("127.0.0.1", s.port());
                    for (java.net.Socket[] p : new java.net.Socket[][] {{a, b}, {b, a}}) {
                        Thread c = new Thread(() -> {
                            try {
                                byte[] buf = new byte[4096];
                                for (int n; (n = p[0].getInputStream().read(buf)) > 0;) {
                                    synchronized (seen) { seen.write(buf, 0, n); }
                                    p[1].getOutputStream().write(buf, 0, n);
                                    p[1].getOutputStream().flush();
                                }
                            } catch (IOException e) {
                                // closed
                            }
                        });
                        c.setDaemon(true);
                        c.start();
                    }
                } catch (IOException e) {
                    // closed
                }
            });
            t.setDaemon(true);
            t.start();
            Log la = new Log();
            LobbyClient a = new LobbyClient("127.0.0.1", tap.getLocalPort(), "Ana-the-name", "hunter2-secret", la);
            eq("welcome Ana-the-name", la.next("welcome"));
            a.join("Hidden-lobby", "");
            la.next("joined");
            a.chat("a private line");
            la.next("chat");
            String wire;
            synchronized (seen) { wire = seen.toString(java.nio.charset.StandardCharsets.ISO_8859_1); }
            check(wire.length() > 300, "the tap saw the traffic");
            for (String secret : new String[] {"hunter2", "Ana-the-name", "Hidden-lobby", "a private line", "welcome"}) {
                check(!wire.contains(secret), "not readable on the wire: " + secret);
            }
        } finally {
            s.stop();
        }
    }

    static void testLobbiesAreSeparateAndLocked() throws Exception {
        LobbyServer s = new LobbyServer(0, "secret", true);
        Log la = new Log(), lb = new Log(), lc = new Log();
        try {
            new LobbyClient("127.0.0.1", s.port(), "Eve", "guess", lc);
            eq("error Wrong password for this lobby server.", lc.next("error"));
            eq("closed Wrong password for this lobby server.", lc.next("closed"));

            LobbyClient a = new LobbyClient("127.0.0.1", s.port(), "Ana", "secret", la);
            LobbyClient b = new LobbyClient("127.0.0.1", s.port(), "Bob", "secret", lb);
            la.next("welcome");
            lb.next("welcome");
            a.join("One", "key1");
            la.next("joined One");
            b.join("One", "nope");
            eq("error Wrong key for the lobby \"One\".", lb.next("error"));
            b.join("Two", "");
            lb.next("joined Two");
            check(lb.next("lobbies [{\"name\":\"One\"").contains("\"locked\":true"), "lobby One is shown as locked");
            a.phones(List.of(new Phone("p1", A, "Nokia N95 8GB", "dialing " + B)));
            b.phones(List.of(new Phone("p9", B, "Nokia 5800", "idle")));
            check(lb.silent("action", 1200), "a phone in another lobby does not ring");
            eq(2, s.people());
            a.close();
            eq("closed null", la.next("closed"));
        } finally {
            s.stop();
        }
        eq("closed The lobby server was stopped.", lb.next("closed"));
    }
}
