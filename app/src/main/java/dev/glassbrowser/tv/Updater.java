package dev.glassbrowser.tv;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Checks version.json in the GitHub repo for a newer APK and installs it through the system installer (the user confirms). */
final class Updater {
    static final String REPO = "Sargeist/glass-browser";
    interface Cb { void on(String state, String ver, int pct); }

    final Context ctx;
    final Handler h = new Handler(Looper.getMainLooper());
    String ver, url;           // newest release found
    long instAt;
    String state = "idle";     // idle, checking, none, avail, dl, inst, err
    int pct;
    long lastCheck;
    Cb cb;

    Updater(Context c) { ctx = c.getApplicationContext(); }

    private void post(String s) { state = s; h.post(() -> { if (cb != null) cb.on(state, ver, pct); }); }

    static int cmp(String a, String b) {
        String[] x = a.replaceAll("[^0-9.]", "").split("\\."), y = b.replaceAll("[^0-9.]", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length && !x[i].isEmpty() ? Integer.parseInt(x[i]) : 0, q = i < y.length && !y[i].isEmpty() ? Integer.parseInt(y[i]) : 0;
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }

    static final String RAW = "https://raw.githubusercontent.com/" + REPO + "/main/";
    static final String API = "https://api.github.com/repos/" + REPO + "/contents/";

    /** The API serves the file right after a push; raw.githubusercontent.com keeps an old copy for up to 5 minutes. */
    private static HttpURLConnection fresh(String rawUrl) throws Exception {
        if (rawUrl.startsWith(RAW)) {
            try {
                HttpURLConnection c = open(API + rawUrl.substring(RAW.length()) + "?ref=main");
                c.setRequestProperty("Accept", "application/vnd.github.raw");
                if (c.getResponseCode() == 200) return c;
                c.disconnect();
            } catch (Exception e) { android.util.Log.w("GlassBrowserUpd", "api failed, using raw", e); }
        }
        return open(rawUrl);
    }

    private static HttpURLConnection open(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "GlassLauncher");
        c.setRequestProperty("Accept", "application/vnd.github+json");
        return c;
    }

    /** quiet: background check (no "checking"/"none"/"err" states shown). */
    void check(boolean quiet) { check(quiet, true); }

    void check(boolean quiet, boolean retry) {
        // "inst" can get stuck when the user cancels the system installer screen: after 2 min allow new checks again.
        boolean busy = "checking".equals(state) || "dl".equals(state) || ("inst".equals(state) && System.currentTimeMillis() - instAt < 120000);
        if (busy) return;
        if ("inst".equals(state)) state = "avail";
        lastCheck = System.currentTimeMillis();
        if (!quiet) post("checking");
        new Thread(() -> {
            try {
                HttpURLConnection c = fresh(RAW + "version.json");
                if (c.getResponseCode() != 200) throw new Exception("http " + c.getResponseCode());
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                try (InputStream in = c.getInputStream()) { byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) bo.write(b, 0, n); }
                JSONObject j = new JSONObject(bo.toString("UTF-8"));
                String tag = j.optString("version", "");
                String apk = j.optString("apk", null);
                if (apk != null && cmp(tag, BuildConfig.VERSION_NAME) > 0) { ver = tag.replaceFirst("^[vV]", ""); url = apk; post("avail"); }
                else if (!quiet) post("none");
                else if (!"avail".equals(state)) state = "idle";
            } catch (Exception e) {
                android.util.Log.w("GlassBrowserUpd", "check failed", e);
                if (!quiet && retry) { h.postDelayed(() -> { state = "idle"; check(false, false); }, 3000); return; }
                if (!quiet) post("err"); else if (!"avail".equals(state)) state = "idle";
            }
        }, "upd-check").start();
    }

    void install() {
        if (url == null || "dl".equals(state) || ("inst".equals(state) && System.currentTimeMillis() - instAt < 120000)) return;
        pct = 0;
        post("dl");
        new Thread(() -> {
            PackageInstaller.Session s = null;
            try {
                HttpURLConnection c = fresh(url);
                if (c.getResponseCode() != 200) throw new Exception("http " + c.getResponseCode());
                long total = c.getContentLengthLong();
                PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                sp.setAppPackageName(ctx.getPackageName());
                if (android.os.Build.VERSION.SDK_INT >= 31) sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                int sid = pi.createSession(sp);
                s = pi.openSession(sid);
                try (InputStream in = c.getInputStream(); OutputStream out = s.openWrite("base.apk", 0, total > 0 ? total : -1)) {
                    byte[] b = new byte[65536]; int n; long got = 0; int last = -1;
                    while ((n = in.read(b)) > 0) {
                        out.write(b, 0, n); got += n;
                        if (total > 0) { int p = (int) (got * 100 / total); if (p != last && p % 5 == 0) { last = p; pct = p; post("dl"); } }
                    }
                    s.fsync(out);
                }
                Intent i = new Intent(ctx, Done.class);
                PendingIntent pe = PendingIntent.getBroadcast(ctx, sid, i, PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
                s.commit(pe.getIntentSender());
                s.close();
                instAt = System.currentTimeMillis();
                post("inst");
            } catch (Exception e) {
                android.util.Log.w("GlassBrowserUpd", "install failed", e);
                if (s != null) try { s.abandon(); } catch (Exception ignored) { }
                post("err");
            }
        }, "upd-dl").start();
    }

    /** The system installer reports back here; when it needs the user's OK, show its screen. */
    public static class Done extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) { confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); try { c.startActivity(confirm); } catch (Exception ignored) { } }
            } else if (st != PackageInstaller.STATUS_SUCCESS) {
                android.util.Log.w("GlassBrowserUpd", "installer status " + st + ": " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
                android.widget.Toast.makeText(c, "Обновление не установлено", android.widget.Toast.LENGTH_LONG).show();
            }
        }
    }
}
