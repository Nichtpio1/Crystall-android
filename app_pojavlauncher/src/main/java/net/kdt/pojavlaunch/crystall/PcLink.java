package net.kdt.pojavlaunch.crystall;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Base64;
import android.util.Log;
import android.view.Gravity;
import android.widget.EditText;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.lang.ref.WeakReference;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Lets Crystall for Windows and Mac find this device in the local network, while the player wants that and Crystall is
 * open. What a PC may do then is in LinkServer; who is paired is kept in a file that no backup takes along.
 */
public final class PcLink implements LinkServer.Home {
    private static final String PREF = "crystall_pc";
    private static PcLink sMe;

    private final Context mContext;
    private WeakReference<Activity> mActivity = new WeakReference<>(null);
    private LinkServer mServer;
    private int mPort;
    private NsdManager.RegistrationListener mShown;

    private PcLink(Context context) { mContext = context.getApplicationContext(); }

    static synchronized PcLink get(Context context) {
        if (sMe == null) sMe = new PcLink(context);
        return sMe;
    }

    /** Crystall came to the front */
    public static void open(Activity activity) {
        PcLink me = get(activity);
        me.mActivity = new WeakReference<>(activity);
        new Thread(me::update).start();
    }

    /** Android puts apps to sleep that nobody looks at, connections would only hang */
    public static void close(Activity activity) {
        PcLink me = get(activity);
        if (me.mActivity.get() == activity) me.mActivity.clear();
        new Thread(me::update).start();
    }

