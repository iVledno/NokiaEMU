package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import nokiaemu.profile.PhoneProfile;
import nokiaemu.util.RomFolder;
import nokiaemu.util.RomFolder.Firmware;
import nokiaemu.util.RomFolder.Found;

final class RomFolderTest {
    private static List<Firmware> phones() throws IOException { return RomFolder.readPhones(Path.of("engine", "firmware.json")); }

    private static Path folder() throws IOException { return TestMain.tempDir("nokiaemu-roms"); }

    private static void put(Path dir, String... files) throws IOException {
        for (String f : files) {
            Path p = dir.resolve(f);
            Files.createDirectories(p.getParent());
            Files.writeString(p, "content of " + p.getFileName());
        }
    }

    private static Found found(RomFolder r, String type) {
        return r.scan().found().values().stream().filter(f -> f.firmware().type().equals(type)).findFirst().orElse(null);
    }

    /** Every phone in the list has its firmware described, and its setup script is there. */
    static void testEveryPhoneHasAnEntry() throws Exception {
        RomFolder r = new RomFolder(folder(), phones());
        int n = 0;
        try (var ds = Files.newDirectoryStream(Path.of("phones"))) {
            for (Path d : ds) {
                if (!Files.isRegularFile(d.resolve("phone.json"))) continue;
                PhoneProfile p = PhoneProfile.load(d);
                Firmware f = r.firmware(p.engineDevice);
                check(f != null, "engine/firmware.json knows " + p.engineDevice);
                eq(p.name, f.phone());
                check(Files.isRegularFile(Path.of("engine", f.setup())), "engine/" + f.setup() + " exists");
                for (RomFolder.Part part : f.parts()) check(part.match().matcher(part.name()).matches(), part.name() + " matches its own pattern");
                n++;
            }
        }
        eq(phones().size(), n);
    }

    /** Whatever the arrangement, each file goes to its own phone. */
    static void testDroppedInAnyArrangement() throws Exception {
        Path d = folder();
        for (Firmware f : phones()) for (String n : f.required()) put(d, n);                          // all loose, together
        RomFolder r = new RomFolder(d, phones());
        eq(phones().size(), r.scan().found().size());
        for (Found f : r.scan().found().values()) {
            check(f.complete(), f.firmware().phone() + " is complete");
            for (var e : f.files().entrySet()) eq(e.getKey().name(), e.getValue().file().getFileName().toString());
        }
        d = folder();
        put(d, "my phones/E71 (new)/v200/rm346_200.21.118_prd.c00", "my phones/E71 (new)/v200/RM346_200.21.118_PRD.V14", "readme.txt");
        r = new RomFolder(d, phones());
        eq(1, r.scan().found().size());
        check(found(r, "RM-346").complete(), "found deep down and in other letter case");
        Path to = folder().resolve("out");
        RomFolder.collect(found(r, "RM-346"), to);
        try (var s = Files.list(to)) {
            eq(List.of("rm346_200.21.118_prd.c00", "rm346_200.21.118_prd.v14"), s.map(p -> p.getFileName().toString()).sorted().toList());
        }
    }

    static void testMissingAndOtherVersion() throws Exception {
        Path d = folder();
        put(d, "n95/RM-320_31.0.002_PR.C0R", "n95/RM-320_31.0.002_PR.v05");
        RomFolder r = new RomFolder(d, phones());
        eq("31.0.002", found(r, "RM-320").otherVersion());
        check(!found(r, "RM-320").complete(), "another version is not taken");
        put(d, "n95/RM-320_35.0.001_PR.C0R");
        eq(List.of("RM-320_35.0.001_PR.v05"), found(r, "RM-320").missing().stream().map(RomFolder.Part::name).toList());
        put(d, "x/rm3080_05.11_prd_core.fpsx", "x/holiday.jpg");
        eq(null, found(r, "RM-308"));
    }

    /** The set that lies together is used, not a mixture of two copies. */
    static void testFilesOfOneFolderStayTogether() throws Exception {
        Path d = folder();
        put(d, "a/RM-313_31.0.016_PR.C0R", "b/RM-313_31.0.016_PR.C0R", "b/RM-313_31.0.016_PR.v05");
        for (var s : found(new RomFolder(d, phones()), "RM-313").files().values()) eq("b", s.file().getParent().getFileName().toString());
    }

    static void testArchivesAndInstallers() throws Exception {
        Path d = folder(), zip = d.resolve("Nokia E61 [RM-89] (1).zip");
        String core = "RM-89 [x]/rm89_m128_h20_ks_prod_306330904_c00_combined.bin", lang = "RM-89 [x]/rm89_m128_h20_ks_prod_306330904_v05_variant.bin";
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (String n : new String[] {core, lang, "RM-89 [x]/../../evil.txt"}) {
                z.putNextEntry(new ZipEntry(n));
                z.write(("inside " + n.substring(n.lastIndexOf('/') + 1)).getBytes(StandardCharsets.UTF_8));
            }
        }
        Files.setLastModifiedTime(zip, FileTime.fromMillis(System.currentTimeMillis() - 60_000));
        put(d, "RM-133_setup.exe", "broken.rar");
        Files.setLastModifiedTime(d.resolve("broken.rar"), FileTime.fromMillis(System.currentTimeMillis() - 60_000));
        RomFolder r = new RomFolder(d, phones());
        check(found(r, "RM-89").complete(), "found inside the zip");
        eq(2, r.scan().notes().size());
        Path to = folder().resolve("out");
        RomFolder.collect(found(r, "RM-89"), to);
        eq("inside rm89_m128_h20_ks_prod_306330904_c00_combined.bin", Files.readString(to.resolve("rm89_m128_h20_ks_prod_306330904_c00_combined.bin")));
        try (var s = Files.list(to)) {
            eq(2L, s.count());
        }
    }

    static void testNoteInTheFolder() throws Exception {
        Path d = folder().resolve("roms");
        RomFolder r = new RomFolder(d, phones());
        check(r.scan().found().isEmpty(), "no folder: nothing found, no error");
        r.create();
        r.create();
        String note = Files.readString(d.resolve("DROP FIRMWARE HERE.txt"));
        for (Firmware f : phones()) check(note.contains(f.phone()) && note.contains(f.required().get(0)), "the note names " + f.phone());
        check(r.scan().found().isEmpty() && r.scan().notes().isEmpty(), "the note itself is not firmware");
    }
}
