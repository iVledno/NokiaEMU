import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Turns a picture of a phone on a plain light ground into skin art: straightens it by the corners of its
 * display, enlarges it (plain bicubic, nothing invented) and cuts the ground away along a smooth line.
 * Used by MakeSkinN79.java and MakeSkinN86.java.
 *
 * How the outline is found: the ground is flooded from the picture's border and the edge of what is left is
 * followed once round the phone. Along that line the picture is read inwards, averaged over a short stretch of the line, which
 * takes out the grain some pictures have there; the edge is where that average has gone from the ground's
 * brightness most of the way (LEVEL) to the darkest value just inside. The art's own edge is that line drawn
 * with soft pixels, and the pixels on it take the phone's colour from just inside, so no ground shows.
 */
final class CleanEdge {
    /** Pixels an art unit. */
    static final int K = 4;

    private static final double FROM = -6, STEP = 0.5;
    private static final int DEPTHS = 41;             // the line is read from 6 pixels outside to 14 inside

    final BufferedImage src;
    final int w, h, artW, artH;
    private final double[] toSrc, toArt;              // art units to picture pixels and back

    /**
     * corners: the display opening's corners on the picture (top left, top right, bottom right, bottom left);
     * box: where that opening lies in the art, in art units.
     */
    CleanEdge(BufferedImage src, double[][] corners, RoundRectangle2D box, int artW, int artH) {
        this.src = src;
        w = src.getWidth();
        h = src.getHeight();
        this.artW = artW;
        this.artH = artH;
        double[][] b = {{box.getMinX(), box.getMinY()}, {box.getMaxX(), box.getMinY()}, {box.getMaxX(), box.getMaxY()}, {box.getMinX(), box.getMaxY()}};
        toSrc = perspective(b, corners);
        toArt = perspective(corners, b);
    }

