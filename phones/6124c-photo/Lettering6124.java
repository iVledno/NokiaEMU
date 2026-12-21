import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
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

/**
 * Makes the enlarged 6124 classic photograph clean without inventing anything: the glossy body is evened out
 * (the photograph's JPEG grain, enlarged, looks like dirt), and everything printed on the phone is redrawn with
 * a clean edge in the place and colour it has in the photograph. Key digits and letters are set from a font
 * into exactly the box their marks took; logos and symbols keep their own shape and only get a clean edge.
 * Boxes are in pixels of the finished art (4 per art unit).
 */
final class Lettering6124 {
    /** kind: text, digit, shape, bar, handset, star, voicemail, space. The menu key's sign, the Vodafone mark and the two small signs left of # stay as photographed. */
    private record Item(String kind, String text, int x0, int y0, int x1, int y1) { }

    private static final int KY = 2288;     // the keypad boxes below were measured from this row down
    private static final Item[] ITEMS = {
        new Item("shape", "NOKIA", 530, 262, 900, 358),
        new Item("shape", "vodafone", 588, 1738, 1012, 1834),
        new Item("bar", "left bar", 200, 1942, 392, 1998),
        new Item("bar", "right bar", 1070, 1942, 1256, 1998),
        new Item("text", "C", 1204, 2100, 1278, 2176),
        new Item("handset", "call", 200, 2282, 400, 2352),
        new Item("handset", "end", 1070, 2272, 1262, 2356),
        k("digit", "1", 212, 140, 282, 262), k("voicemail", "", 292, 196, 396, 262),
        k("digit", "2", 626, 150, 706, 268), k("text", "abc", 712, 190, 828, 268),
        k("text", "def", 1058, 184, 1174, 262), k("digit", "3", 1176, 148, 1252, 262),
        k("digit", "4", 208, 322, 286, 438), k("text", "ghi", 296, 364, 404, 446),
        k("digit", "5", 626, 332, 706, 446), k("text", "jkl", 714, 368, 806, 450),
        k("text", "mno", 1024, 368, 1170, 436), k("digit", "6", 1172, 322, 1250, 438),
        k("digit", "7", 212, 498, 286, 612), k("text", "pqrs", 300, 548, 450, 622),
        k("digit", "8", 626, 508, 706, 622), k("text", "tuv", 714, 552, 826, 622),
        k("text", "wxyz", 1000, 548, 1168, 622), k("digit", "9", 1166, 502, 1246, 618),
        k("star", "", 214, 690, 296, 772), k("text", "+", 352, 724, 412, 786),
        k("digit", "0", 626, 690, 708, 812), k("space", "", 712, 764, 800, 812),
        k("text", "#", 1154, 690, 1226, 772),
    };

    private static Item k(String kind, String text, int x0, int y0, int x1, int y1) {
        return new Item(kind, text, x0, y0 + KY, x1, y1 + KY);
    }

    static void apply(BufferedImage img) {
        even(img);
        for (Item it : ITEMS) redraw(img, it);
    }

