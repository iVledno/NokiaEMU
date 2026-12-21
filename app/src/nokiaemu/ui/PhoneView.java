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

    /** The finger on a touch phone's screen, in screen pixels; down is true to touch, false to lift, null while it moves. */
    public interface TouchSink {
        void touch(int x, int y, Boolean down);
    }

    private final PhoneProfile profile;
    private final Map<String, BufferedImage> art = new HashMap<>();
    /** The artwork resampled to exactly the pixels it covers on screen, per state, for sizedFor. */
    private final Map<String, BufferedImage> sized = new HashMap<>();
    private double sizedFor;
    private final Set<String> pressed = new LinkedHashSet<>();
    private PhoneProfile.State state;
    private double zoom = 1.5;
    private Supplier<BufferedImage> frameSource = () -> null;
    private KeySink sink;
    private KeyDef mouseKey;
    private TouchSink touchSink;
    private Point finger;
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
                Point f = k == null ? screenPoint(e.getPoint()) : null;
                if (f != null && touchSink != null) {
                    finger = f;
                    touchSink.touch(f.x, f.y, Boolean.TRUE);
                }
                if (k == null) return;
                mouseKey = k;
                setPressed(k.name(), true);
                if (sink != null) sink.keyDown(k);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) releaseMouseKey();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (finger == null || touchSink == null) return;
                Point f = screenPointClamped(e.getPoint());
                if (f.equals(finger)) return;
                finger = f;
                touchSink.touch(f.x, f.y, null);
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    /** Releases the key held with the mouse, if any (also called when the window loses focus). */
    public void releaseMouseKey() {
        if (finger != null) {
            Point f = finger;
            finger = null;
            if (touchSink != null) touchSink.touch(f.x, f.y, Boolean.FALSE);
        }
        if (mouseKey == null) return;
        KeyDef k = mouseKey;
        mouseKey = null;
        setPressed(k.name(), false);
        if (sink != null) sink.keyUp(k);
    }

    public void setKeySink(KeySink sink) { this.sink = sink; }

    public void setTouchSink(TouchSink sink) { this.touchSink = sink; }

    /** The screen pixel under a component point on a touch phone whose screen is on, or null. */
    public Point screenPoint(Point p) {
        if (!profile.touch || !showScreen) return null;
        Point f = screenPointClamped(p);
        try {
            Point2D a = artToComponent().inverseTransform(p, null);
            return profile.screen.contains(a.getX(), a.getY()) ? f : null;
        } catch (java.awt.geom.NoninvertibleTransformException e) {
            return null;
        }
    }

    /** The screen pixel nearest to a component point (a finger that slides off the glass stays at its edge). */
    private Point screenPointClamped(Point p) {
        Rectangle sc = profile.screen;
        try {
            Point2D a = artToComponent().inverseTransform(p, null);
            int x = (int) Math.floor(a.getX() - sc.x), y = (int) Math.floor(a.getY() - sc.y);
            return new Point(Math.max(0, Math.min(sc.width - 1, x)), Math.max(0, Math.min(sc.height - 1, y)));
        } catch (java.awt.geom.NoninvertibleTransformException e) {
            return new Point(0, 0);
        }
    }

    public void setFrameSource(Supplier<BufferedImage> source) { this.frameSource = source; }

    /** Something drawn on top of the phone's screen picture (a video call's pictures); null for nothing. */
    public interface Overlay { void paint(Graphics2D g, Rectangle screen); }
    private volatile Overlay overlay;
    public void setOverlay(Overlay o) {
        overlay = o;
        repaint();
    }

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

    /** Repaints the phone's screen only: a video call does this many times a second. */
    public void repaintScreen() {
        Rectangle r = artToComponent().createTransformedShape(profile.screen).getBounds();
        r.grow(2, 2);
        repaint(r);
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

    /**
     * The current state's artwork at the size it is shown: the big picture is reduced once, in
     * halving steps (each an average of four pixels), so it stays sharp instead of shimmering the way
     * a single large reduction at paint time does.
     */
    private BufferedImage sizedArt() {
        double px = zoom * deviceScale;
        if (px != sizedFor) {
            sized.clear();
            sizedFor = px;
        }
        return sized.computeIfAbsent(state.name(), n -> {
            BufferedImage img = art.get(n);
            int w = (int) Math.round(profile.artWidth * px), h = (int) Math.round(profile.artHeight * px);
            if (w >= img.getWidth()) return img;
            while (img.getWidth() / 2 >= w) img = resample(img, img.getWidth() / 2, img.getHeight() / 2, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            return img.getWidth() == w ? img : resample(img, w, h, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        });
    }

    private static BufferedImage resample(BufferedImage src, int w, int h, Object how) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, how);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    private double deviceScale = 1;

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        try {
            deviceScale = Math.abs(g.getTransform().getScaleX()) > 0 ? Math.abs(g.getTransform().getScaleX()) : Math.abs(g.getTransform().getShearX());
            if (deviceScale <= 0) deviceScale = 1;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.transform(artToComponent());

            Rectangle v = state.view();
            g.clip(v);
            g.drawImage(sizedArt(), 0, 0, profile.artWidth, profile.artHeight, null);

            Rectangle sc = profile.screen;
            BufferedImage frame = showScreen ? frameSource.get() : null;
            if (frame != null) {
                boolean crisp = zoom == Math.rint(zoom) && frame.getWidth() == sc.width;
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        crisp ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(frame, sc.x, sc.y, sc.width, sc.height, null);
                Overlay o = overlay;
                if (o != null) {
                    // upright for whoever looks at the phone, also when the phone is turned on its side
                    Graphics2D og = (Graphics2D) g.create();
                    Rectangle upright = sc;
                    if (state.rotation() % 180 != 0) {
                        og.rotate(-Math.toRadians(state.rotation()), sc.getCenterX(), sc.getCenterY());
                        upright = new Rectangle((int) Math.round(sc.getCenterX() - sc.height / 2.0), (int) Math.round(sc.getCenterY() - sc.width / 2.0), sc.height, sc.width);
                    }
                    o.paint(og, upright);
                    og.dispose();
                }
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

    /** The key as drawn; r is the corner arc of a key whose profile gives no corner radius. */
    private static Shape shape(KeyDef k, double r) {
        if (k.round() > 0) r = 2 * k.round();
        Shape s = k.ellipse() ? new Ellipse2D.Double(k.x(), k.y(), k.w(), k.h())
                : new RoundRectangle2D.Double(k.x(), k.y(), k.w(), k.h(), r, r);
        return k.turn() == 0 ? s
                : AffineTransform.getRotateInstance(Math.toRadians(k.turn()), k.x() + k.w() / 2, k.y() + k.h() / 2).createTransformedShape(s);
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
            ig.drawImage(sizedArt(), 0, 0, profile.artWidth, profile.artHeight, null);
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
