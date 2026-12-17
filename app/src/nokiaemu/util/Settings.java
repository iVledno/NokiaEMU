package nokiaemu.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** The user's choices for one phone, kept in settings/<phone id>.properties. A missing or broken file means defaults. */
public final class Settings {
    private final Path file;
    private final Properties p = new Properties();

    public Settings(Path root, String phoneId) {
        file = root.resolve("settings").resolve(phoneId + ".properties");
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                p.load(in);
            } catch (IOException | IllegalArgumentException e) {
                p.clear();
            }
        }
    }

    public String get(String key, String def) { return p.getProperty(key, def); }

    public boolean getBool(String key, boolean def) { return Boolean.parseBoolean(p.getProperty(key, String.valueOf(def))); }

    public int getInt(String key, int def) {
        try {
            return Integer.parseInt(p.getProperty(key, String.valueOf(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public double getDouble(String key, double def) {
        try {
            return Double.parseDouble(p.getProperty(key, String.valueOf(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Sets a value and saves. A failed save is not fatal: the choice still holds for this run. */
    public void set(String key, Object value) {
        p.setProperty(key, String.valueOf(value));
        try {
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                p.store(out, "nokiaemu settings");
            }
        } catch (IOException ignored) {
            // read-only folder: keep going with the in-memory value
        }
    }
}
