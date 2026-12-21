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
        BufferedImage cut = removeGround(src);
        smoothOutline(cut);
        Lettering6124.apply(cut);
        Graphics2D g = cut.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect((int) Math.round(SCREEN_X * K), (int) Math.round(SCREEN_Y * K), (int) Math.round(SCREEN_W * K), (int) Math.round(SCREEN_H * K));
        g.dispose();
        new File(dir, "art").mkdirs();
        ImageIO.write(cut, "png", new File(dir, "art/phone.png"));
        System.out.println("wrote art/phone.png " + cut.getWidth() + "x" + cut.getHeight());
    }

    /** The cut-out's edge follows the photograph's pixels, enlarged: here it becomes one smooth line, a little inside. */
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
