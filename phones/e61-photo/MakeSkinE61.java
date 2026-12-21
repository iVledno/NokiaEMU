import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

/**
 * Builds the E61 photo skin from source/e61.png (make-skin.bat makes that from your own picture, e61.webp:
 * 1280x1920, the phone upright on a light ground).
 *
 *   javac -d out/skin phones/e61-photo/MakeSkinE61.java && java -cp out/skin MakeSkinE61
 *
 * One art unit is one phone pixel. On the picture the screen glass shows 320 phone pixels on 663 picture pixels
 * from (326,504.5), so a unit is 2.072 picture pixels: the art is 384x626 units with the 320x240 screen at (32,96),
 * which puts the art's corner at (259.7,305.6) of the picture. phone.json (make-profile.js) uses the same units.
 * The art is written at four pixels a unit like the other phones; the picture is large enough that this is a
 * plain smooth enlargement of under two times, with no AI enlarger.
 *
 * The phone is silver on a light grey ground with a shadow and a reflection, so the ground cannot be found by
 * its colour: the phone's outline is drawn here instead, measured on the picture (OUTLINE, in picture pixels).
 * The picture's "PREVIEW" marks are part of the picture and stay.
 */
public class MakeSkinE61 {
    static final int K = 4, ART_W = 384, ART_H = 626;
    static final double S = 663.0 / 320, X0 = 326 - 32 * S, Y0 = 504.5 - 96 * S;
    /** The glass over the screen, in picture pixels: blanked whole, the live screen is drawn inside it. */
    static final double[] GLASS = {324.5, 500.5, 990.5, 1006.5};

    public static void main(String[] a) throws Exception {
        File dir = new File("phones/e61-photo");
        BufferedImage src = ImageIO.read(new File(dir, "source/e61.png"));
        if (src.getWidth() != 1280 || src.getHeight() != 1920)
            throw new IllegalStateException("the picture is " + src.getWidth() + "x" + src.getHeight() + ", the positions here are for 1280x1920");
        double f = K / S;
        AffineTransform toArt = new AffineTransform(f, 0, 0, f, -X0 * f, -Y0 * f);

        BufferedImage big = new BufferedImage(ART_W * K, ART_H * K, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, toArt, null);
        g.setColor(Color.BLACK);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.fill(toArt.createTransformedShape(new java.awt.geom.Rectangle2D.Double(GLASS[0], GLASS[1], GLASS[2] - GLASS[0], GLASS[3] - GLASS[1])));
        g.dispose();

        BufferedImage mask = new BufferedImage(ART_W * K, ART_H * K, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D m = mask.createGraphics();
        m.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        m.setColor(Color.WHITE);
        m.fill(toArt.createTransformedShape(outline()));
        m.dispose();

        BufferedImage out = new BufferedImage(ART_W * K, ART_H * K, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < out.getHeight(); y++)
            for (int x = 0; x < out.getWidth(); x++) {
                int al = mask.getRaster().getSample(x, y, 0);
                if (al > 0) out.setRGB(x, y, al << 24 | (big.getRGB(x, y) & 0xffffff));
            }
        new File(dir, "art").mkdirs();
        ImageIO.write(out, "png", new File(dir, "art/phone.png"));
        System.out.println("wrote art/phone.png " + out.getWidth() + "x" + out.getHeight());
    }

    /**
     * The phone's outline in picture pixels, clockwise from the top left corner. The picture was taken from a
     * little below, so the phone is a few pixels wider at the bottom, and its top edge is slightly arched.
     */
    static Path2D outline() {
        Path2D p = new Path2D.Double();
        double[] n = OUTLINE;
        p.moveTo(n[0], n[1]);
        for (int i = 2; i < n.length; i += 6) p.curveTo(n[i], n[i + 1], n[i + 2], n[i + 3], n[i + 4], n[i + 5]);
        p.closePath();
        return p;
    }

    // start point, then cubic curves (two control points and the end point each); a straight edge has its
    // control points on the line
    static final double[] OUTLINE = {
        268, 342,
        268, 328, 276, 319, 290, 318,                 // top left corner
        420, 303, 890, 303, 1020, 318,                // the arched top edge
        1034, 319, 1041, 328, 1041, 342,              // top right corner
        1046, 660, 1051, 980, 1055, 1300,             // right side, leaning out a little
        1056, 1380, 1056, 1450, 1055, 1505,
        1052, 1560, 1022, 1596, 975, 1597,            // bottom right corner
        760, 1598, 550, 1598, 345, 1597,              // bottom edge
        298, 1596, 272, 1560, 271, 1505,              // bottom left corner
        270, 1300, 269, 980, 268, 660,                // left side
        268, 550, 268, 450, 268, 342,
    };
}
