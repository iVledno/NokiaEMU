package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import nokiaemu.util.AppPackage;
import nokiaemu.util.AppPackage.Edition;
import nokiaemu.util.AppPackage.Info;
import nokiaemu.util.AppPackage.Kind;
import nokiaemu.util.AppPackage.Verdict;
import nokiaemu.util.InstallQueue;
import nokiaemu.util.InstallQueue.Item;
import nokiaemu.util.InstallQueue.Route;
import nokiaemu.util.InstallQueue.State;

final class AppPackageTest {

    // ------------------------------------------------------------------ files made for the tests

    static byte[] jar(String manifest) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("Hello.class"));
            zip.write(new byte[] {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE});
            if (manifest != null) {
                zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
                zip.write(manifest.getBytes(StandardCharsets.UTF_8));
            }
        }
        return out.toByteArray();
    }

    private static byte[] le(long v) { return new byte[] {(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)}; }

    private static byte[] cat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.writeBytes(p);
        return out.toByteArray();
    }

    private static byte[] padded(byte[] d) { return cat(d, new byte[(4 - d.length % 4) % 4]); }

    /** An install-file field: type, length, content, padding. */
    private static byte[] field(int type, byte[]... content) {
        byte[] c = cat(content);
        return cat(le(type), le(c.length), padded(c));
    }

    /** An array field: the element type once, then each element as length and content. */
    private static byte[] array(int elementType, byte[]... elements) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(le(elementType));
        for (byte[] e : elements) out.writeBytes(cat(le(e.length), padded(e)));
        return field(2, out.toByteArray());
    }

    private static byte[] utf16(String s) { return s.getBytes(StandardCharsets.UTF_16LE); }

    private static byte[] dependency(int uid) { return cat(field(9, le(uid)), array(1, utf16("a phone"))); }

    /** A Symbian 9 install file as far as its controller: package UID, name, vendor, version and the phones it lists. */
    static byte[] sis(int packageUid, String name, String vendor, int... targetUids) {
        byte[] info = field(14, field(9, le(packageUid)), field(1, utf16("Vendor-EN")), array(1, utf16(name), utf16(name + " (fr)")),
                array(1, utf16(vendor)), field(4, le(1), le(2), le(345)));
        byte[][] deps = new byte[targetUids.length][];
        for (int i = 0; i < deps.length; i++) deps[i] = dependency(targetUids[i]);
        byte[] pre = field(17, array(18, deps), array(18));
        byte[] controller = field(13, info, field(16), pre);
        Deflater def = new Deflater();
        def.setInput(controller);
        def.finish();
        byte[] buf = new byte[controller.length + 64];
        int n = def.deflate(buf);
        def.end();
        byte[] packed = field(3, le(1), le(controller.length), le(0), java.util.Arrays.copyOf(buf, n));
        byte[] contents = field(12, field(34, le(0x1234)), field(35, le(0x5678)), packed, field(33, new byte[40]));
        return cat(le(0x10201A7A), le(0), le(packageUid), le(0xDEADBEEFL), contents);
    }

    // ------------------------------------------------------------------ what a file is

    static void testJarWithMidletNameIsAJavaApp() throws IOException {
        Info i = AppPackage.inspect("Snake.JAR", jar("Manifest-Version: 1.0\r\nMIDlet-Name: Snake\r\nMIDlet-Version: 1.2.0\r\nMIDlet-Vendor: Me\r\nMIDlet-1: Snake, , Snake\r\n"));
        eq(Kind.JAVA_APP, i.kind());
        eq("Snake 1.2.0", i.title());
        eq("Me", i.vendor());
    }

    static void testJarWithoutMidletNameIsNotAnApp() throws IOException {
        eq(Kind.JAVA_NOT_AN_APP, AppPackage.inspect("lib.jar", jar("Manifest-Version: 1.0\nMain-Class: x.Main\n")).kind());
        eq(Kind.JAVA_NOT_AN_APP, AppPackage.inspect("lib.jar", jar(null)).kind());
    }

    static void testZipThatIsNotCalledJarIsNotTaken() throws IOException {
        eq(Kind.UNKNOWN, AppPackage.inspect("photos.sis", jar("MIDlet-Name: X\n")).kind());
    }

    static void testJadIsADescription() {
        Info i = AppPackage.inspect("snake.jad", "MIDlet-Name: Snake\nMIDlet-Jar-URL: snake.jar\nMIDlet-Jar-Size: 1234\nMIDlet-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
        eq(Kind.JAVA_DESCRIPTION, i.kind());
        eq("Snake 1.0", i.title());
    }

    static void testTextThatIsNotAJadIsUnknown() {
        eq(Kind.UNKNOWN, AppPackage.inspect("notes.jad", "hello".getBytes(StandardCharsets.UTF_8)).kind());
        eq(Kind.UNKNOWN, AppPackage.inspect("app.sis", "MIDlet-Name: X\n".getBytes(StandardCharsets.UTF_8)).kind());
        eq(Kind.UNKNOWN, AppPackage.inspect("empty.sisx", new byte[0]).kind());
    }

    static void testManifestLinesWrapAndStopAtTheFirstSection() {
        Map<String, String> a = AppPackage.attributes("\uFEFFMIDlet-Name: A very long\r\n  name\r\nmidlet-version:2.0  \r\n\r\nName: other/section\r\nMIDlet-Vendor: no\r\n");
        eq("A very long name", a.get("midlet-name"));
        eq("2.0", a.get("midlet-version"));
        check(!a.containsKey("midlet-vendor"), "a later section is not the app's own");
    }

    static void testSymbianFileGivesNameVersionUidAndEditions() {
        Info i = AppPackage.inspect("game.sisx", sis(0xE002AF5F, "Bounce", "Vendor", 0x101F7961, 0x102032BE));
        eq(Kind.SYMBIAN, i.kind());
        eq("Bounce 1.2.345", i.title());
        eq("Vendor", i.vendor());
        eq("0xE002AF5F", i.uid());
        eq(List.of(Edition.S60_3RD, Edition.S60_3RD_FP1), i.editions());
        check(!i.otherTargets(), "only editions are listed");
    }

    static void testSymbianFileThatListsSinglePhones() {
        Info i = AppPackage.inspect("x.sis", sis(0x20001234, "X", "V", 0x2000DA56));
        eq(List.of(), i.editions());
        check(i.otherTargets(), "a phone model is not an edition");
    }

    static void testCutOffSymbianFileIsStillRecognised() {
        byte[] whole = sis(0x20001234, "X", "V", 0x1028315F);
        Info i = AppPackage.inspect("x.sis", java.util.Arrays.copyOf(whole, 40));
        eq(Kind.SYMBIAN, i.kind());
        eq("0x20001234", i.uid());
        eq(null, i.title());
    }

    static void testOldSymbianFileIsToldApart() {
        byte[] old = cat(le(0x101F4CD5), le(0x1000006D), le(0x10000419), le(0), new byte[32]);
        Info i = AppPackage.inspect("old.sis", old);
        eq(Kind.SYMBIAN_OLD, i.kind());
        eq(Verdict.UNLIKELY, AppPackage.fit(i, Edition.S60_3RD_FP1).verdict());
    }

    // ------------------------------------------------------------------ does it suit the phone

    static void testPhonesAndTheirEditions() {
        eq(Edition.S60_3RD_FP1, Edition.ofPhone("n95-8gb"));
        eq(Edition.S60_5TH, Edition.ofPhone("5800-xm"));
        eq(Edition.S60_3RD, Edition.ofPhone("n73"));
        for (String fp2 : new String[] {"n79", "n86", "6210n"}) eq(Edition.S60_3RD_FP2, Edition.ofPhone(fp2));
    }

    static void testJavaAppFitsEveryPhone() throws IOException {
        Info i = AppPackage.inspect("a.jar", jar("MIDlet-Name: A\n"));
        for (Edition e : Edition.values()) eq(Verdict.FITS, AppPackage.fit(i, e).verdict());
    }

    static void testThirdEditionAppOnEachPhone() {
        Info i = AppPackage.inspect("a.sis", sis(1, "A", "V", 0x101F7961));
        eq(Verdict.FITS, AppPackage.fit(i, Edition.S60_3RD).verdict());
        eq(Verdict.FITS, AppPackage.fit(i, Edition.S60_3RD_FP1).verdict());
        eq(Verdict.UNSURE, AppPackage.fit(i, Edition.S60_5TH).verdict());
    }

    static void testFifthEditionAppOnEachPhone() {
        Info i = AppPackage.inspect("a.sis", sis(1, "A", "V", 0x1028315F));
        eq(Verdict.FITS, AppPackage.fit(i, Edition.S60_5TH).verdict());
        eq(Verdict.UNLIKELY, AppPackage.fit(i, Edition.S60_3RD_FP1).verdict());
        check(AppPackage.fit(i, Edition.S60_3RD_FP1).text().contains("S60 5th Edition"), "says which edition the file names");
    }

    static void testNewerThirdEditionAppIsUnsureOnAnOlderPhone() {
        Info i = AppPackage.inspect("a.sis", sis(1, "A", "V", 0x102752AE));
        eq(Verdict.UNSURE, AppPackage.fit(i, Edition.S60_3RD).verdict());
    }

    static void testAppThatNamesNoEditionIsUnsure() {
        Info i = AppPackage.inspect("a.sis", sis(1, "A", "V"));
        eq(Verdict.UNSURE, AppPackage.fit(i, Edition.S60_3RD_FP1).verdict());
    }

    // ------------------------------------------------------------------ the queue

    static void testRouteIsBluetoothOnlyForARunningPhoneThatHasIt() {
        eq(Route.BLUETOOTH, InstallQueue.route(Kind.JAVA_APP, true, true));
        eq(Route.NEXT_START, InstallQueue.route(Kind.JAVA_APP, true, false));
        eq(Route.NEXT_START, InstallQueue.route(Kind.SYMBIAN, false, true));
        eq(Route.NEXT_START, InstallQueue.route(Kind.JAVA_DESCRIPTION, true, true));
    }

    static void testSafeNames() {
        eq("My game.jar", InstallQueue.safeName("C:\\Downloads\\My game.jar"));
        eq("a_b_.sis", InstallQueue.safeName("a:b?.sis"));
        eq("app.jar", InstallQueue.safeName(".jar"));
        String longName = InstallQueue.safeName("x".repeat(100) + ".sisx");
        eq(60, longName.length());
        check(longName.endsWith(".sisx"), "the extension stays");
    }

    static void testQueueFoldersAndBookkeeping() throws IOException {
        Path dir = Files.createTempDirectory("nokiaemu-queue");
        try {
            Path src = dir.resolve("src");
            Files.createDirectories(src);
            Path jar = src.resolve("Snake.jar"), sis = src.resolve("Tool.sisx");
            Files.write(jar, jar("MIDlet-Name: Snake\n"));
            Files.write(sis, sis(1, "Tool", "V", 0x101F7961));
            Path files = dir.resolve("phone-files");
            InstallQueue q = new InstallQueue(files);
            eq(List.of(), q.list());

            Item a = q.add(jar, Route.NEXT_START);
            Item b = q.add(sis, Route.BLUETOOTH);
            eq(files.resolve("to-phone").resolve("Installs").resolve("Snake.jar"), a.file());
            eq(files.resolve("bluetooth-send").resolve("Tool.sisx"), b.file());
            check(Files.isRegularFile(a.file()) && Files.isRegularFile(b.file()) && Files.isRegularFile(jar), "copied, the original stays");
            Files.writeString(files.resolve("bluetooth-send").resolve("holiday.jpg"), "not an app");
            eq(2, q.list().size());

            // the engine took the first one at a start, the phone took the second over Bluetooth
            Files.createDirectories(q.folder(State.SENT_START));
            Files.move(a.file(), q.folder(State.SENT_START).resolve("Snake.jar"));
            Item moved = q.reroute(b, Route.NEXT_START);
            eq(State.WAITING_START, moved.state());
            check(!Files.exists(b.file()), "moved, not copied");
            List<Item> l = q.list();
            eq(List.of(State.WAITING_START, State.SENT_START), l.stream().map(Item::state).toList());

            check(q.remove(l.get(0)), "a waiting file can be removed");
            check(!q.remove(l.get(0)), "already gone");
            TestMain.throwsMsg(IllegalArgumentException.class, () -> q.remove(l.get(1)));
            eq(1, q.clearSent());
            eq(List.of(), q.list());
            check(Files.exists(files.resolve("bluetooth-send").resolve("holiday.jpg")), "other files are left alone");
        } finally {
            try (var walk = Files.walk(dir)) {
                for (Path p : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
}
