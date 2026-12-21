package nokiaemu.util;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.spec.X509EncodedKeySpec;
import java.util.HexFormat;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * The lock on a lobby connection. Both ends make a fresh key pair (X25519) and agree on a secret nobody
 * listening can work out; every frame after that is encrypted and guarded against change (AES-GCM, a key for
 * each direction, frames numbered). The server's password is never sent: each side proves it knows it with a
 * keyed sum over this connection's own keys ({@link #proof}), so somebody sitting in the middle can neither
 * read the password nor pass the proof on. Without a password a listener is still shut out, but nothing
 * tells the two ends that nobody sits in between.
 */
public final class LobbySeal {
    private static final byte[] MAGIC = {'N', 'K', 'L', '2'};

    private final SecretKeySpec sendKey, receiveKey;
    private final byte[] transcript;
    private long sent, received;

    private LobbySeal(byte[] secret, byte[] transcript, boolean server) throws GeneralSecurityException {
        this.transcript = transcript;
        SecretKeySpec toServer = key(secret, transcript, "to-server"), toClient = key(secret, transcript, "to-client");
        sendKey = server ? toClient : toServer;
        receiveKey = server ? toServer : toClient;
    }

    private static SecretKeySpec key(byte[] secret, byte[] transcript, String label) throws GeneralSecurityException {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        d.update(secret);
        d.update(transcript);
        return new SecretKeySpec(d.digest(label.getBytes(StandardCharsets.UTF_8)), "AES");
    }

    /** Exchanges keys over a fresh connection. The client speaks first. */
    public static LobbySeal handshake(DataInputStream in, DataOutputStream out, boolean server) throws IOException {
        try {
            KeyPair mine = KeyPairGenerator.getInstance("X25519").generateKeyPair();
            byte[] my = mine.getPublic().getEncoded(), their;
            if (server) {
                their = readKey(in);
                writeKey(out, my);
            } else {
                writeKey(out, my);
                their = readKey(in);
            }
            KeyAgreement ka = KeyAgreement.getInstance("X25519");
            ka.init(mine.getPrivate());
            ka.doPhase(KeyFactory.getInstance("X25519").generatePublic(new X509EncodedKeySpec(their)), true);
            byte[] client = server ? their : my, srv = server ? my : their;
            byte[] transcript = ByteBuffer.allocate(client.length + srv.length).put(client).put(srv).array();
            return new LobbySeal(ka.generateSecret(), transcript, server);
        } catch (GeneralSecurityException e) {
            throw new IOException("the other side is not a lobby of this version", e);
        }
    }

    private static void writeKey(DataOutputStream out, byte[] key) throws IOException {
        out.write(MAGIC);
        out.writeShort(key.length);
        out.write(key);
        out.flush();
    }

    private static byte[] readKey(DataInputStream in) throws IOException {
        byte[] magic = new byte[4];
        in.readFully(magic);
        if (!java.util.Arrays.equals(magic, MAGIC)) throw new IOException("the other side is not a lobby of this version");
        int n = in.readUnsignedShort();
        if (n < 32 || n > 128) throw new IOException("bad key");
        byte[] key = new byte[n];
        in.readFully(key);
        return key;
    }

    private static byte[] nonce(long count) {
        return ByteBuffer.allocate(12).putInt(0).putLong(count).array();
    }

    /** A frame's payload, encrypted for the other side. Frames must be sent in the order they were sealed. */
    public synchronized byte[] seal(byte kind, byte[] data) throws IOException {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, sendKey, new GCMParameterSpec(128, nonce(sent++)));
            c.updateAAD(new byte[] {kind});
            return c.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IOException("could not encrypt", e);
        }
    }

    /** The payload of the next frame that came in; throws when it was changed, repeated or out of order. */
    public byte[] open(byte kind, byte[] data) throws IOException {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, receiveKey, new GCMParameterSpec(128, nonce(received++)));
            c.updateAAD(new byte[] {kind});
            return c.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IOException("a frame did not arrive as it was sent", e);
        }
    }

    /** What one side ("client" or "server") says to show it knows the password, for this connection only. */
    public String proof(String password, String who) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(MessageDigest.getInstance("SHA-256").digest((password == null ? "" : password).getBytes(StandardCharsets.UTF_8)), "HmacSHA256"));
            mac.update(who.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(mac.doFinal(transcript));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean same(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
