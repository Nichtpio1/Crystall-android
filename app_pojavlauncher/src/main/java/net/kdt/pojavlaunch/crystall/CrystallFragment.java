package net.kdt.pojavlaunch.crystall;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.progresskeeper.ProgressListener;
import net.kdt.pojavlaunch.progresskeeper.TaskCountListener;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.Map;

/** Crystall's screen: one web view with the pages in assets/crystall. The base's own screens open on top of it. */
public class CrystallFragment extends Fragment {
    private static final String[] TASKS = {ProgressLayout.DOWNLOAD_MINECRAFT, ProgressLayout.UNPACK_RUNTIME, ProgressLayout.INSTALL_MODPACK,
            ProgressLayout.AUTHENTICATE_MICROSOFT, ProgressLayout.DOWNLOAD_VERSION_LIST};
    private static WeakReference<CrystallFragment> sCurrent = new WeakReference<>(null);

    interface Answer { void with(Object value, String error); }

    private WebView mWeb;
    private boolean mReady, mFullscreen;
    private Bridge mBridge;
    private Pages mPages;
    private Answer mWaitingForIcon;
    private String mIconProfile;
    private final Map<String, JSONObject> mTasks = new LinkedHashMap<>();
    private final Map<String, ProgressListener> mListeners = new LinkedHashMap<>();
    private long mTasksShown;
    private boolean mTasksQueued;

    private final TaskCountListener mTaskCount = count -> { if (count == 0) refresh(); };

