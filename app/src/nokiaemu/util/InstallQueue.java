package nokiaemu.util;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The app files on their way to a phone, kept as plain files in the phone's files folder (phone-files):
 * <ul>
 * <li>{@code to-phone/Installs}: waiting for the phone's next start, when the engine copies them to the
 * folder Installs on the phone's memory (E:) and moves them to {@code sent/Installs};</li>
 * <li>{@code bluetooth-send}: waiting to be sent to a running phone by the virtual Bluetooth computer,
 * which then moves them to {@code bluetooth-send/sent}. The phone puts them in its Messaging inbox.</li>
 * </ul>
 * There is no list besides the folders: what lies in them is the queue.
 */
public final class InstallQueue {
    /** The folder on the phone's memory the app files are copied to. */
    public static final String PHONE_FOLDER = "Installs";

    public enum Route { BLUETOOTH, NEXT_START }

    public enum State { WAITING_BLUETOOTH, WAITING_START, SENT_BLUETOOTH, SENT_START;
        public boolean waiting() { return this == WAITING_BLUETOOTH || this == WAITING_START; }
    }

    /** One app file in the queue. modified: the file's time; for a sent file about when it was added, not when it went. */
    public record Item(Path file, State state, long size, long modified) {
        public String name() { return file.getFileName().toString(); }
    }

    private final Path dir;

    /** dir: the phone's files folder (phone-files, or phone-files/&lt;phone&gt;). */
    public InstallQueue(Path dir) { this.dir = dir; }

    public Path folder(State s) {
        return switch (s) {
            case WAITING_BLUETOOTH -> dir.resolve("bluetooth-send");
            case WAITING_START -> dir.resolve("to-phone").resolve(PHONE_FOLDER);
            case SENT_BLUETOOTH -> dir.resolve("bluetooth-send").resolve("sent");
            case SENT_START -> dir.resolve("sent").resolve(PHONE_FOLDER);
        };
    }

    /**
     * The quickest way this phone takes the file now. Bluetooth only reaches a running phone that has
     * it, and a .jad goes with the next start: alone in the inbox it is no use to the phone.
     */
    public static Route route(AppPackage.Kind kind, boolean phoneHasBluetooth, boolean phoneRunning) {
        if (phoneHasBluetooth && phoneRunning && kind != AppPackage.Kind.JAVA_DESCRIPTION) return Route.BLUETOOTH;
        return Route.NEXT_START;
    }

    /**
     * A file name the phone's memory and the Bluetooth transfer both take: no path, none of the
     * characters FAT forbids, at most 60 characters with the extension kept.
     */
    public static String safeName(String name) {
        String n = name.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[:*?\"<>|\\p{Cntrl}]", "_").strip();
        if (n.startsWith(".")) n = "app" + n;
        int dot = n.lastIndexOf('.');
        String ext = dot <= 0 ? "" : n.substring(dot);
        String base = (dot <= 0 ? n : n.substring(0, dot)).strip();
        if (base.isEmpty()) base = "app";
        if (ext.length() > 8) ext = "";
        int room = 60 - ext.length();
        if (base.length() > room) base = base.substring(0, room).strip();
        return base + ext;
    }

    /** Copies an app file from the PC into the queue and returns where it now waits. A waiting file of the same name is replaced. */
    public Item add(Path source, Route route) throws IOException {
        State state = route == Route.BLUETOOTH ? State.WAITING_BLUETOOTH : State.WAITING_START;
        Path folder = folder(state);
        Files.createDirectories(folder);
        String name = safeName(source.getFileName().toString());
        Path part = folder.resolve(name + ".part"), target = folder.resolve(name);   // the Bluetooth side skips *.part
        Files.copy(source, part, StandardCopyOption.REPLACE_EXISTING);
        Files.setLastModifiedTime(part, FileTime.fromMillis(System.currentTimeMillis()));
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        return new Item(target, state, Files.size(target), Files.getLastModifiedTime(target).toMillis());
    }

    /** Everything in the queue: waiting files first (oldest first), then sent ones (newest first). Only app files are listed. */
    public List<Item> list() {
        List<Item> waiting = new ArrayList<>(), sent = new ArrayList<>();
        for (State s : State.values()) {
            Path folder = folder(s);
            if (!Files.isDirectory(folder)) continue;
            try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
                for (Path f : files) {
                    if (!Files.isRegularFile(f) || !AppPackage.accepted(f.getFileName().toString())) continue;
                    (s.waiting() ? waiting : sent).add(new Item(f, s, Files.size(f), Files.getLastModifiedTime(f).toMillis()));
                }
            } catch (IOException e) {
                // a folder that cannot be read has nothing to show
            }
        }
        waiting.sort(Comparator.comparingLong(Item::modified).thenComparing(Item::name));
        sent.sort(Comparator.comparingLong(Item::modified).reversed().thenComparing(Item::name));
        waiting.addAll(sent);
        return waiting;
    }

    /** Takes a waiting file out of the queue. False when it is no longer waiting (it went to the phone meanwhile). */
    public boolean remove(Item item) throws IOException {
        if (!item.state().waiting()) throw new IllegalArgumentException("only a waiting file can be removed");
        return Files.deleteIfExists(item.file());
    }

    /** Moves a waiting file to the other way of delivery. Returns null when it is no longer waiting. */
    public Item reroute(Item item, Route route) throws IOException {
        if (!item.state().waiting()) throw new IllegalArgumentException("only a waiting file can be moved");
        State to = route == Route.BLUETOOTH ? State.WAITING_BLUETOOTH : State.WAITING_START;
        if (to == item.state()) return item;
        if (!Files.isRegularFile(item.file())) return null;
        Files.createDirectories(folder(to));
        Path target = folder(to).resolve(item.name());
        Files.move(item.file(), target, StandardCopyOption.REPLACE_EXISTING);
        Files.setLastModifiedTime(target, FileTime.fromMillis(System.currentTimeMillis()));
        return new Item(target, to, Files.size(target), Files.getLastModifiedTime(target).toMillis());
    }

    /** Offers a file to the phone again over Bluetooth after the phone said no: the sender retries a file whose time changed. */
    public void offerAgain(Item item) throws IOException {
        if (item.state() != State.WAITING_BLUETOOTH) throw new IllegalArgumentException("only a file waiting for Bluetooth can be offered again");
        if (Files.isRegularFile(item.file())) Files.setLastModifiedTime(item.file(), FileTime.fromMillis(System.currentTimeMillis()));
    }

    /** Forgets the sent files (the copies kept on the PC; what is on the phone stays). Returns how many were deleted. */
    public int clearSent() throws IOException {
        int n = 0;
        for (Item i : list()) {
            if (!i.state().waiting() && Files.deleteIfExists(i.file())) n++;
        }
        return n;
    }
}
