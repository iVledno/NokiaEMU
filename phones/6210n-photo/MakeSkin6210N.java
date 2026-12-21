import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;

import javax.imageio.ImageIO;

/**
 * Builds the 6210 Navigator photo skin from source/6210.png (make-skin.bat makes that from your own picture,
 * 6210.webp: 1537x2000, the phone slid open, upright on a white ground).
 *
 *   javac -d out/skin phones/6210n-photo/MakeSkin6210N.java && java -cp out/skin MakeSkin6210N
 *
 * One art unit is one phone pixel. On the picture the 240x320 screen is 537.6x716.8 pixels from (505,294), so a
 * unit is 2.24 picture pixels: the art is 320x864 units with the screen at (38,114). The art is written at four
 * pixels a unit: a plain smooth enlargement of 1.8 times, no AI enlarger. The white ground and the soft shadow
 * on it are cut away (everything from the border inwards that is at least GROUND bright), specks are tidied
 * off, and the screen is blanked.
 */
public class MakeSkin6210N {
    static final int K = 4, ART_W = 320, ART_H = 864;
    static final double S = 2.24, X0 = 505 - 38 * S, Y0 = 294 - 114 * S;
    static final int GROUND = 202;   // the ground and its shadow are 204 and up; the phone's pale rim is 199 and down
    static final int GROUND_RIGHT = 176;   // the light comes from the left: on the right the shadow is as dark as 183 and the rim is 130 and down
    static final double[] GLASS = {499, 287, 1049, 1018};   // picture pixels: the display under the black glass

    public static void main(String[] a) throws Exception {
        File dir = new File("phones/6210n-photo");
        BufferedImage src = ImageIO.read(new File(dir, "source/6210.png"));
        if (src.getWidth() != 1537 || src.getHeight() != 2000)
            throw new IllegalStateException("the picture is " + src.getWidth() + "x" + src.getHeight() + ", the positions here are for 1537x2000");
        double f = K / S;
        AffineTransform toArt = new AffineTransform(f, 0, 0, f, -X0 * f, -Y0 * f);
        BufferedImage big = new BufferedImage(ART_W * K, ART_H * K, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = big.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, big.getWidth(), big.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, toArt, null);
        g.setColor(Color.BLACK);
        g.fill(toArt.createTransformedShape(new java.awt.geom.Rectangle2D.Double(GLASS[0], GLASS[1], GLASS[2] - GLASS[0], GLASS[3] - GLASS[1])));
        g.dispose();
        BufferedImage cut = removeGround(big);
        new File(dir, "art").mkdirs();
        ImageIO.write(cut, "png", new File(dir, "art/phone.png"));
        System.out.println("wrote art/phone.png " + cut.getWidth() + "x" + cut.getHeight());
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
            if (low(src.getRGB(x, y)) < (x > w * 0.62 ? GROUND_RIGHT : GROUND)) continue;
            bg[i] = true;
            if (x > 0) q.add(i - 1);
            if (x < w - 1) q.add(i + 1);
            if (y > 0) q.add(i - w);
            if (y < h - 1) q.add(i + w);
        }
        tidy(bg, w, h);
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
                    alpha = Math.max(0, Math.min(255, (255 - low(rgb)) * 255 / 60));
                    if (alpha < 40) continue;
                    rgb = unmix(rgb >> 16 & 255, alpha) << 16 | unmix(rgb >> 8 & 255, alpha) << 8 | unmix(rgb & 255, alpha);
                }
                out.setRGB(x, y, alpha << 24 | rgb);
            }
        }
        return out;
    }

    /**
     * Takes away what the shadow leaves behind: specks and thin slivers that hang outside the phone. The phone is
     * shrunk by R pixels (which removes anything thinner than 2R), its largest piece is kept and grown back by R,
     * and only what lies inside that stays.
     */
    static void tidy(boolean[] bg, int w, int h) {
        final int R = 5;
        boolean[] core = spread(bg, w, h, R);                 // true: ground, grown into the phone by R
        int[] label = new int[w * h];
        int best = 0, bestSize = 0, next = 0;
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int s = 0; s < w * h; s++) {
            if (core[s] || label[s] != 0) continue;
            int size = 0; label[s] = ++next; q.add(s);
            while (!q.isEmpty()) {
                int i = q.poll(), x = i % w; size++;
                if (x > 0 && !core[i - 1] && label[i - 1] == 0) { label[i - 1] = next; q.add(i - 1); }
                if (x < w - 1 && !core[i + 1] && label[i + 1] == 0) { label[i + 1] = next; q.add(i + 1); }
                if (i >= w && !core[i - w] && label[i - w] == 0) { label[i - w] = next; q.add(i - w); }
                if (i < w * (h - 1) && !core[i + w] && label[i + w] == 0) { label[i + w] = next; q.add(i + w); }
            }
            if (size > bestSize) { bestSize = size; best = next; }
        }
        boolean[] keep = new boolean[w * h];
        for (int i = 0; i < w * h; i++) keep[i] = label[i] == best;
        keep = spread(keep, w, h, R);
        for (int i = 0; i < w * h; i++) if (!keep[i]) bg[i] = true;
    }

    /** Every pixel within r (a square) of a true pixel becomes true. */
    static boolean[] spread(boolean[] in, int w, int h, int r) {
        boolean[] rows = new boolean[w * h], out = new boolean[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            if (!in[y * w + x]) continue;
            for (int nx = Math.max(0, x - r); nx <= Math.min(w - 1, x + r); nx++) rows[y * w + nx] = true;
        }
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            if (!rows[y * w + x]) continue;
            for (int ny = Math.max(0, y - r); ny <= Math.min(h - 1, y + r); ny++) out[ny * w + x] = true;
        }
        return out;
    }

    /** The colour that, laid over white with this alpha, gives v. */
    static int unmix(int v, int alpha) {
        return Math.max(0, Math.min(255, 255 - (255 - v) * 255 / alpha));
    }
}
