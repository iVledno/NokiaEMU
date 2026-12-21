package nokiaemu.ui;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.Timer;

import nokiaemu.profile.PhoneProfile;
import nokiaemu.util.PhoneExchange;
import nokiaemu.util.SmsPdu;

/**
 * The phones that are open in this app, and the exchange between them (nokiaemu.util.PhoneExchange): a
 * call to another open phone's number rings that phone, and a text sent to it arrives there. Everything
 * here runs on the event thread.
 */
final class PhoneLink {
    private PhoneLink() { }

    private static final List<PhoneFrame> PHONES = new ArrayList<>();
    private static PhoneExchange EXCHANGE = new PhoneExchange();
    private static boolean inLobby;
    private static Timer timer;
    private static final Map<String, CallWindow> CALLS = new java.util.concurrent.ConcurrentHashMap<>();     // answered calls between phones of this PC

    static void add(PhoneFrame phone) {
        PHONES.add(phone);
        if (timer == null) {
            timer = new Timer(400, e -> tick());
            timer.start();
        }
    }

    static void remove(PhoneFrame phone) { PHONES.remove(phone); }

    /** The open phones other than this one. */
    static List<PhoneFrame> others(PhoneFrame phone) {
        List<PhoneFrame> out = new ArrayList<>(PHONES);
        out.remove(phone);
        return out;
    }

    static boolean any() { return !PHONES.isEmpty(); }

    /** The open phone that uses this profile's engine (two skins of one phone share it), or null. */
    static PhoneFrame running(PhoneProfile profile) {
        for (PhoneFrame f : PHONES) if (f.linkId().equals(String.valueOf(profile.qmpPort))) return f;
        return null;
    }

    /** True while this phone's call is with another open phone. */
    static boolean linked(PhoneFrame phone) { return EXCHANGE.linked(phone.linkId()) || LobbyLink.linked(phone.linkId()); }

    private static List<PhoneExchange.Phone> snapshot() {
        List<PhoneExchange.Phone> out = new ArrayList<>();
        for (PhoneFrame f : PHONES) out.add(new PhoneExchange.Phone(f.linkId(), f.number(), f.lastCall()));
        return out;
    }

    static PhoneFrame byId(String id) {
        for (PhoneFrame f : PHONES) if (f.linkId().equals(id)) return f;
        return null;
    }

    private static void tick() {
        if (LobbyLink.active()) {                    // in a lobby its server is the exchange, for this PC's phones too
            if (!inLobby) EXCHANGE = new PhoneExchange();      // calls it had connected are the lobby's to end now
            inLobby = true;
            for (CallWindow w : CALLS.values()) w.end();
            CALLS.clear();
            LobbyLink.report(PHONES);
            return;
        }
        inLobby = false;
        for (PhoneExchange.Action a : EXCHANGE.step(snapshot())) {
            PhoneFrame f = byId(a.id());
            if (f == null) continue;
            f.callCommand(a.command(), error -> { });
            if (a.command().startsWith("incoming")) f.notice("Another open phone is calling this one.");
        }
        callWindows();
    }

    /** An answered call between two open phones gets a window on each: the webcam's picture can be shown in it. */
    private static void callWindows() {
        for (String id : new ArrayList<>(CALLS.keySet())) {
            if (EXCHANGE.talkingTo(id) != null && byId(id) != null) continue;
            CALLS.remove(id).end();
        }
        for (PhoneFrame f : PHONES) {
            String id = f.linkId(), peerId = EXCHANGE.talkingTo(id);
            PhoneFrame peer = peerId == null ? null : byId(peerId);
            if (peer == null || CALLS.containsKey(id)) continue;
            CallWindow w = new CallWindow(f, "the " + peer.phoneName(), peer.phoneName(), peer.number(), data -> { }, data -> {
                CallWindow other = CALLS.get(peerId);
                if (other != null) other.remote(data);
            }, LobbyLink.settings());
            CALLS.put(id, w);
            w.beginLocal();
        }
    }

    /** A text the phone sent (SMS-SUBMIT in hex, from its modem): handed to the open phone it is addressed to. */
    static void sent(PhoneFrame from, String submitHex) {
        if (LobbyLink.active()) {
            LobbyLink.sent(from, submitHex);
            return;
        }
        try {
            String to = SmsPdu.submitDestination(submitHex);
            PhoneExchange.Phone p = PhoneExchange.find(snapshot(), from.linkId(), to);
            PhoneFrame target = p == null ? null : byId(p.id());
            if (target == null) {
                from.notice("The phone sent a text to " + to + " – no open phone has that number.");
                return;
            }
            String why = target.deliverSms(SmsPdu.deliverFromSubmit(submitHex, from.number(), ZonedDateTime.now(ZoneOffset.systemDefault())));
            from.notice(why != null ? "The text to " + to + " could not be delivered: " + why
                    : "The text was delivered to the " + target.phoneName() + ".");
            if (why == null) target.notice("A text arrived from the " + from.phoneName() + ".");
        } catch (IllegalArgumentException e) {
            from.notice("The phone sent a text that could not be passed on (" + e.getMessage() + ").");
        }
    }
}
