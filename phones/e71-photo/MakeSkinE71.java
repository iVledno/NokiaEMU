import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;

import javax.imageio.ImageIO;

/**
 * Builds the E71 photo skin from source/photo-4x.png: the front view cut from the product picture, enlarged
 * with Real-ESRGAN and brought to four pixels per art unit (make-skin.bat, prep.py). Here the white around
 * the phone is made transparent, the screen is blanked (the emulator draws the live screen there) and the
 * lettering of the keys is drawn again from a font: the picture is small, and the enlarger turned the small
 * marks (the digits, Ctrl, Chr) into blobs.
 *
 *   javac -d out/skin phones/e71-photo/MakeSkinE71.java && java -cp out/skin MakeSkinE71
 *
 * One art unit is one phone pixel (0.675 pixels of the picture): the art is 392x758 units and the 320x240
 * screen is at (38,125). phone.json uses the same units.
 *
 * The phone is dark and silver on a white ground, so the ground is found by walking in from the picture's
 * edges over near-white pixels.
 */
public class MakeSkinE71 {
    static final int K = 4;
    static final double SCREEN_X = 37.5, SCREEN_Y = 124.5, SCREEN_W = 321, SCREEN_H = 241;
    static final int GROUND = 236;   // every channel at least this: the white ground

    public static void main(String[] a) throws Exception {
        File dir = new File("phones/e71-photo");
        BufferedImage src = ImageIO.read(new File(dir, "source/photo-4x.png"));
        BufferedImage cut = removeGround(src);
        Graphics2D g = cut.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect((int) Math.round(SCREEN_X * K), (int) Math.round(SCREEN_Y * K), (int) Math.round(SCREEN_W * K), (int) Math.round(SCREEN_H * K));
        g.dispose();
        if (System.getenv("NO_LETTERING") == null) lettering(cut);
        new File(dir, "art").mkdirs();
        ImageIO.write(cut, "png", new File(dir, "art/phone.png"));
        System.out.println("wrote art/phone.png " + cut.getWidth() + "x" + cut.getHeight());
    }

    // ---------------------------------------------------------------- lettering (positions in pixels of the art)

    static final String FACE = "Segoe UI Semibold";
    static final int[] COL = {120, 254, 388, 522, 656, 792, 926, 1060, 1194, 1330, 1464};   // the keyboard's ten columns
    static final int[] ROW = {1900, 2084, 2264, 2452, 2644};
    static final int[] TILE = {1915, 2105, 2295};          // the top of the digit tiles on the keys of each row, 60 high

