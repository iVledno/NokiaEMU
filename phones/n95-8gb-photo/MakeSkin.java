import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;

import javax.imageio.ImageIO;

/**
 * Builds the photo skin from source/photo-4x.png: a 4000x4000 picture with the phone twice (slide open
 * on the left, closed on the right), which compose.py puts together from two photos enlarged four
 * times with Real-ESRGAN, see make-skin.bat. Only the lettering is redrawn (Lettering.java); the numbers below are positions in the 1000x1000 picture.
 *
 *   javac -d out/skin phones/n95-8gb-photo/*.java && java -cp out/skin MakeSkin   (from the repository root)
 *
 * Writes art/closed.png and art/keypad.png, OUT pixels per art unit. One art unit is one phone
 * pixel; the screen is 240x320 at (SCREEN_X, SCREEN_Y). The closed phone comes from the right-hand
 * picture (it is the sharper one); the open state adds the keypad half of the left-hand picture
 * behind it. phone.json's key regions use the same art units (see make-profile.js).
 */
public class MakeSkin {
    static final int K = 4;                               // the enlargement of photo-4x.png
    static final double R_SCALE = 430.0 / 240.0;          // right picture: photo pixels per art unit
    static final double R_SCREEN_X = 504, R_SCREEN_Y = 129;
    static final double L_SCALE = 323.0 / 240.0;          // left picture
    static final double L_SCREEN_X = 62, L_SCREEN_Y = 105;
    static final int SCREEN_X = 32, SCREEN_Y = 66;
    static final int ART_W = 317, ART_H = 736;
    // The numbers above place the live screen edge to edge in the photo's screen opening. The real
    // phone shows a black border around the lit part, so the finished art is enlarged by GROW about
    // the opening's middle: the 240x320 screen then sits at (NEW_X, NEW_Y) with that border around it.
    static final double LIT_X = 507, LIT_Y = 132.5, LIT_W = 426, LIT_H = 568.75;   // the opening, photo pixels
    static final double BORDER = 2;                                                 // art units left and right
    static final double PX = LIT_W / (240 + 2 * BORDER);                            // photo pixels per art unit now
    static final double GROW = R_SCALE / PX;
    static final int NEW_X = 37, NEW_Y = 73;
    static final double OLD_X = SCREEN_X + (LIT_X + LIT_W / 2 - 120 * PX - R_SCREEN_X) / R_SCALE;
    static final double OLD_Y = SCREEN_Y + (LIT_Y + LIT_H / 2 - 160 * PX - R_SCREEN_Y) / R_SCALE;

    /** Old art units (the SCREEN_X, SCREEN_Y layout) to finished art units. */
    static AffineTransform regrow() {
        AffineTransform t = new AffineTransform();
        t.translate(NEW_X, NEW_Y);
        t.scale(GROW, GROW);
        t.translate(-OLD_X, -OLD_Y);
        return t;
    }
    static final int OUT = 4;
    static final int SPLIT_X = 441;                       // photo column between the two phones
    static final int SLIDE_TOP = 726;                     // left picture: first row of the keypad half

    public static void main(String[] a) throws Exception {
        File dir = new File("phones/n95-8gb-photo");
        BufferedImage src = ImageIO.read(new File(dir, "source/photo-4x.png"));
        BufferedImage cut = removeBackground(src);

        BufferedImage closed = new BufferedImage(ART_W * OUT, ART_H * OUT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = graphics(closed);
        drawRight(g, cut);
        blankScreen(g);
        g.dispose();

        BufferedImage keypad = new BufferedImage(ART_W * OUT, ART_H * OUT, BufferedImage.TYPE_INT_ARGB);
        g = graphics(keypad);
        // the keypad half of the left picture, placed where it sits relative to the screen
        AffineTransform t = new AffineTransform();
        t.scale(OUT, OUT);
        t.concatenate(regrow());
        t.translate(SCREEN_X, SCREEN_Y);
        t.scale(1 / L_SCALE, 1 / L_SCALE);
        t.translate(-L_SCREEN_X, -L_SCREEN_Y);
        t.scale(1.0 / K, 1.0 / K);
        BufferedImage slide = cut.getSubimage(0, SLIDE_TOP * K, SPLIT_X * K, src.getHeight() - SLIDE_TOP * K);
        AffineTransform ts = new AffineTransform(t);
        ts.translate(0, SLIDE_TOP * K);
        g.drawImage(slide, ts, null);
        drawRight(g, cut);
        blankScreen(g);
        g.dispose();

        Lettering.apply(closed, false);
        Lettering.apply(keypad, true);

        new File(dir, "art").mkdirs();
        ImageIO.write(closed, "png", new File(dir, "art/closed.png"));
        ImageIO.write(keypad, "png", new File(dir, "art/keypad.png"));
        System.out.println("wrote art/closed.png and art/keypad.png (" + closed.getWidth() + "x" + closed.getHeight() + ")");
    }

    static Graphics2D graphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        return g;
    }

