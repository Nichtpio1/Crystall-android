package net.kdt.pojavlaunch.crystall;

import org.json.JSONException;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** Downloads, always over https and checked where the source names a checksum. */
final class Net {
    static final Charset UTF8 = Charset.forName("UTF-8");

    interface Progress { void at(long received, long expected); }

    private Net() {}

    static HttpURLConnection open(String address) throws IOException {
        URL url = new URL(address);
        if (!url.getProtocol().equals("https")) throw new IOException("https only");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setRequestProperty("User-Agent", "Nichtpio1/Crystall-android");
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        return c;
    }

    static byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        copy(in, out);
        return out.toByteArray();
    }

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[65536];
        for (int n; (n = in.read(buffer)) != -1; ) out.write(buffer, 0, n);
    }

    static String text(String address) throws IOException {
        HttpURLConnection c = open(address);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) { return new String(read(in), UTF8); }
        } finally {
            c.disconnect();
        }
    }

    /** A JSONObject or a JSONArray. */
    static Object json(String address) throws IOException, JSONException {
        return new JSONTokener(text(address)).nextValue();
    }

    static boolean isUnder(String address, String... hosts) {
        try {
            URL url = new URL(address);
            String host = url.getHost().toLowerCase(Locale.ROOT);
            if (!url.getProtocol().equals("https")) return false;
            for (String h : hosts) if (host.equals(h) || host.endsWith("." + h)) return true;
        } catch (IOException ignored) { }
        return false;
    }

    /** Loads into a file next to the target, checks it (sum: SHA-1 or SHA-256) and only then puts it in place. */
    static void download(String address, File target, String sum, Progress progress) throws IOException {
        File folder = target.getParentFile();
        if (folder != null && !folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) throw new IOException(folder.getPath());
        File part = new File(folder, "." + target.getName() + ".part");
        HttpURLConnection c = open(address);
        try {
            if (c.getResponseCode() / 100 != 2) throw new IOException("HTTP " + c.getResponseCode());
            long expected = c.getContentLength(), received = 0, told = 0;
            MessageDigest digest = MessageDigest.getInstance(sum != null && sum.length() == 64 ? "SHA-256" : "SHA-1");
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) != -1; ) {
                    out.write(buffer, 0, n);
                    digest.update(buffer, 0, n);
                    received += n;
                    long now = System.currentTimeMillis();
                    if (progress != null && now - told > 200) {
                        told = now;
                        progress.at(received, expected);
                    }
                }
            }
            if (sum != null && !sum.isEmpty() && !hex(digest.digest()).equalsIgnoreCase(sum))
                throw new Crystall.Problem("The download is damaged. Try again.", "Der Download ist beschädigt. Versuch es nochmal.");
            if (target.exists() && !target.delete() || !part.renameTo(target))
                throw new Crystall.Problem("The file could not be saved.", "Die Datei konnte nicht gespeichert werden.");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        } finally {
            c.disconnect();
            part.delete();
        }
    }

    static String hex(byte[] bytes) {
        StringBuilder s = new StringBuilder();
        for (byte b : bytes) s.append(String.format(Locale.ROOT, "%02x", b));
        return s.toString();
    }

    static byte[] read(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) { return read(in); }
    }
}