    /**
     * Evens out flat surfaces and keeps edges: each pixel becomes the average of the pixels around it that
     * are close to it in colour (a bilateral filter). Transparent pixels are left alone and not counted.
     */
    private static void even(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight(), rad = 7;
        int[] src = img.getRGB(0, 0, w, h, null, 0, w), out = src.clone();
        double[] range = new double[256 * 3 + 1];
        for (int i = 0; i < range.length; i++) range[i] = Math.exp(-(double) i * i / (2 * 26.0 * 26.0));
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = src[y * w + x];
                if (p >>> 24 < 255) continue;
                int pr = p >> 16 & 255, pg = p >> 8 & 255, pb = p & 255;
                double sr = 0, sg = 0, sb = 0, sw = 0;
                for (int dy = -rad; dy <= rad; dy += 1) {
                    int yy = y + dy;
                    if (yy < 0 || yy >= h) continue;
                    for (int dx = -rad; dx <= rad; dx += 1) {
                        int xx = x + dx;
                        if (xx < 0 || xx >= w) continue;
                        int q = src[yy * w + xx];
                        if (q >>> 24 < 255) continue;
                        int qr = q >> 16 & 255, qg = q >> 8 & 255, qb = q & 255;
                        double wt = range[Math.abs(qr - pr) + Math.abs(qg - pg) + Math.abs(qb - pb)];
                        sr += wt * qr; sg += wt * qg; sb += wt * qb; sw += wt;
                    }
                }
                out[y * w + x] = 0xff000000 | (int) Math.round(sr / sw) << 16 | (int) Math.round(sg / sw) << 8 | (int) Math.round(sb / sw);
            }
        }
        img.setRGB(0, 0, w, h, out, 0, w);
    }

    private static void redraw(BufferedImage img, Item it) {
        Rectangle box = new Rectangle(it.x0, it.y0, it.x1 - it.x0, it.y1 - it.y0);
        int w = box.width, h = box.height;
        int[] before = img.getRGB(box.x, box.y, w, h, null, 0, w);
        // how far each pixel is from the surface it sits on: the surface of a row is what its two ends show
        double[] far = new double[w * h];
        double top = 0;
        for (int y = 0; y < h; y++) {
            int l = ends(before, w, y, 0), r = ends(before, w, y, w - 5);
            for (int x = 0; x < w; x++) {
                double t = x / (double) (w - 1);
                int p = before[y * w + x];
                double d = Math.abs((p >> 16 & 255) - mix(l >> 16 & 255, r >> 16 & 255, t)) + Math.abs((p >> 8 & 255) - mix(l >> 8 & 255, r >> 8 & 255, t))
                        + Math.abs((p & 255) - mix(l & 255, r & 255, t));
                far[y * w + x] = d;
                top = Math.max(top, d);
            }
        }
        if (top < 45) { System.out.println("lettering: nothing found for " + it.kind + " " + it.text); return; }
        double lo = top * 0.22, hi = top * 0.62;
        boolean[] mark = new boolean[w * h];
        int minX = w, minY = h, maxX = -1, maxY = -1;
        long cr = 0, cg = 0, cb = 0, cn = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double d = far[y * w + x];
                if (d < (lo + hi) / 2) continue;
                mark[y * w + x] = true;
                minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y);
                if (d > top * 0.8) { int p = before[y * w + x]; cr += p >> 16 & 255; cg += p >> 8 & 255; cb += p & 255; cn++; }
            }
        }
        if (maxX < 0 || cn == 0) return;
        Color ink = new Color((int) (cr / cn), (int) (cg / cn), (int) (cb / cn));
        erase(img, box, mark);
        Rectangle2D old = new Rectangle2D.Double(box.x + minX + 0.5, box.y + minY + 0.5, maxX - minX, maxY - minY);
        double x = old.getX(), y = old.getY(), ow = old.getWidth(), oh = old.getHeight();
        Graphics2D g = graphics(img);
        g.setColor(ink);
        switch (it.kind) {
            case "digit" -> g.fill(fit(new Font("Segoe UI Semilight", Font.PLAIN, 100).createGlyphVector(g.getFontRenderContext(), it.text).getOutline(), old));
            case "text" -> g.fill(fit(new Font("Segoe UI", Font.PLAIN, 100).createGlyphVector(g.getFontRenderContext(), it.text).getOutline(), old));
            case "voicemail" -> {
                float t = (float) (oh * 0.16);
                g.setStroke(new BasicStroke(t));
                double d = oh - t;
                g.draw(new Ellipse2D.Double(x + t / 2, y + t / 2, d, d));
                g.draw(new Ellipse2D.Double(x + ow - t / 2 - d, y + t / 2, d, d));
                g.draw(new Line2D.Double(x + oh / 2, y + oh - t / 2, x + ow - oh / 2, y + oh - t / 2));
            }
            case "space" -> {
                float t = (float) Math.max(5, oh * 0.3);
                g.setStroke(new BasicStroke(t, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
                Path2D p = new Path2D.Double();
                p.moveTo(x + t / 2, y);
                p.lineTo(x + t / 2, y + oh - t / 2);
                p.lineTo(x + ow - t / 2, y + oh - t / 2);
                p.lineTo(x + ow - t / 2, y);
                g.draw(p);
            }
            case "bar" -> g.fill(new java.awt.geom.RoundRectangle2D.Double(x, y, ow, oh, oh, oh));
            case "star" -> {
                g.setStroke(new BasicStroke((float) (oh * 0.11), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                double cx = x + ow / 2, cy = y + oh / 2, r = Math.min(ow, oh) / 2;
                for (int i = 0; i < 3; i++) {
                    double a = Math.PI / 2 + i * Math.PI / 3;
                    g.draw(new Line2D.Double(cx - r * Math.cos(a), cy - r * Math.sin(a), cx + r * Math.cos(a), cy + r * Math.sin(a)));
                }
            }
            case "handset" -> {
                // a telephone handset seen from the side, lying face down: an arched grip with an ear piece at each end
                float t = (float) (oh * 0.36);
                double l = x + t * 0.9, r = x + ow - t * 0.9, bot = y + oh - t * 0.75;
                g.setStroke(new BasicStroke(t, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
                g.draw(new java.awt.geom.QuadCurve2D.Double(l, bot, x + ow / 2, y - oh * 0.30 + t, r, bot));
                double ew = t * 2.3, eh = t * 1.6;
                for (double ex : new double[] { l, r }) {
                    AffineTransform keep = g.getTransform();
                    g.rotate(ex == l ? -0.55 : 0.55, ex, bot);
                    g.fill(new java.awt.geom.RoundRectangle2D.Double(ex - ew / 2, bot - eh / 2, ew, eh, eh * 0.6, eh * 0.6));
                    g.setTransform(keep);
                }
            }
            case "shape" -> shape(img, box, far, lo, hi, ink);
            default -> throw new IllegalArgumentException(it.kind);
        }
        g.dispose();
    }

    /** The mark keeps its own shape: its coverage is enlarged, smoothed and cut to a clean edge. */
    private static void shape(BufferedImage img, Rectangle box, double[] far, double lo, double hi, Color ink) {
        int n = 4, w = box.width, h = box.height, bw = w * n, bh = h * n;
        float[] cov = new float[bw * bh];
        for (int y = 0; y < bh; y++) {
            double fy = Math.max(0, Math.min(h - 1.001, (y + 0.5) / n - 0.5));
            int y0 = (int) fy;
            for (int x = 0; x < bw; x++) {
                double fx = Math.max(0, Math.min(w - 1.001, (x + 0.5) / n - 0.5));
                int x0 = (int) fx;
                double a = fx - x0, b = fy - y0;
                double v = far[y0 * w + x0] * (1 - a) * (1 - b) + far[y0 * w + x0 + 1] * a * (1 - b) + far[(y0 + 1) * w + x0] * (1 - a) * b + far[(y0 + 1) * w + x0 + 1] * a * b;
                cov[y * bw + x] = (float) Math.max(0, Math.min(1, (v - lo) / (hi - lo)));
            }
        }
        cov = blur(blur(cov, bw, bh, 5), bw, bh, 5);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int in = 0;
                for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) if (cov[(y * n + j) * bw + x * n + i] > 0.5f) in++;
                if (in == 0) continue;
                double a = in / (double) (n * n);
                int rgb = img.getRGB(box.x + x, box.y + y);
                int r = mix(rgb >> 16 & 255, ink.getRed(), a), gr = mix(rgb >> 8 & 255, ink.getGreen(), a), b = mix(rgb & 255, ink.getBlue(), a);
                img.setRGB(box.x + x, box.y + y, rgb & 0xff000000 | r << 16 | gr << 8 | b);
            }
        }
    }

    private static float[] blur(float[] v, int w, int h, int rad) {
        float[] t = new float[w * h], out = new float[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float s = 0; int c = 0;
                for (int i = Math.max(0, x - rad); i <= Math.min(w - 1, x + rad); i++) { s += v[y * w + i]; c++; }
                t[y * w + x] = s / c;
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float s = 0; int c = 0;
                for (int j = Math.max(0, y - rad); j <= Math.min(h - 1, y + rad); j++) { s += t[j * w + x]; c++; }
                out[y * w + x] = s / c;
            }
        }
        return out;
    }

    /** The average of five pixels of a row, from x. */
    private static int ends(int[] px, int w, int y, int x) {
        int r = 0, g = 0, b = 0;
        for (int i = 0; i < 5; i++) { int p = px[y * w + x + i]; r += p >> 16 & 255; g += p >> 8 & 255; b += p & 255; }
        return (r / 5) << 16 | (g / 5) << 8 | b / 5;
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

    /** Paints out the marks, row by row, with the surface on either side of them, then evens the rows out. */
    private static void erase(BufferedImage img, Rectangle box, boolean[] mark) {
        int w = box.width, h = box.height, grow = 7;
        boolean[] wide = new boolean[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) wide[y * w + x] = near(mark, w, h, x, y, grow);
        for (int y = 0; y < h; y++) {
            int x = 0;
            while (x < w) {
                if (!wide[y * w + x]) { x++; continue; }
                int a = x;
                while (x < w && wide[y * w + x]) x++;
                int left = side(img, box.x + a - 1, box.y + y, -1), right = side(img, box.x + x, box.y + y, 1);
                for (int i = a; i < x; i++) {
                    double t = (i - a + 1) / (double) (x - a + 1);
                    int old = img.getRGB(box.x + i, box.y + y);
                    int r = mix(left >> 16 & 255, right >> 16 & 255, t), g = mix(left >> 8 & 255, right >> 8 & 255, t), b = mix(left & 255, right & 255, t);
                    img.setRGB(box.x + i, box.y + y, old & 0xff000000 | r << 16 | g << 8 | b);
                }
            }
        }
        int[] src = img.getRGB(box.x, box.y, w, h, null, 0, w);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!wide[y * w + x]) continue;
                int r = 0, g = 0, b = 0, n = 0;
                for (int dy = -4; dy <= 4; dy++) {
                    int yy = y + dy;
                    if (yy < 0 || yy >= h) continue;
                    int p = src[yy * w + x];
                    r += p >> 16 & 255; g += p >> 8 & 255; b += p & 255; n++;
                }
                img.setRGB(box.x + x, box.y + y, src[y * w + x] & 0xff000000 | (r / n) << 16 | (g / n) << 8 | b / n);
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

    private static Graphics2D graphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g;
    }
}
