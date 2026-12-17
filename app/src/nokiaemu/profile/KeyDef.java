package nokiaemu.profile;

import java.util.List;
import java.util.Set;

/**
 * One phone key: where it is on the artwork (art units), what the engine calls it (a QEMU key
 * name), in which slide states it can be pressed, and which PC keys press it.
 */
public record KeyDef(String name, String label, String qcode, boolean ellipse,
                     double x, double y, double w, double h,
                     Set<String> states, List<Integer> pcKeys) {

    /** Edges count as inside. */
    public boolean contains(double px, double py) {
        if (px < x || py < y || px > x + w || py > y + h) return false;
        if (!ellipse) return true;
        double dx = (px - (x + w / 2)) / (w / 2);
        double dy = (py - (y + h / 2)) / (h / 2);
        return dx * dx + dy * dy <= 1.0;
    }

    public boolean visibleIn(String state) {
        return states.isEmpty() || states.contains(state);
    }
}
