package net.kdt.pojavlaunch.crystall;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;
import android.view.ViewGroup;

import net.kdt.pojavlaunch.Logger;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Covers the game from Play until its first picture: a wire cube with a solid cube inside, built by shards that swirl in,
 * and what the game is doing, read from its log. The same drawing as in Crystall for iPhone and iPad.
 */
@SuppressLint("ViewConstructor")
public final class LoadingView extends View implements Logger.eventLogListener {
    private static final int PREPARING = 0, JAVA = 1, MINECRAFT = 2, LOADER = 3, MODS = 4, MIXIN = 5, GRAPHICS = 6, DONE = 7;
    private static final float[] PROGRESS = {.05f, .18f, .28f, .36f, .44f, .54f, .74f, 1f};
    private static final Pattern MOD_COUNT = Pattern.compile("Loading (\\d+) mods");

    private static final int[][] CORNERS = {{-1, -1, -1}, {1, -1, -1}, {1, 1, -1}, {-1, 1, -1}, {-1, -1, 1}, {1, -1, 1}, {1, 1, 1}, {-1, 1, 1}};
    private static final int[][] FACES = {{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {4, 5, 1, 0}, {3, 2, 6, 7}};
    /** The order the edges are built in: bottom square, the four uprights, top square */
    private static final int[][] EDGES = {{2, 3}, {3, 7}, {7, 6}, {6, 2}, {3, 0}, {2, 1}, {6, 5}, {7, 4}, {0, 1}, {1, 5}, {5, 4}, {4, 0}};
    private static final double[] LIGHT = {-.42, -.78, -.46};
    private static final double PITCH = .6155, COMPLETE = 2.3;
    private static final int PIECES = 18, STREAKS = 12;

    // background, edge, inner edge, trail, burst, inner cube, shard top and bottom, inner shard top and bottom
    private static final int[] WHITE = {0x111114, 0xF5F5F8, 0xFFFFFF, 0xE6E6EC, 0xFFFFFF, 0xECEDF3, 0xFFFFFF, 0xA6A8B2, 0xFFFFFF, 0xC4C6CF};
    private static final int[] ICE = {0x0B1015, 0xDEF6FF, 0xE1F8FF, 0xBEE8FF, 0xD7F5FF, 0x76D4FF, 0xF1FBFF, 0x6CC6EE, 0xE8FAFF, 0x4FB8E8};
    private static final int[] PINK = {0x111114, 0xF5F0FA, 0xFFE2FC, 0xEBE6F0, 0xFFFFFF, 0xEE76DE, 0xFFFFFF, 0xB6B0C4, 0xFFD0F4, 0xE05CC8};

    private final int[] mStyle;
    private final boolean mStill;
    private final String mName, mVersion;
    private final String[] mTips;
    private final int mFirstTip;
    private final float mDp;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint mText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final double[] mArrive = new double[PIECES], mDuration = new double[PIECES], mAngle = new double[PIECES], mFar = new double[PIECES],
            mSweep = new double[PIECES], mSize = new double[PIECES], mSpin = new double[PIECES];
    private final Shader[] mShards = new Shader[PIECES];
    private final double[][] mOuter = new double[8][3], mInner = new double[8][3];
    private StaticLayout mTip;
    private int mTipShown = -1;

    private volatile int mStage = PREPARING, mMods;
    private volatile long mGraphicsSince;
    private final int mFramesBefore;
    private long mStart, mLeaving;
    private float mShown;

    /** Pictures the game has shown so far */
    private static native int frames();

    /** Puts the loading screen over the game, below the log. */
    public static void show(Activity activity, ViewGroup game, String name, String version) {
        LoadingView view = new LoadingView(activity, name, version);
        game.addView(view, 1, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private LoadingView(Context context, String name, String version) {
        super(context);
        String look = LauncherPreferences.DEFAULT_PREF.getString("crystall_loading", "white");
        mStyle = "ice".equals(look) ? ICE : "pink".equals(look) ? PINK : WHITE;
        mStill = Settings.Global.getFloat(context.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1) == 0;
        mName = name;
        mVersion = version;
        mDp = getResources().getDisplayMetrics().density;
        mFramesBefore = frames();
        mTips = new String[]{
                Crystall.say("The first start of a new version takes longest: Java compiles the game's code while it runs.", "Der erste Start einer neuen Version dauert am längsten: Java übersetzt den Code des Spiels, während es läuft."),
                Crystall.say("A render distance of 6 to 8 chunks keeps the game smooth on most devices.", "Mit einer Sichtweite von 6 bis 8 Chunks läuft das Spiel auf den meisten Geräten flüssig."),
                Crystall.say("The small button at the top opens the menu with the log and the controls.", "Der kleine Knopf oben öffnet das Menü mit Log und Steuerung."),
                Crystall.say("A Bluetooth mouse, keyboard or game controller works in the game.", "Bluetooth-Maus, Tastatur und Controller funktionieren im Spiel."),
                Crystall.say("If the game closes by itself, give it a little less memory in the settings.", "Schließt sich das Spiel von selbst, gib ihm in den Einstellungen etwas weniger Speicher."),
                Crystall.say("Each profile can have its own game folder, so mods for different versions don't get mixed up.", "Jedes Profil kann einen eigenen Spielordner haben. So kommen Mods für verschiedene Versionen nicht durcheinander.")};
        mFirstTip = (int) (System.currentTimeMillis() / 1000 % mTips.length);
        for (int i = 0; i < PIECES; i++) {
            boolean edge = i < 12;
            mArrive[i] = edge ? .85 + i * .085 : 1.9 + (i - 12) * .07;
            mDuration[i] = .72 + random(i + 81) * .16;
            mAngle[i] = i * 2.39996 + random(i + 1) * .4;
            mFar[i] = .72 + random(i + 21) * .32;
            mSweep[i] = 2 + random(i + 41) * .9;
            mSize[i] = edge ? 7 + random(i + 101) * 4 : 8 + random(i + 101) * 5;
            mSpin[i] = random(i + 121) * 6;
            mShards[i] = new LinearGradient(0, (float) -mSize[i], 0, (float) mSize[i], 0xff000000 | mStyle[edge ? 6 : 8], 0xff000000 | mStyle[edge ? 7 : 9], Shader.TileMode.CLAMP);
        }
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        mPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    // ---------------- what the game is doing ----------------

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mStart = SystemClock.uptimeMillis();
        Logger.addLogListener(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        Logger.removeLogListener(this);
        super.onDetachedFromWindow();
    }

    /** Runs on the thread that writes the log. */
    @Override
    public void onEventLogged(String text) {
        if (text == null) return;
        int stage = -1;
        if (text.contains("Info: Launcher version")) stage = JAVA;
        if (text.contains("Loading Minecraft ") || text.contains("Setting user:")) stage = MINECRAFT;
        if (text.contains("with Fabric Loader") || text.contains("with Quilt Loader") || text.contains("ModLauncher") || text.contains("FML")) stage = LOADER;
        if (text.contains("Loading ")) {
            Matcher m = MOD_COUNT.matcher(text);
            if (m.find() && m.group(1).length() < 6) {
                mMods = Integer.parseInt(m.group(1));
                stage = MODS;
            }
        }
        if (text.contains("SpongePowered MIXIN")) stage = MIXIN;
        if (text.contains("Backend library:") || text.contains("LWJGL Version") || text.contains("EGLBridge")) stage = GRAPHICS;
        if (stage <= mStage) return;
        if (stage == GRAPHICS) mGraphicsSince = SystemClock.uptimeMillis();
        mStage = stage;
    }

    private String stageText() {
        switch (mStage) {
            case JAVA: return Crystall.say("Starting Java", "Java startet");
            case MINECRAFT: return Crystall.say("Starting Minecraft", "Minecraft startet");
            case LOADER: return Crystall.say("Starting the mod loader", "Mod-Loader startet");
            case MODS: return Crystall.say("Loading " + mMods + " mods", mMods + " Mods werden geladen");
            case MIXIN: return Crystall.say("Applying mod changes", "Mod-Änderungen werden angewendet");
            case GRAPHICS: return Crystall.say("Preparing graphics", "Grafik wird vorbereitet");
            case DONE: return Crystall.say("Ready", "Fertig");
            default: return Crystall.say("Getting ready", "Wird vorbereitet");
        }
    }

    // ---------------- drawing ----------------

    private static double clamp(double x) { return x < 0 ? 0 : Math.min(x, 1); }
    private static double easeOut(double x) { return 1 - Math.pow(1 - clamp(x), 2.2); }
    private static double easeIn(double x) { return Math.pow(clamp(x), 2.2); }

    private static double spring(double t) {
        if (t <= 0) return 0;
        double z = .55, w = 13, wd = w * Math.sqrt(1 - z * z);
        return 1 - Math.exp(-z * w * t) * (Math.cos(wd * t) + z * w / wd * Math.sin(wd * t));
    }

    /** The same "random" numbers every time, so it always looks the same */
    private static double random(double seed) {
        double x = Math.sin(seed * 12.9898 + 78.233) * 43758.5453;
        return x - Math.floor(x);
    }

    private static int color(int rgb, double alpha) {
        return (int) Math.round(255 * clamp(alpha)) << 24 | rgb;
    }

    /** Turns the corners of a cube; x and y are where they are on the screen, z how far back. */
    private static void turn(double[][] out, double yaw, double size, double cx, double cy, double unit) {
        double cosY = Math.cos(yaw), sinY = Math.sin(yaw), cosP = Math.cos(PITCH), sinP = Math.sin(PITCH);
        for (int i = 0; i < 8; i++) {
            int[] v = CORNERS[i];
            double x = v[0] * cosY + v[2] * sinY, z = -v[0] * sinY + v[2] * cosY, y = v[1];
            double qx = x * size, qy = (y * cosP - z * sinP) * size, qz = (y * sinP + z * cosP) * size, f = 700 / (700 + qz / unit);
            out[i][0] = cx + qx * f;
            out[i][1] = cy + qy * f;
            out[i][2] = qz;
        }
    }

    private void line(Canvas canvas, int color, double alpha, double width) {
        mPaint.setShader(null);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setColor(color(color, alpha));
        mPaint.setStrokeWidth((float) width);
        canvas.drawPath(mPath, mPaint);
    }

    private void trail(int i, double from, double to, double tx, double ty, double reach) {
        mPath.rewind();
        for (int k = 0; k <= 5; k++) {
            double u = Math.max(0, from + (to - from) * k / 5), e = easeIn(u), r = mFar[i] * reach * (1 - e), a = mAngle[i] + mSweep[i] * e;
            float x = (float) (tx + Math.cos(a) * r), y = (float) (ty + Math.sin(a) * r);
            if (k == 0) mPath.moveTo(x, y);
            else mPath.lineTo(x, y);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        double t = mStill ? COMPLETE + 1.5 : (now - mStart) / 1000.0, turning = mStill ? 0 : t;
        int width = getWidth(), height = getHeight();
        // Vulkan shows its pictures without telling anybody, so that ends some seconds after the graphics began
        if (mLeaving == 0 && (frames() != mFramesBefore || mGraphicsSince > 0 && now - mGraphicsSince > 12000)) {
            mLeaving = now;
            mStage = DONE;
        }
        float gone = mLeaving == 0 ? 0 : Math.min(1, (now - mLeaving) / 450f);
        if (gone >= 1) {
            post(() -> { if (getParent() != null) ((ViewGroup) getParent()).removeView(this); });
            return;
        }
        setAlpha(1 - gone);
        canvas.drawColor(0xff000000 | mStyle[0]);

        boolean low = height < 420 * mDp;
        double s = mDp * (low ? .72 : Math.min(width, height) < 600 * mDp ? .95 : 1.25);
        double cx = width / 2.0, cy = height * (low ? .34 : .4);
        if (!mStill) cy -= 4 * s * clamp((t - COMPLETE) / .8) * Math.sin(2 * Math.PI * Math.max(0, t - COMPLETE) / 3.4);
        crystal(canvas, t, turning, cx, cy, s, Math.hypot(width, height) / 2);
        words(canvas, now, width, height, low, (float) (height * (low ? .34 : .4) + 118 * s));
        postInvalidateOnAnimation();
    }

    private void crystal(Canvas canvas, double t, double turning, double cx, double cy, double s, double reach) {
        turn(mOuter, .785 - .32 * turning, 54 * s, cx, cy, s);
        // One short burst when it is complete
        for (int i = 0; i < STREAKS && !mStill; i++) {
            double u = (t - COMPLETE - random(i + 43) * .08) / (.7 + random(i + 44) * .2);
            if (u <= 0 || u >= 1) continue;
            double head = easeOut(u / .7), tail = easeOut((u - .25) / .75), angle = i * Math.PI / 6 + (random(i + 40) - .5) * .4;
            mPath.rewind();
            for (int k = 0; k <= 12; k++) {
                double v = tail + (head - tail) * k / 12, r = (95 + (150 + random(i + 41) * 130) * v) * s, a = angle - .35 * v;
                float x = (float) (cx + Math.cos(a) * r), y = (float) (cy + Math.sin(a) * r);
                if (k == 0) mPath.moveTo(x, y);
                else mPath.lineTo(x, y);
            }
            line(canvas, mStyle[4], .8 * (u > .5 ? 1 - (u - .5) / .5 : 1), (2.5 + random(i + 42) * 1.5) * s * (1 - .4 * u));
        }
        edges(canvas, t, s, true);

        // The inner cube grows a step with every shard that reaches the middle
        double inner = 0;
        for (int i = 12; i < PIECES; i++) inner += spring(t - mArrive[i]) / 6;
        if (inner > .001) {
            double seen = Math.min(1, inner * 2.5), strength = Math.sqrt(LIGHT[0] * LIGHT[0] + LIGHT[1] * LIGHT[1] + LIGHT[2] * LIGHT[2]);
            turn(mInner, .785 + .75 * turning, 27 * s * inner, cx, cy, s);
            for (int[] f : FACES) {
                double nx = 0, ny = 0, nz = 0;
                mPath.rewind();
                for (int k = 0; k < 4; k++) {
                    double[] p = mInner[f[k]];
                    nx += p[0] - cx;
                    ny += p[1] - cy;
                    nz += p[2];
                    if (k == 0) mPath.moveTo((float) p[0], (float) p[1]);
                    else mPath.lineTo((float) p[0], (float) p[1]);
                }
                mPath.close();
                double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (length <= 0 || nz >= 0) continue;
                double light = .36 + .74 * Math.max(0, (nx * LIGHT[0] + ny * LIGHT[1] + nz * LIGHT[2]) / length / strength);
                int c = mStyle[5], r = (int) Math.min(255, (c >> 16) * light), g = (int) Math.min(255, (c >> 8 & 255) * light), b = (int) Math.min(255, (c & 255) * light);
                mPaint.setShader(null);
                mPaint.setStyle(Paint.Style.FILL);
                mPaint.setColor(color(r << 16 | g << 8 | b, .97 * seen));
                canvas.drawPath(mPath, mPaint);
                line(canvas, mStyle[2], .6 * seen, 1.5 * s);
            }
        }
        edges(canvas, t, s, false);

        for (int i = 0; i < PIECES && !mStill; i++) {
            double u = (t - (mArrive[i] - mDuration[i])) / mDuration[i];
            if (u <= 0 || u >= 1) continue;
            double tx = cx, ty = cy;
            if (i < 12) {
                double[] a = mOuter[EDGES[i][0]], b = mOuter[EDGES[i][1]];
                tx = (a[0] + b[0]) / 2;
                ty = (a[1] + b[1]) / 2;
            }
            double in = clamp(u / .15), shrink = 1 - clamp((u - .86) / .14), e = easeIn(u), r = mFar[i] * reach * (1 - e), angle = mAngle[i] + mSweep[i] * e;
            trail(i, u - .16, u - .08, tx, ty, reach);
            line(canvas, mStyle[3], .14 * in, 1.6 * s);
            trail(i, u - .08, u, tx, ty, reach);
            line(canvas, mStyle[3], .32 * in, 2.2 * s);
            float size = (float) mSize[i];
            canvas.save();
            canvas.translate((float) (tx + Math.cos(angle) * r), (float) (ty + Math.sin(angle) * r));
            canvas.rotate((float) Math.toDegrees(mSpin[i] + 7 * u));
            canvas.scale((float) (s * shrink), (float) (s * shrink));
            mPath.rewind();
            mPath.moveTo(0, -size);
            mPath.lineTo(size * .55f, 0);
            mPath.lineTo(0, size);
            mPath.lineTo(-size * .55f, 0);
            mPath.close();
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(color(0, in));
            mPaint.setShader(mShards[i]);
            canvas.drawPath(mPath, mPaint);
            mPaint.setShader(null);
            canvas.restore();
        }
    }

    /** Edges grow out of the spot where their shard landed; the ones at the back are dimmer. */
    private void edges(Canvas canvas, double t, double s, boolean back) {
        mPath.rewind();
        for (int i = 0; i < 12; i++) {
            double grown = easeOut((t - mArrive[i]) / .24);
            double[] a = mOuter[EDGES[i][0]], b = mOuter[EDGES[i][1]];
            if (grown <= 0 || (a[2] + b[2]) / 2 > 54 * s * .25 != back) continue;
            double mx = (a[0] + b[0]) / 2, my = (a[1] + b[1]) / 2;
            mPath.moveTo((float) (mx + (a[0] - mx) * grown), (float) (my + (a[1] - my) * grown));
            mPath.lineTo((float) (mx + (b[0] - mx) * grown), (float) (my + (b[1] - my) * grown));
        }
        line(canvas, mStyle[1], back ? .3 : 1, 3 * s);
    }

    private void words(Canvas canvas, long now, int width, int height, boolean low, float y) {
        float cx = width / 2f, bar = Math.min(320 * mDp, width - 64 * mDp);
        mText.setTextAlign(Paint.Align.CENTER);
        mText.setTypeface(Typeface.DEFAULT_BOLD);
        mText.setTextSize(22 * mDp);
        mText.setColor(0xffffffff);
        canvas.drawText(android.text.TextUtils.ellipsize(mName, mText, width - 48 * mDp, android.text.TextUtils.TruncateAt.END).toString(), cx, y, mText);
        mText.setTypeface(Typeface.DEFAULT);
        mText.setTextSize(14 * mDp);
        mText.setColor(0x99ffffff);
        if (!mVersion.equals(mName)) canvas.drawText(android.text.TextUtils.ellipsize(mVersion, mText, width - 48 * mDp, android.text.TextUtils.TruncateAt.END).toString(), cx, y + 21 * mDp, mText);

        // Moves on a little within a stage as well, so that it does not look stuck
        float goal = PROGRESS[mStage], next = mStage < DONE ? PROGRESS[mStage + 1] : 1;
        goal += (next - goal) * .6f * (1 - (float) Math.exp(-(now - mStart) / 40000.0));
        mShown += (Math.max(goal, mShown) - mShown) * .06f;
        float by = y + (low ? 38 : 48) * mDp, h = 6 * mDp;
        mPaint.setShader(null);
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(0x1affffff);
        canvas.drawRoundRect(cx - bar / 2, by, cx + bar / 2, by + h, h / 2, h / 2, mPaint);
        mPaint.setColor(0xfff2f2f5);
        canvas.drawRoundRect(cx - bar / 2, by, cx - bar / 2 + Math.max(h, bar * mShown), by + h, h / 2, h / 2, mPaint);

        mText.setTextSize(13 * mDp);
        mText.setColor(0xb3ffffff);
        mText.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(stageText(), cx - bar / 2, by + 25 * mDp, mText);
        mText.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText((now - mStart) / 1000 + " s", cx + bar / 2, by + 25 * mDp, mText);

        int tip = (int) ((now - mStart) / 9000 + mFirstTip) % mTips.length;
        mText.setTextAlign(Paint.Align.LEFT);
        mText.setColor(0x80ffffff);
        int wide = (int) Math.min(460 * mDp, width - 48 * mDp);
        if (tip != mTipShown || mTip == null || mTip.getWidth() != wide) {
            mTip = new StaticLayout(mTips[tip], new TextPaint(mText), Math.max(1, wide), Layout.Alignment.ALIGN_CENTER, 1.15f, 0, false);
            mTipShown = tip;
        }
        float ty = height - mTip.getHeight() - (low ? 14 : 34) * mDp;
        if (ty < by + 34 * mDp) return;
        canvas.save();
        canvas.translate(cx - wide / 2f, ty);
        mTip.draw(canvas);
        canvas.restore();
    }
}
