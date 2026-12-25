package net.kdt.pojavlaunch.crystall;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * What a PC in the same network may do with this Crystall once the player has typed its code here: look at worlds,
 * screenshots and mods, copy them, and start a version. It never sees anything outside of a version's own folders,
 * and it cannot remove a world. Knows nothing of Android, so that it can be tried on a PC against the real thing.
 */
final class LinkServer {
    private static final int CHUNK = 1 << 18;

    interface Home extends LinkPeer.Keys {
        JSONObject state() throws JSONException;
        /** {key, name, version, path} */
        List<JSONObject> versions() throws JSONException, IOException;
        JSONArray games() throws JSONException;
        byte[] icon(String key) throws IOException;
        byte[] log(boolean before) throws IOException;
        /** Without "tests": what can be measured and what came out last. With: starts it. */
        JSONObject benchmark(JSONObject ask) throws IOException, JSONException;
        /** What went wrong, or null */
        String play(JSONObject ask) throws IOException, JSONException;
        /** A small copy of a picture, or null */
        byte[] picture(File file, int width);
        /** Asks the player; null: refused */
        String code(String pc, LinkPeer peer);
        void remember(byte[] identity, String name, byte[] key);
        void saw(byte[] identity);
        boolean isBlocked(byte[] identity);
        void forget(byte[] identity, boolean block);
        /** {id, name, seen, blocked} */
        JSONArray known() throws JSONException;
        boolean day();
        void setDay(boolean on);
    }

    private final Home mHome;
    private final Set<LinkPeer> mPeers = Collections.synchronizedSet(new HashSet<LinkPeer>());
    private final Semaphore mAsking = new Semaphore(1);
    private volatile ServerSocket mListener;

    LinkServer(Home home) { mHome = home; }

    /** The port it listens on: the wished one if it is free */
    synchronized int start(int port) throws IOException {
        if (mListener != null) return mListener.getLocalPort();
        ServerSocket listener = new ServerSocket();
        listener.setReuseAddress(true);
        try {
            listener.bind(new InetSocketAddress(port), 8);
        } catch (IOException taken) {
            listener.close();
            listener = new ServerSocket(0, 8);
        }
        mListener = listener;
        ServerSocket mine = listener;
        Thread thread = new Thread(() -> accept(mine), "Crystall PC link");
        thread.setDaemon(true);
        thread.start();
        return listener.getLocalPort();
    }

    synchronized void stop() {
        try {
            if (mListener != null) mListener.close();
        } catch (IOException ignored) { }
        mListener = null;
        for (LinkPeer peer : peers()) peer.close();
    }

    private List<LinkPeer> peers() {
        synchronized (mPeers) { return new ArrayList<>(mPeers); }
    }

    /** Ends every connection of this PC */
    void cut(byte[] identity) {
        for (LinkPeer peer : peers()) if (Arrays.equals(peer.identity, identity)) peer.close();
    }

    private void accept(ServerSocket listener) {
        while (!listener.isClosed()) {
            Socket socket;
            try {
                socket = listener.accept();
            } catch (IOException e) {
                if (listener.isClosed()) return;
                continue;
            }
            if (mPeers.size() >= 12) {
                try { socket.close(); } catch (IOException ignored) { }
                continue;
            }
            Thread thread = new Thread(() -> {
                LinkPeer peer = null;
                try {
                    peer = new LinkPeer(socket);
                    mPeers.add(peer);
                    if (!listener.isClosed() && peer.greet(mHome)) serve(peer);
                } catch (IOException | GeneralSecurityException | JSONException | RuntimeException ignored) {
                    // The connection is over
                } finally {
                    if (peer != null) {
                        peer.close();
                        mPeers.remove(peer);
                    }
                }
            }, "Crystall PC");
            thread.setDaemon(true);
            thread.start();
        }
    }

    private void serve(LinkPeer peer) throws IOException, JSONException {
        if (peer.pairing) {
            pair(peer);
            return;
        }
        while (true) {
            peer.patience(60);
            JSONObject ask = LinkPeer.object(peer.receive());
            // Removed, blocked or over since it connected
            if (mHome.keyFor(peer.identity) == null) return;
            peer.patience(15);
            if (!answer(ask, peer)) return;
        }
    }

