package nokiaemu.profile;

import java.util.List;
import java.util.Set;

/**
 * One phone key: where it is on the artwork (art units), what the engine calls it (a QEMU key
 * name), in which slide states it can be pressed, and which PC keys press it. {@code halfQcode} is for a
 * two-stage key (a camera button): the engine key of its first stage, which goes down before this
 * key and comes up after it, as a finger does; null for an ordinary key. {@code round} is the radius of the corners (0: the
 * view chooses), {@code turn} how far the key is turned about its middle (degrees, clockwise) and {@code reach} how far
 * outside its drawn shape the mouse still finds it, for keys that are thin on the picture.
 */
public record KeyDef(String name, String label, String qcode, String halfQcode, boolean ellipse,
                     double x, double y, double w, double h,
                     double round, double turn, double reach,
                     Set<String> states, List<Integer> pcKeys) {

    /** Edges count as inside. */
    public boolean contains(double px, double py) {
        if (!drawn()) return false;
        if (turn != 0) {
            double a = Math.toRadians(-turn), ox = px - (x + w / 2), oy = py - (y + h / 2);
            px = x + w / 2 + ox * Math.cos(a) - oy * Math.sin(a);
            py = y + h / 2 + ox * Math.sin(a) + oy * Math.cos(a);
        }
        if (px < x - reach || py < y - reach || px > x + w + reach || py > y + h + reach) return false;
        if (!ellipse) return true;
        double dx = (px - (x + w / 2)) / (w / 2 + reach);
        double dy = (py - (y + h / 2)) / (h / 2 + reach);
        return dx * dx + dy * dy <= 1.0;
    }

    /** False for a key that is not on the picture (keyboard only). */
    public boolean drawn() { return w > 0 && h > 0; }

    public boolean visibleIn(String state) {
        return states.isEmpty() || states.contains(state);
    }
}
