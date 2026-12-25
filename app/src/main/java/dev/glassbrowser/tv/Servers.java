package dev.glassbrowser.tv;

import android.content.Context;
import android.net.Network;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The free Russian servers listed at vpnobratno.info. The list and the profiles are kept, so the VPN also starts while the site is down. */
final class Servers {
    static final String SITE = "https://vpnobratno.info/", LIST = SITE + "russia_server_list.html";
    static final class S { String name, city, region = "", url, info = ""; boolean europe; }

    private final File dir;
    Servers(Context c) { dir = new File(c.getFilesDir(), "vpn"); dir.mkdirs(); }

    /** Servers in Europe first, otherwise in the site's own order (best first). */
    List<S> list(Network n, boolean refresh) {
        File f = new File(dir, "list.html");
        if (refresh || !f.exists() || System.currentTimeMillis() - f.lastModified() > 20 * 60000) {
            try { String s = get(n, LIST); if (!parse(s).isEmpty()) write(f, s); } catch (Exception e) { android.util.Log.w("GlassVpn", "list: " + e); }
        }
        try { return parse(read(f)); } catch (Exception e) { return new ArrayList<>(); }
    }

    static List<S> parse(String h) {
        List<S> a = new ArrayList<>(), b = new ArrayList<>();
        for (String x : h.split("<div class=\"server\">")) {
            S s = new S();
            for (String k : new String[]{"_ip_udp", "_ddns_udp", "_ip_tcp", "_ddns_tcp"}) if (s.url == null) s.url = find(x, "href=\"(" + Pattern.quote(SITE) + "servers/[\\w./-]+" + k + "\\.ovpn)\"");
            s.city = find(x, "<strong>([^<]+)</strong>"); s.name = find(x, "([\\w-]+\\.opengw\\.net)");
            if (s.url == null || s.city == null || s.name == null) continue;
            String r = find(x, "Регион: ([^<]+)<"), v = find(x, "Скорость ([^<]+)<");
            if (r != null) s.region = r.trim();
            if (v != null) s.info = v.trim();
            s.city = s.city.trim(); s.europe = x.contains("region: Europe");
            (s.europe ? a : b).add(s);
        }
        a.addAll(b);
        return a;
    }
    private static String find(String s, String re) { Matcher m = Pattern.compile(re).matcher(s); return m.find() ? m.group(1) : null; }

    String profile(Network n, S s) throws Exception {
        File f = new File(dir, s.name + ".ovpn");
        try { String t = get(n, s.url); Ovpn.Profile.parse(t); write(f, t); return t; }
        catch (Exception e) { if (f.exists()) return read(f); throw e; }
    }

    private static String get(Network n, String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) (n == null ? new URL(u).openConnection() : n.openConnection(new URL(u)));
        c.setConnectTimeout(8000); c.setReadTimeout(8000); c.setRequestProperty("User-Agent", "GlassBrowser");
        try (InputStream in = c.getInputStream()) {
            if (c.getResponseCode() != 200) throw new Exception("http " + c.getResponseCode());
            ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int r;
            while ((r = in.read(b)) > 0) { o.write(b, 0, r); if (o.size() > 2000000) throw new Exception("too big"); }
            return o.toString("UTF-8");
        } finally { c.disconnect(); }
    }
    private static String read(File f) throws Exception { return new String(Files.readAllBytes(f.toPath()), "UTF-8"); }
    private static void write(File f, String s) throws Exception { try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes("UTF-8")); } }
}
