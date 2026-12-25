package net.kdt.pojavlaunch.crystall;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * One encrypted connection from Crystall for Windows or Mac. The connection is described in crystall-ios,
 * windows/Crystall.Link/SecureLink.cs; this is the side that is asked. Sending is safe from any thread.
 */
final class LinkPeer {
    static final byte JSON = 1, BYTES = 2, ERROR = 6, END = 9;
    static final int MOST = 4 << 20;
    private static final int TAG = 16;
    private static final byte[] MAGIC = "CRYSPC01".getBytes(Charset.forName("US-ASCII"));
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final SecureRandom RANDOM = new SecureRandom();

    /** What a connection needs to know about the PCs that were here before */
    interface Keys {
        byte[] ownIdentity();
        /** null: not paired, blocked or over */
        byte[] keyFor(byte[] identity);
    }

    final byte[] identity = new byte[16];
    boolean pairing;
    /** While pairing: the six digits the PC shows, and what both keep when the player typed them */
    String code;
    byte[] pairKey;

    private final Socket mSocket;
    private final DataInputStream mIn;
    private final OutputStream mOut;
    private byte[] mSendKey, mSendMac, mReceiveKey, mReceiveMac;
    private long mSent, mReceived;

    LinkPeer(Socket socket) throws IOException {
        mSocket = socket;
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(15000);
        mIn = new DataInputStream(new java.io.BufferedInputStream(socket.getInputStream(), 1 << 16));
        mOut = socket.getOutputStream();
    }

    void close() {
        try {
            mSocket.close();
        } catch (IOException ignored) { }
    }

    boolean isClosed() { return mSocket.isClosed(); }

    /** How long the next message may take */
    void patience(int seconds) throws IOException { mSocket.setSoTimeout(seconds * 1000); }

