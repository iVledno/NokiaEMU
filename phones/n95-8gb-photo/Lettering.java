import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;

/**
 * Replaces the lettering of the enlarged photo with cleanly drawn lettering: for each piece the
 * old marks are found inside a rough box (the bright pixels), painted out with the surface around
 * them, and the same text is drawn from a font into exactly the place the old marks took. The
 * NOKIA logo is not a font, so its own shape is kept and only its edges are made clean.
 * Boxes are in pixels of the finished art (4 per art unit).
 */
final class Lettering {
    private static final String FACE = "Agency FB";
    private static final Color WHITE = new Color(246, 247, 248);

    /** kind: text, voicemail, star, shift, space. */
    private record Item(String kind, String text, int x0, int y0, int x1, int y1) { }

    private static final int KY = 2164;     // the keypad boxes below were measured from this row down
    private static final Item[] KEYPAD = {
        k("text", "1", 283, 110, 325, 173), k("voicemail", "", 335, 136, 393, 175),
        k("text", "2", 540, 115, 590, 180), k("text", "abc", 592, 130, 660, 180),
        k("text", "def", 800, 125, 870, 175), k("text", "3", 880, 105, 935, 170),
        k("text", "4", 283, 234, 332, 300), k("text", "ghi", 338, 256, 400, 305),
        k("text", "5", 540, 245, 590, 305), k("text", "jkl", 598, 258, 660, 310),
        k("text", "mno", 795, 258, 875, 300), k("text", "6", 880, 235, 935, 300),
        k("text", "7", 283, 358, 324, 416), k("text", "pqrs", 328, 386, 406, 429),
        k("text", "8", 540, 370, 590, 430), k("text", "tuv", 595, 385, 662, 430),
        k("text", "wxyz", 790, 380, 880, 428), k("text", "9", 882, 355, 935, 420),
        k("star", "", 280, 493, 330, 546), k("text", "+", 349, 514, 381, 546),
        k("text", "0", 540, 515, 590, 570), k("space", "", 600, 548, 660, 572),
        k("shift", "", 818, 512, 858, 552), k("text", "#", 880, 490, 938, 550),
    };

    private static Item k(String kind, String text, int x0, int y0, int x1, int y1) {
        return new Item(kind, text, x0, y0 + KY, x1, y1 + KY);
    }

    static void apply(BufferedImage img, boolean keypad) {
        model(img);
        logo(img, moved(455, 1600, 765, 1690));
        if (keypad && System.getenv("NO_KEYPAD_LETTERING") == null) for (Item it : KEYPAD) redraw(img, it, 150, WHITE);
    }

    /** The boxes were measured before the art was enlarged about the screen (MakeSkin.regrow): this moves one along. */
    private static Rectangle moved(int x0, int y0, int x1, int y1) {
        AffineTransform t = AffineTransform.getScaleInstance(MakeSkin.OUT, MakeSkin.OUT);
        t.concatenate(MakeSkin.regrow());
        t.scale(1.0 / MakeSkin.OUT, 1.0 / MakeSkin.OUT);
        return t.createTransformedShape(new Rectangle(x0, y0, x1 - x0, y1 - y0)).getBounds();
    }

    /** "N95 8GB" above the screen: thin silver letters. */
    private static void model(BufferedImage img) {
        Rectangle box = moved(108, 92, 308, 162);
        Rectangle2D old = erase(img, box, 105);
        if (old == null) return;
        Graphics2D g = graphics(img);
        Font f = new Font("Segoe UI Semilight", Font.PLAIN, 100);
        Shape s = f.createGlyphVector(g.getFontRenderContext(), "N95 8GB").getOutline();
        g.setPaint(new GradientPaint(0, (float) old.getMinY(), new Color(176, 178, 182), 0, (float) old.getMaxY(), new Color(132, 134, 138)));
        g.fill(fit(s, old));
        g.dispose();
    }

