package nokiaemu.util;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.concurrent.LinkedBlockingDeque;

/**
 * The sending side of a lobby connection: frames wait in a queue and one thread writes them, so nobody who
 * sends is held up by a slow line. Messages always get in; sound and pictures are dropped while the queue is long
 * (old sound is worth nothing).
 */
final class LobbyOutbox {
    private static final int MEDIA_LIMIT = 40;

    private final LinkedBlockingDeque<LobbyWire.Frame> queue = new LinkedBlockingDeque<>();
    private final Thread thread;
    private volatile boolean closed;

    LobbyOutbox(DataOutputStream out, LobbySeal seal, String name, Runnable onBroken) {
        thread = new Thread(() -> {
            try {
                while (!closed) {
                    LobbyWire.Frame f = queue.take();
                    if (f.data() == null) break;
                    LobbyWire.write(out, f.kind(), seal.seal(f.kind(), f.data()));
                }
            } catch (IOException e) {
                if (!closed) onBroken.run();
            } catch (InterruptedException e) {
                // closing
            }
        }, name);
        thread.setDaemon(true);
        thread.start();
    }

    void send(java.util.Map<String, Object> message) {
        if (!closed) queue.add(new LobbyWire.Frame(LobbyWire.JSON, LobbyWire.json(message)));
    }

    /** Sound or a picture: false when it was dropped. */
    boolean media(byte kind, byte[] payload) {
        if (closed || queue.size() >= MEDIA_LIMIT) return false;
        queue.add(new LobbyWire.Frame(kind, payload));
        return true;
    }

    /** Writes what is queued, then stops. */
    void close() {
        queue.add(new LobbyWire.Frame(LobbyWire.JSON, null));
        try {
            thread.join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        closed = true;
        thread.interrupt();
    }
}
