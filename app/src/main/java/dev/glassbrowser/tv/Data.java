package dev.glassbrowser.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Bookmarks, history, switches and the small pictures that go with them. */
final class Data {
    static final class Page { String t, u; long at; }
    private final SharedPreferences sp;
    private final File dir;

    Data(Context c) { sp = c.getSharedPreferences("browser", 0); dir = new File(c.getFilesDir(), "pics"); dir.mkdirs(); }

    boolean on(String k, boolean def) { return sp.getBoolean(k, def); }
    void set(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }
    int num(String k, int def) { return sp.getInt(k, def); }
    void num(String k, int v, boolean save) { if (save) sp.edit().putInt(k, v).apply(); }

    List<Page> list(String key) {
        List<Page> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Page p = new Page(); p.t = o.optString("t"); p.u = o.optString("u"); p.at = o.optLong("at"); r.add(p); }
        } catch (Exception ignored) { }
        return r;
    }

    private void save(String key, List<Page> l) {
        JSONArray a = new JSONArray();
        try { for (Page p : l) a.put(new JSONObject().put("t", p.t).put("u", p.u).put("at", p.at)); } catch (Exception ignored) { }
        sp.edit().putString(key, a.toString()).apply();
    }

    /** Newest first, one entry per address. */
    void add(String key, String title, String url, int max) {
        List<Page> l = list(key);
        l.removeIf(p -> p.u.equals(url));
        Page p = new Page();
        p.t = title == null || title.isEmpty() ? host(url) : title; p.u = url; p.at = System.currentTimeMillis();
        l.add(0, p);
        while (l.size() > max) shot(l.remove(l.size() - 1).u).delete();
        save(key, l);
    }

    void remove(String key, String url) { List<Page> l = list(key); l.removeIf(p -> p.u.equals(url)); save(key, l); }
    boolean has(String key, String url) { for (Page p : list(key)) if (p.u.equals(url)) return true; return false; }
    void clearHistory() { sp.edit().remove("hist").apply(); File[] f = dir.listFiles((d, n) -> n.startsWith("s_")); if (f != null) for (File x : f) x.delete(); }

    File shot(String url) { return new File(dir, "s_" + Integer.toHexString(url.hashCode()) + ".jpg"); }
    File icon(String url) { return new File(dir, "i_" + Integer.toHexString(host(url).hashCode()) + ".png"); }
    void put(File f, Bitmap b, boolean png) { try (FileOutputStream o = new FileOutputStream(f)) { b.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 82, o); } catch (Exception ignored) { } }
    static Bitmap get(File f) { return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null; }

    static String host(String u) { try { String h = android.net.Uri.parse(u).getHost(); return h == null ? "" : h.replaceFirst("^www\\.", ""); } catch (Exception e) { return ""; } }
}
