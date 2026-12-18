package nokiaemu.util;

import java.util.Locale;

/** The place the phone's GPS receiver reports: "latitude, longitude" as people copy it from a map. */
public final class GpsPosition {
    private GpsPosition() {}

    /** Nokia House in Espoo, where the phone was designed. */
    public static final String DEFAULT = "60.220600,24.757000";

    /**
     * What was typed -> "lat,lon" with six decimals, the form the engine takes. A decimal comma is allowed
     * when the two numbers are separated by a semicolon or a space. Throws IllegalArgumentException with a
     * reason meant for the user.
     */
    public static String parse(String typed) {
        String t = typed == null ? "" : typed.strip();
        String[] parts = t.contains(";") ? t.split(";") : t.matches(".*\\d\\s+[-+]?\\d.*") ? t.split("\\s+") : t.split(",");
        if (parts.length != 2) throw new IllegalArgumentException("type the position as latitude, longitude – for example 60.2206, 24.7570");
        double lat = number(parts[0]), lon = number(parts[1]);
        if (Math.abs(lat) > 90) throw new IllegalArgumentException("the latitude must be between -90 and 90");
        if (Math.abs(lon) > 180) throw new IllegalArgumentException("the longitude must be between -180 and 180");
        return String.format(Locale.ROOT, "%.6f,%.6f", lat, lon);
    }

    private static double number(String s) {
        String n = s.strip().replaceAll(",$", "").replace(',', '.');
        if (!n.matches("[-+]?\\d{1,3}(\\.\\d*)?")) throw new IllegalArgumentException("type the position as latitude, longitude – for example 60.2206, 24.7570");
        return Double.parseDouble(n);
    }

    /** "60.220600,24.757000" -> "60.2206, 24.757" for a text field. */
    public static String show(String position) {
        String[] p = position.split(",");
        return trim(p[0]) + ", " + trim(p[1]);
    }

    private static String trim(String n) {
        return n.contains(".") ? n.replaceAll("0+$", "").replaceAll("\\.$", "") : n;
    }
}