    /**
     * ground: how bright the ground is at least; level: how far towards the dark rim the edge lies (0.5 for a
     * sharp picture, more for one with a grainy fringe); smooth: the stretch of line averaged, in picture
     * pixels; deep: how far inside the averaged colours give way to the picture's own; even: how strongly the
     * found edge is evened out along the line; straight: on the right-hand side the edge is a straight line between these two
     * heights on the picture (null for none).
     */
    BufferedImage cut(int ground, double level, double smooth, double deep, double even, double[] straight) {
        double[][] line = follow(ground, smooth);
        int n = line.length;
        double[][] normal = new double[n][];
        for (int i = 0; i < n; i++) {
            double[] a = line[(i + n - 2) % n], b = line[(i + 2) % n];
            double tx = b[0] - a[0], ty = b[1] - a[1], l = Math.max(1e-9, Math.hypot(tx, ty));
            normal[i] = new double[] {-ty / l, tx / l};          // the phone is on the right of the line
        }
        double[][][] rgb = new double[3][DEPTHS][n];
        for (int i = 0; i < n; i++) for (int d = 0; d < DEPTHS; d++) {
            double t = FROM + d * STEP;
            double[] c = sample(line[i][0] + normal[i][0] * t, line[i][1] + normal[i][1] * t);
            for (int k = 0; k < 3; k++) rgb[k][d][i] = c[k];
        }
        for (double[][] ch : rgb) for (int d = 0; d < DEPTHS; d++) ch[d] = blur(ch[d], smooth);

        double[] edge = new double[n];
        for (int i = 0; i < n; i++) {
            double lowest = 255, out = low(rgb, 0, i);
            for (int d = 12; d <= 26; d++) lowest = Math.min(lowest, low(rgb, d, i));
            double at = out - level * (out - lowest);
            for (int d = 1; d < DEPTHS; d++) {
                double v = low(rgb, d, i), before = low(rgb, d - 1, i);
                if (v < at) {
                    edge[i] = FROM + (d - 1 + (before - at) / Math.max(1e-9, before - v)) * STEP;
                    break;
                }
            }
        }
        edge = blur(median(edge, (int) Math.ceil(smooth * 2)), even);
        if (straight != null) straighten(line, normal, edge, straight[0], straight[1]);

        Path2D path = new Path2D.Double();
        for (int i = 0; i < n; i++) {
            double[] p = map(toArt, line[i][0] + normal[i][0] * edge[i], line[i][1] + normal[i][1] * edge[i]);
            if (i == 0) path.moveTo(p[0] * K, p[1] * K);
            else path.lineTo(p[0] * K, p[1] * K);
        }
        path.closePath();
        BufferedImage cover = shape(path);

        int cell = 16, gw = w / cell + 1, gh = h / cell + 1;
        List<List<Integer>> near = new ArrayList<>();
        for (int i = 0; i < gw * gh; i++) near.add(new ArrayList<>());
        for (int i = 0; i < n; i++) near.get(clamp((int) line[i][1] / cell, gh) * gw + clamp((int) line[i][0] / cell, gw)).add(i);

        BufferedImage out = new BufferedImage(artW * K, artH * K, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < out.getWidth(); x++) {
            int alpha = cover.getRGB(x, y) >>> 24;
            if (alpha == 0) continue;
            double[] p = map(toSrc, (x + 0.5) / K, (y + 0.5) / K);
            double[] c = sample(p[0], p[1]);
            int best = -1, cx = (int) p[0] / cell, cy = (int) p[1] / cell;
            double bestD = 15 * 15;
            for (int j = Math.max(0, cy - 1); j <= Math.min(gh - 1, cy + 1); j++) for (int i = Math.max(0, cx - 1); i <= Math.min(gw - 1, cx + 1); i++) {
                for (int s : near.get(j * gw + i)) {
                    double dx = p[0] - line[s][0], dy = p[1] - line[s][1], dd = dx * dx + dy * dy;
                    if (dd < bestD) { bestD = dd; best = s; }
                }
            }
            if (best >= 0) {
                double t = (p[0] - line[best][0]) * normal[best][0] + (p[1] - line[best][1]) * normal[best][1], depth = t - edge[best];
                double own = Math.max(0, Math.min(1, (depth - deep) / 2.5));
                if (own < 1) {
                    double at = Math.max(0, Math.min(DEPTHS - 1.001, (Math.max(t, edge[best] + 0.9) - FROM) / STEP));
                    int d = (int) at;
                    for (int k = 0; k < 3; k++) {
                        double v = rgb[k][d][best] * (1 - at + d) + rgb[k][d + 1][best] * (at - d);
                        c[k] = c[k] * own + v * (1 - own);
                    }
                }
            }
            out.setRGB(x, y, alpha << 24 | byt(c[0]) << 16 | byt(c[1]) << 8 | byt(c[2]));
        }
        return out;
    }

    /** Lays the edge of the right-hand side on a straight line between two heights: what sticks out there goes. */
    private void straighten(double[][] line, double[][] normal, double[] edge, double from, double to) {
        double a = 0, b = 0, nearA = 9, nearB = 9;
        for (int i = 0; i < line.length; i++) {
            if (line[i][0] < w / 2.0) continue;
            double x = line[i][0] + normal[i][0] * edge[i], y = line[i][1];
            if (Math.abs(y - from) < nearA) { nearA = Math.abs(y - from); a = x; }
            if (Math.abs(y - to) < nearB) { nearB = Math.abs(y - to); b = x; }
        }
        for (int i = 0; i < line.length; i++) {
            double y = line[i][1];
            if (line[i][0] < w / 2.0 || y < from || y > to) continue;
            normal[i] = new double[] {-1, 0};
            edge[i] = line[i][0] - (a + (b - a) * (y - from) / (to - from));
        }
    }