    private static void redraw(BufferedImage img, Item it, int threshold, Color c) {
        Rectangle2D old = erase(img, moved(it.x0, it.y0, it.x1, it.y1), threshold);
        if (old == null) { System.out.println("lettering: nothing found for " + it.kind + " " + it.text); return; }
        Graphics2D g = graphics(img);
        g.setColor(c);
        double x = old.getX(), y = old.getY(), w = old.getWidth(), h = old.getHeight();
        switch (it.kind) {
            case "text" -> {
                Font f = new Font(FACE, Font.BOLD, 100);
                if (!f.getFamily().equals(FACE)) f = new Font("Bahnschrift", Font.BOLD, 100);
                g.fill(fit(f.createGlyphVector(g.getFontRenderContext(), it.text).getOutline(), old));
            }
            case "voicemail" -> {
                float t = (float) (h * 0.17);
                g.setStroke(new BasicStroke(t));
                double d = h - t;
                g.draw(new Ellipse2D.Double(x + t / 2, y + t / 2, d, d));
                g.draw(new Ellipse2D.Double(x + w - t / 2 - d, y + t / 2, d, d));
                g.draw(new Line2D.Double(x + h / 2, y + h - t / 2, x + w - h / 2, y + h - t / 2));
            }
            case "star" -> {
                g.setStroke(new BasicStroke((float) (h * 0.17)));
                double cx = x + w / 2, cy = y + h / 2, r = h / 2;
                for (int i = 0; i < 3; i++) {
                    double a = Math.PI / 2 + i * Math.PI / 3;
                    g.draw(new Line2D.Double(cx - r * Math.cos(a), cy - r * Math.sin(a), cx + r * Math.cos(a), cy + r * Math.sin(a)));
                }
            }
            case "space" -> {
                float t = (float) Math.max(4, h * 0.3);
                g.setStroke(new BasicStroke(t, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
                Path2D p = new Path2D.Double();
                p.moveTo(x + t / 2, y);
                p.lineTo(x + t / 2, y + h - t / 2);
                p.lineTo(x + w - t / 2, y + h - t / 2);
                p.lineTo(x + w - t / 2, y);
                g.draw(p);
            }
            case "shift" -> {
                float t = (float) (h * 0.13);
                g.setStroke(new BasicStroke(t, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
                double l = x + t / 2, r = x + w - t / 2, top = y + t, bot = y + h - t / 2, mid = y + h * 0.52, cx = x + w / 2, s = w * 0.2;
                Path2D p = new Path2D.Double();
                p.moveTo(cx, top);
                p.lineTo(r, mid);
                p.lineTo(cx + s, mid);
                p.lineTo(cx + s, bot);
                p.lineTo(cx - s, bot);
                p.lineTo(cx - s, mid);
                p.lineTo(l, mid);
                p.closePath();
                g.draw(p);
            }
            default -> throw new IllegalArgumentException(it.kind);
        }
        g.dispose();
    }

    /** The logo keeps its own shape: its coverage is enlarged, smoothed and cut to a clean edge. */
    private static void logo(BufferedImage img, Rectangle box) {
        int n = 4, w = box.width, h = box.height;
        BufferedImage cov = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = Math.max(0, Math.min(255, (lum(img.getRGB(box.x + x, box.y + y)) - 60) * 255 / 130));
                cov.getRaster().setSample(x, y, 0, v);
            }
        }
        BufferedImage big = new BufferedImage(w * n, h * n, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(cov, 0, 0, w * n, h * n, null);
        g.dispose();
        float[] kern = new float[81];
        java.util.Arrays.fill(kern, 1f / 81);
        big = new ConvolveOp(new Kernel(9, 9, kern), ConvolveOp.EDGE_NO_OP, null).filter(big, null);
        Rectangle2D old = erase(img, box, 105);
        if (old == null) return;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int in = 0;
                for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) if (big.getRaster().getSample(x * n + i, y * n + j, 0) > 118) in++;
                if (in == 0) continue;
                double a = in / (double) (n * n), t = (y - (old.getMinY() - box.y)) / Math.max(1, old.getHeight());
                int silver = (int) Math.round(236 - 46 * Math.max(0, Math.min(1, t)));
                int rgb = img.getRGB(box.x + x, box.y + y);
                int r = mix(rgb >> 16 & 255, silver, a), gr = mix(rgb >> 8 & 255, silver, a), b = mix(rgb & 255, Math.min(255, silver + 3), a);
                img.setRGB(box.x + x, box.y + y, rgb & 0xff000000 | r << 16 | gr << 8 | b);
            }
        }
    }

    private static int mix(int from, int to, double a) { return (int) Math.round(from + (to - from) * a); }

