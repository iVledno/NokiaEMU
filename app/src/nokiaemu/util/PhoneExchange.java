package nokiaemu.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The telephone exchange between the phones that run at the same time. Every phone has its own engine and
 * modem, which plays "the network" for it; this class looks at all of them and passes calls on: when phone
 * A dials phone B's number B rings with A's number, when B answers A's call connects, and when either
 * hangs up the other one's call ends. It only decides: {@link #step} gets what every phone's network sees
 * and returns the commands for the phones' modems (engine "call" property).
 */
public final class PhoneExchange {
    /** One running phone: id, its own number, and its call as the engine reports it ("idle", "dialing 0722...", ...). */
    public record Phone(String id, String number, String call) { }

    /** A command for one phone's modem: "incoming NUMBER", "answer", "wait" or "hangup". */
    public record Action(String id, String command) { }

    private static final class Link {
        final String callee;
        boolean rang, answered;
        int waited;

        Link(String callee) { this.callee = callee; }
    }

    /** How many steps the called phone may stay silent after it was told to ring before the caller hears "busy". */
    static final int RING_PATIENCE = 8;

    private final Map<String, Link> links = new HashMap<>();   // by the caller's id
    /** Callers we told to hang up whose call has not ended yet: their old call must not start a new one. */
    private final java.util.Set<String> released = new java.util.HashSet<>();

    /** True while this phone is in a call with another running phone (as caller or as the one called). */
    public synchronized boolean linked(String id) {
        return links.containsKey(id) || links.values().stream().anyMatch(l -> l.callee.equals(id));
    }

    /** A call between two running phones: who dialled, who was called, and whether it was answered yet. */
    public record Call(String caller, String callee, boolean answered) { }

    /** The calls between running phones as they stand now. */
    public synchronized List<Call> calls() {
        List<Call> out = new ArrayList<>();
        for (Map.Entry<String, Link> e : links.entrySet()) out.add(new Call(e.getKey(), e.getValue().callee, e.getValue().answered));
        return out;
    }

    /** The phone this one is talking to in an answered call, or null. */
    public synchronized String talkingTo(String id) {
        for (Map.Entry<String, Link> e : links.entrySet()) {
            if (!e.getValue().answered) continue;
            if (e.getKey().equals(id)) return e.getValue().callee;
            if (e.getValue().callee.equals(id)) return e.getKey();
        }
        return null;
    }

    /** Call this a few times a second with every running phone. Returns what to tell which phone. */
    public synchronized List<Action> step(List<Phone> phones) {
        Map<String, Phone> byId = new HashMap<>();
        for (Phone p : phones) if (p.call() != null) byId.put(p.id(), p);
        List<Action> out = new ArrayList<>();

        for (Iterator<Map.Entry<String, Link>> it = links.entrySet().iterator(); it.hasNext();) {
            Map.Entry<String, Link> e = it.next();
            Link l = e.getValue();
            Phone a = byId.get(e.getKey()), b = byId.get(l.callee);
            boolean aBusy = a != null && inCall(a.call()), bBusy = b != null && inCall(b.call());
            if (!aBusy) {                                   // the caller gave up or hung up (or was switched off)
                if (bBusy) out.add(new Action(l.callee, "hangup"));
                it.remove();
            } else if (!bBusy) {
                // the called phone rejected, hung up, went off, or never started to ring
                if (l.rang || b == null || ++l.waited > RING_PATIENCE) {
                    out.add(new Action(a.id(), "hangup"));
                    released.add(a.id());
                    it.remove();
                }
            } else {
                l.rang = true;
                if (!l.answered && b.call().startsWith("active")) {
                    l.answered = true;
                    out.add(new Action(a.id(), "answer"));
                }
            }
        }

        released.removeIf(id -> byId.get(id) == null || !inCall(byId.get(id).call()));
        for (Phone a : phones) {
            if (a.call() == null || links.containsKey(a.id()) || released.contains(a.id())) continue;
            if (!a.call().startsWith("dialing") && !a.call().startsWith("alerting")) continue;
            Phone b = find(phones, a.id(), dialled(a.call()));
            if (b == null) continue;                        // nobody we know: the engine's own "network" answers
            if (linked(b.id()) || !"idle".equals(b.call())) {
                out.add(new Action(a.id(), "hangup"));      // busy
                released.add(a.id());
                continue;
            }
            links.put(a.id(), new Link(b.id()));
            out.add(new Action(a.id(), "wait"));
            out.add(new Action(b.id(), "incoming " + callerId(a.number())));
        }
        return out;
    }

    /** The running phone (other than {@code fromId}) that has this number, or null. */
    public static Phone find(List<Phone> phones, String fromId, String number) {
        for (Phone p : phones) {
            if (!p.id().equals(fromId) && p.call() != null && sameNumber(p.number(), number)) return p;
        }
        return null;
    }

    private static boolean inCall(String call) {
        return !call.equals("idle") && !call.startsWith("ending");
    }

    private static String dialled(String call) {
        int sp = call.indexOf(' ');
        return sp < 0 ? "" : call.substring(sp + 1).strip();
    }

    private static String callerId(String number) {
        String n = CallText.tidyNumber(number);
        return CallText.validNumber(n) ? n : "";
    }

    /**
     * Whether two written numbers are the same subscriber: "0722 000 095", "+40722000095" and
     * "0040722000095" are. Numbers of nine digits or more are compared by their last nine.
     */
    public static boolean sameNumber(String a, String b) {
        String x = digits(a), y = digits(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        if (x.equals(y)) return true;
        return x.length() >= 9 && y.length() >= 9 && x.substring(x.length() - 9).equals(y.substring(y.length() - 9));
    }

    private static String digits(String s) {
        return s == null ? "" : s.replaceAll("[^0-9*#]", "");
    }

    /** The number a phone has until the user gives it one: 0722 and six digits from the model ("n95-8gb" -> 0722000095). */
    public static String defaultNumber(String phoneId) { return defaultNumber(phoneId, 1); }

    /** The same for a copy of the phone: copy 2 of the N95 8GB is 0722100095, copy 3 is 0722200095. */
    public static String defaultNumber(String phoneId, int copy) {
        String n = defaultNumberOf(phoneId);
        if (copy <= 1 || copy > 9) return n;
        int at = n.charAt(4) == '0' ? 4 : n.length() - 1;      // a free digit: after 0722, or the last one for a six-digit model
        return n.substring(0, at) + (char) ('0' + (at == 4 ? copy - 1 : copy)) + n.substring(at + 1);
    }

    private static String defaultNumberOf(String phoneId) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d+").matcher(phoneId == null ? "" : phoneId);
        String model = m.find() ? m.group() : "1";
        if (model.length() > 6) model = model.substring(0, 6);
        return "0722" + "0".repeat(6 - model.length()) + model;
    }
}
