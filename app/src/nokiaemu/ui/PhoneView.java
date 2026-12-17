package nokiaemu.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

import nokiaemu.profile.KeyDef;
import nokiaemu.profile.PhoneProfile;

/**
 * Draws the phone: the artwork for the current slide state, the live screen inside it, and a
 * highlight on every pressed key. Turns mouse presses on drawn keys into key down/up calls.
 * All geometry is in the profile's art units; zoom and the state's rotation are applied here.
 */
public final class PhoneView extends JComponent {

    /** Receives phone key presses made with the mouse. */
    public interface KeySink {
        void keyDown(KeyDef key);

        void keyUp(KeyDef key);
    }

    private final PhoneProfile profile;
    private final Map<String, BufferedImage> art = new HashMap<>();
    private final Set<String> pressed = new LinkedHashSet<>();
    private PhoneProfile.State state;
    private double zoom = 1.5;
    private Supplier<BufferedImage> frameSource = () -> null;
    private KeySink sink;
    private KeyDef mouseKey;
    private String statusTitle = "";
    private List<String> statusLines = List.of();
    private boolean showScreen;

    public PhoneView(PhoneProfile profile) throws IOException {
        this.profile = profile;
        for (PhoneProfile.State s : profile.states) {
            BufferedImage img;
            try {
                img = ImageIO.read(s.image().toFile());
            } catch (IOException e) {
                throw new IOException("cannot read the phone artwork " + s.image() + ": " + e.getMessage());
            }
            if (img == null) throw new IOException("the phone artwork " + s.image() + " is not an image");
            art.put(s.name(), img);
        }
        state = profile.states.get(0);
        setOpaque(false);
        MouseAdapter m = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) return;
                KeyDef k = keyAt(e.getPoint());
                if (k == null) return;
                mouseKey = k;
                setPressed(k.name(), true);
                if (sink != null) sink.keyDown(k);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) releaseMouseKey();
            }
        };
        addMouseListener(m);
    }

    /** Releases the key held with the mouse, if any (also called when the window loses focus). */
    public void releaseMouseKey() {
        if (mouseKey == null) return;
        KeyDef k = mouseKey;
        mouseKey = null;
        setPressed(k.name(), false);
        if (sink != null) sink.keyUp(k);
    }

    public void setKeySink(KeySink sink) { this.sink = sink; }

    public void setFrameSource(Supplier<BufferedImage> source) { this.frameSource = source; }

    /** True: paint the live screen. False: paint the status text in the screen area instead. */
    public void setShowScreen(boolean show) {
        showScreen = show;
        repaint();
    }

    public void setStatus(String title, List<String> lines) {
        statusTitle = title == null ? "" : title;
        statusLines = lines == null ? List.of() : List.copyOf(lines);
        repaint();
    }

    public void setPressed(String keyName, boolean down) {
        if (down ? pressed.add(keyName) : pressed.remove(keyName)) repaint();
    }

    public void clearPressed() {
        if (!pressed.isEmpty()) {
            pressed.clear();
            repaint();
        }
    }

    public PhoneProfile.State state() { return state; }

    public void setState(PhoneProfile.State s) {
        releaseMouseKey();
        state = s;
        revalidate();
        repaint();
    }

    public double zoom() { return zoom; }

    public void setZoom(double z) {
        zoom = z;
        revalidate();
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        Rectangle v = state.view();
        int w = (int) Math.ceil(v.width * zoom), h = (int) Math.ceil(v.height * zoom);
        return state.rotation() == 0 ? new Dimension(w, h) : new Dimension(h, w);
    }

    /** Component pixels -> art units for the current state, zoom and rotation. */
    AffineTransform artToComponent() {
        Rectangle v = state.view();
        AffineTransform t = new AffineTransform();
        if (state.rotation() == 90) {
            t.translate(v.height * zoom, 0);
            t.rotate(Math.PI / 2);
        } else if (state.rotation() == 270) {
            t.translate(0, v.width * zoom);
            t.rotate(-Math.PI / 2);
        }
        t.scale(zoom, zoom);
        t.translate(-v.x, -v.y);
        return t;
    }

    /** The phone key under a component point, or null. */
    public KeyDef keyAt(Point p) {
        try {
            Point2D a = artToComponent().inverseTransform(p, null);
            return profile.keyAt(state.name(), a.getX(), a.getY());
        } catch (java.awt.geom.NoninvertibleTransformException e) {
            return null;
        }
    }

    /** True when the point is on the phone's body (not on the transparent surround). */
    public boolean onBody(Point p) {
        try {
            Point2D a = artToComponent().inverseTransform(p, null);
            BufferedImage img = art.get(state.name());
            int ix = (int) (a.getX() * img.getWidth() / profile.artWidth);
            int iy = (int) (a.getY() * img.getHeight() / profile.artHeight);
            if (ix < 0 || iy < 0 || ix >= img.getWidth() || iy >= img.getHeight()) return false;
            return (img.getRGB(ix, iy) >>> 24) > 40;
        } catch (java.awt.geom.NoninvertibleTransformException e) {
            return false;
        }
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.transform(artToComponent());

            Rectangle v = state.view();
            g.clip(v);
            g.drawImage(art.get(state.name()), 0, 0, profile.artWidth, profile.artHeight, null);

            Rectangle sc = profile.screen;
            BufferedImage frame = showScreen ? frameSource.get() : null;
            if (frame != null) {
                boolean crisp = zoom == Math.rint(zoom) && frame.getWidth() == sc.width;
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        crisp ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(frame, sc.x, sc.y, sc.width, sc.height, null);
            } else {
                paintStatus(g, sc);
            }
            // a faint reflection on the glass
            g.setPaint(new GradientPaint(sc.x, sc.y, new Color(255, 255, 255, 22), sc.x + sc.width * 0.7f, sc.y + sc.height * 0.45f, new Color(255, 255, 255, 0)));
            g.fillRect(sc.x, sc.y, sc.width, sc.height);

            for (KeyDef k : profile.keys) {
                if (pressed.contains(k.name()) && k.drawn() && k.visibleIn(state.name())) paintPressed(g, k);
            }
        } finally {
            g.dispose();
        }
    }

    private static Shape shape(KeyDef k, double r) {
        return k.ellipse() ? new Ellipse2D.Double(k.x(), k.y(), k.w(), k.h())
                : new RoundRectangle2D.Double(k.x(), k.y(), k.w(), k.h(), r, r);
    }

    /** The middle of a key in component pixels. */
    public Point keyCentre(KeyDef k) {
        Point2D c = artToComponent().transform(new Point2D.Double(k.x() + k.w() / 2, k.y() + k.h() / 2), null);
        return new Point((int) Math.round(c.getX()), (int) Math.round(c.getY()));
    }

    /** A pressed key: its own picture sunk a little into the body, darker, with a shadow under its top edge. */
    private void paintPressed(Graphics2D g, KeyDef k) {
        double r = Math.min(8, Math.min(k.w(), k.h()) / 3);
        java.awt.geom.Area s = new java.awt.geom.Area(shape(k, r));
        // keys later in the file lie on top of this one: they do not move with it
        for (int i = profile.keys.indexOf(k) + 1; i < profile.keys.size(); i++) {
            KeyDef o = profile.keys.get(i);
            if (o.drawn() && o.visibleIn(state.name())) s.subtract(new java.awt.geom.Area(shape(o, 4)));
        }
        Graphics2D kg = (Graphics2D) g.create();
        try {
            kg.clip(s);
            double cx = k.x() + k.w() / 2, cy = k.y() + k.h() / 2;
            AffineTransform sink = new AffineTransform();
            sink.translate(cx, cy + 1.6);
            sink.scale(0.95, 0.95);
            sink.translate(-cx, -cy);
            Graphics2D ig = (Graphics2D) kg.create();
            ig.transform(sink);
            ig.drawImage(art.get(state.name()), 0, 0, profile.artWidth, profile.artHeight, null);
            ig.dispose();
            kg.setColor(new Color(0, 0, 0, 95));
            kg.fill(s);
            float top = (float) k.y();
            kg.setPaint(new GradientPaint(0, top, new Color(0, 0, 0, 150), 0, top + (float) Math.min(7, k.h() * 0.4), new Color(0, 0, 0, 0)));
            kg.fill(s);
            kg.setColor(new Color(120, 200, 255, 60));
            kg.setStroke(new BasicStroke(1f));
            kg.draw(s);
        } finally {
            kg.dispose();
        }
    }

    private void paintStatus(Graphics2D g, Rectangle sc) {
        g.setColor(new Color(6, 7, 10));
        g.fillRect(sc.x, sc.y, sc.width, sc.height);
        Shape old = g.getClip();
        g.clip(sc);
        g.setFont(new Font("Segoe UI", Font.BOLD, 13));
        g.setColor(new Color(235, 238, 242));
        int y = sc.y + 34;
        for (String line : wrap(statusTitle, g.getFontMetrics(), sc.width - 24)) {
            g.drawString(line, sc.x + 12, y);
            y += 17;
        }
        y += 6;
        g.setFont(new Font("Segoe UI", Font.PLAIN, 9));
        g.setColor(new Color(160, 168, 180));
        FontMetrics fm = g.getFontMetrics();
        for (String raw : statusLines) {
            for (String line : wrap(raw, fm, sc.width - 24)) {
                if (y > sc.y + sc.height - 8) break;
                g.drawString(line, sc.x + 12, y);
                y += 11;
            }
            y += 2;
        }
        g.setClip(old);
    }

    private static List<String> wrap(String text, FontMetrics fm, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            while (fm.stringWidth(word) > width && word.length() > 1) {       // a single over-long word (a path)
                int n = word.length();
                while (n > 1 && fm.stringWidth(line + (line.length() > 0 ? " " : "") + word.substring(0, n)) > width) n--;
                if (line.length() > 0) line.append(' ');
                line.append(word, 0, n);
                out.add(line.toString());
                line.setLength(0);
                word = word.substring(n);
            }
            if (line.length() > 0 && fm.stringWidth(line + " " + word) > width) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }
}
