package nokiaemu.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;

import javax.imageio.ImageIO;

import nokiaemu.profile.PhoneProfile;

/** The photograph of a phone (phones/&lt;phone&gt;/art). A phone without one is only its screen, in a plain black edge. */
final class PhonePhoto {
    private static final int EDGE = 14;

    private PhonePhoto() { }

    static boolean there(PhoneProfile p) { return p.states.stream().allMatch(s -> Files.isRegularFile(s.image())); }

    static BufferedImage load(PhoneProfile p, PhoneProfile.State s) throws IOException {
        BufferedImage img;
        try {
            img = ImageIO.read(s.image().toFile());
        } catch (IOException e) {
            throw new IOException("cannot read the phone artwork " + s.image() + ": " + e.getMessage());
        }
        if (img == null) throw new IOException("the phone artwork " + s.image() + " is not an image");
        return img;
    }

    /** The part of the artwork that is shown when there is no photograph. */
    static Rectangle screenOnly(PhoneProfile p) {
        Rectangle r = new Rectangle(p.screen);
        r.grow(EDGE, EDGE);
        return r;
    }

    static BufferedImage plain(PhoneProfile p) {
        Rectangle r = screenOnly(p);
        BufferedImage img = new BufferedImage(p.artWidth * 2, p.artHeight * 2, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(2, 2);
        g.setColor(new Color(0x0c0d10));
        g.fillRoundRect(r.x, r.y, r.width, r.height, EDGE, EDGE);
        g.dispose();
        return img;
    }
}
