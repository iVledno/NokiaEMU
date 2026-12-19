package nokiaemu.util;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The WLAN networks the phone finds: phone-files/wlan-networks.json, which the engine reads at every search.
 *
 * The networks around this PC can be added to it, as Windows lists them. They are copies with the real names and
 * signal: the phone goes online through this PC, and a protected one takes the emulator's key, never the real one
 * (keys stored in Windows are not read).
 */
public final class WlanNetworks {
    public static final String DEFAULT_KEY = "nokiaemu";
    /** The N95 has a 2.4 GHz radio: it never sees a network on another band. */
    private static final int MAX_CHANNEL = 14;
    private static final int MAX_NEARBY = 12;

    /** One network as Windows saw it; signal in percent. */
    public record Net(String ssid, String bssid, int channel, boolean secured, int signal) { }

    private WlanNetworks() { }

    private static final Pattern SSID = Pattern.compile("^SSID\\s+\\d+\\s*:\\s?(.*)$");
    private static final Pattern BSSID = Pattern.compile("^BSSID\\s+\\d+\\s*:\\s*([0-9A-Fa-f]{2}(?::[0-9A-Fa-f]{2}){5})\\s*$");
    private static final Pattern SECURED = Pattern.compile("WPA|WEP|OWE|802\\.1[xX]|CCMP|TKIP|GCMP");

    /**
     * Reads the output of "netsh wlan show networks mode=bssid". Only "SSID" and "BSSID" are searched for by name;
     * the other labels are translated by Windows, so those lines are told apart by their place and their values.
     */
    public static List<Net> parseNetsh(String output) {
        List<Net> all = new ArrayList<>();
        String ssid = null, bssid = null;
        boolean secured = false;
        int head = 0, signal = -1, channel = 0;
        for (String raw : (output + "\nSSID 0 : ").split("\\R")) {
            String line = raw.strip();
            Matcher s = SSID.matcher(line), b = BSSID.matcher(line);
            boolean newNet = s.matches(), newAp = b.matches();
            if ((newNet || newAp) && bssid != null && ssid != null) {
                all.add(new Net(ssid, bssid.toLowerCase(), channel, secured, Math.max(signal, 0)));
            }
            if (newNet) {
                ssid = s.group(1).strip();
                bssid = null;
                secured = false;
                head = 0;
            } else if (newAp) {
                bssid = b.group(1);
                signal = -1;
                channel = 0;
            } else if (ssid != null) {
                int colon = line.indexOf(':');
                if (colon < 0) continue;
                String value = line.substring(colon + 1).strip();
                if (bssid == null) {
                    // network type, authentication, encryption
                    if (++head >= 2 && SECURED.matcher(value).find()) secured = true;
                } else if (signal < 0) {
                    if (value.matches("\\d{1,3}\\s*%")) signal = Integer.parseInt(value.replaceAll("\\D", ""));
                } else if (channel == 0 && value.matches("\\d{1,3}")) {
                    channel = Integer.parseInt(value);
                }
            }
        }
        return all;
    }

    /** Why a listing shows no network, in words for the user; null when it shows some. */
    public static String problem(String output) {
        if (!parseNetsh(output).isEmpty()) return null;
        if (output.contains("ms-settings:privacy-location")) {
            return "Windows lists WLAN networks only with Location services on (Settings – Privacy & security – Location).";
        }
        return "Windows found no WLAN network around this PC (is its WLAN switched on?).";
    }

    /** Asks Windows for the networks around this PC. Reads nothing but their public names and signal. */
    public static String scan() throws IOException {
        Process p = new ProcessBuilder("netsh", "wlan", "show", "networks", "mode=bssid").redirectErrorStream(true).start();
        p.getOutputStream().close();
        byte[] out = p.getInputStream().readAllBytes();
        try {
            if (!p.waitFor(10, TimeUnit.SECONDS)) p.destroyForcibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        String enc = System.getProperty("native.encoding");
        Charset cs;
        try {
            cs = enc == null ? Charset.defaultCharset() : Charset.forName(enc);
        } catch (IllegalArgumentException e) {
            cs = Charset.defaultCharset();
        }
        return new String(out, cs);
    }

    private static Map<String, Object> ap(String ssid, String bssid, int channel, String key, int rcpi) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ssid", ssid);
        m.put("bssid", bssid);
        m.put("channel", (double) channel);
        m.put("security", key == null ? "open" : "wpa2");
        if (key != null) m.put("passphrase", key);
        m.put("rcpi", (double) rcpi);
        return m;
    }