    /** Whether the PC left while it is our turn */
    boolean gone() {
        try {
            mSocket.setSoTimeout(1);
            mIn.mark(1);
            if (mIn.read() < 0) return true;
            mIn.reset();
            return false;
        } catch (SocketTimeoutException e) {
            return false;
        } catch (IOException e) {
            return true;
        }
    }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.write(part, 0, part.length);
        return out.toByteArray();
    }

    private static byte[] sha256(byte[] data) throws GeneralSecurityException { return MessageDigest.getInstance("SHA-256").digest(data); }

    private static byte[] mac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] fixed(BigInteger number) {
        byte[] raw = number.toByteArray(), out = new byte[32];
        int length = Math.min(32, raw.length);
        System.arraycopy(raw, raw.length - length, out, 32 - length, length);
        return out;
    }

    /** Refuses a point that is not on the curve: with one, somebody could find out parts of our key */
    private static ECPoint point(byte[] data, int at, ECParameterSpec curve) throws GeneralSecurityException {
        if (data[at] != 4) throw new GeneralSecurityException("not a key");
        BigInteger x = new BigInteger(1, Arrays.copyOfRange(data, at + 1, at + 33)), y = new BigInteger(1, Arrays.copyOfRange(data, at + 33, at + 65));
        BigInteger p = ((ECFieldFp) curve.getCurve().getField()).getP();
        BigInteger right = x.multiply(x).add(curve.getCurve().getA()).multiply(x).add(curve.getCurve().getB()).mod(p);
        if (x.compareTo(p) >= 0 || y.compareTo(p) >= 0 || !y.multiply(y).mod(p).equals(right)) throw new GeneralSecurityException("not on the curve");
        return new ECPoint(x, y);
    }

    /** Both sides say who they are and make their keys. false: this one may not come in. */
    boolean greet(Keys keys) throws IOException, GeneralSecurityException {
        byte[] first = new byte[8 + 1 + 16 + 65 + 32];
        mIn.readFully(first);
        if (!Arrays.equals(Arrays.copyOf(first, 8), MAGIC)) return false;
        pairing = first[8] == 1;
        System.arraycopy(first, 9, identity, 0, 16);
        byte[] known = pairing ? null : keys.keyFor(identity);
        boolean refused = !pairing && known == null;

        KeyPairGenerator maker = KeyPairGenerator.getInstance("EC");
        maker.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair mine = maker.generateKeyPair();
        ECPublicKey open = (ECPublicKey) mine.getPublic();
        byte[] nonce = new byte[32];
        RANDOM.nextBytes(nonce);
        byte[] answer = join(MAGIC, new byte[]{(byte) (refused ? 1 : 0)}, keys.ownIdentity(), new byte[]{4}, fixed(open.getW().getAffineX()), fixed(open.getW().getAffineY()), nonce);
        mOut.write(answer);
        if (refused) return false;

        byte[] theirs = new byte[0];
        if (pairing) {
            // The PC promised its number before it saw ours
            theirs = new byte[32];
            mIn.readFully(theirs);
            if (!MessageDigest.isEqual(sha256(theirs), Arrays.copyOfRange(first, first.length - 32, first.length))) return false;
        }
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(mine.getPrivate());
        agreement.doPhase(KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point(first, 25, open.getParams()), open.getParams())), true);
        byte[] shared = agreement.generateSecret();
        if (shared.length != 32) return false;
        byte[] root = mac(known == null ? new byte[32] : known, join(shared, sha256(join(first, answer, theirs))));
        mSendKey = mac(root, "pad enc".getBytes(UTF8));
        mSendMac = mac(root, "pad mac".getBytes(UTF8));
        mReceiveKey = mac(root, "pc enc".getBytes(UTF8));
        mReceiveMac = mac(root, "pc mac".getBytes(UTF8));
        pairKey = mac(root, "pair key".getBytes(UTF8));
        BigInteger digits = new BigInteger(1, Arrays.copyOf(mac(root, "code".getBytes(UTF8)), 8)).mod(BigInteger.valueOf(1000000));
        code = String.format(java.util.Locale.ROOT, "%06d", digits.intValue());
        return true;
    }

    synchronized void send(byte kind, byte[] data, int length) throws IOException {
        if (length >= MOST) throw new IOException("too long");
        try {
            byte[] iv = new byte[16];
            RANDOM.nextBytes(iv);
            Cipher aes = Cipher.getInstance("AES/CBC/PKCS5Padding");
            aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(mSendKey, "AES"), new IvParameterSpec(iv));
            byte[] plain = new byte[length + 1];
            plain[0] = kind;
            System.arraycopy(data, 0, plain, 1, length);
            byte[] text = aes.doFinal(plain);
            // The counter is checked but not sent
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(mSendMac, "HmacSHA256"));
            mac.update(ByteBuffer.allocate(8).putLong(mSent++).array());
            mac.update(iv);
            byte[] tag = mac.doFinal(text);
            ByteBuffer out = ByteBuffer.allocate(4 + 16 + text.length + TAG);
            out.putInt(16 + text.length + TAG).put(iv).put(text).put(tag, 0, TAG);
            mOut.write(out.array());
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    void send(byte kind, byte[] data) throws IOException { send(kind, data, data.length); }
    void json(Object object) throws IOException { send(JSON, object.toString().getBytes(UTF8)); }
    void done() throws IOException { json(new JSONObject()); }
    void error(String text) throws IOException { send(ERROR, (text == null ? "?" : text).getBytes(UTF8)); }

    /** The next message; its first byte is the kind. */
    byte[] receive() throws IOException {
        int length = mIn.readInt(), cipher = length - 16 - TAG;
        if (cipher < 16 || cipher % 16 != 0 || length > MOST + 64) throw new IOException("wrong length");
        byte[] in = new byte[length];
        mIn.readFully(in);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(mReceiveMac, "HmacSHA256"));
            mac.update(ByteBuffer.allocate(8).putLong(mReceived++).array());
            mac.update(in, 0, 16 + cipher);
            if (!MessageDigest.isEqual(Arrays.copyOf(mac.doFinal(), TAG), Arrays.copyOfRange(in, 16 + cipher, length))) throw new IOException("changed on its way");
            Cipher aes = Cipher.getInstance("AES/CBC/PKCS5Padding");
            aes.init(Cipher.DECRYPT_MODE, new SecretKeySpec(mReceiveKey, "AES"), new IvParameterSpec(in, 0, 16));
            byte[] plain = aes.doFinal(in, 16, cipher);
            if (plain.length < 1) throw new IOException("empty");
            return plain;
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    static JSONObject object(byte[] message) throws IOException {
        if (message[0] != JSON) throw new IOException("not a question");
        try {
            Object value = new JSONTokener(new String(message, 1, message.length - 1, UTF8)).nextValue();
            if (value instanceof JSONObject) return (JSONObject) value;
        } catch (JSONException ignored) { }
        throw new IOException("not a question");
    }

    static String text(byte[] message) { return new String(message, 1, message.length - 1, UTF8); }
}