    static void lettering(BufferedImage img) {
        String[] tiles = {"123*", "456#", "7890"};
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 4; c++) tile(img, tiles[r].substring(c, c + 1), COL[4 + c] - 30, TILE[r], TILE[r] + 60);
        String[] rows = {"QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM"};
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < rows[r].length(); c++) mark(img, rows[r].substring(c, c + 1), c, r, false);
        mark(img, "+", 7, 0, true); mark(img, "\u2013", 7, 1, true);
        mark(img, ";", 7, 2, true); mark(img, ",", 7, 2, false); mark(img, ":", 8, 2, true); mark(img, ".", 8, 2, false);
        mark(img, "/", 2, 3, true); mark(img, "@", 2, 3, false);
        mark(img, "&", 7, 3, true); mark(img, "'", 7, 3, false); mark(img, "!", 8, 3, true); mark(img, "?", 8, 3, false);
        redraw(img, "Ctrl", new Rectangle(1330, 2466, 108, 60), 175);      // the last key is cut round and the bright frame is close:
        redraw(img, "Chr", new Rectangle(1318, 2536, 104, 60), 175);       // these two get their own boxes
    }

    /** A white mark on a dark key: column and row of the keyboard, in the key's upper or lower half. */
    static void mark(BufferedImage img, String text, int col, int row, boolean upper) {
        int x0 = COL[col] + 14, x1 = COL[col + 1] - 10, y0 = ROW[row] + 10, y1 = ROW[row + 1] - 12, mid = y0 + (y1 - y0) * 9 / 20;
        if (row < 3 && col >= 3 && col <= 6) mid = TILE[row] + 68;      // under the digit tile
        redraw(img, text, upper ? new Rectangle(x0, y0, x1 - x0, mid - y0) : new Rectangle(x0, mid, x1 - x0, y1 - mid), 175);
    }

    /** Finds the bright mark inside the box, paints it out with the surface beside it and draws the text into its place. */
    static void redraw(BufferedImage img, String text, Rectangle box, int bright) {
        boolean[][] m = new boolean[box.height][box.width];
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = -1, maxY = -1;
        for (int y = 0; y < box.height; y++)
            for (int x = 0; x < box.width; x++)
                if (lum(img.getRGB(box.x + x, box.y + y)) > bright) {
                    minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y);
                    for (int dy = -5; dy <= 5; dy++)
                        for (int dx = -5; dx <= 5; dx++)
                            if (y + dy >= 0 && y + dy < box.height && x + dx >= 0 && x + dx < box.width) m[y + dy][x + dx] = true;
                }
        if (maxX < 0) { System.out.println("no mark found for " + text); return; }
        for (int y = 0; y < box.height; y++) {
            for (int x = 0; x < box.width; x++) {
                if (!m[y][x]) continue;
                int a = x - 1, b = x;
                while (b < box.width && m[y][b]) b++;
                int left = img.getRGB(box.x + Math.max(a, 0), box.y + y), right = img.getRGB(box.x + Math.min(b, box.width - 1), box.y + y);
                if (a < 0) left = right;
                if (b >= box.width) right = left;
                for (int i = x; i < b; i++) img.setRGB(box.x + i, box.y + y, mix(left, right, (i - a) / (double) (b - a)));
                x = b;
            }
        }
        draw(img, text, new Rectangle2D.Double(box.x + minX, box.y + minY, maxX - minX + 1, maxY - minY + 1), new Color(244, 245, 246));
    }

    /** A digit on one of the lighter tiles: its right edge and the tile's top and bottom. The old mark is wiped across the tile. */
    static void tile(BufferedImage img, String text, int right, int top, int bottom) {
        int x0 = right - 62, x1 = right + 6;
        for (int y = top + 4; y < bottom - 4; y++) {
            int left = img.getRGB(x0 - 3, y), rgt = img.getRGB(x1 + 3, y);
            for (int x = x0; x <= x1; x++) img.setRGB(x, y, mix(left, rgt, (x - x0 + 3) / (double) (x1 - x0 + 6)));
        }
        Font f = new Font(FACE, Font.PLAIN, 100);
        Graphics2D g = img.createGraphics();
        Rectangle2D b = f.createGlyphVector(g.getFontRenderContext(), text).getVisualBounds();
        g.dispose();
        double h = text.equals("*") ? 24 : 38, w = b.getWidth() * h / b.getHeight(), cy = (top + bottom) / 2.0;
        draw(img, text, new Rectangle2D.Double(right - w, cy - h / 2, w, h), new Color(240, 241, 243));
    }

    /** Draws the text into the middle of the box, as high as the box. */
    static void draw(BufferedImage img, String text, Rectangle2D box, Color color) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Shape s = new Font(FACE, Font.PLAIN, 100).createGlyphVector(g.getFontRenderContext(), text).getOutline();
        Rectangle2D b = s.getBounds2D();
        AffineTransform t = AffineTransform.getTranslateInstance(box.getX(), box.getY());
        double k = Math.min(box.getHeight() / b.getHeight(), box.getWidth() * 1.5 / b.getWidth());   // the old mark's height, not wider than it was
        t.translate((box.getWidth() - b.getWidth() * k) / 2, (box.getHeight() - b.getHeight() * k) / 2);
        t.scale(k, k);
        t.translate(-b.getX(), -b.getY());
        g.setColor(color);
        g.fill(t.createTransformedShape(s));
        g.dispose();
    }

    static int lum(int rgb) { return (((rgb >> 16) & 255) * 3 + ((rgb >> 8) & 255) * 6 + (rgb & 255)) / 10; }

    static int mix(int a, int b, double t) {
        int out = 0xFF000000;
        for (int sh = 0; sh <= 16; sh += 8) out |= (int) Math.round(((a >> sh) & 255) * (1 - t) + ((b >> sh) & 255) * t) << sh;
        return out;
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
