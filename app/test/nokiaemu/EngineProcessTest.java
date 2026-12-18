package nokiaemu;

import static nokiaemu.TestMain.eq;

import java.nio.file.Path;

import nokiaemu.engine.EngineProcess;

final class EngineProcessTest {
    static void testWindowsPathAsWslSeesIt() {
        eq("/mnt/c/Users/Ann/Nokia Emulator/phone-files", EngineProcess.wslPath(Path.of("C:\\Users\\Ann\\Nokia Emulator\\phone-files")));
        eq("/mnt/d/x", EngineProcess.wslPath(Path.of("D:\\x")));
    }

    static void testNetworkPathHasNoWslForm() {
        eq(null, EngineProcess.wslPath(Path.of("\\\\server\\share\\phone-files")));
    }
}
