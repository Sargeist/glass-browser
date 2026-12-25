package dev.glassbrowser.tv;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/** Which country sites see. */
final class Vpn {
    static final String NORKA = "app.norka.io";
    private final Context c;
    private final Handler h = new Handler(Looper.getMainLooper());
    String country = "";      // "RU", "SK"…, "" while unknown
    boolean failed;
    private int run;
    Runnable changed;

    Vpn(Context c) { this.c = c; }

    /** Another app's VPN covers the TV. */
    boolean other() {
        if ("on".equals(Tunnel.state)) return false;
        try {
            ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities k = m.getNetworkCapabilities(m.getActiveNetwork());
            return k != null && k.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        } catch (Exception e) { return false; }
    }

    void check() {
        int id = ++run;
        new Thread(() -> {
            String r = "";
            for (int i = 0; i < 2 && r.isEmpty(); i++) try {
                HttpURLConnection k = (HttpURLConnection) new URL("https://www.cloudflare.com/cdn-cgi/trace").openConnection();
                k.setConnectTimeout(8000); k.setReadTimeout(8000); k.setRequestProperty("Connection", "close");
                try (BufferedReader b = new BufferedReader(new InputStreamReader(k.getInputStream()))) { String l; while ((l = b.readLine()) != null) if (l.startsWith("loc=")) r = l.substring(4); }
            } catch (Exception ignored) { }
            String f = r;
            h.post(() -> { if (id != run) return; country = f; failed = f.isEmpty(); if (changed != null) changed.run(); });
        }, "vpn-check").start();
    }
}
