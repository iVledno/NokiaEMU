import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;

import javax.imageio.ImageIO;

/**
 * Builds the 6124 classic photo skin from source/photo-4x.png: the phone cut from the product photograph, enlarged
 * with Real-ESRGAN and brought to four pixels per art unit (make-skin.bat, prep.py). Here the white around
 * the phone is made transparent and the screen is blanked: the photograph shows a menu there, the emulator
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
    static final int GROUND = 176;   // every channel at least this: the white ground and the soft shadow the phone throws on it (183 and up); the phone's own edge is darker

    public static void main(String[] a) throws Exception {
        File dir = new File("phones/6124c-photo");
        BufferedImage src = ImageIO.read(new File(dir, "source/photo-4x.png"));
        BufferedImage cut = removeGround(src);
        Graphics2D g = cut.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect((int) Math.round(SCREEN_X * K), (int) Math.round(SCREEN_Y * K), (int) Math.round(SCREEN_W * K), (int) Math.round(SCREEN_H * K));
        g.dispose();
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
            if (low(src.getRGB(x, y)) < GROUND) continue;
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
                    alpha = Math.max(0, Math.min(255, (255 - low(rgb)) * 255 / 150));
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
