import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;

import javax.imageio.ImageIO;

/**
 * Builds the N73 photo skin from source/photo-4x.png: the phone cut from the product photograph, enlarged
 * with Real-ESRGAN and brought to four pixels per art unit (make-skin.bat, prep.py). Here the white around
 * the phone is made transparent and the screen is blanked: the photograph shows a menu there, the emulator
 * draws the live screen.
 *
 *   javac -d out/skin phones/n73-photo/MakeSkinN73.java && java -cp out/skin MakeSkinN73
 *
 * One art unit is one phone pixel (2.53 pixels of the photograph): the picture is 334x730 units, the 240x320
 * screen is at (46,84) inside a black frame that reaches from about (42,78) to (289,408). phone.json uses the
 * same units.
 *
 * The phone is white with a red rim on a white ground, so the ground is found by walking in from the
 * picture's edges over near-white pixels: the rim stops the walk before it reaches the white front.
 */
public class MakeSkinN73 {
    static final int K = 4;
    static final double SCREEN_X = 45.5, SCREEN_Y = 83.5, SCREEN_W = 241, SCREEN_H = 321;
    static final int GROUND = 236;   // every channel at least this: the white ground

    public static void main(String[] a) throws Exception {
        File dir = new File("phones/n73-photo");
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
