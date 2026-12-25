package dev.glassbrowser.tv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayInputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    static final int DIM = 0xFF9FB0C8, BLUE = 0xFF5AB4FF, VOICE = 7, ALLOW = 8;
    final Handler h = new Handler(Looper.getMainLooper());
    float k;
    Data d; Vpn vpn; Updater upd;
    Typeface reg, semi;
    FrameLayout root, home, webBox, sheet, body;
    LinearLayout tabs, side;
    EditText search;
    TextView clock, date, chip;
    WebView web;
    Cursor cur;
    View bar, full;
    WebChromeClient.CustomViewCallback fullCb;
    String tab = "home", cat = "all";
    boolean priv, okLong, okDown;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        k = getResources().getDisplayMetrics().widthPixels / 1920f;
        d = new Data(this); vpn = new Vpn(this); upd = new Updater(this);
        reg = Typeface.createFromAsset(getAssets(), font("400", "500")); semi = Typeface.createFromAsset(getAssets(), font("600", "700"));
        root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF0F2A48, 0xFF0A1424, 0xFF1C1430});
        root.setBackground(bg);
        home = new FrameLayout(this);
        webBox = new FrameLayout(this); webBox.setBackgroundColor(Color.BLACK); webBox.setVisibility(View.GONE);
        sheet = new FrameLayout(this); sheet.setVisibility(View.GONE);
        root.addView(home); root.addView(webBox); root.addView(sheet);
        setContentView(root);
        buildHome();
        vpn.changed = this::showVpn;
        upd.cb = (s, v, p) -> onUpdate(s, v, p);
        String u = getIntent().getDataString();
        Tunnel.changed = this::onTunnel;
        if (d.on("vpn", true) && !vpn.other()) vpnOn(); else vpn.check();
        if (u != null) open(u);
        h.postDelayed(() -> upd.check(true), 6000);
        h.post(tick);
    }

    private String font(String... w) {
        try { String[] l = getAssets().list("fonts"); for (String x : w) for (String f : l) if (f.startsWith("inter") && f.contains(x)) return "fonts/" + f; return "fonts/" + l[0]; } catch (Exception e) { throw new RuntimeException(e); }
    }

    final Runnable tick = new Runnable() { @Override public void run() {
        Date n = new Date(); Locale ru = new Locale("ru");
        clock.setText(new SimpleDateFormat("HH:mm", ru).format(n)); date.setText(new SimpleDateFormat("EEEE, d MMMM", ru).format(n));
        h.postDelayed(this, 10000);
    } };

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (i.getDataString() != null) open(i.getDataString()); }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); if (!"wait".equals(Tunnel.state)) vpn.check(); }
    @Override protected void onPause() { super.onPause(); if (cur != null) cur.stop(); if (web != null) web.onPause(); }
    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); upd.cb = null; vpn.changed = null; Tunnel.changed = null; if (isFinishing()) Tunnel.stop(this); if (web != null) web.destroy(); super.onDestroy(); }

    // ---------------------------------------------------------------- small helpers
    int px(float v) { return Math.round(v * k); }
    GradientDrawable shape(int col, float r, int line, float lw) { GradientDrawable g = new GradientDrawable(); g.setColor(col); g.setCornerRadius(px(r)); if (lw > 0) g.setStroke(px(lw), line); return g; }
    Drawable focus(int col, float r) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, shape(mix(col), r, BLUE, 4));
        s.addState(new int[]{}, shape(col, r, 0x22FFFFFF, 1.5f));
        return s;
    }
    static int mix(int c) { int a = Math.max(Color.alpha(c), 0x50); return Color.argb(Math.min(255, a + 30), Math.min(255, Color.red(c) + 26), Math.min(255, Color.green(c) + 32), Math.min(255, Color.blue(c) + 44)); }
    TextView text(String t, float s, int col, boolean bold) { TextView v = new TextView(this); v.setText(t); v.setTextSize(0, s * k); v.setTextColor(col); v.setTypeface(bold ? semi : reg); v.setIncludeFontPadding(false); v.setSingleLine(); v.setEllipsize(TextUtils.TruncateAt.END); return v; }
    ImageView icon(String n, float s) { ImageView v = new ImageView(this); v.setImageResource(getResources().getIdentifier("ic_" + n, "drawable", getPackageName())); v.setLayoutParams(new LinearLayout.LayoutParams(px(s), px(s))); return v; }
    LinearLayout box(boolean vertical) { LinearLayout l = new LinearLayout(this); l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); l.setClipChildren(false); l.setClipToPadding(false); return l; }
    LinearLayout.LayoutParams lp(float w, float hh, float l, float t, float r, float b) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w < 0 ? (int) w : px(w), hh < 0 ? (int) hh : px(hh)); p.setMargins(px(l), px(t), px(r), px(b)); return p; }
    FrameLayout.LayoutParams fp(float w, float hh, int g, float l, float t, float r, float b) { FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w < 0 ? (int) w : px(w), hh < 0 ? (int) hh : px(hh), g); p.setMargins(px(l), px(t), px(r), px(b)); return p; }
    <T extends View> T act(T v, float zoom, Runnable r) {
        v.setFocusable(true); v.setOnClickListener(x -> r.run());
        if (zoom > 1) v.setOnFocusChangeListener((x, f) -> { x.animate().scaleX(f ? zoom : 1).scaleY(f ? zoom : 1).setDuration(130).start(); x.setTranslationZ(f ? 10 : 0); });
        return v;
    }
    void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

    // ---------------------------------------------------------------- home
    void buildHome() {
        LinearLayout top = box(false); top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(px(48), 0, px(48), 0); top.setBackgroundColor(0x14FFFFFF);
        ImageView g = icon("globe", 50); g.setColorFilter(BLUE); top.addView(g);
        top.addView(text("Glass Browser", 28, Color.WHITE, true), lp(-2, -2, 16, 0, 34, 0));
        tabs = box(false); top.addView(tabs, lp(-2, 76, 0, 0, 0, 0));
        View gap = new View(this); LinearLayout.LayoutParams gl = lp(0, 1, 0, 0, 0, 0); gl.weight = 1; top.addView(gap, gl);
        search = field("Поиск или адрес сайта"); top.addView(search, lp(350, 64, 10, 0, 10, 0));
        search.setOnEditorActionListener((v, a, e) -> { if (a == EditorInfo.IME_ACTION_GO || e != null && e.getAction() == KeyEvent.ACTION_DOWN) { String q = v.getText().toString(); keyboard(v, false); if (!q.trim().isEmpty()) { v.setText(""); open(q); } } return true; });
        top.addView(round("mic", this::voice));
        chip = text("VPN…", 22, Color.WHITE, true); chip.setGravity(Gravity.CENTER); chip.setPadding(px(22), 0, px(22), 0);
        top.addView(act(chip, 1, this::vpnSheet), lp(-2, 60, 12, 0, 12, 0));
        LinearLayout c = box(true); c.setGravity(Gravity.END); clock = text("", 28, Color.WHITE, true); date = text("", 17, DIM, false); c.addView(clock); c.addView(date, lp(-2, -2, 0, 5, 0, 0)); top.addView(c, lp(-2, -2, 0, 0, 12, 0));
        top.addView(round("gear", this::settings));
        body = new FrameLayout(this); side = box(true);
        home.addView(body, fp(-1, -1, 0, 170, 112, 0, 0));
        home.addView(side, fp(150, -1, 0, 10, 150, 0, 0));
        home.addView(top, fp(-1, 112, Gravity.TOP, 0, 0, 0, 0));
        showTab("home", false); showVpn();
        body.post(() -> body.requestFocus());
    }

    EditText field(String hint) {
        EditText e = new EditText(this); e.setHint(hint); e.setHintTextColor(DIM); e.setTextColor(Color.WHITE); e.setTextSize(0, 23 * k); e.setTypeface(reg); e.setSingleLine(); e.setBackground(focus(0x30FFFFFF, 32)); e.setPadding(px(28), 0, px(28), 0);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI); e.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI); e.setShowSoftInputOnFocus(false);
        e.setOnClickListener(v -> keyboard(e, true));
        return e;
    }
    void keyboard(View v, boolean on) { InputMethodManager m = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); if (on) { v.requestFocus(); m.showSoftInput(v, InputMethodManager.SHOW_FORCED); } else m.hideSoftInputFromWindow(v.getWindowToken(), 0); }
    View round(String ic, Runnable r) { FrameLayout f = new FrameLayout(this); f.addView(icon(ic, 34), fp(34, 34, Gravity.CENTER, 0, 0, 0, 0)); f.setBackground(focus(0x18FFFFFF, 30)); f.setLayoutParams(lp(60, 60, 0, 0, 0, 0)); return act(f, 1.08f, r); }

    void showTab(String t, boolean keep) {
        tab = t; tabs.removeAllViews();
        for (String[] x : new String[][]{{"home", "Главная"}, {"marks", "Закладки"}, {"hist", "История"}, {"priv", "Приватно"}}) {
            TextView v = text(x[1], 24, x[0].equals(tab) ? Color.WHITE : DIM, x[0].equals(tab)); v.setGravity(Gravity.CENTER); v.setPadding(px(18), 0, px(18), 0); v.setBackground(focus(x[0].equals(tab) ? 0x24FFFFFF : 0, 22));
            tabs.addView(act(v, 1, () -> { if ("priv".equals(x[0])) setPrivate(!priv); showTab(x[0], true); }), lp(-2, 60, 2, 8, 2, 8));
            if (keep && x[0].equals(tab)) v.requestFocus();
        }
        side.removeAllViews(); side.setVisibility("home".equals(t) ? View.VISIBLE : View.GONE);
        for (String[] x : Sites.CATS) {
            boolean on = x[0].equals(cat); LinearLayout l = box(true); l.setGravity(Gravity.CENTER); ImageView i = icon(x[2], 38); i.setColorFilter(on ? BLUE : DIM); l.addView(i); l.addView(text(x[1], 19, on ? Color.WHITE : DIM, on), lp(-2, -2, 0, 9, 0, 0)); l.setBackground(focus(on ? 0x28FFFFFF : 0, 20));
            side.addView(act(l, 1, () -> { cat = x[0]; showTab("home", false); for (int n = 0; n < Sites.CATS.length; n++) if (Sites.CATS[n][0].equals(cat)) side.getChildAt(n).requestFocus(); }), lp(140, 112, 0, 0, 0, 10));
        }
        fillBody();
    }

    void fillBody() {
        body.removeAllViews();
        ScrollView sc = new ScrollView(this); sc.setVerticalScrollBarEnabled(false); sc.setClipToPadding(false); sc.setClipChildren(false); sc.setPadding(px(30), px(30), px(48), px(40)); sc.setFocusable(false);
        LinearLayout l = box(true); sc.addView(l); body.addView(sc);
        if ("home".equals(tab)) {
            l.addView(text("Быстрый доступ", 26, Color.WHITE, true), lp(-2, -2, 0, 0, 0, 20));
            LinearLayout row = null; int n = 0;
            for (String[] s : Sites.ALL) {
                if (!"all".equals(cat) && !(" " + s[3] + " ").contains(" " + cat + " ")) continue;
                if (n++ % 6 == 0) { row = box(false); l.addView(row, lp(-1, -2, 0, 0, 0, 22)); }
                row.addView(tile(s[0], s[1], Color.parseColor(s[2])), lp(258, 176, 0, 0, 22, 0));
            }
            List<Data.Page> r = d.list("hist");
            if (!r.isEmpty()) {
                l.addView(text("Продолжить", 26, Color.WHITE, true), lp(-2, -2, 0, 16, 0, 20));
                HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false); hs.setClipChildren(false); hs.setClipToPadding(false); hs.setFocusable(false);
                LinearLayout hl = box(false); hs.addView(hl); l.addView(hs, lp(-1, -2, 0, 0, 0, 30));
                for (Data.Page p : r.subList(0, Math.min(12, r.size()))) hl.addView(card(p), lp(400, 300, 0, 8, 22, 8));
            }
        } else if ("priv".equals(tab)) {
            l.addView(text(priv ? "Приватный режим включён" : "Приватный режим выключен", 34, Color.WHITE, true), lp(-2, -2, 0, 20, 0, 18));
            TextView t = text("История не сохраняется, а входы и cookie этого режима стираются, когда он выключается. Нажми «Приватно» ещё раз, чтобы переключить.", 24, DIM, false); t.setSingleLine(false); t.setLineSpacing(0, 1.3f); l.addView(t, lp(1200, -2, 0, 0, 0, 0));
        } else {
            String key = "marks".equals(tab) ? "marks" : "hist"; List<Data.Page> r = d.list(key);
            if (r.isEmpty()) l.addView(text("marks".equals(key) ? "Закладок пока нет. На странице удержи OK и выбери звёздочку." : "История пуста.", 26, DIM, false));
            else if ("hist".equals(key)) l.addView(row("Очистить историю", "", () -> { d.clearHistory(); showTab("hist", true); }), lp(1500, 74, 0, 0, 0, 12));
            for (Data.Page p : r) {
                View v = row(p.t, Data.host(p.u), () -> open(p.u));
                v.setOnLongClickListener(x -> { d.remove(key, p.u); showTab(tab, true); toast("Удалено"); return true; });
                l.addView(v, lp(1500, 74, 0, 0, 0, 12));
            }
        }
    }

    View tile(String name, String url, int col) {
        FrameLayout f = new FrameLayout(this); f.setBackground(focus(Color.argb(0x70, Color.red(col), Color.green(col), Color.blue(col)), 24));
        Bitmap b = Data.get(d.icon(url));
        if (b != null && b.getWidth() >= 32) { ImageView i = new ImageView(this); i.setImageBitmap(b); f.addView(i, fp(70, 70, Gravity.CENTER_HORIZONTAL, 0, 30, 0, 0)); }
        else { TextView t = text(name.substring(0, 1).toUpperCase(), 40, Color.WHITE, true); t.setGravity(Gravity.CENTER); t.setBackground(shape(col, 20, 0x40FFFFFF, 1.5f)); f.addView(t, fp(74, 74, Gravity.CENTER_HORIZONTAL, 0, 28, 0, 0)); }
        f.addView(text(name, 23, Color.WHITE, true), fp(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM, 0, 0, 0, 24));
        return act(f, 1.06f, () -> open(url));
    }

    View card(Data.Page p) {
        LinearLayout l = box(true); l.setBackground(focus(0x24FFFFFF, 24)); l.setPadding(px(8), px(8), px(8), px(8));
        ImageView i = new ImageView(this); i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setBackground(shape(0x30000000, 18, 0, 0)); i.setClipToOutline(true); i.setImageBitmap(Data.get(d.shot(p.u))); l.addView(i, lp(-1, 198, 0, 0, 0, 0));
        l.addView(text(p.t, 22, Color.WHITE, true), lp(-1, -2, 10, 14, 10, 0)); l.addView(text(Data.host(p.u), 18, DIM, false), lp(-1, -2, 10, 8, 10, 0));
        return act(l, 1.04f, () -> open(p.u));
    }

    View row(String a, String b, Runnable r) {
        LinearLayout l = box(false); l.setGravity(Gravity.CENTER_VERTICAL); l.setPadding(px(26), 0, px(26), 0); l.setBackground(focus(0x1CFFFFFF, 20));
        LinearLayout.LayoutParams p = lp(0, -2, 0, 0, 20, 0); p.weight = 1; l.addView(text(a, 24, Color.WHITE, true), p); TextView t = text(b, 21, DIM, false); t.setMaxWidth(px(480)); l.addView(t); return act(l, 1, r);
    }

    // ---------------------------------------------------------------- side sheet: settings and VPN
    LinearLayout openSheet(String title) {
        sheet.removeAllViews(); sheet.setVisibility(View.VISIBLE); sheet.setBackgroundColor(0x99000000);
        ScrollView s = new ScrollView(this); s.setFocusable(false); s.setBackground(shape(0xF5101C30, 36, 0x30FFFFFF, 1.5f)); s.setPadding(px(34), px(38), px(34), px(30)); LinearLayout l = box(true); s.addView(l); sheet.addView(s, fp(780, -1, Gravity.END, 0, 24, 24, 24));
        l.addView(text(title, 34, Color.WHITE, true), lp(-1, -2, 6, 0, 0, 26));
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS); l.post(l::requestFocus);
        return l;
    }
    void closeSheet() { sheet.setVisibility(View.GONE); sheet.removeAllViews(); home.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS); if (webShown()) web.requestFocus(); else (body.getFocusedChild() == null ? body : home).requestFocus(); }
    void add(LinearLayout l, String a, String b, Runnable r) { l.addView(row(a, b, r), lp(-1, 82, 0, 0, 0, 12)); }
    void flip(LinearLayout l, String a, String key, boolean def) { add(l, a, d.on(key, def) ? "Вкл." : "Выкл.", () -> { d.set(key, !d.on(key, def)); if (web != null) tune(web); int i = l.indexOfChild(l.getFocusedChild()); settings(); LinearLayout n = (LinearLayout) ((ViewGroup) sheet.getChildAt(0)).getChildAt(0); n.post(() -> { if (n.getChildAt(i) != null) n.getChildAt(i).requestFocus(); }); }); }
    TextView updRow;

    void settings() {
        LinearLayout l = openSheet("Настройки");
        add(l, "VPN", vpnState(), this::vpnSheet);
        flip(l, "Блокировать рекламу", "ads", true);
        flip(l, "Полные версии сайтов", "desktop", true);
        add(l, "Обновление", "avail".equals(upd.state) ? "Установить " + upd.ver : "Версия " + BuildConfig.VERSION_NAME, () -> { if ("avail".equals(upd.state)) upd.install(); else upd.check(false); });
        updRow = (TextView) ((ViewGroup) l.getChildAt(l.getChildCount() - 1)).getChildAt(1);
    }
    void onUpdate(String s, String v, int p) {
        String t = "checking".equals(s) ? "Проверяю…" : "none".equals(s) ? "Новых версий нет" : "avail".equals(s) ? "Установить " + v : "dl".equals(s) ? "Загрузка " + p + "%" : "inst".equals(s) ? "Устанавливаю…" : "Не получилось проверить";
        if (updRow != null) updRow.setText(t);
        if ("avail".equals(s) && sheet.getVisibility() != View.VISIBLE) toast("Вышла версия " + v + ". Обновить можно в настройках браузера.");
    }

    /** Starts the built-in VPN; the first time Android asks the user to allow it. */
    void vpnOn() {
        d.set("vpn", true);
        Intent i = VpnService.prepare(this);
        if (i != null) { try { startActivityForResult(i, ALLOW); } catch (Exception e) { d.set("vpn", false); toast("Телевизор не дал включить VPN"); } return; }
        vpn.country = ""; vpn.failed = false; Tunnel.start(this); showVpn();
    }
    void vpnOff() { d.set("vpn", false); Tunnel.stop(this); }

    void onTunnel() {
        String s = Tunnel.state;
        if ("on".equals(s) || "off".equals(s)) { vpn.country = ""; vpn.failed = false; vpn.check(); if (later != null) { String u = later; later = null; if (webShown()) web.loadUrl(u); } }
        showVpn();
    }
    String later;    // a page waiting for the VPN

    String vpnState() {
        if ("wait".equals(Tunnel.state)) return "Подключаю VPN…";
        if ("err".equals(Tunnel.state)) return "VPN не отвечает";
        return vpn.country.isEmpty() ? (vpn.failed ? "Нет связи" : "Проверяю…") : "RU".equals(vpn.country) ? "Россия" : new Locale("", vpn.country).getDisplayCountry(new Locale("ru"));
    }
    void showVpn() {
        boolean ru = "RU".equals(vpn.country) && !"wait".equals(Tunnel.state) && !"err".equals(Tunnel.state);
        chip.setText(ru ? "● Россия" : "○ " + vpnState()); chip.setTextColor(ru ? 0xFF7BE3A0 : 0xFFFFC46B); chip.setBackground(focus(ru ? 0x3030C070 : 0x30FF9A30, 30));
    }
    void vpnSheet() {
        LinearLayout l = openSheet("VPN");
        Servers.S n = Tunnel.now; boolean on = d.on("vpn", true) && !"off".equals(Tunnel.state);
        TextView t = text(vpnState() + ("on".equals(Tunnel.state) && n != null ? ". Сервер: " + n.city : vpn.other() ? ". Включён VPN другого приложения." : ""), 24, "RU".equals(vpn.country) ? 0xFF7BE3A0 : 0xFFFFC46B, false); t.setSingleLine(false); l.addView(t, lp(-1, -2, 6, 0, 0, 24));
        add(l, "VPN в браузере", on ? "Вкл." : "Выкл.", () -> { closeSheet(); if (on) vpnOff(); else vpnOn(); });
        add(l, "Выбрать сервер", Tunnel.pick == null ? "Самый быстрый" : "Свой выбор", this::serverSheet);
        Intent g = getPackageManager().getLeanbackLaunchIntentForPackage(Vpn.NORKA); if (g == null) g = getPackageManager().getLaunchIntentForPackage(Vpn.NORKA);
        if (g != null) { Intent go = g; add(l, "Открыть Норку", "VPN на весь телевизор", () -> { closeSheet(); startActivity(go); }); }
        TextView w = text("Бесплатные серверы из списка vpnobratno.info держат добровольцы проекта VPN Gate. Они могут вести журнал сайтов, которые ты открываешь. Для банков и важных входов VPN лучше выключить.", 20, DIM, false); w.setSingleLine(false); w.setLineSpacing(0, 1.25f); l.addView(w, lp(-1, -2, 6, 14, 0, 0));
    }
    void serverSheet() {
        LinearLayout l = openSheet("Серверы");
        add(l, "Самый быстрый", Tunnel.pick == null ? "Выбран" : "", () -> { Tunnel.pick = null; closeSheet(); vpnOn(); });
        new Thread(() -> { List<Servers.S> a = new Servers(this).list(Tunnel.under(this), false); h.post(() -> {
            if (l.getParent() == null || l.getParent() != sheet.getChildAt(0)) return;
            if (a.isEmpty()) l.addView(text("Список сейчас недоступен", 22, DIM, false), lp(-1, -2, 6, 10, 0, 0));
            for (Servers.S x : a) add(l, x.city, (Tunnel.now != null && x.name.equals(Tunnel.now.name) ? "Сейчас. " : "") + x.info, () -> { Tunnel.pick = x.name; closeSheet(); vpnOn(); });
        }); }, "servers").start();
    }

    // ---------------------------------------------------------------- pages
    boolean webShown() { return webBox.getVisibility() == View.VISIBLE; }
    static String address(String q) {
        q = q.trim();
        if (q.matches("(?i)https?://.*")) return q;
        if (!q.contains(" ") && q.matches("(?i)[\\p{L}\\d-]+(\\.[\\p{L}\\d-]+)*\\.[\\p{L}]{2,}(:\\d+)?([/?#].*)?")) return "https://" + q;
        return "https://ya.ru/search/?text=" + Uri.encode(q);
    }

    void open(String q) {
        if (web == null) makeWeb();
        if (sheet.getVisibility() == View.VISIBLE) closeSheet();
        webBox.setVisibility(View.VISIBLE); home.setVisibility(View.GONE);
        fresh = true; later = null; web.requestFocus();
        if ("wait".equals(Tunnel.state) || "err".equals(Tunnel.state)) { later = address(q); web.loadDataWithBaseURL(null, "<body style='background:#0A1424;color:#9FB0C8;font:26px sans-serif;display:flex;height:95vh;align-items:center;justify-content:center'>Подключаю VPN, страница откроется сама…", "text/html", "utf-8", null); }
        else web.loadUrl(address(q)); cur.wake();
    }
    boolean fresh;   // the first page after home: Back leads home, not to the page before it

    void goHome() {
        if (full != null) exitFull();
        hideBar(); snap();
        later = null;
        if (web != null) { web.stopLoading(); web.loadUrl("about:blank"); fresh = true; }
        webBox.setVisibility(View.GONE); home.setVisibility(View.VISIBLE);
        showTab(tab, false); body.requestFocus();
    }

    void setPrivate(boolean on) {
        priv = on;
        if (web != null) { webBox.removeAllViews(); web.destroy(); web = null; bar = null; }
        if (!on && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) h.postDelayed(() -> { try { ProfileStore.getInstance().deleteProfile("private"); } catch (Exception ignored) { } }, 500);
    }

    @SuppressLint("SetJavaScriptEnabled")
    void makeWeb() {
        web = new WebView(this);
        if (priv && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) { ProfileStore.getInstance().getOrCreateProfile("private"); WebViewCompat.setProfile(web, "private"); }
        else CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setBackgroundColor(Color.WHITE); web.setOverScrollMode(View.OVER_SCROLL_NEVER); web.setFocusableInTouchMode(true);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false); s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true); s.setDisplayZoomControls(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE); s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        tune(web);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { String c = r.getUrl().getScheme(); return !"http".equals(c) && !"https".equals(c); }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { return blockAds && !r.isForMainFrame() && Sites.ad(r.getUrl().getHost()) ? new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0])) : null; }
            @Override public void onPageFinished(WebView v, String u) {
                if (!u.startsWith("http")) return;
                if (fresh) { v.clearHistory(); fresh = false; }
                if (!priv) { d.add("hist", v.getTitle(), u, 60); h.removeCallbacks(snap); h.postDelayed(snap, 3000); }
            }
            @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail x) {
                String u = v.getUrl(); webBox.removeAllViews(); v.destroy(); web = null; bar = null; full = null;
                toast("Страница перезапущена: телевизору не хватило памяти"); if (webShown() && u != null && u.startsWith("http")) open(u); return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedIcon(WebView v, Bitmap b) { String u = v.getUrl(); if (!priv && u != null && u.startsWith("http") && b.getWidth() >= 32) d.put(d.icon(u), b, true); }
            // Only what protected films need: never the camera or the microphone.
            @Override public void onPermissionRequest(PermissionRequest r) { for (String x : r.getResources()) if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID.equals(x)) { r.grant(new String[]{x}); return; } r.deny(); }
            @Override public void onShowCustomView(View v, CustomViewCallback cb) {
                if (full != null) { cb.onCustomViewHidden(); return; }
                full = v; fullCb = cb; v.setBackgroundColor(Color.BLACK); webBox.addView(v, 1, new FrameLayout.LayoutParams(-1, -1)); cur.target = v; hideBar(); getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
            @Override public void onHideCustomView() { if (full == null) return; webBox.removeView(full); full = null; fullCb = null; cur.target = web; web.requestFocus(); getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }
        });
        webBox.addView(web, new FrameLayout.LayoutParams(-1, -1));
        cur = new Cursor(this, k); cur.target = web; webBox.addView(cur, new FrameLayout.LayoutParams(-1, -1));
    }
    void exitFull() { if (fullCb != null) fullCb.onCustomViewHidden(); }

    volatile boolean blockAds = true;
    void tune(WebView w) {
        blockAds = d.on("ads", true);
        String def = WebSettings.getDefaultUserAgent(this); Matcher m = Pattern.compile("Chrome/(\\d+)").matcher(def); String ver = m.find() ? m.group(1) : "140";
        w.getSettings().setUserAgentString("Mozilla/5.0 (" + (d.on("desktop", true) ? "X11; Linux x86_64" : "Linux; Android 12") + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + ver + ".0.0.0 Safari/537.36");
        w.getSettings().setTextZoom(d.num("zoom", 100));
    }

    final Runnable snap = this::snap;
    void snap() {
        h.removeCallbacks(snap);
        if (priv || web == null || !webShown() || web.getWidth() == 0 || web.getUrl() == null || !web.getUrl().startsWith("http")) return;
        try { Bitmap b = Bitmap.createBitmap(480, 270, Bitmap.Config.RGB_565); Canvas c = new Canvas(b); float s = 480f / web.getWidth(); c.scale(s, s); c.translate(-web.getScrollX(), -web.getScrollY()); web.draw(c); d.put(d.shot(web.getUrl()), b, false); } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- page menu (hold OK)
    void showBar() {
        hideBar(); if (web == null) return;
        LinearLayout l = box(false); l.setGravity(Gravity.CENTER); l.setPadding(px(18), px(14), px(18), px(14)); l.setBackground(shape(0xF2101C30, 48, 0x40FFFFFF, 1.5f));
        String u = web.getUrl() == null ? "" : web.getUrl(); boolean m = d.has("marks", u);
        Object[][] b = {{"home", (Runnable) this::goHome}, {"back", (Runnable) () -> { if (web.canGoBack()) web.goBack(); }}, {"fwd", (Runnable) () -> { if (web.canGoForward()) web.goForward(); }}, {"reload", (Runnable) () -> web.reload()},
                {"star", (Runnable) () -> { if (m) d.remove("marks", u); else d.add("marks", web.getTitle(), u, 200); toast(m ? "Убрано из закладок" : "Добавлено в закладки"); }}, {"zoom", (Runnable) this::zoom}, {"mic", (Runnable) this::voice}, {"shield", (Runnable) this::vpnSheet}, {"gear", (Runnable) this::settings}};
        for (Object[] x : b) { FrameLayout v = (FrameLayout) round((String) x[0], () -> { hideBar(); ((Runnable) x[1]).run(); }); if (m && "star".equals(x[0])) ((ImageView) v.getChildAt(0)).setColorFilter(0xFFFFC46B); l.addView(v, lp(76, 72, 6, 0, 6, 0)); }
        TextView t = text(Data.host(u), 22, DIM, false); t.setMaxWidth(px(360)); l.addView(t, lp(-2, -2, 18, 0, 14, 0));
        bar = l; webBox.addView(l, fp(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 36)); l.post(() -> l.getChildAt(0).requestFocus());
    }
    void hideBar() { if (bar != null) { webBox.removeView(bar); bar = null; if (web != null) web.requestFocus(); } }
    void zoom() { int z = d.num("zoom", 100); z = z >= 175 ? 75 : z + 25; d.num("zoom", z, true); if (web != null) web.getSettings().setTextZoom(z); toast("Размер текста " + z + "%"); }

    void voice() {
        try { startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU"), VOICE); }
        catch (Exception e) { toast("Голосовой ввод на телевизоре недоступен"); }
    }
    @Override protected void onActivityResult(int q, int r, Intent i) { if (q == ALLOW) { if (r == RESULT_OK) vpnOn(); else { d.set("vpn", false); vpn.check(); toast("VPN выключен. Включить его можно кнопкой со страной вверху."); } return; } if (q == VOICE && r == RESULT_OK && i != null) { List<String> l = i.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS); if (l != null && !l.isEmpty()) open(l.get(0)); } }

    // ---------------------------------------------------------------- remote
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int c = e.getKeyCode(); boolean down = e.getAction() == KeyEvent.ACTION_DOWN, first = down && e.getRepeatCount() == 0;
        Runnable r = c == KeyEvent.KEYCODE_PROG_RED ? this::voice : c == KeyEvent.KEYCODE_PROG_GREEN ? () -> tabFromKey("marks") : c == KeyEvent.KEYCODE_PROG_YELLOW ? () -> tabFromKey("hist") : c == KeyEvent.KEYCODE_PROG_BLUE ? this::zoom : null;
        if (r != null) { if (first) r.run(); return true; }
        if (webShown() && sheet.getVisibility() != View.VISIBLE && bar == null && web != null) {
            if (c == KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER) {
                if (first) { okDown = true; okLong = false; }
                else if (down && okDown && !okLong && (e.getRepeatCount() >= 6 || e.isLongPress())) { okLong = true; showBar(); }
                else if (!down) { if (okDown && !okLong) cur.click(); okDown = false; }
                return true;
            }
            if (c == KeyEvent.KEYCODE_MENU) { if (first) showBar(); return true; }
            if (cur.arrow(e)) return true;
        }
        // The hold that opened the menu must not press its first button when released.
        if (okLong && (c == KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER)) { if (!down) { okLong = false; okDown = false; } return true; }
        return super.dispatchKeyEvent(e);
    }
    void tabFromKey(String t) { if (webShown()) goHome(); showTab(t, true); }

    @Override public void onBackPressed() {
        if (sheet.getVisibility() == View.VISIBLE) closeSheet();
        else if (bar != null) hideBar();
        else if (full != null) exitFull();
        else if (webShown()) { if (web != null && web.canGoBack() && !fresh) web.goBack(); else goHome(); }
        else if (!"home".equals(tab)) showTab("home", true);
        else super.onBackPressed();
    }
}
