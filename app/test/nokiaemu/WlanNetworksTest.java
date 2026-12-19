package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import java.util.List;
import java.util.Map;

import nokiaemu.util.Json;
import nokiaemu.util.WlanNetworks;
import nokiaemu.util.WlanNetworks.Net;

final class WlanNetworksTest {
    private static final String ENGLISH = """

            Interface name : Wi-Fi
            There are 4 networks currently visible.

            SSID 1 : Home Net
                Network type            : Infrastructure
                Authentication          : WPA2-Personal
                Encryption              : CCMP
                BSSID 1                 : AA:bb:cc:00:11:22
                     Signal             : 86%
                     Radio type         : 802.11n
                     Band               : 2.4 GHz
                     Channel            : 6
                     Bss Load:
                         Connected Stations:         3
                         Channel Utilization:        40 (15 %)
                     Basic rates (Mbps) : 1 2 5.5 11
                     Other rates (Mbps) : 6 9 12 18 24 36 48 54
                BSSID 2                 : aa:bb:cc:00:11:23
                     Signal             : 60%
                     Radio type         : 802.11ax
                     Band               : 5 GHz
                     Channel            : 44
                     Basic rates (Mbps) : 6 12 24

            SSID 2 : Cafe: free
                Network type            : Infrastructure
                Authentication          : Open
                Encryption              : None
                BSSID 1                 : 10:20:30:40:50:60
                     Signal             : 35%
                     Radio type         : 802.11g
                     Channel            : 11
                     Basic rates (Mbps) : 1 2

            SSID 3 :
                Network type            : Infrastructure
                Authentication          : WPA3-Personal
                Encryption              : CCMP
                BSSID 1                 : 10:20:30:40:50:61
                     Signal             : 99%
                     Radio type         : 802.11n
                     Channel            : 1

            SSID 4 : Old
                Network type            : Infrastructure
                Authentication          : Open
                Encryption              : WEP
                BSSID 1                 : 10:20:30:40:50:62
                     Signal             : 20%
                     Radio type         : 802.11b
                     Channel            : 3
            """;

    static void testReadsWhatWindowsLists() {
        List<Net> n = WlanNetworks.parseNetsh(ENGLISH);
        eq(5, n.size());
        eq(new Net("Home Net", "aa:bb:cc:00:11:22", 6, true, 86), n.get(0));
        eq(new Net("Home Net", "aa:bb:cc:00:11:23", 44, true, 60), n.get(1));
        eq(new Net("Cafe: free", "10:20:30:40:50:60", 11, false, 35), n.get(2));
        eq(new Net("", "10:20:30:40:50:61", 1, true, 99), n.get(3));
        eq(new Net("Old", "10:20:30:40:50:62", 3, true, 20), n.get(4));
    }

    static void testReadsATranslatedListing() {
        String romanian = "SSID 1 : Acasa\r\n    Tip retea : Infrastructura\r\n    Autentificare : WPA2-Personal\r\n    Criptare : CCMP\r\n"
                + "    BSSID 1 : 00:11:22:33:44:55\r\n         Semnal : 70%\r\n         Tip radio : 802.11n\r\n         Canal : 9\r\n"
                + "SSID 2 : Liber\r\n    Tip retea : Infrastructura\r\n    Autentificare : Deschis\r\n    Criptare : Fara\r\n"
                + "    BSSID 1 : 00:11:22:33:44:56\r\n         Semnal : 40%\r\n         Tip radio : 802.11g\r\n         Canal : 1\r\n";
        eq(List.of(new Net("Acasa", "00:11:22:33:44:55", 9, true, 70), new Net("Liber", "00:11:22:33:44:56", 1, false, 40)),
                WlanNetworks.parseNetsh(romanian));
    }

    static void testSaysWhyNothingIsListed() {
        eq(null, WlanNetworks.problem(ENGLISH));
        check(WlanNetworks.problem("Network shell commands need location permission.\nstart ms-settings:privacy-location\n").contains("Location"),
                "the Location switch is named");
        check(WlanNetworks.problem("There is no wireless interface on the system.").contains("no WLAN network"), "no adapter");
        eq(List.of(), WlanNetworks.parseNetsh(""));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> aps(String json) {
        return (List<Map<String, Object>>) ((Map<String, Object>) Json.parse(json)).get("aps");
    }

    static void testAddsOnlyWhatThePhoneCouldSee() {
        String json = WlanNetworks.merge(null, WlanNetworks.parseNetsh(ENGLISH), "secret key");
        List<Map<String, Object>> a = aps(json);
        // the two built-in ones, then by signal; no hidden network, nothing on 5 GHz, each name once
        eq(List.of("Nokia Emulator", "Nokia Emulator WPA2", "Home Net", "Cafe: free", "Old"), a.stream().map(m -> m.get("ssid")).toList());
        eq("wpa2", a.get(2).get("security"));
        eq("secret key", a.get(2).get("passphrase"));
        eq(6.0, a.get(2).get("channel"));
        eq("aa:bb:cc:00:11:22", a.get(2).get("bssid"));
        eq("open", a.get(3).get("security"));
        check(!a.get(3).containsKey("passphrase"), "an open network has no key");
        eq(Boolean.TRUE, a.get(3).get("nearby"));
        check(!a.get(0).containsKey("nearby"), "the built-in ones are not marked");
        eq(3, WlanNetworks.nearbyCount(json));
        check(json.contains("\"channel\": 6,"), "whole numbers are written as such: " + json);
    }

    static void testKeepsTheUsersOwnNetworks() {
        String mine = "{\"aps\": [{\"ssid\": \"Mine\", \"bssid\": \"02:00:00:00:00:09\", \"channel\": 3, \"security\": \"open\", \"rcpi\": 150, \"note\": \"x\"},"
                + " {\"ssid\": \"Gone\", \"bssid\": \"02:00:00:00:00:0a\", \"channel\": 1, \"security\": \"open\", \"nearby\": true}]}";
        String json = WlanNetworks.merge(mine, List.of(new Net("Mine", "aa:aa:aa:aa:aa:aa", 1, false, 90), new Net("New", "aa:aa:aa:aa:aa:ab", 2, false, 50)), "12345678");
        List<Map<String, Object>> a = aps(json);
        eq(List.of("Mine", "New"), a.stream().map(m -> m.get("ssid")).toList());
        eq("02:00:00:00:00:09", a.get(0).get("bssid"));
        eq("x", a.get(0).get("note"));
        // switched off: only the user's own stay, and doing it twice changes nothing
        String off = WlanNetworks.merge(json, List.of(), "12345678");
        eq(List.of("Mine"), aps(off).stream().map(m -> m.get("ssid")).toList());
        eq(off, WlanNetworks.merge(off, List.of(), "12345678"));
    }

    static void testTakesAtMostTwelve() {
        List<Net> many = new java.util.ArrayList<>();
        for (int i = 0; i < 30; i++) many.add(new Net("net" + i, String.format("02:00:00:00:01:%02x", i), 1 + i % 13, false, i));
        List<Map<String, Object>> a = aps(WlanNetworks.merge(null, many, "12345678"));
        eq(14, a.size());
        eq("net29", a.get(2).get("ssid"));
    }

    static void testKeys() {
        check(WlanNetworks.validKey("nokiaemu"), "8 characters");
        check(!WlanNetworks.validKey("short"), "too short");
        check(!WlanNetworks.validKey("x".repeat(64)), "too long");
        check(!WlanNetworks.validKey("păsărică1"), "not ASCII");
        check(!WlanNetworks.validKey(null), "none");
    }
}
