import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

/**
 * Builds the N79 photo skin from source/n79.png (make-skin.bat makes that from your own picture, n79.webp:
 * 1000x1957, the white phone from the front on a white ground).
 *
 *   javac -d out/skin phones/CleanEdge.java phones/n79-photo/MakeSkinN79.java && java -cp out/skin MakeSkinN79
 *
 * One art unit is one phone pixel. The phone is turned by about a quarter of a degree on the picture; its
 * display opening (CORNERS, measured where the black frame meets the white front) is 620x822 picture pixels and is
 * made upright. The 240x320 screen lies in the middle of it with 2 units of the phone's black frame round it,
 * which makes a unit 2.54 picture pixels. The art is written at four pixels a unit: a plain smooth enlargement of
 * 1.6 times, no AI enlarger. The picture has a grainy fringe of 2 to 4 pixels round the phone; the cut goes along its
 * inside (see CleanEdge). The slivers of the volume and camera keys on the right-hand side are a few grainy pixels
 * on the picture; that side is cut straight.
 */
public class MakeSkinN79 {
    static final int ART_W = 330, ART_H = 724, SCREEN_X = 43, SCREEN_Y = 78;
    static final double[][] CORNERS = {{201.8, 274.4}, {821.05, 274.9}, {818.4, 1097.3}, {197.8, 1095.0}};
    static final double S = 2.54, OPEN_W = 619.9 / S, OPEN_H = 821.5 / S, ROUND = 3.6;

    public static void main(String[] a) throws Exception {
        File dir = new File("phones/n79-photo");
        BufferedImage src = ImageIO.read(new File(dir, "source/n79.png"));
        if (src.getWidth() != 1000 || src.getHeight() != 1957)
            throw new IllegalStateException("the picture is " + src.getWidth() + "x" + src.getHeight() + ", the positions here are for 1000x1957");
        RoundRectangle2D open = new RoundRectangle2D.Double(SCREEN_X + 120 - OPEN_W / 2, SCREEN_Y + 160 - OPEN_H / 2, OPEN_W, OPEN_H, ROUND, ROUND);
        BufferedImage phone = new CleanEdge(src, CORNERS, open, ART_W, ART_H).cut(238, 0.8, 5, 2.5, 14, new double[] {545, 1560});
        CleanEdge.blank(phone, open);
        new File(dir, "art").mkdirs();
        ImageIO.write(phone, "png", new File(dir, "art/phone.png"));
        System.out.println("wrote art/phone.png " + phone.getWidth() + "x" + phone.getHeight());
    }
}