    private final ActivityResultLauncher<String[]> mPickBackground = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::takeBackground);
    private final ActivityResultLauncher<String[]> mPickIcon = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::takeIcon);

    /** Something changed (a profile, an account, a download): the pages look again. */
    public static void refresh() {
        Tools.runOnUiThread(() -> {
            CrystallFragment f = sCurrent.get();
            if (f != null) f.run("CrystallHost.refresh()");
        });
    }

    /** false: no page is there to run it */
    static boolean call(String script) {
        CrystallFragment f = sCurrent.get();
        if (f == null || f.mWeb == null || !f.mReady) return false;
        f.run(script);
        return true;
    }

    /** Something long goes on, 0 to 100; -1: it is over */
    static void progress(String task, int at, String text) {
        Tools.runOnUiThread(() -> {
            CrystallFragment f = sCurrent.get();
            if (f != null) f.task(task, at, -1, text);
        });
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        // Kept while another screen is on top, so that coming back does not start from the beginning
        if (mWeb != null) {
            if (mWeb.getParent() != null) ((ViewGroup) mWeb.getParent()).removeView(mWeb);
            return mWeb;
        }
        if (mPages == null) mPages = new Pages(requireContext());
        if (mBridge == null) mBridge = new Bridge(this);
        // The base is dark only; the pages follow the device, and take that from the theme
        mWeb = new WebView(new ContextThemeWrapper(requireActivity(), R.style.CrystallWeb));
        mWeb.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mWeb.setBackgroundColor(pageColor());
        mWeb.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings s = mWeb.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);
        mWeb.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void post(int id, String message) {
                mBridge.handle(message, (value, error) -> reply(id, value, error));
            }
        }, "CrystallNative");
        mWeb.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage m) {
                android.util.Log.println(m.messageLevel() == ConsoleMessage.MessageLevel.ERROR ? android.util.Log.ERROR : android.util.Log.INFO, "CrystallPage",
                        m.message() + " (" + m.sourceId() + ":" + m.lineNumber() + ")");
                return true;
            }
        });
        mWeb.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) { return mPages.answer(request); }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return !request.getUrl().toString().startsWith(Pages.HOME); }
            @Override public void onPageFinished(WebView view, String url) {
                mReady = true;
                showTasks();
            }
            // Android ended the page, for its memory say: from the start again instead of taking the app with it
            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                drop();
                if (isAdded()) requireActivity().recreate();
                return true;
            }
        });
        mWeb.loadUrl(Pages.HOME + "index.html");
        return mWeb;
    }

    private int pageColor() {
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return night ? 0xff000000 : 0xfff2f2f7;
    }

    void run(String script) {
        Tools.runOnUiThread(() -> { if (mWeb != null && mReady) mWeb.evaluateJavascript(script, null); });
    }

    /** JSON may hold two line ends that JavaScript did not allow in a text for a long time. */
    static String literal(Object value) {
        String text = value == null ? "null" : value instanceof String ? JSONObject.quote((String) value) : value.toString();
        return text.replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
    }

    private void reply(int id, Object value, String error) {
        String script = "CrystallHost.reply(" + id + "," + (error == null) + "," + literal(error == null ? value : error) + ")";
        Tools.runOnUiThread(() -> {
            if (mWeb == null) return;
            // Whoever asks can listen, also while Android still calls the page unfinished. Before, such answers were lost and Home stayed empty
            mReady = true;
            mWeb.evaluateJavascript(script, null);
        });
    }

    // ---------------- the screen around the page ----------------

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        sCurrent = new WeakReference<>(this);
        for (String task : TASKS) {
            ProgressListener listener = new ProgressListener() {
                @Override public void onProgressStarted() { }
                @Override public void onProgressUpdated(int progress, int resid, Object... va) { task(task, progress, resid, va); }
                @Override public void onProgressEnded() { task(task, -1, -1); }
            };
            mListeners.put(task, listener);
            ProgressKeeper.addListener(task, listener);
        }
        ProgressKeeper.addTaskCountListener(mTaskCount, false);
    }

    @Override
    public void onDestroy() {
        for (Map.Entry<String, ProgressListener> e : mListeners.entrySet()) ProgressKeeper.removeListener(e.getKey(), e.getValue());
        ProgressKeeper.removeTaskCountListener(mTaskCount);
        if (sCurrent.get() == this) sCurrent.clear();
        drop();
        super.onDestroy();
    }

    private void drop() {
        mReady = false;
        if (mWeb == null) return;
        if (mWeb.getParent() != null) ((ViewGroup) mWeb.getParent()).removeView(mWeb);
        mWeb.destroy();
        mWeb = null;
    }

    @Override
    public void onResume() {
        super.onResume();
        mWeb.onResume();
        paintBars(true);
        run("CrystallHost.active(true);CrystallHost.refresh()");
    }

    @Override
    public void onPause() {
        if (mWeb != null) {
            mWeb.evaluateJavascript("window.CrystallHost&&CrystallHost.active(false)", null);
            mWeb.onPause();
        }
        paintBars(false);
        super.onPause();
    }

    /** The bars of the phone in the colour of the page; the base's screens get theirs back. */
    void paintBars(boolean mine) {
        Window window = requireActivity().getWindow();
        boolean background = LauncherPreferences.DEFAULT_PREF.getString("crystall_background", "").length() > 0;
        int color = mFullscreen || background ? 0xff0d0a14 : pageColor();
        window.setStatusBarColor(mine ? color : getResources().getColor(R.color.background_status_bar));
        window.setNavigationBarColor(mine ? color : getResources().getColor(R.color.background_app));
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window, window.getDecorView());
        boolean light = mine && color == 0xfff2f2f7;
        bars.setAppearanceLightStatusBars(light);
        bars.setAppearanceLightNavigationBars(light);
        if (mine && mFullscreen) {
            bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            bars.hide(WindowInsetsCompat.Type.systemBars());
        } else bars.show(WindowInsetsCompat.Type.systemBars());
        if (mWeb != null && mine) mWeb.setBackgroundColor(color);
    }

    void setFullscreen(boolean on) {
        mFullscreen = on;
        if (isResumed()) paintBars(true);
    }

    /** The page may have something to close first. */
    public void onBack(Runnable leave) {
        if (mWeb == null || !mReady) leave.run();
        else mWeb.evaluateJavascript("CrystallHost.back()", done -> { if (!"true".equals(done)) leave.run(); });
    }

    // ---------------- downloads ----------------

    private void task(String task, int progress, int resid, Object... va) {
        String text = "";
        try {
            // The words come from the base, in the player's language
            if (resid != -1) text = requireContext().getString(resid, va);
            else if (va.length > 0 && va[0] != null) text = String.valueOf(va[0]);
        } catch (RuntimeException ignored) { /* not attached, or fewer words than places */ }
        synchronized (mTasks) {
            if (progress == -1 && resid == -1) mTasks.remove(task);
            else try {
                mTasks.put(task, new JSONObject().put("text", text).put("at", progress));
            } catch (JSONException ignored) { }
            if (mTasksQueued) return;
            mTasksQueued = true;
        }
        long wait = Math.max(0, 150 - (System.currentTimeMillis() - mTasksShown));
        Tools.MAIN_HANDLER.postDelayed(this::showTasks, wait);
    }

    private void showTasks() {
        JSONArray list = new JSONArray();
        synchronized (mTasks) {
            mTasksQueued = false;
            mTasksShown = System.currentTimeMillis();
            for (JSONObject t : mTasks.values()) list.put(t);
        }
        run("CrystallHost.tasks(" + literal(list) + ")");
    }

    // ---------------- files the player picks ----------------

    void pickBackground() {
        mPickBackground.launch(new String[]{"image/*", "video/*"});
    }

    private void takeBackground(Uri uri) {
        if (uri == null) return;
        Context context = requireContext().getApplicationContext();
        new Thread(() -> {
            String type = context.getContentResolver().getType(uri);
            File target = Home.backgroundFile(), part = new File(target.getPath() + ".part");
            target.getParentFile().mkdirs();
            try (InputStream in = context.getContentResolver().openInputStream(uri); OutputStream out = new FileOutputStream(part)) {
                if (in == null || type == null) throw new IOException("no file");
                Net.copy(in, out);
            } catch (IOException | SecurityException e) {
                part.delete();
                run("CrystallHost.toast(" + literal(Crystall.say("This file cannot be opened.", "Diese Datei lässt sich nicht öffnen.")) + ")");
                return;
            }
            target.delete();
            part.renameTo(target);
            LauncherPreferences.DEFAULT_PREF.edit().putString("crystall_background", type.startsWith("video/") ? "video" : "image")
                    .putString("crystall_background_type", type).commit();
            backgroundChanged();
        }).start();
    }

    void backgroundChanged() {
        Tools.runOnUiThread(() -> { if (isResumed()) paintBars(true); });
        refresh();
    }

    void pickIcon(String profile, Answer answer) {
        mIconProfile = profile;
        mWaitingForIcon = answer;
        Tools.runOnUiThread(() -> mPickIcon.launch(new String[]{"image/*"}));
    }

    private void takeIcon(Uri uri) {
        Answer answer = mWaitingForIcon;
        String profile = mIconProfile;
        mWaitingForIcon = null;
        // The app was started again in between: there is no page left that waits
        if (answer == null) return;
        if (uri == null) {
            answer.with(null, null);
            return;
        }
        Context context = requireContext().getApplicationContext();
        new Thread(() -> {
            try {
                String icon = "data:image/png;base64," + Base64.encodeToString(square(context, uri, 192), Base64.NO_WRAP);
                answer.with(Bridge.saveProfile(new JSONObject().put("key", profile).put("icon", icon)), null);
            } catch (IOException | JSONException | RuntimeException e) {
                answer.with(null, Crystall.say("This picture cannot be opened.", "Dieses Bild lässt sich nicht öffnen."));
            }
        }).start();
    }

    /** The middle of a picture, as a small square */
    private static byte[] square(Context context, Uri uri, int size) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
        o.inJustDecodeBounds = false;
        o.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.min(o.outWidth, o.outHeight) / size)));
        Bitmap all;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) { all = BitmapFactory.decodeStream(in, null, o); }
        if (all == null) throw new IOException("not a picture");
        int side = Math.min(all.getWidth(), all.getHeight());
        Bitmap cut = Bitmap.createBitmap(all, (all.getWidth() - side) / 2, (all.getHeight() - side) / 2, side, side);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Bitmap.createScaledBitmap(cut, size, size, true).compress(Bitmap.CompressFormat.PNG, 100, out);
        return out.toByteArray();
    }
}