    /** The two networks every phone gets (the same as the engine's launcher writes). */
    static List<Map<String, Object>> builtIn() {
        List<Map<String, Object>> l = new ArrayList<>();
        l.add(ap("Nokia Emulator", "02:51:3e:00:00:01", 6, null, 180));
        l.add(ap("Nokia Emulator WPA2", "02:51:3e:00:00:02", 11, DEFAULT_KEY, 160));
        return l;
    }

    /** True for a key WPA2 takes: 8 to 63 printable ASCII characters. */
    public static boolean validKey(String key) {
        return key != null && key.matches("[\\x20-\\x7e]{8,63}");
    }

    /**
     * The new text of wlan-networks.json: what is in it now (the user's own entries stay as they are), without the
     * networks added here before, plus NEARBY. A missing or unreadable file starts from the two built-in networks.
     */
    @SuppressWarnings("unchecked")
    public static String merge(String existing, List<Net> nearby, String key) {
        List<Map<String, Object>> aps = new ArrayList<>();
        try {
            Object root = Json.parse(existing);
            for (Object o : (List<Object>) ((Map<String, Object>) root).get("aps")) {
                Map<String, Object> m = (Map<String, Object>) o;
                if (!Boolean.TRUE.equals(m.get("nearby")) && m.get("ssid") instanceof String) aps.add(m);
            }
        } catch (RuntimeException e) {
            aps = builtIn();
        }
        List<Net> sorted = new ArrayList<>(nearby);
        sorted.sort(Comparator.comparingInt(Net::signal).reversed());
        int added = 0;
        for (Net n : sorted) {
            if (added >= MAX_NEARBY) break;
            if (n.ssid().isEmpty() || n.ssid().getBytes(StandardCharsets.UTF_8).length > 32 || n.ssid().indexOf('\uFFFD') >= 0) continue;
            if (n.channel() < 1 || n.channel() > MAX_CHANNEL) continue;
            if (aps.stream().anyMatch(m -> n.ssid().equals(m.get("ssid")))) continue;
            Map<String, Object> m = ap(n.ssid(), n.bssid(), n.channel(), n.secured() ? key : null, 40 + Math.min(n.signal(), 100) * 8 / 5);
            m.put("nearby", Boolean.TRUE);
            aps.add(m);
            added++;
        }
        StringBuilder b = new StringBuilder("{\"aps\": [\n");
        for (int i = 0; i < aps.size(); i++) {
            b.append("  {");
            boolean first = true;
            for (Map.Entry<String, Object> e : aps.get(i).entrySet()) {
                Object v = e.getValue();
                if (!(v instanceof String || v instanceof Double || v instanceof Boolean)) continue;
                if (!first) b.append(", ");
                first = false;
                b.append(Json.quote(e.getKey())).append(": ");
                if (v instanceof String s) b.append(Json.quote(s));
                else if (v instanceof Double d && d == Math.rint(d) && Math.abs(d) < 1e15) b.append(d.longValue());
                else b.append(v);
            }
            b.append(i + 1 < aps.size() ? "},\n" : "}\n");
        }
        return b.append("]}\n").toString();
    }

    /** How many networks in the file's text came from around this PC. */
    public static int nearbyCount(String json) {
        int n = 0;
        for (int i = json.indexOf("\"nearby\": true"); i >= 0; i = json.indexOf("\"nearby\": true", i + 1)) n++;
        return n;
    }

    /**
     * Brings FILE up to date: with NEARBY on, the networks Windows lists now are put in; off, they are taken out.
     * Returns a sentence for the user. The phone sees the change at its next search.
     */
    public static String update(Path file, boolean nearby, String key) {
        try {
            String old = Files.exists(file) ? Files.readString(file) : null;
            if (!nearby) {
                if (old != null && nearbyCount(old) > 0) Files.writeString(file, merge(old, List.of(), key));
                return "The phone finds only its own virtual networks.";
            }
            String listing = scan();
            String problem = problem(listing);
            String now = merge(old, parseNetsh(listing), validKey(key) ? key : DEFAULT_KEY);
            if (!now.equals(old)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, now);
            }
            if (problem != null) return problem;
            int n = nearbyCount(now);
            return n == 0 ? "No network around this PC is one the phone could see (it has a 2.4 GHz radio)."
                    : n + (n == 1 ? " network" : " networks") + " around this PC added: search for WLAN on the phone.";
        } catch (IOException e) {
            return "The networks could not be read: " + e.getMessage();
        }
    }
}
