package nokiaemu.engine;

import static nokiaemu.TestMain.eq;

import java.util.Set;

public final class PhoneImportTest {
    static void testWhatTheEngineHas() {
        PhoneImport.Status s = PhoneImport.read("ENGINE\nbuild/roms/nokia-e61-rm89/06.33.09.04/hybrid.img\nbuild/roms/nokia-e71-rm346@200.21.118/x/hybrid.img\r\nEND\n");
        eq(true, s.usable());
        eq(true, s.engine());
        eq(Set.of("nokia-e61-rm89", "nokia-e71-rm346@200.21.118"), s.phones());
    }

    static void testNothingBuiltYet() {
        PhoneImport.Status s = PhoneImport.read("END\n");
        eq(true, s.usable());
        eq(false, s.engine());
        eq(Set.of(), s.phones());
    }

    static void testNoUbuntu() {
        PhoneImport.Status s = PhoneImport.read("There is no distribution with the supplied name.\r\n");
        eq(false, s.usable());
        eq("Ubuntu for WSL is not installed.", s.problem());
    }
}