    /** Fills the display opening with black: the picture's own screen content is gone, its frame stays. */
    static void blank(BufferedImage art, RoundRectangle2D box) {
        Graphics2D g = graphics(art);
        g.scale(K, K);
        double in = 0.25;                              // the picture keeps the soft edge of its opening
        g.setColor(new Color(2, 2, 3));
        g.fill(new RoundRectangle2D.Double(box.getX() + in, box.getY() + in, box.getWidth() - 2 * in, box.getHeight() - 2 * in, box.getArcWidth(), box.getArcHeight()));
        g.dispose();
    }

    /** What lies inside the line stays; points on the picture, joined by a smooth curve and closed. */
    BufferedImage keepInside(BufferedImage art, double[][] points) {
        Path2D path = new Path2D.Double();
        int n = points.length;
        for (int i = 0; i < n; i++) {
            double[] a = points[(i + n - 1) % n], b = points[i], c = points[(i + 1) % n], d = points[(i + 2) % n];
            for (int s = 0; s < 16; s++) {
                double u = s / 16.0;
                double[] p = map(toArt, spline(a[0], b[0], c[0], d[0], u), spline(a[1], b[1], c[1], d[1], u));
                if (i == 0 && s == 0) path.moveTo(p[0] * K, p[1] * K);
                else path.lineTo(p[0] * K, p[1] * K);
            }
        }
        path.closePath();
        BufferedImage cover = shape(path), out = new BufferedImage(art.getWidth(), art.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < out.getWidth(); x++) {
            int c = art.getRGB(x, y), alpha = (c >>> 24) * (cover.getRGB(x, y) >>> 24) / 255;
            if (alpha > 0) out.setRGB(x, y, alpha << 24 | c & 0xffffff);
        }
        return out;
    }

    static Graphics2D graphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    private BufferedImage shape(Path2D path) {
        BufferedImage img = new BufferedImage(artW * K, artH * K, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = graphics(img);
        g.setColor(Color.BLACK);
        g.fill(path);
        g.dispose();
        return img;
    }

    /** The line round the phone: the ground is flooded, the edge of the rest is walked once, clockwise, and smoothed. */
    private double[][] follow(int ground, double smooth) {
        boolean[] bg = new boolean[w * h];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int x = 0; x < w; x++) { q.add(x); q.add((h - 1) * w + x); }
        for (int y = 0; y < h; y++) { q.add(y * w); q.add(y * w + w - 1); }
        while (!q.isEmpty()) {
            int i = q.poll(), x = i % w, y = i / w;
            if (bg[i] || low(src.getRGB(x, y)) < ground) continue;
            bg[i] = true;
            if (x > 0) q.add(i - 1);
            if (x < w - 1) q.add(i + 1);
            if (y > 0) q.add(i - w);
            if (y < h - 1) q.add(i + w);
        }
        // start on the phone's upper edge, above its middle, and walk with the phone on the right
        int x = w / 2, y = h / 2;
        while (!bg[(y - 1) * w + x]) y--;
        int x0 = x, y0 = y, dx = 1, dy = 0;
        List<double[]> pts = new ArrayList<>();
        do {
            pts.add(new double[] {x, y});
            x += dx;
            y += dy;
            boolean left = phone(bg, x + (dx + dy - 1) / 2, y + (dy - dx - 1) / 2), right = phone(bg, x + (dx - dy - 1) / 2, y + (dy + dx - 1) / 2);
            int ox = dx;
            if (left) { dx = dy; dy = -ox; }           // turn left
            else if (!right) { dx = -dy; dy = ox; }    // turn right
        } while (x != x0 || y != y0 || dx != 1);
        double[] xs = new double[pts.size()], ys = new double[pts.size()];
        for (int i = 0; i < xs.length; i++) { xs[i] = pts.get(i)[0]; ys[i] = pts.get(i)[1]; }
        xs = blur(xs, smooth);
        ys = blur(ys, smooth);
        double[][] line = new double[xs.length][];
        for (int i = 0; i < xs.length; i++) line[i] = new double[] {xs[i], ys[i]};
        return line;
    }

    private boolean phone(boolean[] bg, int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h && !bg[y * w + x];
    }

