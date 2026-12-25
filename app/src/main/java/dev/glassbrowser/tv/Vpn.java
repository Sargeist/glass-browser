package dev.glassbrowser.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.net.URL;

/** The way out to Russia: a proxy used by this browser only, or a VPN app running on the TV. "country" is what sites really see. */
final class Vpn {
    static final String NORKA = "app.norka.io";
    private final Context c;
    private final SharedPreferences sp;
    private final Handler h = new Handler(Looper.getMainLooper());
    String country = "";      // "RU", "SK"…, "" while unknown
    boolean failed;
    private int run;
    Runnable changed;

    Vpn(Context c) { this.c = c; sp = c.getSharedPreferences("browser", 0); }

    String server() { return sp.getString("proxy", ""); }

    /** Accepts http://host:port and socks5://host:port. False when the address is not one of these. */
    boolean setServer(String s) {
        s = s.trim();
        if (!s.isEmpty() && parse(s) == null) return false;
        sp.edit().putString("proxy", s).apply();
        apply(null);
        return true;
    }

    private static URI parse(String s) {
        try {
            URI u = new URI(s);
            boolean ok = u.getHost() != null && u.getPort() > 0 && u.getUserInfo() == null && s.matches("(?i)(http|socks5?)://.*");
            return ok ? u : null;
        } catch (Exception e) { return null; }
    }

    /** Points the pages at the proxy (no direct fallback, so the real address never leaks), then runs "then". */
    void apply(Runnable then) {
        Runnable done = () -> { if (then != null) then.run(); check(); };
        URI u = parse(server());
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) { done.run(); return; }
        if (u == null) { ProxyController.getInstance().clearProxyOverride(h::post, done); return; }
        String rule = (u.getScheme().toLowerCase().startsWith("socks") ? "socks5://" : "http://") + u.getHost() + ":" + u.getPort();
        ProxyController.getInstance().setProxyOverride(new ProxyConfig.Builder().addProxyRule(rule).build(), h::post, done);
    }

    boolean system() {
        try {
            ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = m.getActiveNetwork();
            NetworkCapabilities k = n == null ? null : m.getNetworkCapabilities(n);
            return k != null && k.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        } catch (Exception e) { return false; }
    }

    /** Asks Cloudflare which country the connection comes out in. */
    void check() {
        int id = ++run;
        URI u = parse(server());
        new Thread(() -> {
            String r = "";
            try {
                URL url = new URL("https://www.cloudflare.com/cdn-cgi/trace");
                Proxy p = u == null ? Proxy.NO_PROXY : new Proxy(u.getScheme().toLowerCase().startsWith("socks") ? Proxy.Type.SOCKS : Proxy.Type.HTTP, new InetSocketAddress(u.getHost(), u.getPort()));
                HttpURLConnection k = (HttpURLConnection) url.openConnection(p);
                k.setConnectTimeout(8000); k.setReadTimeout(8000);
                try (BufferedReader b = new BufferedReader(new InputStreamReader(k.getInputStream()))) { String l; while ((l = b.readLine()) != null) if (l.startsWith("loc=")) r = l.substring(4); }
            } catch (Exception ignored) { }
            String f = r;
            h.post(() -> { if (id != run) return; country = f; failed = f.isEmpty(); if (changed != null) changed.run(); });
        }, "vpn-check").start();
    }
}