    private synchronized void update() {
        boolean wanted = mActivity.get() != null && LauncherPreferences.DEFAULT_PREF.getBoolean(PREF, false);
        if (wanted == (mServer != null)) return;
        NsdManager nsd = (NsdManager) mContext.getSystemService(Context.NSD_SERVICE);
        if (!wanted) {
            try {
                if (mShown != null) nsd.unregisterService(mShown);
            } catch (IllegalArgumentException ignored) { /* it was never shown */ }
            mShown = null;
            mServer.stop();
            mServer = null;
            return;
        }
        LinkServer server = new LinkServer(this);
        try {
            mPort = server.start(51515);
        } catch (IOException e) {
            Log.w("Crystall", "No link to a PC", e);
            return;
        }
        mServer = server;
        NsdServiceInfo info = new NsdServiceInfo();
        info.setServiceName(deviceName());
        info.setServiceType("_crystall._tcp");
        info.setPort(mPort);
        mShown = new NsdManager.RegistrationListener() {
            @Override public void onRegistrationFailed(NsdServiceInfo i, int why) { Log.w("Crystall", "PCs cannot find this device: " + why); }
            @Override public void onUnregistrationFailed(NsdServiceInfo i, int why) { }
            @Override public void onServiceRegistered(NsdServiceInfo i) { }
            @Override public void onServiceUnregistered(NsdServiceInfo i) { }
        };
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, mShown);
    }

    // ---------------- for the page ----------------

    /** {on, address, day, pcs} */
    JSONObject page() throws JSONException {
        return new JSONObject().put("on", LauncherPreferences.DEFAULT_PREF.getBoolean(PREF, false)).put("address", address()).put("day", day()).put("pcs", known());
    }

    void setOn(boolean on) {
        LauncherPreferences.DEFAULT_PREF.edit().putBoolean(PREF, on).commit();
        update();
    }

    /** From the page: forget, block or unblock */
    void change(String id, boolean block) {
        byte[] identity = bytes(id);
        forget(identity, block);
        LinkServer server;
        synchronized (this) { server = mServer; }
        if (server != null) server.cut(identity);
    }

    private synchronized String address() {
        if (mServer == null) return "";
        try {
            for (NetworkInterface net : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                // Not the mobile network and not a VPN
                if (!net.isUp() || net.isLoopback() || !net.getName().matches("(wlan|eth|ap|swlan).*")) continue;
                for (InetAddress a : Collections.list(net.getInetAddresses())) if (a instanceof Inet4Address && !a.isLinkLocalAddress()) return a.getHostAddress() + ":" + mPort;
            }
        } catch (IOException | RuntimeException ignored) { }
        return "";
    }

    private String deviceName() {
        String name = Build.VERSION.SDK_INT >= 25 ? Settings.Global.getString(mContext.getContentResolver(), Settings.Global.DEVICE_NAME) : null;
        if (name == null || name.trim().isEmpty()) name = Build.MODEL;
        // A name in the network has at most 63 bytes
        while (name.getBytes(Net.UTF8).length > 60) name = name.substring(0, name.length() - 1);
        return name;
    }

    // ---------------- who is paired ----------------

    private File file() { return new File(mContext.getNoBackupFilesDir(), "pcs.json"); }

    private synchronized JSONObject load() {
        try {
            return new JSONObject(Tools.read(file().getPath()));
        } catch (IOException | JSONException e) {
            return new JSONObject();
        }
    }

    private synchronized void save(JSONObject all) {
        File part = new File(file().getPath() + ".part");
        try {
            Tools.write(part.getPath(), all.toString());
            if (!part.renameTo(file())) throw new IOException("cannot rename");
        } catch (IOException e) {
            Log.w("Crystall", "The paired PCs could not be kept", e);
        }
    }

    private static String hex(byte[] data) {
        StringBuilder out = new StringBuilder();
        for (byte b : data) out.append(String.format(java.util.Locale.ROOT, "%02x", b));
        return out.toString();
    }

    private static byte[] bytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    private static JSONObject pcs(JSONObject all) throws JSONException {
        if (!all.has("pcs")) all.put("pcs", new JSONObject());
        return all.getJSONObject("pcs");
    }

    private interface Change { void in(JSONObject all) throws JSONException; }

    private synchronized void edit(Change change) {
        JSONObject all = load();
        try {
            change.in(all);
        } catch (JSONException e) {
            return;
        }
        save(all);
    }

    @Override
    public synchronized byte[] ownIdentity() {
        String me = load().optString("me");
        if (me.length() == 32) return bytes(me);
        byte[] made = new byte[16];
        new SecureRandom().nextBytes(made);
        edit(all -> all.put("me", hex(made)));
        return made;
    }

    @Override
    public synchronized byte[] keyFor(byte[] identity) {
        JSONObject all = load(), pcs = all.optJSONObject("pcs"), pc = pcs == null ? null : pcs.optJSONObject(hex(identity));
        if (pc == null || pc.optBoolean("blocked") || pc.optString("key").length() != 64) return null;
        if (all.optBoolean("day") && System.currentTimeMillis() - pc.optLong("made") >= 86400000L) {
            forget(identity, false);
            return null;
        }
        return bytes(pc.optString("key"));
    }

    @Override
    public void remember(byte[] identity, String name, byte[] key) {
        long now = System.currentTimeMillis();
        edit(all -> pcs(all).put(hex(identity), new JSONObject().put("name", name).put("key", hex(key)).put("made", now).put("seen", now)));
        CrystallFragment.refresh();
    }

    @Override
    public synchronized void saw(byte[] identity) {
        long now = System.currentTimeMillis();
        JSONObject pcs = load().optJSONObject("pcs"), pc = pcs == null ? null : pcs.optJSONObject(hex(identity));
        if (pc != null && now - pc.optLong("seen") > 60000) edit(all -> pcs(all).getJSONObject(hex(identity)).put("seen", now));
    }

    @Override
    public boolean isBlocked(byte[] identity) {
        JSONObject pcs = load().optJSONObject("pcs"), pc = pcs == null ? null : pcs.optJSONObject(hex(identity));
        return pc != null && pc.optBoolean("blocked");
    }

    @Override
    public void forget(byte[] identity, boolean block) {
        edit(all -> {
            JSONObject pc = pcs(all).optJSONObject(hex(identity));
            if (pc == null) return;
            pc.remove("key");
            if (block) pc.put("blocked", true);
            else pcs(all).remove(hex(identity));
        });
    }

    @Override
    public JSONArray known() throws JSONException {
        JSONObject all = load(), pcs = all.optJSONObject("pcs");
        List<JSONObject> list = new ArrayList<>();
        if (pcs != null) for (Iterator<String> i = pcs.keys(); i.hasNext(); ) {
            String id = i.next();
            JSONObject pc = pcs.getJSONObject(id);
            boolean blocked = pc.optBoolean("blocked");
            if (blocked || keyFor(bytes(id)) != null)
                list.add(new JSONObject().put("id", id).put("name", pc.optString("name", "PC")).put("seen", pc.optLong("seen") / 1000).put("blocked", blocked));
        }
        Collections.sort(list, (a, b) -> Long.compare(b.optLong("seen"), a.optLong("seen")));
        return new JSONArray(list);
    }

    @Override public boolean day() { return load().optBoolean("day"); }

    /** Turning it on gives every pairing one more day */
    @Override
    public void setDay(boolean on) {
        long now = System.currentTimeMillis();
        edit(all -> {
            JSONObject pcs = pcs(all);
            for (Iterator<String> i = pcs.keys(); i.hasNext(); ) pcs.getJSONObject(i.next()).put("made", now);
            all.put("day", on);
        });
    }

    @Override
    public String code(String pc, LinkPeer peer) {
        CountDownLatch over = new CountDownLatch(1);
        String[] typed = {null};
        AlertDialog[] shown = {null};
        Tools.runOnUiThread(() -> {
            Activity activity = mActivity.get();
            if (activity == null || activity.isFinishing()) {
                over.countDown();
                return;
            }
            EditText field = new EditText(activity);
            field.setInputType(InputType.TYPE_CLASS_NUMBER);
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
            field.setGravity(Gravity.CENTER);
            field.setTextSize(28);
            field.setHint("000000");
            shown[0] = new AlertDialog.Builder(activity)
                    .setTitle(Crystall.say("Connect with “" + pc + "”?", "Mit „" + pc + "“ verbinden?"))
                    .setMessage(Crystall.say("Type the six digits that your PC shows. It can then see and copy your worlds, screenshots and mods.",
                            "Tippe die sechs Ziffern ein, die dein PC zeigt. Er kann dann deine Welten, Screenshots und Mods sehen und kopieren."))
                    .setView(field)
                    .setPositiveButton(Crystall.say("Connect", "Verbinden"), (d, w) -> typed[0] = field.getText().toString())
                    .setNegativeButton(Crystall.say("Don't allow", "Nicht erlauben"), null)
                    .setOnDismissListener(d -> over.countDown())
                    .show();
        });
        try {
            // Two minutes, or until the PC gives up
            for (int i = 0; i < 240 && !over.await(500, TimeUnit.MILLISECONDS); i++) if (peer.gone()) break;
            if (over.getCount() > 0) Tools.runOnUiThread(() -> { if (shown[0] != null) shown[0].dismiss(); });
            else return typed[0];
        } catch (InterruptedException ignored) { }
        return null;
    }

    // ---------------- what a PC sees ----------------

    @Override
    public JSONObject state() throws JSONException {
        Intent battery = mContext.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level = battery == null ? 100 : battery.getIntExtra(BatteryManager.EXTRA_LEVEL, 100), of = battery == null ? 100 : battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return new JSONObject().put("platform", "android").put("name", deviceName()).put("model", Build.MANUFACTURER + " " + Build.MODEL).put("version", BuildConfig.VERSION_NAME)
                .put("battery", level * 100 / Math.max(1, of)).put("charging", battery != null && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
                .put("free", new File(Tools.DIR_GAME_HOME).getUsableSpace()).put("streamable", false).put("java", false);
    }

    @Override
    public List<JSONObject> versions() throws JSONException, IOException {
        Map<String, MinecraftProfile> all = Crystall.profiles();
        List<JSONObject> out = new ArrayList<>();
        for (String key : Crystall.keysByName(all)) {
            MinecraftProfile p = all.get(key);
            out.add(new JSONObject().put("key", key).put("name", Crystall.name(p)).put("version", Crystall.version(p)).put("path", Crystall.gameDir(key).getPath()));
        }
        return out;
    }

    @Override public JSONArray games() { return new JSONArray(); }

    @Override
    public byte[] icon(String key) throws IOException {
        String icon = Crystall.icon(Crystall.profile(key));
        int at = icon.indexOf("base64,");
        if (at > 0) return Base64.decode(icon.substring(at + 7), Base64.DEFAULT);
        try (InputStream in = mContext.getResources().openRawResource(R.drawable.icon_crystall)) { return Net.read(in); }
    }

    @Override
    public byte[] log(boolean before) throws IOException {
        File log = new File(Tools.DIR_GAME_HOME, "latestlog.txt");
        if (before || !log.isFile()) return new byte[0];
        try (RandomAccessFile in = new RandomAccessFile(log, "r")) {
            byte[] end = new byte[(int) Math.min(in.length(), 1 << 20)];
            in.seek(in.length() - end.length);
            in.readFully(end);
            return end;
        }
    }

    @Override
    public JSONObject benchmark(JSONObject ask) throws IOException, JSONException {
        try {
            if (!ask.has("tests")) return Benchmark.state(mContext);
            Benchmark.plan(mContext, ask.optJSONArray("tests"), ask.optInt("length", 1));
        } catch (IOException e) {
            throw new LinkServer.Refused(e.getMessage());
        }
        Tools.runOnUiThread(() -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true));
        return new JSONObject();
    }

    @Override
    public String play(JSONObject ask) throws IOException, JSONException {
        if (ask.has("game")) return "This game is not on Android.";
        Crystall.select(ask.getString("instance"));
        CrystallFragment.refresh();
        Tools.runOnUiThread(() -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true));
        return null;
    }

    @Override
    public byte[] picture(File file, int width) {
        if (!file.isFile()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), o);
        o.inJustDecodeBounds = false;
        o.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, o.outWidth / width)));
        Bitmap small = BitmapFactory.decodeFile(file.getPath(), o);
        if (small == null) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // Small pictures (a world's icon) stay exact
        small.compress(small.getWidth() <= 128 ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 82, out);
        small.recycle();
        return out.toByteArray();
    }
}