    private static double[] blur(double[] v, double sigma) {
        int n = v.length, r = (int) Math.ceil(sigma * 3);
        double[] k = new double[r + 1], out = new double[n];
        for (int i = 0; i <= r; i++) k[i] = Math.exp(-i * i / (2 * sigma * sigma));
        for (int i = 0; i < n; i++) {
            double sum = 0, weight = 0;
            for (int j = -r; j <= r; j++) { sum += v[Math.floorMod(i + j, n)] * k[Math.abs(j)]; weight += k[Math.abs(j)]; }
            out[i] = sum / weight;
        }
        return out;
    }

    private static double[] median(double[] v, int r) {
        int n = v.length;
        double[] out = new double[n], part = new double[2 * r + 1];
        for (int i = 0; i < n; i++) {
            for (int j = -r; j <= r; j++) part[j + r] = v[Math.floorMod(i + j, n)];
            Arrays.sort(part);
            out[i] = part[r];
        }
        return out;
    }

    /** The picture's colour at a point (pixel 0 covers 0 to 1), bicubic. */
    private double[] sample(double x, double y) {
        x -= 0.5;
        y -= 0.5;
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        double[] kx = cubic(x - ix), ky = cubic(y - iy), out = new double[3];
        for (int j = 0; j < 4; j++) for (int i = 0; i < 4; i++) {
            int c = src.getRGB(clamp(ix + i - 1, w), clamp(iy + j - 1, h));
            double k = kx[i] * ky[j];
            out[0] += k * (c >> 16 & 255);
            out[1] += k * (c >> 8 & 255);
            out[2] += k * (c & 255);
        }
        return out;
    }

    private static double[] cubic(double t) {
        double u = 1 - t;
        return new double[] {-0.5 * t * u * u, 1 + t * t * (1.5 * t - 2.5), 1 + u * u * (1.5 * u - 2.5), -0.5 * u * t * t};
    }

    private static double spline(double a, double b, double c, double d, double u) {
        double[] k = cubic(u);
        return a * k[0] + b * k[1] + c * k[2] + d * k[3];
    }

    private static double low(double[][][] rgb, int d, int i) { return Math.min(rgb[0][d][i], Math.min(rgb[1][d][i], rgb[2][d][i])); }

    private static int low(int rgb) { return Math.min(rgb >> 16 & 255, Math.min(rgb >> 8 & 255, rgb & 255)); }

    private static int clamp(int v, int size) { return Math.max(0, Math.min(size - 1, v)); }

    private static int byt(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }

    /** The perspective that takes four points to four others. */
    private static double[] perspective(double[][] from, double[][] to) {
        double[][] m = new double[8][9];
        for (int i = 0; i < 4; i++) {
            double x = from[i][0], y = from[i][1], u = to[i][0], v = to[i][1];
            m[2 * i] = new double[] {x, y, 1, 0, 0, 0, -u * x, -u * y, u};
            m[2 * i + 1] = new double[] {0, 0, 0, x, y, 1, -v * x, -v * y, v};
        }
        for (int c = 0; c < 8; c++) {
            int p = c;
            for (int r = c + 1; r < 8; r++) if (Math.abs(m[r][c]) > Math.abs(m[p][c])) p = r;
            double[] t = m[c]; m[c] = m[p]; m[p] = t;
            for (int r = 0; r < 8; r++) {
                if (r == c) continue;
                double f = m[r][c] / m[c][c];
                for (int k = c; k < 9; k++) m[r][k] -= f * m[c][k];
            }
        }
        double[] out = new double[8];
        for (int i = 0; i < 8; i++) out[i] = m[i][8] / m[i][i];
        return out;
    }

    private static double[] map(double[] p, double x, double y) {
        double d = p[6] * x + p[7] * y + 1;
        return new double[] {(p[0] * x + p[1] * y + p[2]) / d, (p[3] * x + p[4] * y + p[5]) / d};
    }
}
