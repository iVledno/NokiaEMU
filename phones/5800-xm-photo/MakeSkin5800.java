import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

/**
 * Builds the 5800 photo skin from source/photo-4x.png: the 469x1000 product photograph source/photo.png
 * enlarged four times with Real-ESRGAN (make-skin.bat). The white background is cut away (MakeSkin's
 * removeBackground, shared with the N95 skin) and the screen opening is blanked: the photograph shows a menu
 * there, the emulator draws the live screen.
 *
 *   javac -d out/skin phones/n95-8gb-photo/*.java phones/5800-xm-photo/MakeSkin5800.java && java -cp out/skin MakeSkin5800
 *
 * One art unit is one pixel of the photograph, which is one phone pixel to within half a percent (the soft-key
 * bar of the photographed menu is 357 pixels wide, the real one 355): the 360x640 screen sits at (54,179) in an
 * opening of about 363x645 at (53,177.5). phone.json uses the same units.
 */
public class MakeSkin5800 {
    static final int K = 4;
    static final double OPEN_X = 53, OPEN_Y = 177.5, OPEN_W = 363.5, OPEN_H = 645;

    public static void main(String[] a) throws Exception {
        File dir = new File("phones/5800-xm-photo");
        BufferedImage src = ImageIO.read(new File(dir, "source/photo-4x.png"));
        BufferedImage cut = MakeSkin.removeBackground(src);
        Graphics2D g = cut.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect((int) Math.round(OPEN_X * K), (int) Math.round(OPEN_Y * K), (int) Math.round(OPEN_W * K), (int) Math.round(OPEN_H * K));
        g.dispose();
        new File(dir, "art").mkdirs();
        ImageIO.write(cut, "png", new File(dir, "art/phone.png"));
        System.out.println("wrote art/phone.png " + cut.getWidth() + "x" + cut.getHeight());
    }
}
