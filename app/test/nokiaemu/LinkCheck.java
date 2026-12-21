package nokiaemu;

import java.io.IOException;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import nokiaemu.qmp.QmpClient;
import nokiaemu.util.PhoneExchange;
import nokiaemu.util.SmsPdu;

/**
 * A check tool, not a unit test: runs the exchange between engines that are already running, without the
 * phone windows.  java nokiaemu.LinkCheck SECONDS id:qmpPort:number id:qmpPort:number ... [-- script]
 * Prints every command it gives and every text it passes on. The script presses keys meanwhile (the engines
 * take one control connection each, so it has to come from here): a phone id selects the phone, then
 * key:QCODE, wait:MS, tap:X,Y (of WxH given as size:W,H) and dump:NAME (a picture in the engine's nokiadev folder).
 */
public final class LinkCheck {
    private static final String MODEM = "/machine/modem";

    public static void main(String[] args) throws Exception {
        int seconds = Integer.parseInt(args[0]);
        List<String[]> phones = new ArrayList<>();
        List<QmpClient> links = new ArrayList<>();
        int scriptAt = java.util.Arrays.asList(args).indexOf("--");
        String[] script = scriptAt < 0 ? new String[0] : java.util.Arrays.copyOfRange(args, scriptAt + 1, args.length);
        for (int i = 1; i < (scriptAt < 0 ? args.length : scriptAt); i++) {
            String[] p = args[i].split(":");
            phones.add(p);
            QmpClient q = new QmpClient("127.0.0.1", Integer.parseInt(p[1]));
            q.connect();
            links.add(q);
        }
        int[] seen = new int[phones.size()];
        java.util.Arrays.fill(seen, -1);
        String[] last = new String[phones.size()];
        PhoneExchange x = new PhoneExchange();
        Thread keys = new Thread(() -> {
            try {
                java.lang.reflect.Method raw = QmpClient.class.getDeclaredMethod("command", String.class);
                raw.setAccessible(true);
                QmpClient q = null;
                int w = 240, h = 320;
                for (String step : script) {
                    for (int i = 0; i < phones.size(); i++) if (phones.get(i)[0].equals(step)) q = links.get(i);
                    int c = step.indexOf(':');
                    if (c < 0) continue;
                    String op = step.substring(0, c), arg = step.substring(c + 1);
                    switch (op) {
                        case "wait" -> Thread.sleep(Long.parseLong(arg));
                        case "key" -> { q.keyDown(arg); Thread.sleep(150); q.keyUp(arg); }
                        case "size" -> { w = Integer.parseInt(arg.split(",")[0]); h = Integer.parseInt(arg.split(",")[1]); }
                        case "tap" -> {
                            int px = Integer.parseInt(arg.split(",")[0]) * 32767 / (w - 1), py = Integer.parseInt(arg.split(",")[1]) * 32767 / (h - 1);
                            q.pointer(px, py, null); Thread.sleep(60); q.pointer(px, py, true); Thread.sleep(120); q.pointer(px, py, false);
                        }
                        case "dump" -> raw.invoke(q, "{\"execute\":\"screendump\",\"arguments\":{\"filename\":\"/root/qembian/build/nokiadev/" + arg + ".png\",\"format\":\"png\"}}");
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
        long end = System.currentTimeMillis() + seconds * 1000L;
        while (System.currentTimeMillis() < end) {
            List<PhoneExchange.Phone> now = new ArrayList<>();
            for (int i = 0; i < phones.size(); i++) {
                String call = links.get(i).qomGet(MODEM, "call");
                if (!call.equals(last[i])) System.out.println(phones.get(i)[0] + ": " + call);
                last[i] = call;
                now.add(new PhoneExchange.Phone(phones.get(i)[0], phones.get(i)[2], call));
            }
            for (PhoneExchange.Action a : x.step(now)) {
                System.out.println("  -> " + a.id() + ": " + a.command());
                for (int i = 0; i < phones.size(); i++) {
                    if (!phones.get(i)[0].equals(a.id())) continue;
                    try {
                        links.get(i).qomSet(MODEM, "call", a.command());
                    } catch (IOException e) {
                        System.out.println("  refused: " + e.getMessage());
                    }
                }
            }
            for (int i = 0; i < phones.size(); i++) {
                String[] parts = links.get(i).qomGet(MODEM, "sent").strip().split("\\s+");
                int count = Integer.parseInt(parts[0]);
                if (seen[i] < 0) seen[i] = count;
                int fresh = Math.min(count - seen[i], parts.length - 1);
                seen[i] = count;
                for (int k = parts.length - fresh; k < parts.length; k++) {
                    String to = SmsPdu.submitDestination(parts[k]);
                    PhoneExchange.Phone t = PhoneExchange.find(now, phones.get(i)[0], to);
                    System.out.println(phones.get(i)[0] + " sent a text to " + to + " -> " + (t == null ? "nobody" : t.id()) + "  " + parts[k]);
                    if (t == null) continue;
                    for (int j = 0; j < phones.size(); j++) {
                        if (phones.get(j)[0].equals(t.id())) {
                            links.get(j).qomSet(MODEM, "sms", SmsPdu.deliverFromSubmit(parts[k], phones.get(i)[2], ZonedDateTime.now()));
                        }
                    }
                }
            }
            Thread.sleep(400);
        }
    }
}
