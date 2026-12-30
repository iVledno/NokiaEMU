package nokiaemu;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Objects;

/** A tiny test runner: runs every static no-argument method whose name starts with "test". */
public final class TestMain {
    static final Class<?>[] SUITES = {JsonTest.class, QmpClientTest.class, RfbClientTest.class, PhoneProfileTest.class, SmsPduTest.class, CallTextTest.class, EngineProcessTest.class, GpsPositionTest.class, WebcamTest.class, CallAudioTest.class, WlanNetworksTest.class, TvOutTest.class, TypedTextTest.class, AppPackageTest.class, RadioStationsTest.class, PhoneExchangeTest.class, RomFolderTest.class, LobbyTest.class, RouterPortTest.class, nokiaemu.ui.LobbyJoinTest.class, nokiaemu.engine.PhoneImportTest.class};

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        int pass = 0, fail = 0;
        for (Class<?> c : SUITES) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().startsWith("test") || !Modifier.isStatic(m.getModifiers()) || m.getParameterCount() != 0) continue;
                m.setAccessible(true);
                try {
                    m.invoke(null);
                    pass++;
                } catch (InvocationTargetException e) {
                    fail++;
                    System.out.println("FAIL " + c.getSimpleName() + "." + m.getName() + ": " + e.getCause());
                    for (StackTraceElement el : e.getCause().getStackTrace()) {
                        if (el.getClassName().startsWith("nokiaemu")) System.out.println("     at " + el);
                    }
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        for (java.nio.file.Path d : TEMP) delete(d.toFile());
        System.out.println(pass + " passed, " + fail + " failed");
        System.exit(fail == 0 ? 0 : 1);
    }

    private static final java.util.List<java.nio.file.Path> TEMP = new java.util.ArrayList<>();

    /** A folder for one test; all of them are deleted when the tests are done. */
    public static java.nio.file.Path tempDir(String name) throws java.io.IOException {
        java.nio.file.Path d = java.nio.file.Files.createTempDirectory(name);
        TEMP.add(d);
        return d;
    }

    private static void delete(java.io.File f) {
        java.io.File[] in = f.listFiles();
        if (in != null) for (java.io.File x : in) delete(x);
        f.delete();
    }

    public static void eq(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
    }

    public static void check(boolean cond, String what) {
        if (!cond) throw new AssertionError(what);
    }

    interface Thrower { void run() throws Exception; }

    /** Runs the code and returns the message of the expected exception. */
    static String throwsMsg(Class<? extends Throwable> type, Thrower t) {
        try {
            t.run();
        } catch (Throwable e) {
            if (type.isInstance(e)) return String.valueOf(e.getMessage());
            throw new AssertionError("expected " + type.getSimpleName() + " but got " + e);
        }
        throw new AssertionError("expected " + type.getSimpleName() + " but nothing was thrown");
    }
}
