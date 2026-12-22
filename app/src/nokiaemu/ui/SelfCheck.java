package nokiaemu.ui;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

import nokiaemu.profile.KeyDef;

/**
 * "--selfcheck DIR key,key,...": once the phone is connected, presses the named keys ("@controls" pictures the control panel, "@waitN"
 * waits N seconds, "@state-NAME" puts the phone into a position, "@call-NUMBER" rings it, "@unlock" is the menu's "Unlock keys", "lsk+star" presses keys quickly one after the other) on the
 * picture the way the mouse would (events sent to the view, not to Windows) and saves a picture
 * of the window while each key is down and after it is released. Used to check a skin's key map.
 */
public final class SelfCheck {
    private SelfCheck() { }

    public static void start(PhoneFrame frame, PhoneView view, Path dir, String[] keys) {
        Thread t = new Thread(() -> {
            try {
                Files.createDirectories(dir);
                long deadline = System.currentTimeMillis() + 150_000;
                while (!frame.isPhoneConnected()) {
                    if (System.currentTimeMillis() > deadline) { System.out.println("selfcheck: the phone did not connect"); return; }
                    Thread.sleep(500);
                }
                Thread.sleep(25_000);                       // let the phone finish starting up
                snap(view, dir.resolve("00-start.png"));
                int n = 1;
                for (String step : keys) {
                    String name = step;
                    if (name.equals("@controls")) {            // open the control panel and take its picture
                        frame.snapshotControls(dir.resolve(String.format("%02d-controls.png", n++)));
                        continue;
                    }
                    if (name.startsWith("@wait")) {              // "@wait20" = wait 20 seconds, then a picture
                        Thread.sleep(Long.parseLong(name.substring(5)) * 1000);
                        snap(view, dir.resolve(String.format("%02d-wait.png", n++)));
                        continue;
                    }
                    if (name.equals("@unlock")) {                // "Unlock keys" of the phone's menu
                        frame.unlockKeys();
                        Thread.sleep(6000);
                        snap(view, dir.resolve(String.format("%02d-unlock.png", n++)));
                        continue;
                    }
                    if (name.startsWith("@state-")) {
                        SwingUtilities.invokeLater(() -> frame.selectState(step.substring(7)));
                        Thread.sleep(5000);
                        snap(view, dir.resolve(String.format("%02d-%s.png", n++, name.substring(1))));
                        continue;
                    }
                    if (name.startsWith("@call-")) {             // "@call-0722000095" rings the phone, "@call-" hangs up
                        frame.callCommand(name.length() == 6 ? "hangup" : "incoming " + name.substring(6), why -> { if (why != null) System.out.println("selfcheck: " + why); });
                        Thread.sleep(6000);
                        snap(view, dir.resolve(String.format("%02d-call.png", n++)));
                        continue;
                    }
                    if (name.startsWith("@type-")) {             // "@type-Hello_you" = the PC keyboard types "Hello you"
                        for (char c : name.substring(6).replace('_', ' ').toCharArray()) {
                            int vk = java.awt.event.KeyEvent.getExtendedKeyCodeForChar(c);
                            pcKey(frame, view, java.awt.event.KeyEvent.KEY_PRESSED, vk, c);
                            Thread.sleep(60);
                            pcKey(frame, view, java.awt.event.KeyEvent.KEY_RELEASED, vk, c);
                            Thread.sleep(120);
                        }
                        Thread.sleep(4000);
                        snap(view, dir.resolve(String.format("%02d-type.png", n++)));
                        continue;
                    }
                    int plus = name.lastIndexOf('+');
                    if (plus > 0) {                              // the keys before the last one, without pictures
                        for (String first : name.substring(0, plus).split("\\+")) {
                            KeyDef k = frame.profile().key(first, view.state().name());
                            if (k == null) { System.out.println("selfcheck: no key " + first + " in this state"); continue; }
                            frame.pressKey(k, true);
                            Thread.sleep(200);
                            frame.pressKey(k, false);
                            Thread.sleep(500);
                        }
                        name = name.substring(plus + 1);
                    }
                    KeyDef k = frame.profile().key(name, view.state().name());
                    if (k != null && !k.drawn()) {               // a key on the phone's side: only the PC keyboard has it
                        frame.pressKey(k, true);
                        Thread.sleep(700);
                        frame.pressKey(k, false);
                        Thread.sleep(5000);
                        snap(view, dir.resolve(String.format("%02d-%s-after.png", n++, name)));
                        continue;
                    }
                    if (k == null) { System.out.println("selfcheck: no drawn key " + name + " in this state"); continue; }
                    Point p = view.keyCentre(k);
                    mouse(view, MouseEvent.MOUSE_PRESSED, p);
                    Thread.sleep(250);
                    snap(view, dir.resolve(String.format("%02d-%s-down.png", n, name)));
                    mouse(view, MouseEvent.MOUSE_RELEASED, p);
                    Thread.sleep(2500);
                    snap(view, dir.resolve(String.format("%02d-%s-after.png", n, name)));
                    n++;
                }
                System.out.println("selfcheck: done");
            } catch (InterruptedException | IOException | RuntimeException e) {
                System.out.println("selfcheck failed: " + e);
            }
        }, "selfcheck");
        t.setDaemon(true);
        t.start();
    }

    private static void pcKey(PhoneFrame frame, PhoneView view, int id, int vk, char c) throws InterruptedException {
        try {
            SwingUtilities.invokeAndWait(() -> frame.pcKey(new java.awt.event.KeyEvent(view, id, System.currentTimeMillis(), 0, vk, c)));
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new IllegalStateException(e.getCause());
        }
    }

    private static void mouse(PhoneView view, int id, Point p) throws InterruptedException {
        try {
            SwingUtilities.invokeAndWait(() -> view.dispatchEvent(new MouseEvent(view, id, System.currentTimeMillis(),
                    MouseEvent.BUTTON1_DOWN_MASK, p.x, p.y, 1, false, MouseEvent.BUTTON1)));
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new IllegalStateException(e.getCause());
        }
    }

    private static void snap(PhoneView view, Path file) throws IOException, InterruptedException {
        BufferedImage img = new BufferedImage(view.getWidth(), view.getHeight(), BufferedImage.TYPE_INT_ARGB);
        try {
            SwingUtilities.invokeAndWait(() -> {
                Graphics2D g = img.createGraphics();
                view.paint(g);
                g.dispose();
            });
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new IllegalStateException(e.getCause());
        }
        ImageIO.write(img, "png", file.toFile());
    }
}
