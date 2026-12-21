import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

/**
 * Builds the N86 8MP photo skin from source/n86.png (make-skin.bat makes that from your own picture, n86.webp:
 * 906x2000, the black phone slid open on a white ground).
 *
 *   javac -d out/skin phones/CleanEdge.java phones/n86-photo/MakeSkinN86.java && java -cp out/skin MakeSkinN86
 *
 * One art unit is one phone pixel. The phone is turned by a sixth of a degree on the picture; its display opening
 * (CORNERS) is 548x723 picture pixels and is made upright, with the 240x320 screen in the middle of it, a unit
 * being 2.24 picture pixels. The art is written at four pixels a unit: a plain smooth enlargement of 1.8 times,
 * no AI enlarger. art/open.png is the whole phone; art/closed.png is its upper half alone, cut along the lower
 * edge of that half (LOWER_EDGE, measured where its dark underside meets the grey of the number keys' half).
 */
public class MakeSkinN86 {
    static final int ART_W = 320, ART_H = 806, SCREEN_X = 42, SCREEN_Y = 89;
    static final double[][] CORNERS = {{182.8, 290.7}, {730.6, 292.4}, {729.4, 1015.2}, {180.75, 1014.1}};
    static final double S = 2.24, OPEN_W = 548.3 / S, OPEN_H = 723.0 / S, ROUND = 7.2;
    /** Left to right; the points above 1360 run outside the phone's straight sides. */
    static final double[][] LOWER_EDGE = {
        {88, 1300}, {102, 1316}, {107.5, 1332}, {109.4, 1350}, {111.6, 1368}, {116.8, 1384.8}, {124.4, 1403}, {134.8, 1420.2}, {147.7, 1436.5}, {164.1, 1449.6},
        {183.1, 1459.3}, {203.7, 1465.1}, {225, 1468.6}, {258, 1472.4}, {291, 1475.6}, {324, 1478.4}, {357, 1480.6}, {390, 1482.2},
        {423, 1483.2}, {456, 1483.6}, {489, 1483.4}, {522, 1482.7}, {555, 1481.4}, {588, 1479.7}, {621, 1477.4}, {654, 1474.3}, {687, 1469.8},
        {701.6, 1466.9}, {722.3, 1460.3}, {741, 1450.2}, {757, 1436.4}, {769.5, 1419.6}, {780, 1402.8}, {787.6, 1384.8}, {792.6, 1368},
        {794.6, 1350}, {796.5, 1332}, {802, 1316}, {816, 1300}, {860, 1290}, {860, 60}, {450, 40}, {50, 60}, {50, 1290}};

    public static void main(String[] a) throws Exception {
        File dir = new File("phones/n86-photo");
        BufferedImage src = ImageIO.read(new File(dir, "source/n86.png"));
        if (src.getWidth() != 906 || src.getHeight() != 2000)
            throw new IllegalStateException("the picture is " + src.getWidth() + "x" + src.getHeight() + ", the positions here are for 906x2000");
        RoundRectangle2D open = new RoundRectangle2D.Double(SCREEN_X + 120 - OPEN_W / 2, SCREEN_Y + 160 - OPEN_H / 2, OPEN_W, OPEN_H, ROUND, ROUND);
        CleanEdge edge = new CleanEdge(src, CORNERS, open, ART_W, ART_H);
        BufferedImage phone = edge.cut(235, 0.55, 1.2, 0.8, 1.2, null);
        CleanEdge.blank(phone, open);
        BufferedImage closed = edge.keepInside(phone, LOWER_EDGE);
        new File(dir, "art").mkdirs();
        ImageIO.write(phone, "png", new File(dir, "art/open.png"));
        ImageIO.write(closed, "png", new File(dir, "art/closed.png"));
        System.out.println("wrote art/open.png and art/closed.png " + phone.getWidth() + "x" + phone.getHeight());
    }
}
