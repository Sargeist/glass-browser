package dev.glassbrowser.tv;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** Opens the START app with the Russian VPN already up. The launcher starts this instead of START itself. */
public class StartVpn extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView t;
    private long from;
    private boolean asked;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        t = new TextView(this); t.setBackgroundColor(0xFF15060A); t.setTextColor(0xFFF3E6BD); t.setGravity(Gravity.CENTER); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDisplayMetrics().widthPixels / 60f);
        t.setText("Подключаю VPN для START…");
        setContentView(t);
        if (!new Data(this).on("start", true)) { go(); return; }
        Intent i = VpnService.prepare(this);
        if (i != null) { try { asked = true; startActivityForResult(i, 1); } catch (Exception e) { go(); } } else on();
    }
    @Override protected void onActivityResult(int q, int r, Intent i) { if (r == RESULT_OK) on(); else go(); }
    private void on() {
        Tunnel.web = false; Tunnel.film = true;
        if ("on".equals(Tunnel.state)) Tunnel.shape(this); else if (!"wait".equals(Tunnel.state)) Tunnel.start(this);
        from = SystemClock.uptimeMillis(); h.postDelayed(tick, 500);
    }
    private final Runnable tick = this::tick;
    private void tick() {
        if ("on".equals(Tunnel.state)) { go(); return; }
        if (SystemClock.uptimeMillis() - from > 40000) { t.setText("Российский сервер не ответил. Открываю START без VPN…"); h.postDelayed(this::go, 2500); return; }
        h.postDelayed(tick, 300);
    }
    private void go() {
        Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(Tunnel.START);
        if (i == null) i = getPackageManager().getLaunchIntentForPackage(Tunnel.START);
        if (i == null) { t.setText("Приложение START не установлено"); return; }
        String u = getIntent().getStringExtra("next");   // a film from the launcher's "continue watching" row
        if (u != null) try { Intent n = Intent.parseUri(u, Intent.URI_INTENT_SCHEME); n.setComponent(null); n.setSelector(null); n.setPackage(Tunnel.START); n.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(n); finish(); return; } catch (Exception ignored) { }
        startActivity(i); finish(); overridePendingTransition(0, 0);
    }
    @Override protected void onStop() { super.onStop(); h.removeCallbacksAndMessages(null); if (!isFinishing() && !asked) finish(); }
}
