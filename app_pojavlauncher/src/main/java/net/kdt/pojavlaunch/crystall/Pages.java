package net.kdt.pojavlaunch.crystall;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Log;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

import org.json.JSONException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Answers the addresses of Crystall's own pages: the files in assets/crystall, and the pictures and worlds of the player.
 * The host is one that Google keeps free for exactly this, nothing of it ever goes out to the internet.
 */
final class Pages {
    static final String HOME = "https://appassets.androidplatform.net/crystall/";

    private final Context mContext;
    private final Worlds mWorlds;

    Pages(Context context) {
        mContext = context.getApplicationContext();
        mWorlds = new Worlds(mContext);
    }

    WebResourceResponse answer(WebResourceRequest request) {
        Uri url = request.getUrl();
        if (!url.toString().startsWith(HOME)) {
            // Pictures from Modrinth and CurseForge may load; a page from elsewhere never does, it could talk to the app
            String accept = request.getRequestHeaders() == null ? null : request.getRequestHeaders().get("Accept");
            boolean page = request.isForMainFrame() || accept != null && accept.contains("text/html");
            return page || !"https".equals(url.getScheme()) && !"data".equals(url.getScheme()) && !"blob".equals(url.getScheme()) ? nothing() : null;
        }
        String path = url.getPath() == null ? "" : url.getPath().substring("/crystall/".length());
        try {
            WebResourceResponse found = find(path, url, request);
            return found == null ? nothing() : found;
        } catch (FileNotFoundException e) {
            return nothing();
        } catch (IOException | JSONException | RuntimeException e) {
            Log.w("Crystall", "No answer for " + path, e);
            return nothing();
        }
    }

    private WebResourceResponse find(String path, Uri url, WebResourceRequest request) throws IOException, JSONException {
        if (path.startsWith("api/")) {
            Object answer = mWorlds.answer(path.substring(4), url);
            if (answer == null) return null;
            return answer instanceof byte[] ? reply("application/octet-stream", new ByteArrayInputStream((byte[]) answer))
                    : reply("application/json", new ByteArrayInputStream(answer.toString().getBytes(Net.UTF8)));
        }
        String name = url.getQueryParameter("name");
        switch (path) {
            case "background": return range(Home.backgroundFile(), request);
            case "face": {
                String user = url.getQueryParameter("u");
                return Crystall.isSafeName(user) ? reply("image/png", new FileInputStream(new File(Tools.DIR_CACHE, user + ".png"))) : null;
            }
            case "shot": return Crystall.isSafeName(name) ? reply("image/png", new FileInputStream(shot(name))) : null;
            case "thumb": return Crystall.isSafeName(name) ? reply("image/jpeg", new ByteArrayInputStream(thumb(shot(name)))) : null;
        }
        if (path.startsWith("icon/")) return reply("image/png", mContext.getResources().openRawResource(R.drawable.icon_crystall));
        if (path.isEmpty()) path = "index.html";
        if (path.contains("..")) return null;
        InputStream in = mContext.getAssets().open("crystall/" + path);
        if (!path.endsWith(".html")) return reply(type(path), in);
        String page = new String(Net.read(in), Net.UTF8);
        in.close();
        if (!path.equals("index.html")) page = page.replaceFirst("<head>", "<head><script src=\"bridge.js\"></script>");
        return reply("text/html", new ByteArrayInputStream(page.getBytes(Net.UTF8)));
    }

    static File shot(String name) throws IOException {
        return new File(Crystall.gameDir(Crystall.selected()), "screenshots/" + name);
    }

    private static byte[] thumb(File file) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), o);
        o.inJustDecodeBounds = false;
        o.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, o.outWidth / 480)));
        Bitmap small = BitmapFactory.decodeFile(file.getPath(), o);
        if (small == null) throw new FileNotFoundException(file.getPath());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        small.compress(Bitmap.CompressFormat.JPEG, 82, out);
        small.recycle();
        return out.toByteArray();
    }

    private static String type(String path) {
        return path.endsWith(".js") ? "text/javascript" : path.endsWith(".css") ? "text/css" : path.endsWith(".png") ? "image/png" : "application/json";
    }

    private static WebResourceResponse reply(String type, InputStream data) {
        WebResourceResponse r = new WebResourceResponse(type, type.startsWith("text/") ? "utf-8" : null, data);
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        r.setStatusCodeAndReasonPhrase(200, "OK");
        r.setResponseHeaders(headers);
        return r;
    }

    private static WebResourceResponse nothing() {
        WebResourceResponse r = new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
        r.setStatusCodeAndReasonPhrase(404, "Not Found");
        return r;
    }

    /** Videos are asked for in parts. */
    private static WebResourceResponse range(File file, WebResourceRequest request) throws IOException {
        String type = net.kdt.pojavlaunch.prefs.LauncherPreferences.DEFAULT_PREF.getString("crystall_background_type", "image/png");
        String range = request.getRequestHeaders() == null ? null : request.getRequestHeaders().get("Range");
        FileInputStream in = new FileInputStream(file);
        WebResourceResponse r = reply(type, in);
        Map<String, String> headers = new HashMap<>();
        headers.put("Accept-Ranges", "bytes");
        long size = file.length(), from = 0;
        if (range != null && range.matches("bytes=\\d+-\\d*")) {
            from = Math.min(size, Long.parseLong(range.substring(6, range.indexOf('-'))));
            // The rest of the file: the player stops reading when it has enough
            headers.put("Content-Range", "bytes " + from + "-" + Math.max(from, size - 1) + "/" + size);
            in.getChannel().position(from);
            r.setStatusCodeAndReasonPhrase(206, "Partial Content");
        }
        headers.put("Content-Length", "" + (size - from));
        r.setResponseHeaders(headers);
        return r;
    }
}
