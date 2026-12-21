import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;

import javax.imageio.ImageIO;

/**
 * Builds the 6124 classic photo skin from source/photo-4x.png: the phone cut from the product photograph and
 * enlarged smoothly to four pixels per art unit (make-skin.bat, prep.py; no AI enlarger). Here the white around
 * the phone is made transparent, its outline smoothed, the body evened out and the lettering redrawn
 * (Lettering6124.java), and the screen is blanked: the photograph shows a menu there, the emulator
 * draws the live screen.
 *
 *   javac -d out/skin phones/6124c-photo/MakeSkin6124.java && java -cp out/skin MakeSkin6124
 *
 * One art unit is one phone pixel (0.535 pixels of the picture): the art is 374x822 units, the 240x320
 * screen is at (61,101). phone.json uses the
 * same units.
 *
 * The phone is black on a white ground, so the ground is found by walking in from the
 * picture's edges over near-white pixels: the phone itself stops the walk.
 */
public class MakeSkin6124 {
    static final int K = 4;
    static final double SCREEN_X = 60, SCREEN_Y = 100, SCREEN_W = 242, SCREEN_H = 322;
    static final int GROUND = 224;   // every channel at least this: the white ground

    public static void main(String[] a) throws Exception {
        File dir = new File("phones/6124c-photo");
        BufferedImage src = ImageIO.read(new File(dir, "source/photo-4x.png"));
        BufferedImage cut = traceOutline(src);
        Lettering6124.apply(cut);
        Graphics2D g = cut.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect((int) Math.round(SCREEN_X * K), (int) Math.round(SCREEN_Y * K), (int) Math.round(SCREEN_W * K), (int) Math.round(SCREEN_H * K));
        g.dispose();
        new File(dir, "art").mkdirs();
        ImageIO.write(cut, "png", new File(dir, "art/phone.png"));
        System.out.println("wrote art/phone.png " + cut.getWidth() + "x" + cut.getHeight());
    }

