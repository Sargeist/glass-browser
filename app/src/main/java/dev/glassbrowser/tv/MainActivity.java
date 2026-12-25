package dev.glassbrowser.tv;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.InputType;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Base {
    static final int VOICE = 7, ALLOW = 8;
    static final String[][] TABS = {{"home", "Главная"}, {"marks", "Закладки"}, {"hist", "История"}, {"set", "Настройки"}};
    static final String[][] SETS = {{"vpn", "VPN"}, {"page", "Страницы"}, {"look", "Оформление"}, {"upd", "Обновление"}};
    Data d; Vpn vpn; Updater upd;
    FrameLayout root, home, host, webBox, sheet;
    ImageView wallIv;
    View topFade, vpnPill, privBtn;
    TextView clock, date, vpnText, toastV;
    GradientDrawable dot;
    Ui.Nav top, tabs, setCol;
    Ui.Slide page;
    WebView web;
    Cursor cur;
    View bar, full, before;
    WebChromeClient.CustomViewCallback fullCb;
    String tab = "home", set = "vpn", panel = "";
    final Map<String, String> mem = new HashMap<>();
    boolean priv, okLong, okDown, busy;
    long checked;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        d = new Data(this); vpn = new Vpn(this); upd = new Updater(this);
        initLook(d.num("wall", 6));
        root = new FrameLayout(this);
        home = frame(); wallIv = new ImageView(this); wallIv.setScaleType(ImageView.ScaleType.MATRIX);
        host = frame(); topFade = new View(this); topFade.setAlpha(0); top = hbox();
        home.addView(wallIv, fp(-1, -1, 0, 0, 0, 0, 0)); home.addView(host, fp(-1, -1, 0, 0, 0, 0, 0));
        home.addView(topFade, fp(-1, 168, 0, 0, 0, 0, 0)); home.addView(top, fp(1920 - 2 * SIDE, 72, 0, SIDE, 40, 0, 0));
        webBox = new FrameLayout(this); webBox.setBackgroundColor(Color.BLACK); webBox.setVisibility(View.GONE);
        sheet = frame(); sheet.setVisibility(View.GONE);
        toastV = text("", 22, 2, Color.WHITE); toastV.setGravity(Gravity.CENTER); toastV.setPadding(px(28), 0, px(28), 0); toastV.setAlpha(0);
        root.addView(home); root.addView(webBox); root.addView(sheet); root.addView(toastV, fp(-2, 60, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 28));
        setContentView(root);
        top.miss = (f, dir) -> dir == View.FOCUS_DOWN ? entry() : f;
        paint();
        vpn.changed = this::showVpn;
        upd.cb = (s, v, p) -> onUpdate(s, v, p);
        String u = getIntent().getDataString();
        Tunnel.changed = this::onTunnel;
        if (d.on("vpn", true) && !vpn.other()) vpnOn(); else vpn.check();
        if (u != null) open(u);
        h.post(tick);
    }

    /** Everything that depends on the chosen wallpaper. */
    void paint() {
        initLook(d.num("wall", 6));
        root.setBackgroundColor(c("stagebg"));
        String[] f = th.optString("fade").split(",");
        int fc = Color.rgb(Integer.parseInt(f[0].trim()), Integer.parseInt(f[1].trim()), Integer.parseInt(f[2].trim()));
        topFade.setBackground(new Ui.Lin(180, new int[]{fc, Ui.alpha(fc, .97f), Ui.alpha(fc, 0)}, new float[]{0, .62f, 1}, 0));
        toastV.setBackground(round(c("sheet"), c("line"), 1, 30)); toastV.setTextColor(c("ink"));
        buildTop(); render(null); wall();
    }

    void wall() {
        int idx = d.num("wall", 6), w = getResources().getDisplayMetrics().widthPixels, hh = getResources().getDisplayMetrics().heightPixels;
        File f = new File(getCacheDir(), "wall_" + idx + "_" + w + "x" + hh + ".png");
        new Thread(() -> {
            Bitmap b = Data.get(f);
            if (b == null) { b = Wall.finish(Wall.paint(idx, w, hh), 0, 0); d.put(f, b, true); }
            Bitmap r = b;
            h.post(() -> {
                if (idx != d.num("wall", 6)) return;
                boolean first = wallIv.getDrawable() == null;
                wallIv.setImageBitmap(r);
                if (first) { wallIv.setAlpha(0f); wallIv.animate().alpha(1).setDuration(500).start(); }
            });
        }, "wall").start();
    }

    final Runnable tick = new Runnable() { @Override public void run() {
        Date n = new Date(); Locale ru = new Locale("ru");
        String s = new SimpleDateFormat("EEEE, d MMMM", ru).format(n);
        clock.setText(new SimpleDateFormat("H:mm", ru).format(n)); date.setText(Character.toUpperCase(s.charAt(0)) + s.substring(1));
        h.removeCallbacks(this); h.postDelayed(this, 5000);
    } };
    /** Looks for a new version a few seconds after the browser comes to the front, at most every 10 minutes. */
    final Runnable look = () -> { if (System.currentTimeMillis() - checked > 600000) { checked = System.currentTimeMillis(); upd.check(true); } };

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (i.getDataString() != null) open(i.getDataString()); }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); if (!"wait".equals(Tunnel.state)) vpn.check(); h.postDelayed(look, 6000); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(look); if (cur != null) cur.stop(); if (web != null) web.onPause(); }
    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); io.shutdown(); upd.cb = null; vpn.changed = null; Tunnel.changed = null; if (isFinishing()) Tunnel.stop(this); if (web != null) web.destroy(); super.onDestroy(); }

    void toast(String t) {
        toastV.setText(t); toastV.animate().cancel(); toastV.setTranslationY(px(8));
        toastV.animate().alpha(1).translationY(0).setStartDelay(0).setDuration(160).withEndAction(() -> toastV.animate().alpha(0).setStartDelay(3200).setDuration(200).start()).start();
    }

    // ---------------------------------------------------------------- top bar
    void buildTop() {
        top.removeAllViews();
        LinearLayout l = hbox(), pill = hbox(), rt = hbox();
        pill.setPadding(px(24), 0, px(24), 0);
        View dv = new View(this); dot = round(AMBER, 0, 0, 6); dv.setBackground(dot); pill.addView(dv, lp(12, 12));
        vpnText = text("VPN", 22, 2, c("ink")); vpnText.setMaxWidth(px(230)); pill.addView(vpnText, lp(-2, -2, 12, 0, 0, 0));
        TextView vt = vpnText;
        vpnPill = act(pill, null, 1.04f, null, on -> { pill.setBackground(on ? round(c("fbg"), 0, 0, 30) : glass(30)); vt.setTextColor(on ? c("ffg") : c("ink")); }, this::vpnSheet);
        l.addView(vpnPill, lp(-2, 60, 0, 0, 22, 0));
        date = text("", 24, 1, c("mute")); l.addView(date, lp(-2, -2));
        top.addView(l, fill(72));

        tabs = hbox(); tabs.setPadding(px(6), px(6), px(6), px(6)); tabs.setBackground(glass(36));
        for (String[] x : TABS) {
            TextView v = text(x[1], 25, 1, c("mute")); v.setGravity(Gravity.CENTER); v.setPadding(px(30), 0, px(30), 0); v.setActivated(x[0].equals(tab));
            act(v, null, 1.04f, null, on -> {
                v.setBackground(on ? round(c("fbg"), 0, 0, 30) : v.isActivated() ? round(c("tabcur"), 0, 0, 30) : null);
                v.setTextColor(on ? c("ffg") : v.isActivated() ? c("ink") : c("mute")); v.setTypeface(tf[v.isActivated() ? 2 : 1]);
                if (on && !busy && !tab.equals(x[0])) { mark(x[0]); h.removeCallbacks(flush); h.postDelayed(flush, 60); }
            }, () -> { View e = entry(); if (e != null) e.requestFocus(); });
            tabs.addView(v, lp(-2, 60, tabs.getChildCount() == 0 ? 0 : 4, 0, 0, 0));
        }
        top.addView(tabs, lp(-2, 72));

        rt.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        rt.addView(ccBtn("search", null, this::searchSheet), lp(60, 60, 22, 0, 0, 0));
        rt.addView(ccBtn("mic", null, this::voice), lp(60, 60, 22, 0, 0, 0));
        privBtn = ccBtn("priv", null, () -> setPrivate(!priv)); privBtn.setActivated(priv); repaint(privBtn);
        rt.addView(privBtn, lp(60, 60, 22, 0, 0, 0));
        clock = text("", 30, 2, c("ink")); clock.setLetterSpacing(-0.02f); rt.addView(clock, lp(-2, -2, 22, 0, 0, 0));
        top.addView(rt, fill(72));
        tick.run(); showVpn();
    }
    void mark(String t) {
        tab = t;
        for (int i = 0; i < TABS.length; i++) { View v = tabs.getChildAt(i); boolean on = TABS[i][0].equals(t); if (v.isActivated() != on) { v.setActivated(on); repaint(v); } }
    }
    View tabView() { for (int i = 0; i < TABS.length; i++) if (TABS[i][0].equals(tab)) return tabs.getChildAt(i); return tabs.getChildAt(0); }
    final Runnable flush = () -> render(null);

    // ---------------------------------------------------------------- pages of the start screen
    String shown = "";
    /** Rebuilds the page. focus: an item to focus, "" for the first one, null to leave the focus where it is. */
    void render(String focus) {
        h.removeCallbacks(flush);
        boolean changed = !tab.equals(shown); int keep = page != null && !changed ? page.goal : 0;
        shown = tab;
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS); busy = true;
        host.removeAllViews(); setCol = null;
        page = new Ui.Slide(this, false, px(150), px(80));
        Ui.Slide p = page;
        p.moved = () -> { topFade.animate().alpha(p.goal > 8 ? 1 : 0).setDuration(250).start(); };
        p.miss = (f, dir) -> dir == View.FOCUS_UP ? tabView() : f;
        topFade.setAlpha(0);
        Ui.Nav col = vbox(); page.addView(col, new FrameLayout.LayoutParams(-1, -2));
        host.addView(page, fp(-1, -1, 0, 0, 0, 0, 0));
        if ("home".equals(tab)) homePage(col); else if ("set".equals(tab)) setPage(col); else listPage(col, tab);
        busy = false; home.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        if (sheet.getVisibility() == View.VISIBLE) home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        if (focus != null) { View v = byId(page, focus); if (v == null) v = first(page); if (v == null) v = tabView(); v.requestFocus(); }
        else if (keep > 0) page.post(() -> p.to(keep, true));
        if (changed) { host.setAlpha(.55f); host.setTranslationY(px(8)); host.animate().alpha(1).translationY(0).setDuration(200).setInterpolator(dec).start(); }
    }
    /** Where Down from the top bar leads. */
    View entry() { if ("set".equals(tab)) { View v = byId(page, "c-" + set); if (v != null) return v; } return first(page); }

    static String logo(String url) { String x = Data.host(url); for (String[] s : Sites.ALL) if (Data.host(s[1]).replaceFirst("^hd\\.", "").equals(x.replaceFirst("^(hd|m)\\.", ""))) return s[2]; return null; }
    View pageTile(Data.Page p, String key) {
        View v = pageTile(p.t, Data.host(p.u), d.shot(p.u), logo(p.u), "p-" + p.u, () -> open(p.u));
        v.setOnLongClickListener(x -> {
            List<Data.Page> l = d.list(key); int i = 0; while (i < l.size() && !l.get(i).u.equals(p.u)) i++;
            String next = i + 1 < l.size() ? "p-" + l.get(i + 1).u : i > 0 && l.size() > 1 ? "p-" + l.get(i - 1).u : "";   // never land on "clear history"
            d.remove(key, p.u); render(next); toast("Удалено"); return true;
        });
        return v;
    }

    void homePage(LinearLayout col) {
        List<Data.Page> r = d.list("hist");
        Data.Page last = priv || r.isEmpty() ? null : r.get(0);
        int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String hi = priv ? "Приватный режим" : hr < 5 ? "Доброй ночи" : hr < 12 ? "Доброе утро" : hr < 18 ? "Добрый день" : "Добрый вечер";
        LinearLayout in = vbox(); in.setTag("hero"); in.setGravity(Gravity.BOTTOM); in.setPadding(px(SIDE), 0, px(SIDE), px(48));
        if (last != null && d.shot(last.u).exists()) {
            ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); iv.setBackgroundColor(0xFF1C1C1E); Ui.clipRound(iv, px(16)); load(iv, d.shot(last.u));
            in.addView(iv, lp(176, 99, 0, 0, 0, 20));
        }
        in.addView(text(last != null ? "Последняя страница · " + Data.host(last.u) : "Glass Browser", 22, 2, c("kick")), lp(-1, 30, 0, 0, 0, 2));
        String t = last != null ? last.t : hi;
        TextView h1 = text(t, t.length() > 34 ? 60 : 84, 3, c("ink")); h1.setLetterSpacing(-0.035f); in.addView(h1, lp(-1, t.length() > 34 ? 78 : 104));
        in.addView(text(last != null ? "Нажмите «Продолжить», чтобы вернуться" : priv ? "История не сохраняется, входы сотрутся при выключении" : "Выберите сайт ниже или введите адрес", 22, 1, c("mute")), lp(-1, 30, 0, 6, 0, 32));
        LinearLayout b = hbox();
        if (last != null) b.addView(button("play", "Продолжить", "h-go", true, () -> open(last.u)), lp(-2, 68, 0, 0, 18, 0));
        b.addView(button("search", "Поиск или адрес сайта", "h-find", last == null, this::searchSheet), lp(-2, 68));
        in.addView(b, lp(-1, 68));
        col.addView(in, lp(-1, 640));
        for (String[] ct : Sites.CATS) {
            LinearLayout row = section(col, ct[1]);
            for (String[] s : Sites.ALL) if ((" " + s[5] + " ").contains(" " + ct[0] + " ")) addTile(row, siteTile(s, "s-" + ct[0] + s[2], () -> open(s[1])));
            if ("film".equals(ct[0]) && !priv && r.size() > 1) { LinearLayout q = section(col, "Недавние страницы"); for (Data.Page p : r.subList(1, Math.min(13, r.size()))) addTile(q, pageTile(p, "hist")); }
        }
        col.addView(space(), lp(-1, 40));
    }

    void listPage(LinearLayout col, String key) {
        boolean m = "marks".equals(key); List<Data.Page> r = d.list(key);
        col.addView(title(m ? "Закладки" : "История"), lp(-1, 76, SIDE, 145, SIDE, 3));
        col.addView(text(r.isEmpty() ? (m ? "Пока пусто. На странице удержите OK и нажмите звёздочку." : "Здесь появятся страницы, которые вы открывали.") : "Удержите OK на странице, чтобы убрать её из списка", 24, 0, c("mute")), lp(-1, 32, SIDE, 0, SIDE, 36));
        if (r.isEmpty()) return;
        LinearLayout in = vbox(); col.addView(in, lp(-1, -2, SIDE, 0, SIDE, 0));
        if (!m) { LinearLayout b = hbox(); b.addView(button("trash", "Очистить историю", "h-clear", false, () -> { d.clearHistory(); render(""); }), lp(-2, 68)); in.addView(b, lp(-1, 68, 0, 0, 0, 36)); }
        Grid g = new Grid(in, 5);
        for (Data.Page p : r) g.add(pageTile(p, key));
        col.addView(space(), lp(-1, 60));
    }

    // ---------------------------------------------------------------- settings
    void setPage(LinearLayout col) {
        LinearLayout in = new LinearLayout(this); in.setClipChildren(false);
        Ui.Nav l = vbox();
        l.addView(title("Настройки"), lp(-1, 76, 28, 0, 0, 14));
        for (String[] x : SETS) {
            View v = srow(x[1], null, "c-" + x[0], () -> { View f = first(setCol); if (f != null) f.requestFocus(); });
            v.setActivated(x[0].equals(set)); repaint(v);
            View.OnFocusChangeListener o = v.getOnFocusChangeListener();
            v.setOnFocusChangeListener((y, f) -> { if (f && !set.equals(x[0])) { set = x[0]; for (String[] z : SETS) { View q = byId(l, "c-" + z[0]); if (q != y) { q.setActivated(z[0].equals(set)); repaint(q); } else q.setActivated(true); } fillSet(false); } o.onFocusChange(y, f); });
            l.addView(v, lp(-1, 78, 0, 0, 0, 6));
        }
        l.miss = (f, dir) -> dir == View.FOCUS_RIGHT ? first(setCol) : null;
        in.addView(l, lp(588, -2, SIDE - 28, 0, 0, 0));
        setCol = vbox(); setCol.miss = (f, dir) -> dir == View.FOCUS_LEFT ? byId(l, "c-" + set) : dir == View.FOCUS_UP ? null : f;
        LinearLayout.LayoutParams p = fill(-2); p.setMargins(px(60), 0, px(SIDE), 0); in.addView(setCol, p);
        col.addView(in, lp(-1, 850, 0, 150, 0, 0));
        fillSet(false);
    }
    /** Fills the right column again, keeping the focus on the same line. */
    void fillSet(boolean move) {
        if (setCol == null) return;
        View f = setCol.findFocus(); String id = f == null ? null : (String) f.getTag(R_ID);
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS); busy = true;
        setCol.removeAllViews(); lines(setCol, set, () -> fillSet(false));
        busy = false; home.setDescendantFocusability(sheet.getVisibility() == View.VISIBLE ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        if (id != null) { View v = byId(setCol, id); if (v == null) v = first(setCol); if (v != null) v.requestFocus(); }
        else if (!move) { setCol.setAlpha(0); setCol.animate().alpha(1).setDuration(140).start(); }
    }
    void line(LinearLayout l, String a, String b, String id, Runnable r) { l.addView(srow(a, b, id, r), lp(-1, 78, 0, 0, 0, 6)); }
    void flip(LinearLayout l, String a, String key, Runnable again) { line(l, a, d.on(key, true) ? "Включено" : "Выключено", "x-" + key, () -> { d.set(key, !d.on(key, true)); if (web != null) tune(web); again.run(); }); }
    void head(LinearLayout l, String t) { l.addView(text(t, 28, 2, c("ink")), lp(-1, 40, 28, 18, 0, 20)); }

    void lines(LinearLayout l, String what, Runnable again) {
        switch (what) {
            case "vpn":
                boolean on = d.on("vpn", true) && !"off".equals(Tunnel.state);
                head(l, vpnTitle());
                line(l, "VPN в браузере", on ? "Включён" : "Выключен", "x-vpn", () -> { if (on) vpnOff(); else vpnOn(); again.run(); });
                line(l, "Сервер", Tunnel.pick == null ? "Самый быстрый" : "Выбран вручную", "x-srv", this::serverSheet);
                Intent g = norka(); if (g != null) line(l, "Норка", "VPN на весь телевизор", "x-nor", () -> startActivity(g));
                l.addView(para(NOTE, 22, c("mute")), lp(-1, -2, 28, 24, 28, 0));
                break;
            case "page":
                head(l, "Страницы");
                flip(l, "Блокировать рекламу", "ads", again);
                flip(l, "Полные версии сайтов", "desktop", again);
                line(l, "Размер текста", d.num("zoom", 100) + "%", "x-zoom", () -> { zoom(false); again.run(); });
                if (!webShown()) line(l, "Приватный режим", priv ? "Включён" : "Выключен", "x-priv", () -> { setPrivate(!priv); again.run(); });
                break;
            case "look":
                head(l, "Обои и цвета");
                LinearLayout w = vbox(); l.addView(w, lp(-1, -2, 28, 0, 0, 0)); Grid gr = new Grid(w, 3);
                for (int i : Themes.ORDER) gr.add(wallTile(i, i == d.num("wall", 6), "w-" + i, () -> { d.num("wall", i, true); paint(); View v = byId(page, "w-" + i); if (v != null) v.requestFocus(); }));
                break;
            default:
                head(l, "Glass Browser " + BuildConfig.VERSION_NAME);
                line(l, "avail".equals(upd.state) ? "Установить новую версию" : "Проверить обновления", updText(upd.state, upd.ver, 0), "x-upd", () -> { if ("avail".equals(upd.state)) upd.install(); else upd.check(false); });
                View v = l.getChildAt(l.getChildCount() - 1); updRow = (TextView) ((ViewGroup) v).getChildAt(1);
                l.addView(para("Браузер сам проверяет новые версии на GitHub и предлагает их установить.", 22, c("mute")), lp(-1, -2, 28, 24, 28, 0));
        }
    }
    static final String NOTE = "Бесплатные серверы из списка vpnobratno.info держат добровольцы проекта VPN Gate. Они могут вести журнал сайтов, которые вы открываете. Для банков и важных входов VPN лучше выключить.";
    TextView updRow;
    String updText(String s, String v, int p) { return "checking".equals(s) ? "Проверяю…" : "none".equals(s) ? "Новых версий нет" : "avail".equals(s) ? "Версия " + v : "dl".equals(s) ? "Загрузка " + p + "%" : "inst".equals(s) ? "Устанавливаю…" : "err".equals(s) ? "Не получилось" : ""; }
    void onUpdate(String s, String v, int p) {
        if ("avail".equals(s)) { if ("set".equals(tab) && "upd".equals(set)) fillSet(true); else if (sheet.getVisibility() != View.VISIBLE) toast("Вышла версия " + v + ". Обновить можно в настройках."); }
        else if (updRow != null) updRow.setText(updText(s, v, p));
    }

    // ---------------------------------------------------------------- panels over the screen
    void cover(View v, FrameLayout.LayoutParams p, boolean side) {
        if (sheet.getVisibility() != View.VISIBLE) before = getCurrentFocus();
        sheet.setVisibility(View.VISIBLE); home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS); webBox.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        boolean first = sheet.getChildCount() == 0;
        sheet.removeAllViews(); sheet.setBackgroundColor(0x59000000);
        sheet.addView(v, p);
        if (first) { if (side) v.setTranslationX(px(16)); else v.setTranslationY(px(-10)); v.setAlpha(0); v.animate().translationX(0).translationY(0).alpha(1).setDuration(160).setInterpolator(dec).start(); }
    }
    /** The launcher's control panel on the right. Returns the column to fill. */
    LinearLayout openSheet(String title) {
        panel = title;
        LinearLayout p = vbox(); p.setBackground(round(c("sheet"), c("line"), 1, 44)); p.setPadding(px(20), px(36), px(20), px(28));
        p.addView(text(title, 32, 3, c("ink")), lp(-1, 43, 18, 0, 0, 10));
        FrameLayout clip = frame(); Ui.clipRound(clip, px(28));
        Ui.Slide s = new Ui.Slide(this, false, px(16), px(16));
        Ui.Nav l = vbox(); l.setPadding(px(12), px(12), px(12), px(12)); s.addView(l, new FrameLayout.LayoutParams(-1, -2)); clip.addView(s, fp(-1, -1, 0, 0, 0, 0, 0));
        p.addView(clip, new LinearLayout.LayoutParams(-1, 0, 1));
        cover(p, fp(640, -1, Gravity.END, 0, 24, 24, 24), true);
        return l;
    }
    void focusSheet(LinearLayout l, String id) { View v = byId(l, id); if (v == null) v = first(l); if (v != null) v.requestFocus(); }
    void closeSheet() {
        if (sheet.getVisibility() != View.VISIBLE) return;
        keyboard(sheet, false); getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        busy = true; panel = ""; sheet.setVisibility(View.GONE); sheet.removeAllViews(); busy = false;
        home.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS); webBox.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        if (webShown()) web.requestFocus();
        else if (before == null || !before.isAttachedToWindow() || !before.requestFocus()) { View v = byId(page, lastId); (v != null ? v : tabView()).requestFocus(); }
        before = null;
    }
    void wide(LinearLayout l, View v) { l.addView(v, lp(-1, 110, 0, 0, 0, 16)); }

    /** Settings that matter while a page is open. */
    void settings() {
        LinearLayout l = openSheet("Настройки"); again = () -> { View f = l.findFocus(); String id = f == null ? null : (String) f.getTag(R_ID); l.removeAllViews(); quickSet(l); focusSheet(l, id); };
        quickSet(l); focusSheet(l, null);
    }
    Runnable again;
    void quickSet(LinearLayout l) {
        boolean a = d.on("ads", true), full = d.on("desktop", true);
        wide(l, quick("shield", "VPN", vpnState(), "on".equals(Tunnel.state), "q-vpn", this::vpnSheet));
        wide(l, quick("minus", "Блокировка рекламы", a ? "Включена" : "Выключена", a, "q-ads", () -> { d.set("ads", !a); if (web != null) tune(web); again.run(); }));
        wide(l, quick("tv", "Полные версии сайтов", full ? "Включены, как на компьютере" : "Мобильные версии", full, "q-desk", () -> { d.set("desktop", !full); if (web != null) { tune(web); web.reload(); } again.run(); }));
        wide(l, quick("zoom", "Размер текста", d.num("zoom", 100) + "%", d.num("zoom", 100) != 100, "q-zoom", () -> { zoom(false); again.run(); }));
    }

    void searchSheet() {
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        LinearLayout p = vbox(); p.setBackground(round(c("sheet"), c("line"), 1, 44)); p.setPadding(px(34), px(34), px(34), px(34));
        ((Ui.Nav) p).miss = null;
        p.addView(text("Поиск или адрес сайта", 32, 3, c("ink")), lp(-1, 43, 8, 0, 0, 24));
        LinearLayout l = hbox(); EditText e = field();
        l.addView(e, fill(76)); l.addView(ccBtn("mic", null, () -> { closeSheet(); voice(); }), lp(60, 60, 22, 0, 0, 0)); p.addView(l, lp(-1, 76));
        Ui.Flow fl = new Ui.Flow(this, px(14), px(14)); Set<String> seen = new LinkedHashSet<>();
        if (!priv) for (Data.Page x : d.list("hist")) if (!x.u.isEmpty()) seen.add(Data.host(x.u));
        for (String[] s : Sites.ALL) seen.add(Data.host(s[1]));
        int n = 0; for (String s : seen) { if (s.isEmpty()) continue; if (n++ == 9) break; fl.addView(chip(s, null, () -> open(s)), new ViewGroup.LayoutParams(-2, px(56))); }
        p.addView(fl, lp(-1, -2, 0, 26, 0, 0));
        cover(p, fp(1500, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 60, 0, 0), false);
        e.requestFocus(); e.postDelayed(() -> { if (e.isAttachedToWindow()) keyboard(e, true); }, 200);
    }
    EditText field() {
        EditText e = new EditText(this);
        e.setHint("Например: rutube.ru или прогноз погоды"); e.setTextSize(0, 27 * k); e.setTypeface(tf[1]); e.setSingleLine(); e.setPadding(px(32), 0, px(32), 0);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI); e.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI); e.setShowSoftInputOnFocus(false);
        View.OnFocusChangeListener f = (v, on) -> { e.setBackground(on ? round(c("fbg"), 0, 0, 38) : glass(38)); e.setTextColor(on ? c("ffg") : c("ink")); e.setHintTextColor(on ? c("ffg2") : c("mute")); };
        f.onFocusChange(e, false); e.setOnFocusChangeListener(f);
        e.setOnClickListener(v -> keyboard(e, true));
        e.setOnEditorActionListener((v, a, ev) -> { if (a == EditorInfo.IME_ACTION_GO || ev != null && ev.getAction() == KeyEvent.ACTION_DOWN) { String q = v.getText().toString(); if (!q.trim().isEmpty()) open(q); } return true; });
        return e;
    }
    void keyboard(View v, boolean on) { InputMethodManager m = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); if (on) { v.requestFocus(); m.showSoftInput(v, InputMethodManager.SHOW_FORCED); } else m.hideSoftInputFromWindow(v.getWindowToken(), 0); }

    // ---------------------------------------------------------------- VPN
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
    String back;     // the tile a page was opened from
    String later;    // a page waiting for the VPN

    boolean ru() { return "RU".equals(vpn.country) && !"wait".equals(Tunnel.state) && !"err".equals(Tunnel.state); }
    String vpnState() {
        if ("wait".equals(Tunnel.state)) return "Подключаю VPN…";
        if ("err".equals(Tunnel.state)) return "VPN не отвечает";
        return vpn.country.isEmpty() ? (vpn.failed ? "Нет связи" : "Проверяю…") : "RU".equals(vpn.country) ? "Россия" : new Locale("", vpn.country).getDisplayCountry(new Locale("ru"));
    }
    String vpnTitle() { Servers.S n = Tunnel.now; return vpnState() + ("on".equals(Tunnel.state) && n != null ? ", сервер: " + n.city : vpn.other() ? ", включён VPN другого приложения" : ""); }
    void showVpn() {
        vpnText.setText(vpnState()); dot.setColor(ru() ? GREEN : AMBER);
        if ("VPN".equals(panel)) again.run(); else if (setCol != null && "vpn".equals(set) && !webShown()) fillSet(true);
    }
    Intent norka() { Intent g = getPackageManager().getLeanbackLaunchIntentForPackage(Vpn.NORKA); return g != null ? g : getPackageManager().getLaunchIntentForPackage(Vpn.NORKA); }
    void vpnSheet() {
        LinearLayout l = openSheet("VPN"); again = () -> { View f = l.findFocus(); String id = f == null ? null : (String) f.getTag(R_ID); l.removeAllViews(); quickVpn(l); focusSheet(l, id); };
        quickVpn(l); focusSheet(l, null);
    }
    void quickVpn(LinearLayout l) {
        boolean on = d.on("vpn", true) && !"off".equals(Tunnel.state);
        wide(l, quick("shield", "VPN в браузере", on ? vpnTitle() : "Выключен", on, "q-on", () -> { if (on) vpnOff(); else vpnOn(); if (!"VPN".equals(panel)) return; again.run(); }));
        wide(l, quick("globe", "Сервер", Tunnel.pick == null ? "Самый быстрый" : "Выбран вручную", false, "q-srv", this::serverSheet));
        Intent g = norka(); if (g != null) wide(l, quick("src", "Норка", "VPN на весь телевизор", false, "q-nor", () -> { closeSheet(); startActivity(g); }));
        l.addView(para(NOTE, 20, c("dim")), lp(-1, -2, 6, 8, 6, 0));
    }
    void serverSheet() {
        LinearLayout l = openSheet("Серверы");
        line(l, "Самый быстрый", Tunnel.pick == null ? "Выбран" : "", "auto", () -> { Tunnel.pick = null; closeSheet(); vpnOn(); });
        focusSheet(l, null);
        new Thread(() -> { List<Servers.S> a = new Servers(this).list(Tunnel.under(this), false); h.post(() -> {
            if (!l.isAttachedToWindow()) return;
            if (a.isEmpty()) l.addView(text("Список сейчас недоступен", 22, 0, c("mute")), lp(-1, -2, 28, 14, 0, 0));
            for (Servers.S x : a) line(l, x.city, Tunnel.now != null && x.name.equals(Tunnel.now.name) ? "Сейчас" : x.info, x.name, () -> { Tunnel.pick = x.name; closeSheet(); vpnOn(); });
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
        if (!webShown()) back = lastId;
        if (web == null) makeWeb();
        if (sheet.getVisibility() == View.VISIBLE) closeSheet();
        webBox.setVisibility(View.VISIBLE); home.setVisibility(View.GONE);
        fresh = true; later = null; web.requestFocus();
        if ("wait".equals(Tunnel.state) || "err".equals(Tunnel.state)) { later = address(q); web.loadDataWithBaseURL(null, "<body style='background:#2a070c;color:#F3E6BD;font:26px sans-serif;display:flex;height:95vh;align-items:center;justify-content:center'>Подключаю VPN, страница откроется сама…", "text/html", "utf-8", null); }
        else web.loadUrl(address(q)); cur.wake();
    }
    boolean fresh;   // the first page after home: Back leads home, not to the page before it

    void goHome() {
        if (full != null) exitFull();
        hideBar(); snap();
        later = null;
        if (web != null) { web.stopLoading(); web.loadUrl("about:blank"); fresh = true; }
        webBox.setVisibility(View.GONE); home.setVisibility(View.VISIBLE);
        render(back == null ? "" : back);
    }

    void setPrivate(boolean on) {
        priv = on;
        privBtn.setActivated(on); repaint(privBtn); if ("home".equals(tab)) render(null);
        toast(on ? "Приватный режим: история не сохраняется" : "Приватный режим выключен, его входы и cookie стёрты");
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
                if (!u.startsWith("http") || !webShown()) return;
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
        String u = web.getUrl() == null ? "" : web.getUrl(); boolean m = d.has("marks", u);
        Ui.Nav l = hbox(); l.miss = null; l.setPadding(px(20), px(16), px(34), px(16)); l.setBackground(round(c("sheet"), c("line"), 1, 46));
        TextView t = text(Data.host(u), 24, 2, c("ink")); t.setWidth(px(270));
        Object[][] b = {{"home", "На главную", (Runnable) this::goHome}, {"back", "Назад", (Runnable) () -> { if (web.canGoBack()) web.goBack(); }}, {"fwd", "Вперёд", (Runnable) () -> { if (web.canGoForward()) web.goForward(); }}, {"reload", "Обновить", (Runnable) () -> web.reload()},
                {"star", m ? "Убрать из закладок" : "В закладки", (Runnable) () -> { if (m) d.remove("marks", u); else d.add("marks", web.getTitle(), u, 200); toast(m ? "Убрано из закладок" : "Добавлено в закладки"); }}, {"zoom", "Размер текста", (Runnable) () -> zoom(true)},
                {"search", "Поиск", (Runnable) this::searchSheet}, {"mic", "Голосом", (Runnable) this::voice}, {"shield", "VPN", (Runnable) this::vpnSheet}, {"gear", "Настройки", (Runnable) this::settings}};
        for (Object[] x : b) {
            View v = ccBtn((String) x[0], null, () -> { hideBar(); ((Runnable) x[2]).run(); });
            if (m && "star".equals(x[0])) { v.setActivated(true); repaint(v); }
            View.OnFocusChangeListener o = v.getOnFocusChangeListener(); v.setOnFocusChangeListener((y, f) -> { o.onFocusChange(y, f); if (f) t.setText((String) x[1]); });
            l.addView(v, lp(60, 60, l.getChildCount() == 0 ? 0 : 16, 0, 0, 0));
        }
        l.addView(t, lp(-2, -2, 28, 0, 0, 0));
        bar = l; webBox.addView(l, fp(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 60));
        l.setAlpha(0); l.setTranslationY(px(10)); l.animate().alpha(1).translationY(0).setDuration(160).setInterpolator(dec).start(); l.getChildAt(0).requestFocus();
    }
    void hideBar() { if (bar != null) { webBox.removeView(bar); bar = null; if (web != null) web.requestFocus(); } }
    void zoom(boolean say) { int z = d.num("zoom", 100); z = z >= 175 ? 75 : z + 25; d.num("zoom", z, true); if (web != null) web.getSettings().setTextZoom(z); if (say) toast("Размер текста " + z + "%"); }

    void voice() {
        try { startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU"), VOICE); }
        catch (Exception e) { toast("Голосовой ввод на телевизоре недоступен"); }
    }
    @Override protected void onActivityResult(int q, int r, Intent i) { if (q == ALLOW) { if (r == RESULT_OK) vpnOn(); else { d.set("vpn", false); vpn.check(); toast("VPN выключен. Включить его можно в меню VPN слева вверху."); } return; } if (q == VOICE && r == RESULT_OK && i != null) { List<String> l = i.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS); if (l != null && !l.isEmpty()) open(l.get(0)); } }

    // ---------------------------------------------------------------- remote
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int c = e.getKeyCode(); boolean down = e.getAction() == KeyEvent.ACTION_DOWN, first = down && e.getRepeatCount() == 0;
        if (down) Ui.Slide.fast = e.getRepeatCount() > 1;
        Runnable r = c == KeyEvent.KEYCODE_PROG_RED ? this::voice : c == KeyEvent.KEYCODE_PROG_GREEN ? () -> tabFromKey("marks") : c == KeyEvent.KEYCODE_PROG_YELLOW ? () -> tabFromKey("hist") : c == KeyEvent.KEYCODE_PROG_BLUE ? () -> zoom(true) : null;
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
    void tabFromKey(String t) { closeSheet(); mark(t); back = null; if (webShown()) goHome(); else render(null); tabView().requestFocus(); }

    @Override public void onBackPressed() {
        if (sheet.getVisibility() == View.VISIBLE) closeSheet();
        else if (bar != null) hideBar();
        else if (full != null) exitFull();
        else if (webShown()) { if (web != null && web.canGoBack() && !fresh) web.goBack(); else goHome(); }
        else if (page.hasFocus() && page.goal > 0 || !"home".equals(tab)) { if (page.hasFocus()) { tabView().requestFocus(); page.to(0, false); } else { mark("home"); render(null); tabView().requestFocus(); } }
        else super.onBackPressed();
    }
}
