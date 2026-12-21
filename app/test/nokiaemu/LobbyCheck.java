package nokiaemu;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import nokiaemu.audio.VoiceLink;
import nokiaemu.qmp.QmpClient;
import nokiaemu.util.LobbyClient;
import nokiaemu.util.LobbyServer;
import nokiaemu.util.SmsPdu;
import nokiaemu.util.VideoFeed;

/**
 * A check tool, not a unit test: engines that are already running, each joined to a lobby through its own
 * connection, as if each were on another PC. The lobby server runs here, reachable from this PC only.
 *   java nokiaemu.LobbyCheck SECONDS OUT-DIR who:qmpPort:number:model ... [-- script]
 * Prints what the lobby tells each phone. During an answered call each side sends a made-up tone and made-up
 * pictures (no microphone, loudspeaker or camera is used); what arrives is counted, and the last picture each
 * side got is saved in OUT-DIR. Script: a who selects the phone, then key:QCODE, wait:MS, text:SUBMIT-HEX, dump:WSL-PATH.png.
 */
public final class LobbyCheck {
    private static final String MODEM = "/machine/modem";

    public static void main(String[] args) throws Exception {
        int seconds = Integer.parseInt(args[0]);
        Path outDir = Path.of(args[1]);
        int scriptAt = java.util.Arrays.asList(args).indexOf("--");
        String[] script = scriptAt < 0 ? new String[0] : java.util.Arrays.copyOfRange(args, scriptAt + 1, args.length);
        int n = (scriptAt < 0 ? args.length : scriptAt) - 2;
        String[][] phones = new String[n][];
        QmpClient[] qmp = new QmpClient[n];
        LobbyClient[] lobby = new LobbyClient[n];
        boolean[] talking = new boolean[n];
        AtomicInteger[] sound = new AtomicInteger[n], pictures = new AtomicInteger[n];
        LobbyServer server = new LobbyServer(0, "check", true);
        for (int i = 0; i < n; i++) {
            int me = i;
            phones[i] = args[i + 2].split(":");
            String who = phones[i][0];
            qmp[i] = new QmpClient("127.0.0.1", Integer.parseInt(phones[i][1]));
            qmp[i].connect();
            sound[i] = new AtomicInteger();
            pictures[i] = new AtomicInteger();
            lobby[i] = new LobbyClient("127.0.0.1", server.port(), who, "check", new LobbyClient.Listener() {
                public void error(String text) { System.out.println(who + " ! " + text); }
                public void joined(String l) { System.out.println(who + " is in lobby " + l); }
                public void action(String phone, String command) {
                    System.out.println("  lobby -> " + who + ": " + command);
                    try {
                        qmp[me].qomSet(MODEM, "call", command);
                    } catch (IOException e) {
                        System.out.println("  refused: " + e.getMessage());
                    }
                }
                public void link(String phone, boolean on, boolean answered, String peer, String peerPhone, String number) {
                    System.out.println("  lobby -> " + who + ": call with " + peer + "'s " + peerPhone + " (" + number + ") " + (on ? answered ? "answered" : "ringing" : "over"));
                    talking[me] = on && answered;
                }
                public void deliver(String phone, String submitHex, String number, String from) {
                    System.out.println("  lobby -> " + who + ": text from " + from + " (" + number + ")");
                    try {
                        qmp[me].qomSet(MODEM, "sms", SmsPdu.deliverFromSubmit(submitHex, number, ZonedDateTime.now()));
                    } catch (IOException e) {
                        System.out.println("  refused: " + e.getMessage());
                    }
                }
                public void notice(String phone, String text) { System.out.println("  lobby -> " + who + ": " + text); }
                public void audio(String phone, byte[] data) { sound[me].incrementAndGet(); }
                public void video(String phone, byte[] data) {
                    pictures[me].incrementAndGet();
                    try {
                        Files.write(outDir.resolve("lobby-picture-at-" + who + ".jpg"), data);
                    } catch (IOException e) {
                        System.out.println("  picture not saved: " + e.getMessage());
                    }
                }
                public void closed(String why) { System.out.println(who + " closed: " + why); }
            });
            lobby[i].join("Check", "");
        }
        Thread keys = new Thread(() -> {
            try {
                java.lang.reflect.Method raw = QmpClient.class.getDeclaredMethod("command", String.class);
                raw.setAccessible(true);
                QmpClient q = null;
                LobbyClient l = null;
                for (String step : script) {
                    for (int i = 0; i < n; i++) if (phones[i][0].equals(step)) { q = qmp[i]; l = lobby[i]; }
                    int c = step.indexOf(':');
                    if (c < 0) continue;
                    String op = step.substring(0, c), arg = step.substring(c + 1);
                    switch (op) {
                        case "wait" -> Thread.sleep(Long.parseLong(arg));
                        case "key" -> { q.keyDown(arg); Thread.sleep(150); q.keyUp(arg); Thread.sleep(250); }
                        case "text" -> l.sms("phone", arg);          // as if the phone had sent this SMS-SUBMIT
                        case "dump" -> raw.invoke(q, "{\"execute\":\"screendump\",\"arguments\":{\"filename\":\"" + arg + "\",\"format\":\"png\"}}");
                        default -> System.out.println("unknown step " + step);
                    }
                }
                System.out.println("script done");
            } catch (Exception e) {
                System.out.println("script failed: " + e);
            }
        }, "keys");
        keys.setDaemon(true);
        keys.start();

        // the made-up media: a 440 Hz tone, and a picture whose colour says who sent it
        byte[] pcm = new byte[VoiceLink.FRAME * 2];
        for (int i = 0; i < VoiceLink.FRAME; i++) {
            short s = (short) (8000 * Math.sin(i * 2 * Math.PI * 440 / VoiceLink.RATE));
            pcm[2 * i] = (byte) s;
            pcm[2 * i + 1] = (byte) (s >> 8);
        }
        byte[] tone = VoiceLink.pack(pcm, pcm.length);
        byte[][] picture = new byte[n][];
        for (int i = 0; i < n; i++) {
            byte[] raw = new byte[VideoFeed.WIDTH * VideoFeed.HEIGHT * 3];
            for (int p = 0; p < raw.length; p += 3) raw[p + (i % 3)] = (byte) (80 + (p / 3 % VideoFeed.WIDTH) / 2);
            picture[i] = VideoFeed.jpeg(raw);
        }

        int[] seen = new int[n];
        java.util.Arrays.fill(seen, -1);
        String[] last = new String[n];
        long end = System.currentTimeMillis() + seconds * 1000L;
        for (int round = 0; System.currentTimeMillis() < end; round++) {
            if (round % 4 == 0) {
                for (int i = 0; i < n; i++) {
                    String call = qmp[i].qomGet(MODEM, "call");
                    if (!call.equals(last[i])) System.out.println(phones[i][0] + ": " + call);
                    last[i] = call;
                    lobby[i].phones(List.of(new LobbyClient.Phone("phone", phones[i][2], phones[i][3], call)));
                    String[] parts = qmp[i].qomGet(MODEM, "sent").strip().split("\\s+");
                    int count = Integer.parseInt(parts[0]);
                    if (seen[i] < 0) seen[i] = count;
                    int fresh = Math.min(count - seen[i], parts.length - 1);
                    seen[i] = count;
                    for (int k = parts.length - fresh; k < parts.length; k++) {
                        System.out.println(phones[i][0] + " sent a text: " + parts[k]);
                        lobby[i].sms("phone", parts[k]);
                    }
                }
            }
            for (int i = 0; i < n; i++) {
                if (!talking[i]) continue;
                for (int k = 0; k < 5; k++) lobby[i].audio("phone", tone);       // 100 ms of sound
                lobby[i].video("phone", picture[i]);
            }
            Thread.sleep(100);
        }
        List<String> sums = new ArrayList<>();
        for (int i = 0; i < n; i++) sums.add(phones[i][0] + " got " + sound[i].get() + " pieces of sound and " + pictures[i].get() + " pictures");
        System.out.println(String.join("; ", sums));
        server.stop();
    }
}