    private static Shape fit(Shape s, Rectangle2D to) {
        Rectangle2D b = s.getBounds2D();
        AffineTransform t = new AffineTransform();
        t.translate(to.getX(), to.getY());
        t.scale(to.getWidth() / b.getWidth(), to.getHeight() / b.getHeight());
        t.translate(-b.getX(), -b.getY());
        return t.createTransformedShape(s);
    }

    /**
     * Paints out the bright marks inside the box, row by row, with the surface on either side of
     * them. Returns the rectangle the marks took (from their half-bright edge), or null if none.
     */
    private static Rectangle2D erase(BufferedImage img, Rectangle box, int threshold) {
        int w = box.width, h = box.height, grow = 6;
        boolean[] mark = new boolean[w * h];
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = img.getRGB(box.x + x, box.y + y);
                int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                boolean grey = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) < 40;
                if (!grey || lum(rgb) < threshold) continue;
                mark[y * w + x] = true;
                minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            }
        }
        if (maxX < 0) return null;
        for (int y = 0; y < h; y++) {
            int x = 0;
            while (x < w) {
                if (!near(mark, w, h, x, y, grow)) { x++; continue; }
                int a = x;
                while (x < w && near(mark, w, h, x, y, grow)) x++;
                int left = side(img, box.x + a - 1, box.y + y, -1), right = side(img, box.x + x, box.y + y, 1);
                for (int i = a; i < x; i++) {
                    double t = (i - a + 1) / (double) (x - a + 1);
                    int old = img.getRGB(box.x + i, box.y + y);
                    int r = mix(left >> 16 & 255, right >> 16 & 255, t), g = mix(left >> 8 & 255, right >> 8 & 255, t), b = mix(left & 255, right & 255, t);
                    img.setRGB(box.x + i, box.y + y, old & 0xff000000 | r << 16 | g << 8 | b);
                }
            }
        }
        // the painted-out rows are evened out top to bottom so no streaks are left
        smooth(img, new Rectangle(box.x + minX - grow, box.y + minY - grow, maxX - minX + 2 * grow + 1, maxY - minY + 2 * grow + 1), mark, box, grow);
        return new Rectangle2D.Double(box.x + minX + 0.5, box.y + minY + 0.5, maxX - minX, maxY - minY);
    }

    private static void smooth(BufferedImage img, Rectangle area, boolean[] mark, Rectangle box, int grow) {
        int[] src = img.getRGB(area.x, area.y, area.width, area.height, null, 0, area.width);
        for (int y = 0; y < area.height; y++) {
            for (int x = 0; x < area.width; x++) {
                int bx = area.x + x - box.x, by = area.y + y - box.y;
                if (bx < 0 || by < 0 || bx >= box.width || by >= box.height || !near(mark, box.width, box.height, bx, by, grow)) continue;
                int r = 0, g = 0, b = 0, n = 0;
                for (int dy = -3; dy <= 3; dy++) {
                    int yy = y + dy;
                    if (yy < 0 || yy >= area.height) continue;
                    int p = src[yy * area.width + x];
                    r += p >> 16 & 255; g += p >> 8 & 255; b += p & 255; n++;
                }
                int old = src[y * area.width + x];
                img.setRGB(area.x + x, area.y + y, old & 0xff000000 | (r / n) << 16 | (g / n) << 8 | b / n);
            }
        }
    }

    private static boolean near(boolean[] mark, int w, int h, int x, int y, int d) {
        for (int j = Math.max(0, y - d); j <= Math.min(h - 1, y + d); j++) {
            for (int i = Math.max(0, x - d); i <= Math.min(w - 1, x + d); i++) if (mark[j * w + i]) return true;
        }
        return false;
    }

    /** The average of four pixels going away from a painted-out run. */
    private static int side(BufferedImage img, int x, int y, int dir) {
        int r = 0, g = 0, b = 0, n = 0;
        for (int i = 0; i < 4; i++) {
            int xx = x + dir * i;
            if (xx < 0 || xx >= img.getWidth()) break;
            int p = img.getRGB(xx, y);
            r += p >> 16 & 255; g += p >> 8 & 255; b += p & 255; n++;
        }
        return n == 0 ? 0 : (r / n) << 16 | (g / n) << 8 | b / n;
    }

    private static int lum(int rgb) { return ((rgb >> 16 & 255) * 3 + (rgb >> 8 & 255) * 6 + (rgb & 255)) / 10; }

    private static Graphics2D graphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g;
    }
}