    private void pair(LinkPeer peer) throws IOException {
        String name = LinkPeer.object(peer.receive()).optString("name").trim();
        if (name.isEmpty()) return;
        if (name.length() > 40) name = name.substring(0, 40);
        if (mHome.isBlocked(peer.identity)) {
            peer.error("This device has blocked your PC.");
            return;
        }
        try {
            if (!mAsking.tryAcquire(4, TimeUnit.SECONDS)) {
                peer.error("The device is asking for another code right now. Try again in a moment.");
                return;
            }
        } catch (InterruptedException e) {
            return;
        }
        try {
            String typed = mHome.code(name, peer);
            boolean right = peer.code.equals(typed);
            if (right) {
                mHome.remember(peer.identity, name, peer.pairKey);
                peer.done();
            } else {
                peer.error(typed != null ? "The code was not right. Try again with the new one." : "The device did not allow it.");
                // One guess every few seconds
                Thread.sleep(typed != null ? 1000 : 3000);
            }
        } catch (InterruptedException ignored) {
        } finally {
            mAsking.release();
        }
    }

    // ---------------- files ----------------

    static boolean isSafe(String name) {
        if (name.isEmpty() || name.length() >= 250 || name.equals(".") || name.equals("..") || name.startsWith(".crystall-in")) return false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '/' || c == '\\' || Character.isISOControl(c)) return false;
        }
        return true;
    }

    /** What a PC may see of a version: these folders and nothing else */
    private static String folderOf(String kind) {
        switch (kind) {
            case "world": return "saves";
            case "shot": return "screenshots";
            case "mods": case "resourcepacks": case "shaderpacks": return kind;
            default: return null;
        }
    }

    private static boolean isLink(File file) throws IOException {
        File parent = file.getParentFile();
        File real = parent == null ? file : new File(parent.getCanonicalFile(), file.getName());
        return !real.getCanonicalFile().equals(real.getAbsoluteFile());
    }

    /** Files in a folder, without links and without the lock a running game holds: {path from there: file} */
    private static Map<String, File> filesIn(File folder) throws IOException {
        Map<String, File> out = new TreeMap<>();
        collect(folder, "", out);
        return out;
    }

    private static void collect(File folder, String before, Map<String, File> out) throws IOException {
        File[] all = folder.listFiles();
        if (all == null) return;
        for (File file : all) {
            if (isLink(file)) continue;
            if (file.isDirectory()) collect(file, before + file.getName() + "/", out);
            else if (file.isFile() && !file.getName().equals("session.lock")) out.put(before + file.getName(), file);
        }
    }

    private static List<File> list(File folder) {
        List<File> out = new ArrayList<>();
        File[] all = folder.listFiles();
        if (all != null) for (File file : all) if (!file.getName().startsWith(".")) out.add(file);
        Collections.sort(out, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return out;
    }

    private static long size(Map<String, File> files) {
        long size = 0;
        for (File file : files.values()) size += file.length();
        return size;
    }

    private File version(String key) throws IOException, JSONException {
        for (JSONObject version : mHome.versions()) if (version.getString("key").equals(key)) return new File(version.getString("path"));
        return null;
    }

    private static byte[] bytes(String hex) {
        if (!hex.matches("[0-9a-f]{32}")) return null;
        byte[] out = new byte[16];
        for (int i = 0; i < 16; i++) out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    /** false: this connection is used up */
    private boolean answer(JSONObject ask, LinkPeer peer) throws IOException, JSONException {
        String what = ask.optString("do"), kind = ask.optString("kind"), file = ask.optString("file");
        switch (what) {
            case "hello":
                mHome.saw(peer.identity);
                peer.done();
                return true;
            case "log":
                peer.send(LinkPeer.BYTES, mHome.log(ask.optBoolean("before")));
                return true;
            case "state":
                peer.json(mHome.state());
                return true;
            case "pcs": {
                JSONArray all = mHome.known();
                for (int i = 0; i < all.length(); i++) {
                    JSONObject one = all.getJSONObject(i);
                    byte[] identity = bytes(one.getString("id"));
                    boolean on = false;
                    for (LinkPeer other : peers()) on |= Arrays.equals(other.identity, identity);
                    one.put("me", Arrays.equals(identity, peer.identity)).put("on", on && !one.getBoolean("blocked"));
                }
                peer.json(new JSONObject().put("day", mHome.day()).put("pcs", all));
                return true;
            }
            case "forget": case "block": case "unblock": {
                // Without an id: the PC that asks
                byte[] identity = ask.has("id") ? bytes(ask.optString("id")) : peer.identity;
                boolean block = what.equals("block");
                if (identity == null) peer.error("This PC is not known.");
                else if (block && Arrays.equals(identity, peer.identity)) peer.error("A PC cannot block itself.");
                else {
                    if (!what.equals("unblock") || mHome.isBlocked(identity)) mHome.forget(identity, block);
                    peer.done();
                    if (!what.equals("unblock")) cut(identity);
                }
                return true;
            }
            case "day":
                mHome.setDay(ask.optBoolean("on"));
                peer.done();
                return true;
            case "library": {
                JSONArray versions = new JSONArray();
                for (JSONObject version : mHome.versions()) {
                    File home = new File(version.getString("path"));
                    int worlds = 0;
                    for (File world : list(new File(home, "saves"))) if (new File(world, "level.dat").isFile()) worlds++;
                    versions.put(new JSONObject().put("key", version.getString("key")).put("name", version.getString("name")).put("version", version.getString("version"))
                            .put("folder", home.getName()).put("worlds", worlds).put("mods", list(new File(home, "mods")).size()));
                }
                peer.json(new JSONObject().put("instances", versions).put("games", mHome.games()));
                return true;
            }
            case "play": {
                if (!ask.has("game") && version(ask.optString("instance")) == null) peer.error("This version is not on the device any more.");
                else if (ask.has("world") && !isSafe(ask.optString("world"))) peer.error("This name is not allowed.");
                else {
                    String problem = mHome.play(ask);
                    if (problem == null) peer.done();
                    else peer.error(problem);
                }
                return true;
            }
            case "stream":
                peer.error("Crystall for Android cannot stream to a PC yet.");
                return false;
            case "benchmark":
                try {
                    peer.json(mHome.benchmark(ask));
                } catch (Refused e) {
                    peer.error(e.getMessage());
                }
                return true;
            case "shots": {
                List<JSONObject> shots = new ArrayList<>();
                Set<File> seen = new HashSet<>(); // versions may share a folder
                for (JSONObject version : mHome.versions()) {
                    File folder = new File(version.getString("path"), "screenshots");
                    if (!seen.add(folder)) continue;
                    for (File shot : list(folder)) {
                        if (shot.getName().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(png|jpe?g)") && shot.isFile() && !isLink(shot))
                            shots.add(new JSONObject().put("instance", version.getString("key")).put("file", shot.getName()).put("date", shot.lastModified() / 1000).put("size", shot.length()));
                    }
                }
                Collections.sort(shots, (a, b) -> Long.compare(b.optLong("date"), a.optLong("date")));
                peer.json(new JSONArray(shots.size() > 500 ? shots.subList(0, 500) : shots));
                return true;
            }
        }

        // Everything below belongs to a version
        String key = ask.optString("instance"), sub = folderOf(kind);
        File home = version(key);
        if (home == null) {
            peer.error("This version is not on the device any more.");
            return true;
        }
        if (what.equals("worlds")) {
            JSONArray worlds = new JSONArray();
            for (File world : list(new File(home, "saves"))) {
                File level = new File(world, "level.dat");
                if (level.isFile() && !isLink(world)) worlds.put(new JSONObject().put("folder", world.getName()).put("name", world.getName())
                        .put("date", level.lastModified() / 1000).put("size", size(filesIn(world))));
            }
            peer.json(worlds);
            return true;
        }
        if (what.equals("picture")) {
            int width = Math.max(16, Math.min(1024, ask.optInt("width", 400)));
            byte[] data = kind.equals("icon") ? mHome.icon(key)
                    : kind.equals("world") && isSafe(file) ? mHome.picture(new File(home, "saves/" + file + "/icon.png"), width)
                    : kind.equals("shot") && isSafe(file) ? mHome.picture(new File(home, "screenshots/" + file), width) : null;
            peer.send(LinkPeer.BYTES, data == null || data.length >= LinkPeer.MOST ? new byte[0] : data);
            return true;
        }
        if (sub == null) {
            peer.error("Crystall for Android cannot do that yet.");
            return true;
        }
        File folder = new File(home, sub);
        boolean mods = kind.equals("mods"), world = kind.equals("world");
        if (what.equals("list")) {
            JSONArray list = new JSONArray();
            for (File one : list(folder)) {
                boolean off = one.getName().endsWith(".disabled");
                String plain = off ? one.getName().substring(0, one.getName().length() - 9) : one.getName();
                if (!mods || plain.toLowerCase(java.util.Locale.ROOT).endsWith(".jar")) list.put(new JSONObject().put("file", plain).put("size", one.length()).put("on", !off));
            }
            peer.json(list);
            return true;
        }
        if (!isSafe(file)) {
            peer.error("This name is not allowed.");
            return true;
        }
        File path = new File(folder, file), off = new File(folder, file + ".disabled");
        if (what.equals("switch") && mods) {
            boolean on = ask.optBoolean("on");
            if ((on ? off : path).renameTo(on ? path : off)) peer.done();
            else peer.error("This file is not there any more.");
            return true;
        }
        // Worlds are never removed from here
        if (what.equals("remove") && !world) {
            File there = path.exists() ? path : off;
            if (there.isFile() && there.delete()) peer.done();
            else peer.error("This file is not there any more.");
            return true;
        }
        if (what.equals("get")) {
            send(path, file, world, peer);
            return false;
        }
        if (what.equals("put") && !kind.equals("shot")) {
            String[] done = {null};
            String problem;
            try {
                problem = take(file, folder, world, ask.optLong("size"), peer, done);
            } catch (LostException e) {
                return false;
            }
            if (problem != null) peer.error(problem);
            else peer.json(new JSONObject().put("path", done[0]).put("size", 0));
            peer.patience(10);
            // The PC may still be sending what it had begun
            while (true) peer.receive();
        }
        peer.error("Crystall for Android cannot do that yet.");
        return true;
    }

    private static void send(File path, String name, boolean folder, LinkPeer peer) throws IOException, JSONException {
        if (isLink(path) || !(folder ? path.isDirectory() : path.isFile())) {
            peer.error("This is not there any more.");
            return;
        }
        Map<String, File> files;
        if (folder) files = filesIn(path);
        else {
            files = new TreeMap<>();
            files.put(name, path);
        }
        peer.json(new JSONObject().put("path", name).put("size", size(files)));
        byte[] buffer = new byte[CHUNK];
        for (Map.Entry<String, File> one : files.entrySet()) {
            FileInputStream in;
            try {
                in = new FileInputStream(one.getValue());
            } catch (IOException e) {
                // A running game removes files: the rest is still worth having, a single file is not
                if (folder) continue;
                peer.error("This file cannot be read.");
                return;
            }
            try {
                long left = in.getChannel().size();
                peer.json(new JSONObject().put("path", one.getKey()).put("size", left));
                while (left > 0) {
                    int n = in.read(buffer, 0, (int) Math.min(left, CHUNK));
                    if (n <= 0) {
                        peer.error("A file changed while it was sent. Is the world open? Leave it on the device and try again.");
                        return;
                    }
                    peer.send(LinkPeer.BYTES, buffer, n);
                    left -= n;
                }
            } finally {
                in.close();
            }
        }
        peer.send(LinkPeer.END, new byte[0]);
        // Until the PC has it all
        peer.patience(10);
        peer.receive();
    }

    /** Something the PC shall read, while its connection goes on */
    static final class Refused extends IOException {
        Refused(String why) { super(why); }
    }

    private static final class LostException extends IOException { }

    /** Puts everything into a folder of its own first. Returns what went wrong, or null. */
    private static String take(String name, File folder, boolean world, long size, LinkPeer peer, String[] done) throws IOException {
        File part = new File(folder, ".crystall-in-" + UUID.randomUUID());
        if (!part.mkdirs()) return "The folder cannot be written.";
        try {
            if (size + (200L << 20) > folder.getUsableSpace()) return "There is not enough space on the device.";
            peer.done();
            peer.patience(30);
            while (true) {
                byte[] message;
                try {
                    message = peer.receive();
                } catch (IOException e) {
                    throw new LostException();
                }
                if (message[0] == LinkPeer.END) break;
                if (message[0] == LinkPeer.ERROR) return LinkPeer.text(message);
                JSONObject head = LinkPeer.object(message);
                String path = head.optString("path");
                long left = head.optLong("size", -1);
                if (left < 0) throw new LostException();
                for (String piece : path.split("/", -1)) if (!isSafe(piece)) return "This name is not allowed.";
                File to = new File(part, path);
                to.getParentFile().mkdirs();
                if (to.exists()) return "This name is there twice.";
                try (OutputStream out = new FileOutputStream(to)) {
                    while (left > 0) {
                        byte[] data;
                        try {
                            data = peer.receive();
                        } catch (IOException e) {
                            throw new LostException();
                        }
                        if (data[0] != LinkPeer.BYTES || data.length < 2 || data.length - 1 > left) throw new LostException();
                        out.write(data, 1, data.length - 1);
                        left -= data.length - 1;
                    }
                } catch (LostException e) {
                    throw e;
                } catch (IOException e) {
                    return e.getMessage();
                }
            }
            done[0] = name;
            if (world) {
                if (!new File(part, "level.dat").isFile()) return "There is no level.dat in it, so it is not a Minecraft Java world.";
                // Beside a world of the same name, never over it
                for (int i = 2; new File(folder, done[0]).exists(); i++) done[0] = name + " (" + i + ")";
                return part.renameTo(new File(folder, done[0])) ? null : "The world could not be put into its folder.";
            }
            // A mod in its new version takes the old one's place
            File from = new File(part, name), to = new File(folder, name);
            if (!from.isFile()) return "This file did not arrive.";
            if (from.renameTo(to) || to.delete() && from.renameTo(to)) return null;
            return "The file could not be put into its folder.";
        } finally {
            remove(part);
        }
    }

    private static void remove(File file) {
        File[] all = file.listFiles();
        if (all != null) for (File one : all) remove(one);
        file.delete();
    }
}