    /**
     * The phone's outline, traced: in every row the phone runs from its first pixel that is not ground to its last
     * dark pixel (the photograph has a soft grey shadow on the right, which is left out that way), and the two
     * edges are then smoothed along the phone so they are clean lines. Everything between them is the phone.
     */
    static BufferedImage traceOutline(BufferedImage src) {
        int w = src.getWidth(), h = src.getHeight();
        double[] left = new double[h], right = new double[h];
        for (int y = 0; y < h; y++) {
            int l = -1, r = -1;
            for (int x = 0; x < w; x++) {
                int lo = low(src.getRGB(x, y));
                if (l < 0 && lo < 185) l = x;
                if (lo < 120) r = x;
            }
            if (l < 0 || r < 0 || r - l < 40) { left[y] = Double.NaN; right[y] = Double.NaN; continue; }
            left[y] = l; right[y] = r + 3;
        }
        left = even(left, true); right = even(right, false);
        // the same down every column, for the top and bottom ends, where the edge runs along the rows
        double[] top = new double[w], bottom = new double[w];
        for (int x = 0; x < w; x++) {
            int t = -1, b = -1;
            for (int y = 0; y < h; y++) {
                int lo = low(src.getRGB(x, y));
                if (t < 0 && lo < 185) t = y;
                if (lo < 120) b = y;
            }
            if (t < 0 || b < 0 || b - t < 40) { top[x] = Double.NaN; bottom[x] = Double.NaN; continue; }
            top[x] = t; bottom[x] = b + 3;
        }
        top = even(top, true); bottom = even(bottom, false);
        // One clean shape is fitted to the four traced edges: straight sides where the middle of each edge
        // lies, and at each end the corner radius that follows the traced edge best.
        double lx = middle(left), rx = middle(right), ty = middle(top), by = middle(bottom);
        double rt = radius(left, lx, ty, 1), rb = radius(left, lx, by, -1);
        System.out.println("outline: x " + lx + ".." + rx + ", y " + ty + ".." + by + ", corner radius " + rt + " top, " + rb + " bottom");
        java.awt.geom.Path2D p = new java.awt.geom.Path2D.Double();
        double k = 0.5523;
        p.moveTo(lx + rt, ty); p.lineTo(rx - rt, ty);
        p.curveTo(rx - rt + rt * k, ty, rx, ty + rt - rt * k, rx, ty + rt);
        p.lineTo(rx, by - rb);
        p.curveTo(rx, by - rb + rb * k, rx - rb + rb * k, by, rx - rb, by);
        p.lineTo(lx + rb, by);
        p.curveTo(lx + rb - rb * k, by, lx, by - rb + rb * k, lx, by - rb);
        p.lineTo(lx, ty + rt);
        p.curveTo(lx, ty + rt - rt * k, lx + rt - rt * k, ty, lx + rt, ty);
        p.closePath();
        BufferedImage mask = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D mg = mask.createGraphics();
        mg.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        mg.setColor(Color.WHITE);
        mg.fill(p);
        mg.dispose();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int al = mask.getRaster().getSample(x, y, 0);
                if (al > 0) out.setRGB(x, y, al << 24 | (src.getRGB(x, y) & 0xffffff));
            }
        }
        // the rim, drawn: a thin metal edge all the way round, lit from the upper left as in the photograph. It also
        // covers what is left of the white ground where the fitted shape is a little wider than the phone.
        Graphics2D og = out.createGraphics();
        og.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        og.setClip(p);
        og.setPaint(new java.awt.GradientPaint((float) lx, (float) ty, new Color(206, 209, 213), (float) rx, (float) by, new Color(70, 73, 78)));
        og.setStroke(new java.awt.BasicStroke(22f));
        og.draw(p);
        og.setPaint(new Color(20, 21, 23));
        og.setStroke(new java.awt.BasicStroke(3f));
        java.awt.geom.AffineTransform in = java.awt.geom.AffineTransform.getTranslateInstance((lx + rx) / 2, (ty + by) / 2);
        in.scale(1 - 24 / (rx - lx), 1 - 24 / (by - ty));
        in.translate(-(lx + rx) / 2, -(ty + by) / 2);
        og.draw(in.createTransformedShape(p));
        og.dispose();
        return out;
    }

    /** The median of the middle half of an edge: where it runs straight. */
    static double middle(double[] v) {
        double[] m = java.util.Arrays.copyOfRange(v, v.length / 4, v.length * 3 / 4);
        m = java.util.Arrays.stream(m).filter(d -> !Double.isNaN(d)).sorted().toArray();
        return m[m.length / 2];
    }

    /** The corner radius whose arc follows the traced left edge best, at the end that starts at row y0 (dir 1 = down from the top). */
    static double radius(double[] left, double lx, double y0, int dir) {
        double best = 100, bestErr = Double.MAX_VALUE;
        for (double r = 60; r <= 520; r += 4) {
            double err = 0; int n = 0;
            for (int d = 12; d < 520; d += 4) {
                int y = (int) Math.round(y0 + dir * d);
                if (y < 0 || y >= left.length || Double.isNaN(left[y])) continue;
                double want = d >= r ? lx : lx + r - Math.sqrt(r * r - (r - d) * (r - d));
                err += Math.abs(left[y] - want); n++;
            }
            if (n > 0 && err / n < bestErr) { bestErr = err / n; best = r; }
        }
        return best;
    }

    /** A median over 21 rows takes out single rows that went wrong, an average over 13 makes the line smooth. */
    static double[] even(double[] v, boolean isLeft) {
        int h = v.length;
        double[] med = new double[h], out = new double[h];
        for (int y = 0; y < h; y++) {
            if (Double.isNaN(v[y])) { med[y] = Double.NaN; continue; }
            double[] win = new double[21]; int n = 0;
            for (int j = y - 10; j <= y + 10; j++) if (j >= 0 && j < h && !Double.isNaN(v[j])) win[n++] = v[j];
            java.util.Arrays.sort(win, 0, n);
            med[y] = win[n / 2];
        }
        for (int y = 0; y < h; y++) {
            if (Double.isNaN(med[y])) { out[y] = Double.NaN; continue; }
            double s = 0; int n = 0;
            for (int j = y - 6; j <= y + 6; j++) if (j >= 0 && j < h && !Double.isNaN(med[j])) { s += med[j]; n++; }
            out[y] = s / n;
        }
        return out;
    }

    /** (not used any more: the outline is traced by traceOutline) The cut-out's edge follows the photograph's pixels, enlarged: here it becomes one smooth line, a little inside. */
    static void smoothOutline(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight(), rad = 9;
        float[] a = new float[w * h];
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < a.length; i++) a[i] = (px[i] >>> 24) / 255f;
        for (int pass = 0; pass < 2; pass++) {
            float[] t = new float[w * h];
            for (int y = 0; y < h; y++) {
                float s = 0;
                for (int x = -rad; x < w; x++) {
                    if (x + rad < w) s += a[y * w + x + rad];
                    if (x - rad - 1 >= 0) s -= a[y * w + x - rad - 1];
                    if (x >= 0) t[y * w + x] = s / (2 * rad + 1);
                }
            }
            for (int x = 0; x < w; x++) {
                float s = 0;
                for (int y = -rad; y < h; y++) {
                    if (y + rad < h) s += t[(y + rad) * w + x];
                    if (y - rad - 1 >= 0) s -= t[(y - rad - 1) * w + x];
                    if (y >= 0) a[y * w + x] = s / (2 * rad + 1);
                }
            }
        }
        for (int i = 0; i < a.length; i++) {
            // opaque from 0.62 of the smoothed cover, clear below 0.50: a soft, even edge just inside the old one
            float v = Math.max(0, Math.min(1, (a[i] - 0.50f) / 0.12f));
            int alpha = Math.min(px[i] >>> 24 == 0 ? 0 : 255, Math.round(v * 255));
            if (px[i] >>> 24 == 0 && v > 0) alpha = 0;
            px[i] = alpha << 24 | (px[i] & 0xffffff);
        }
        img.setRGB(0, 0, w, h, px, 0, w);
    }

    static int low(int rgb) {
        return Math.min(rgb >> 16 & 255, Math.min(rgb >> 8 & 255, rgb & 255));
    }

    static BufferedImage removeGround(BufferedImage src) {
        int w = src.getWidth(), h = src.getHeight();
        boolean[] bg = new boolean[w * h];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int x = 0; x < w; x++) { q.add(x); q.add((h - 1) * w + x); }
        for (int y = 0; y < h; y++) { q.add(y * w); q.add(y * w + w - 1); }
        while (!q.isEmpty()) {
            int i = q.poll();
            if (bg[i]) continue;
            int x = i % w, y = i / w;
            if (low(src.getRGB(x, y)) < GROUND) continue;
            bg[i] = true;
            if (x > 0) q.add(i - 1);
            if (x < w - 1) q.add(i + 1);
            if (y > 0) q.add(i - w);
            if (y < h - 1) q.add(i + w);
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (bg[y * w + x]) continue;
                int rgb = src.getRGB(x, y) & 0xffffff;
                boolean rim = false;
                for (int dy = -2; dy <= 2 && !rim; dy++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        int nx = x + dx, ny = y + dy;
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h || bg[ny * w + nx]) { rim = true; break; }
                    }
                }
                int alpha = 255;
                if (rim) {
                    // a rim pixel is the rim's colour mixed with the white ground: how much of it is rim
                    alpha = Math.max(0, Math.min(255, (255 - low(rgb)) * 255 / 150));
                    if (alpha < 40) continue;
                    rgb = unmix(rgb >> 16 & 255, alpha) << 16 | unmix(rgb >> 8 & 255, alpha) << 8 | unmix(rgb & 255, alpha);
                }
                out.setRGB(x, y, alpha << 24 | rgb);
            }
        }
        return out;
    }

    /** The colour that, laid over white with this alpha, gives v. */
    static int unmix(int v, int alpha) {
        return Math.max(0, Math.min(255, 255 - (255 - v) * 255 / alpha));
    }
}
