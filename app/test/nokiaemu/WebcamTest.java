package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;
import static nokiaemu.TestMain.throwsMsg;

import java.util.List;

import nokiaemu.util.Webcam;

final class WebcamTest {
    private static final String LIST = "[in#0 @ 000002dd4e323d80] \"USB2.0 HD UVC WebCam\" (video)\n"
            + "[in#0 @ 000002dd4e323d80]   Alternative name \"@device_pnp_\\\\?\\usb#vid\"\n"
            + "[in#0 @ 000002dd4e323d80] \"Microphone Array (Realtek(R) Audio)\" (audio)\n"
            + "[in#0 @ 000002dd4e323d80] \"OBS Virtual Camera\" (video)\n"
            + "[in#0 @ 000002dd4e323d80] \"USB2.0 HD UVC WebCam\" (video)\n"
            + "Error opening input file dummy.\n";

    static void testDeviceList() {
        eq(List.of("USB2.0 HD UVC WebCam", "OBS Virtual Camera"), Webcam.parseDevices(LIST, "video"));
        eq(List.of("Microphone Array (Realtek(R) Audio)"), Webcam.parseDevices(LIST, "audio"));
        eq(List.of(), Webcam.parseDevices("", "video"));
        eq(List.of(), Webcam.parseDevices(null, "video"));
    }

    static void testFfmpegCommand() {
        List<String> c = Webcam.ffmpegCommand("USB2.0 HD UVC WebCam");
        eq("ffmpeg", c.get(0));
        check(c.contains("video=USB2.0 HD UVC WebCam"), "the camera by name");
        check(c.contains("bgr0") && c.get(c.size() - 1).equals("-"), "raw pictures to standard output");
        check(String.join(" ", c).contains("crop=640:480"), "the size the phone side expects");
        check(throwsMsg(IllegalArgumentException.class, () -> Webcam.ffmpegCommand(" ")).contains("camera"), "no camera");
        check(throwsMsg(IllegalArgumentException.class, () -> Webcam.ffmpegCommand("a\"b")).contains("camera"), "no quotes in a name");
    }

    static void testNothingRunningAtFirst() {
        Webcam w = new Webcam();
        check(!w.running(), "not running");
        w.stop();
    }
}
