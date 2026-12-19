package nokiaemu.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import javax.swing.JComponent;
import javax.swing.JFrame;

/**
 * The television on the phone's TV-out cable: a window that shows the phone's screen large, on black, as a TV does.
 * It turns with the phone (a landscape phone fills the TV); R turns the picture by hand, for the applications that
 * draw sideways on an upright phone, as the Camera does. Double-click or F11: full screen; Esc leaves it.
 *
 * The picture is taken from the phone's screen on the PC side; the phone itself is not told that a cable is in.
 */
public final class TvOut extends JFrame {
    private final Supplier<BufferedImage> frames;
    private final IntSupplier rotation;
    private boolean full;
    private int turned;
    private final long hintUntil = System.currentTimeMillis() + 8000;

    TvOut(String phoneName, Supplier<BufferedImage> frames, IntSupplier rotation, java.awt.Image icon) {
        super("TV-out – " + phoneName);
        this.frames = frames;
        this.rotation = rotation;
        setIconImage(icon);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JComponent screen = new JComponent() {
            @Override
            protected void paintComponent(Graphics g0) {
                paintTv((Graphics2D) g0, getWidth(), getHeight());
            }
        };
        screen.setPreferredSize(new Dimension(800, 600));
        screen.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) setFull(!full);
            }
        });
        screen.setFocusable(true);
        screen.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_F11) setFull(!full);
                else if (e.getKeyCode() == KeyEvent.VK_ESCAPE && full) setFull(false);
                else if (e.getKeyCode() == KeyEvent.VK_R) {
                    turned = (turned + 90) % 360;
                    repaint();
                }
            }
        });
        setContentPane(screen);
        getContentPane().setBackground(Color.BLACK);
        pack();
        setLocationByPlatform(true);
    }

    /** Where the picture goes in a W x H television: the largest upright rectangle of the picture's shape, centred. */
    public static java.awt.Rectangle fit(int pictureW, int pictureH, int w, int h) {
        if (pictureW <= 0 || pictureH <= 0 || w <= 0 || h <= 0) return new java.awt.Rectangle(0, 0, 0, 0);
        double scale = Math.min((double) w / pictureW, (double) h / pictureH);
        int pw = Math.max(1, (int) Math.round(pictureW * scale)), ph = Math.max(1, (int) Math.round(pictureH * scale));
        return new java.awt.Rectangle((w - pw) / 2, (h - ph) / 2, pw, ph);
    }

    private void paintTv(Graphics2D g, int w, int h) {
        BufferedImage f = frames.get();
        draw(g, f, Math.floorMod(rotation.getAsInt() + turned, 360), w, h);
        if (f == null) {
            g.setColor(Theme.MUTED);
            g.setFont(Theme.BODY);
            String s = "No signal";
            g.drawString(s, (w - g.getFontMetrics().stringWidth(s)) / 2, h / 2);
            return;
        }
        if (hintUntil > System.currentTimeMillis()) {
            g.setFont(Theme.SMALL);
            g.setColor(new Color(255, 255, 255, 170));
            g.drawString("Double-click or F11: full screen  ·  R: turn the picture  ·  Esc: leave full screen", 12, h - 12);
        }
    }

    /** Draws the television's picture: F turned clockwise by ROT degrees (0, 90, 180, 270), as large as fits, on black. */
    public static void draw(Graphics2D g, BufferedImage f, int rot, int w, int h) {
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, w, h);
        if (f == null) return;
        boolean side = rot == 90 || rot == 270;
        java.awt.Rectangle r = fit(side ? f.getHeight() : f.getWidth(), side ? f.getWidth() : f.getHeight(), w, h);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        AffineTransform old = g.getTransform();
        g.translate(r.x + r.width / 2.0, r.y + r.height / 2.0);
        g.rotate(Math.toRadians(rot));
        int dw = side ? r.height : r.width, dh = side ? r.width : r.height;
        g.drawImage(f, -dw / 2, -dh / 2, dw, dh, null);
        g.setTransform(old);
    }

    private void setFull(boolean on) {
        GraphicsDevice d = getGraphicsConfiguration().getDevice();
        full = on;
        dispose();
        setUndecorated(on);
        if (on) {
            setBounds(d.getDefaultConfiguration().getBounds());
        } else {
            pack();
        }
        setVisible(true);
        getContentPane().requestFocusInWindow();
    }
}
