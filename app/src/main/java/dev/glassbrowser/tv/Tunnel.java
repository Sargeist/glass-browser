package dev.glassbrowser.tv;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The built-in VPN. Only this browser and the START app go through it. While it reconnects the old interface stays, so pages wait instead of going out directly. */
public class Tunnel extends VpnService {
    /** off, wait, on, err */
    static volatile String state = "off";
    static volatile Servers.S now;
    static volatile String pick;          // the server the user chose, null = the quickest
    static Runnable changed;
    static final String START = "ru.start.androidmobile";
    static volatile boolean web, film;   // who needs the tunnel now: the browser, the START app
    private static final Handler H = new Handler(Looper.getMainLooper());

    static void start(Context c) { state = "wait"; c.startService(new Intent(c, Tunnel.class).putExtra("web", web).putExtra("film", film)); }
    static void stop(Context c) { c.startService(new Intent(c, Tunnel.class).setAction("stop")); }
    /** Applies web/film to a running tunnel without connecting again. */
    static void shape(Context c) { if ("on".equals(state)) c.startService(new Intent(c, Tunnel.class).setAction("shape")); }
    private static void set(String s) { state = s; H.post(() -> { if (changed != null) changed.run(); }); }

    private volatile int run;
    private volatile Ovpn live;
    private volatile ParcelFileDescriptor tun;
    private volatile FileOutputStream out;
    private volatile String ip;
    private volatile List<String> dns;

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (i != null && "shape".equals(i.getAction())) { new Thread(() -> { try { if (live != null && "on".equals(state)) open(run, live, ip, dns); } catch (Exception e) { Log.w("GlassVpn", "shape: " + e); } }).start(); return START_NOT_STICKY; }
        run++;
        Ovpn o = live; live = null;
        if (o != null) new Thread(o::close).start();
        if (i == null || "stop".equals(i.getAction())) { down(); now = null; set("off"); stopSelf(); return START_NOT_STICKY; }
        if (i.hasExtra("film") && (f & START_FLAG_REDELIVERY) != 0) { web = false; film = i.getBooleanExtra("film", false); if (!film) { set("off"); stopSelf(); return START_NOT_STICKY; } }   // the system killed us while a film was on
        int me = run;
        set("wait");
        new Thread(() -> loop(me), "vpn").start();
        return film ? START_REDELIVER_INTENT : START_NOT_STICKY;
    }
    @Override public void onRevoke() { run++; Ovpn o = live; if (o != null) new Thread(o::close).start(); down(); now = null; set("off"); stopSelf(); }
    @Override public void onDestroy() { run++; Ovpn o = live; if (o != null) new Thread(o::close).start(); down(); super.onDestroy(); }

    private synchronized void down() { try { if (tun != null) tun.close(); } catch (Exception ignored) { } tun = null; out = null; }

    /** The real network under the VPN. */
    static Network under(Context c) {
        ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network n : m.getAllNetworks()) { NetworkCapabilities k = m.getNetworkCapabilities(n); if (k != null && k.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) && k.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return n; }
        return null;
    }

    private void loop(int me) {
        Servers sv = new Servers(this);
        for (int round = 0; me == run; round++) {
            List<Servers.S> l = sv.list(under(this), round > 0);
            if (pick != null) for (int i = 0; i < l.size(); i++) if (l.get(i).name.equals(pick)) { l.add(0, l.remove(i)); break; }
            boolean was = false;
            // The chosen server gets a try of its own, the others are raced three at a time: the first to answer wins.
            for (int i = 0; i < l.size() && me == run && !was; ) {
                int n = pick != null && i == 0 ? 1 : Math.min(3, l.size() - i);
                was = race(me, sv, l.subList(i, i + n));
                i += n;
            }
            if (me != run) return;
            if (was) { round = -1; set("wait"); continue; }
            set("err");
            try { Thread.sleep(Math.min(60, 10 * (round + 1)) * 1000L); } catch (InterruptedException e) { return; }
            if (me == run) set("wait");
        }
    }

    /** True when one of them connected (and has since been lost). */
    private boolean race(int me, Servers sv, List<Servers.S> l) {
        Object lock = new Object();
        Ovpn[] won = new Ovpn[1];
        List<Ovpn> all = new ArrayList<>();
        CountDownLatch end = new CountDownLatch(l.size());
        for (Servers.S s : l) new Thread(() -> {
            try {
                Ovpn.Profile p = Ovpn.Profile.parse(sv.profile(under(this), s));
                Ovpn[] self = new Ovpn[1];
                self[0] = new Ovpn(p, new Ovpn.Host() {
                    @Override public InetAddress resolve(String h) throws Exception { Network n = under(Tunnel.this); return n == null ? InetAddress.getByName(h) : n.getByName(h); }
                    @Override public void protect(Object k) throws Exception { if (!(k instanceof Socket ? Tunnel.this.protect((Socket) k) : Tunnel.this.protect((DatagramSocket) k))) throw new Exception("protect"); }
                    @Override public void up(String ip, List<String> dns) throws Exception {
                        synchronized (lock) { if (won[0] != null || me != run) throw new Exception("late"); won[0] = self[0]; for (Ovpn o : all) if (o != self[0]) o.close(); }
                        open(me, self[0], ip, dns);
                        now = s; live = self[0];
                        Log.i("GlassVpn", "connected: " + s.name);
                        set("on");
                    }
                    @Override public void packet(byte[] b, int off, int n) throws Exception { FileOutputStream to = out; if (to != null) try { to.write(b, off, n); } catch (java.io.IOException e) { if (to == out) throw e; } }
                });
                synchronized (lock) { if (won[0] != null || me != run) return; all.add(self[0]); }
                self[0].run();
            } catch (Exception e) { Log.i("GlassVpn", s.name + ": " + e); }
            finally { end.countDown(); }
        }, "vpn-" + s.name).start();
        try { while (!end.await(1, TimeUnit.SECONDS)) if (me != run) { synchronized (lock) { for (Ovpn o : all) o.close(); } return false; } } catch (InterruptedException e) { return false; }
        return won[0] != null;
    }

    private Set<String> routes(List<String> dns) {
        Set<String> a = new LinkedHashSet<>(); a.add("185.243.86.0/24");
        Network n = under(this);
        for (String h : new String[]{"api.start.ru", "start.ru", "www.start.ru"}) try { for (InetAddress x : n == null ? InetAddress.getAllByName(h) : n.getAllByName(h)) if (x.getAddress().length == 4) { String p = x.getHostAddress(); a.add(p.substring(0, p.lastIndexOf('.')) + ".0/24"); } } catch (Exception ignored) { }
        for (String d : dns) if (d.indexOf(':') < 0) a.add(d + "/32");
        if (dns.isEmpty()) a.add("8.8.8.8/32");
        return a;
    }
    private synchronized FileOutputStream open(int me, Ovpn o, String ip, List<String> dns) throws Exception {
        if (me != run) throw new Exception("stopped");
        this.ip = ip; this.dns = dns;
        Builder b = new Builder().setSession("Glass Browser").setMtu(1400).addAddress(ip, 32).allowBypass().setBlocking(true);
        if (web || !film) b.addAllowedApplication(getPackageName());
        if (film) { try { b.addAllowedApplication(START); } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { } }
        // For START only its catalogue needs a Russian address. The video itself goes straight, at full speed.
        if (web || !film) b.addRoute("0.0.0.0", 0);
        else for (String x : routes(dns)) b.addRoute(x.substring(0, x.indexOf('/')), Integer.parseInt(x.substring(x.indexOf('/') + 1)));
        for (String d : dns) b.addDnsServer(d);
        if (dns.isEmpty()) b.addDnsServer("8.8.8.8");
        if (Build.VERSION.SDK_INT >= 29) b.setMetered(false);
        ParcelFileDescriptor f = b.establish(), old = tun;
        if (f == null) throw new Exception("not allowed");
        tun = f; out = new FileOutputStream(f.getFileDescriptor());
        if (old != null) old.close();
        new Thread(() -> {
            byte[] x = new byte[2000];
            try (FileInputStream in = new FileInputStream(f.getFileDescriptor())) { int n; while (tun == f && (n = in.read(x)) >= 0) if (n > 0 && x[0] >> 4 == 4) { try { o.send(x, 0, n); } catch (java.io.IOException ignored) { } } }
            catch (Exception ignored) { }
        }, "vpn-out").start();
        return out;
    }
}
