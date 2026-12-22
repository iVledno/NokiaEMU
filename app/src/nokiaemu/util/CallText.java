package nokiaemu.util;

/** Turns what the engine says about a voice call into sentences for the controls window. */
public final class CallText {
    private CallText() {}

    /** A caller's number as the engine takes it: up to 22 digits, * or #, with an optional + in front. */
    public static boolean validNumber(String number) {
        return number != null && number.matches("\\+?[0-9*#]{1,22}");
    }

    /** Spaces, brackets, dots, dashes and slashes people type into numbers, removed. */
    public static String tidyNumber(String typed) {
        return typed == null ? "" : typed.replaceAll("[\\s()./-]", "");
    }

    /** "active +40722123456" as the engine reports the call -> a sentence. */
    public static String describe(String state) {
        if (state == null || state.isBlank() || state.equals("idle")) return "No call.";
        int sp = state.indexOf(' ');
        String what = sp < 0 ? state : state.substring(0, sp);
        String number = sp < 0 ? "" : state.substring(sp + 1).strip();
        String who = number.isEmpty() ? "a hidden number" : number;
        return switch (what) {
            case "dialing" -> "The phone is calling " + who + "...";
            case "alerting" -> "The phone is calling " + who + " – ringing on the other side.";
            case "incoming" -> Character.toUpperCase(who.charAt(0)) + who.substring(1) + " is calling the phone.";
            case "waiting" -> Character.toUpperCase(who.charAt(0)) + who.substring(1)
                    + " is calling. The phone rings as soon as it has finished starting.";
            case "active" -> "In a call with " + who + ".";
            case "held" -> "The call with " + who + " is on hold.";
            case "ending" -> "The call is ending...";
            default -> "No call.";
        };
    }

    /** The engine's refusal as a sentence (its message ends in "call: a call is already in progress"). */
    public static String refusal(String message) {
        if (message == null) return "The phone refused.";
        if (message.contains("Property") && message.contains("not found")) {
            return "This engine cannot do calls yet. Run engine\\setup.sh again to update it.";
        }
        int i = message.lastIndexOf("call: ");
        String why = i >= 0 ? message.substring(i + 6).strip() : message.strip();
        if (why.isEmpty()) return "The phone refused.";
        why = Character.toUpperCase(why.charAt(0)) + why.substring(1);
        return why.endsWith(".") ? why : why + ".";
    }
}