    static void drawRight(Graphics2D g, BufferedImage cut) {
        AffineTransform t = new AffineTransform();
        t.scale(OUT, OUT);
        t.concatenate(regrow());
        t.translate(SCREEN_X, SCREEN_Y);
        t.scale(1 / R_SCALE, 1 / R_SCALE);
        t.translate(-R_SCREEN_X, -R_SCREEN_Y);
        t.scale(1.0 / K, 1.0 / K);
        t.translate(SPLIT_X * K, 0);
        g.drawImage(cut.getSubimage(SPLIT_X * K, 0, cut.getWidth() - SPLIT_X * K, cut.getHeight()), t, null);
    }

    /** The picture's own screen content is replaced by black glass; the app paints the live screen inside it. */
    static void blankScreen(Graphics2D g) {
        double x = NEW_X - BORDER - 0.6, y = NEW_Y + 160 - LIT_H / PX / 2 - 0.6, w = 240 + 2 * BORDER + 1.2, h = LIT_H / PX + 1.2;
        g.setColor(new Color(3, 3, 5));
        g.fill(new RoundRectangle2D.Double(x * OUT, y * OUT, w * OUT, h * OUT, 5 * OUT, 5 * OUT));
    }

    /** Makes the white surround transparent (flood fill from the picture's edges) with a soft rim. */
    static BufferedImage removeBackground(BufferedImage src) {
        int w = src.getWidth(), h = src.getHeight();
        boolean[] bg = new boolean[w * h];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int x = 0; x < w; x++) { q.add(x); q.add((h - 1) * w + x); }
        for (int y = 0; y < h; y++) { q.add(y * w); q.add(y * w + w - 1); }
        while (!q.isEmpty()) {
            int i = q.poll();
            if (bg[i]) continue;
            int x = i % w, y = i / w;
            if (!light(src.getRGB(x, y), 228)) continue;
            bg[i] = true;
            if (x > 0) q.add(i - 1);
            if (x < w - 1) q.add(i + 1);
            if (y > 0) q.add(i - w);
            if (y < h - 1) q.add(i + w);
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x, rgb = src.getRGB(x, y) & 0xffffff;
                if (bg[i]) continue;
                boolean rim = false;
                for (int dy = -K; dy <= K && !rim; dy += 2) {
                    for (int dx = -K; dx <= K; dx += 2) {
                        int nx = x + dx, ny = y + dy;
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h || bg[ny * w + nx]) { rim = true; break; }
                    }
                }
                int alpha = 255;
                if (rim) {
                    // a rim pixel is the body colour mixed with white: recover how much is body
                    int r = rgb >> 16 & 255, gr = rgb >> 8 & 255, b = rgb & 255;
                    int lum = (r + gr + b) / 3;
                    alpha = Math.max(0, Math.min(255, (255 - lum) * 255 / 170));
                    if (alpha < 70) alpha = 0;
                    if (alpha > 8) {
                        r = Math.min(46, unmix(r, alpha)); gr = Math.min(46, unmix(gr, alpha)); b = Math.min(50, unmix(b, alpha));
                        rgb = r << 16 | gr << 8 | b;
                    }
                }
                out.setRGB(x, y, alpha << 24 | rgb);
            }
        }
        return out;
    }

    static int unmix(int c, int alpha) {
        return Math.max(0, Math.min(255, (c * 255 - 255 * (255 - alpha)) / alpha));
    }

    static boolean light(int rgb, int min) {
        return (rgb >> 16 & 255) >= min && (rgb >> 8 & 255) >= min && (rgb & 255) >= min;
    }
}
