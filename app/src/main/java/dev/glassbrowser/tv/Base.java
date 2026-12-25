package dev.glassbrowser.tv;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The look of Glass Launcher: its colours, type, buttons, tiles, rows and focus effects. Sizes are in 1920x1080 units. */
abstract class Base extends Activity {
    static final int TILE_W = 304, TILE_H = 172, GAP = 28, DIAL = 132, PAGE_H = 218, SIDE = 72, GREEN = 0xFF34C759, AMBER = 0xFFFFCC00;
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService io = Executors.newSingleThreadExecutor();
    final Interpolator easeF = new PathInterpolator(.25f, .8f, .3f, 1f), dec = new DecelerateInterpolator(1.6f);
    final Typeface[] tf = new Typeface[4];
    float k;
    JSONObject th = new JSONObject();
    String lastId;                       // the last focused item of a page, to come back to it

    /** Repaints a view for its focused or resting state. */
    interface Look { void on(boolean focused); }

    void initLook(int wall) {
        k = getResources().getDisplayMetrics().widthPixels / 1920f;
        for (int i = 0; i < 4; i++) if (tf[i] == null) tf[i] = Typeface.createFromAsset(getAssets(), "fonts/inter_" + (4 + i) + "00.ttf");
        try { th = new JSONObject(Themes.ALL).getJSONObject(String.valueOf(wall)); } catch (Exception e) { throw new RuntimeException(e); }
    }

    // ---------------------------------------------------------------- basics
    int px(float v) { return Math.round(v * k); }
    private int side(float v) { return v < 0 && v >= -2 ? (int) v : px(v); }
    int c(String n) { return Ui.col(th.optString(n, null), Color.WHITE); }
    GradientDrawable round(int fill, int stroke, float sw, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(px(r));
        if (stroke != 0) g.setStroke(Math.max(1, px(sw)), stroke);
        return g;
    }
    GradientDrawable glass(float r) { return round(c("glite"), c("line"), 1, r); }
    TextView text(String s, float size, int wt, int col) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(0, size * k); t.setTypeface(tf[wt]); t.setTextColor(col);
        t.setIncludeFontPadding(false); t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END); t.setLetterSpacing(-0.011f); t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    TextView para(String s, float size, int col) { TextView t = text(s, size, 0, col); t.setSingleLine(false); t.setEllipsize(null); t.setLineSpacing(0, 1.25f); return t; }
    ImageView icon(String n, int tint) {
        ImageView v = new ImageView(this);
        v.setImageResource(getResources().getIdentifier("ic_" + n, "drawable", getPackageName()));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        tint(v, tint);
        return v;
    }
    static void tint(ImageView v, int col) { v.setColorFilter(col, PorterDuff.Mode.SRC_IN); }
    Ui.Nav hbox() { Ui.Nav l = new Ui.Nav(this, false); l.miss = (f, d) -> null; l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    Ui.Nav vbox() { Ui.Nav l = new Ui.Nav(this, true); l.miss = (f, d) -> null; return l; }
    FrameLayout frame() { FrameLayout f = new FrameLayout(this); f.setClipChildren(false); f.setClipToPadding(false); return f; }
    View space() { return new View(this); }
    LinearLayout.LayoutParams lp(float w, float hh) { return new LinearLayout.LayoutParams(side(w), side(hh)); }
    LinearLayout.LayoutParams lp(float w, float hh, float l, float t, float r, float b) { LinearLayout.LayoutParams p = lp(w, hh); p.setMargins(px(l), px(t), px(r), px(b)); return p; }
    LinearLayout.LayoutParams fill(float hh) { return new LinearLayout.LayoutParams(0, side(hh), 1); }
    FrameLayout.LayoutParams fp(float w, float hh, int g, float l, float t, float r, float b) { FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(side(w), side(hh), g); p.setMargins(px(l), px(t), px(r), px(b)); return p; }
    private FrameLayout.LayoutParams around(float l, float t, float r, float b) { return fp(-1, -1, Gravity.TOP | Gravity.START, -l, -t, -r, -b); }
    private ImageView glowView(int col) {
        ImageView g = new ImageView(this);
        g.setImageBitmap(Ui.glow()); g.setScaleType(ImageView.ScaleType.FIT_XY); tint(g, col); g.setAlpha(0f);
        return g;
    }

    // ---------------------------------------------------------------- focus
    /** Makes a view selectable: grows, glows and is repainted by the look while focused. */
    <T extends View> T act(T v, String id, float zoom, View glow, Look look, Runnable r) {
        v.setFocusable(true);
        v.setOnClickListener(x -> r.run());
        look.on(false);
        v.setOnFocusChangeListener((x, f) -> {
            if (f && id != null) lastId = id;
            look.on(f);
            int ms = Ui.Slide.fast ? 100 : 200;
            v.animate().scaleX(f ? zoom : 1).scaleY(f ? zoom : 1).setDuration(ms).setInterpolator(easeF).start();
            if (glow != null) glow.animate().alpha(f ? 1 : 0).setDuration(ms).start();
        });
        v.setTag(R_ID, id);
        return v;
    }
    static final int R_ID = 0x7f7f0001;
    static View byId(View v, String id) {
        if (id == null) return null;
        if (id.equals(v.getTag(R_ID))) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { View r = byId(((ViewGroup) v).getChildAt(i), id); if (r != null) return r; }
        return null;
    }
    /** The first thing in a container that can take the focus. */
    static View first(View v) {
        if (v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v.isFocusable()) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { View r = first(((ViewGroup) v).getChildAt(i)); if (r != null) return r; }
        return null;
    }
    static void repaint(View v) { if (v.getOnFocusChangeListener() != null) v.getOnFocusChangeListener().onFocusChange(v, v.isFocused()); }

    // ---------------------------------------------------------------- buttons
    /** Round button of the top bar; an activated one stays lit. */
    View ccBtn(String ic, String id, Runnable r) {
        FrameLayout f = frame(), face = frame();
        ImageView g = glowView(0x80F3E6BD), iv = icon(ic, c("ink"));
        tint(g, Ui.alpha(c("fbg"), .5f));
        f.addView(g, around(18, 18, 18, 18));
        face.addView(iv, fp(28, 28, Gravity.CENTER, 0, 0, 0, 0));
        f.addView(face, fp(-1, -1, 0, 0, 0, 0, 0));
        return act(f, id, 1.04f, g, on -> {
            boolean lit = on || f.isActivated();
            face.setBackground(lit ? round(c("fbg"), 0, 0, 30) : glass(30));
            tint(iv, lit ? c("ffg") : c("ink"));
        }, r);
    }

    View button(String ic, String label, String id, boolean pri, Runnable r) {
        FrameLayout cell = frame();
        LinearLayout b = hbox();
        b.setPadding(px(34), 0, px(34), 0);
        ImageView iv = icon(ic, c("ink"));
        b.addView(iv, lp(24, 24));
        TextView t = text(label, 24, 2, c("ink"));
        b.addView(t, lp(-2, -2, 12, 0, 0, 0));
        ImageView g = null;
        if (pri) { g = glowView(c("priglow")); cell.addView(g, around(26, 4, 26, 30)); }
        cell.addView(b, fp(-2, -1, 0, 0, 0, 0, 0));
        return act(cell, id, 1.06f, g, on -> {
            if (pri) b.setBackground(on ? round(c("prion"), c("prering"), 3, 34) : round(0, c("acc"), 2, 34));
            else b.setBackground(on ? round(c("secon"), 0, 0, 34) : round(0, c("btnline"), 2, 34));
            int col = on ? c(pri ? "prifg" : "seconfg") : c("ink");
            t.setTextColor(col); tint(iv, col);
        }, r);
    }

    /** The address bar: what is typed or open now, and a hint on the right. */
    View omnibox(String ic, String s, TextView hint, String id, Runnable r) {
        LinearLayout l = hbox();
        l.setPadding(px(24), 0, px(26), 0);
        ImageView iv = icon(ic, c("mute"));
        l.addView(iv, lp(26, 26));
        TextView t = text(s, 24, 1, c("mute"));
        LinearLayout.LayoutParams p = fill(-2); p.leftMargin = px(16);
        l.addView(t, p);
        if (hint != null) l.addView(hint, lp(-2, -2, 20, 0, 0, 0));
        return act(l, id, 1.01f, null, on -> {
            l.setBackground(on ? round(c("fbg"), 0, 0, 30) : round(0x4D000000, c("line"), 1.5f, 30));
            t.setTextColor(on ? c("ffg") : c("ink")); tint(iv, on ? c("ffg") : c("mute"));
        }, r);
    }

    /** A browser tab: rounded on top, the open one runs into the toolbar below it. */
    View tabView(String ic, String label, Runnable r, Look more) {
        LinearLayout l = hbox();
        l.setPadding(px(24), 0, px(30), 0);
        ImageView iv = icon(ic, c("mute"));
        l.addView(iv, lp(24, 24));
        TextView t = text(label, 22, 1, c("mute"));
        l.addView(t, lp(-2, -2, 13, 0, 0, 0));
        return act(l, null, 1, null, on -> {
            boolean cur = l.isActivated();
            GradientDrawable g = new GradientDrawable();
            float r2 = px(20);
            g.setCornerRadii(new float[]{r2, r2, r2, r2, 0, 0, 0, 0});
            g.setColor(on ? c("fbg") : cur ? chrome() : 0x14FFFFFF);
            l.setBackground(g);
            int col = on ? c("ffg") : cur ? c("ink") : c("mute");
            t.setTextColor(col); t.setTypeface(tf[cur ? 2 : 1]); tint(iv, col);
            more.on(on);
        }, r);
    }
    /** Toolbar colour: the theme's panel, a step lighter and opaque. */
    int chrome() { int s = c("sheet"), k = c("fbg"); return Color.rgb((Color.red(s) * 9 + Color.red(k)) / 10, (Color.green(s) * 9 + Color.green(k)) / 10, (Color.blue(s) * 9 + Color.blue(k)) / 10); }

    View chip(String label, String id, Runnable r) {
        TextView t = text(label, 22, 2, c("ink"));
        t.setGravity(Gravity.CENTER); t.setPadding(px(26), 0, px(26), 0); t.setMaxWidth(px(420)); t.setMinHeight(px(56));
        return act(t, id, 1.06f, null, on -> { t.setBackground(round(on ? c("fbg") : c("chip"), t.isActivated() && !on ? c("fbg") : 0, 2, 28)); t.setTextColor(on ? c("ffg") : c("ink")); }, r);
    }

    /** Settings line: name, value, arrow. Selected one keeps a light plate. */
    View srow(String label, String value, String id, Runnable r) {
        LinearLayout l = hbox();
        l.setPadding(px(28), 0, px(28), 0);
        TextView a = text(label, 25, 1, c("ink")), b = text(value == null ? "" : value, 25, 1, c("mute"));
        b.setMaxWidth(px(420));
        ImageView ch = icon("chev", c("mute"));
        l.addView(a, fill(-2)); l.addView(b, lp(-2, -2, 20, 0, 0, 0)); l.addView(ch, lp(22, 22, 12, 0, 0, 0));
        return act(l, id, 1.015f, null, on -> {
            l.setBackground(on ? round(c("fbg"), 0, 0, 18) : l.isActivated() ? round(c("tabcur"), 0, 0, 18) : null);
            a.setTextColor(on ? c("ffg") : c("ink")); b.setTextColor(on ? 0x8C000000 : c("mute")); tint(ch, on ? 0x8C000000 : c("mute"));
        }, r);
    }

    /** Wide tile of the control panel: round icon, name, state. */
    View quick(String ic, String label, String small, boolean lit, String id, Runnable r) {
        LinearLayout t = hbox();
        t.setPadding(px(22), 0, px(22), 0);
        FrameLayout q = frame();
        ImageView iv = icon(ic, c("ink"));
        q.addView(iv, fp(28, 28, Gravity.CENTER, 0, 0, 0, 0));
        t.addView(q, lp(54, 54));
        LinearLayout tx = vbox();
        TextView a = text(label, 21, 2, c("ink")), b = text(small, 19, 0, c("mute"));
        tx.addView(a, lp(-1, 28)); tx.addView(b, lp(-1, 26));
        LinearLayout.LayoutParams p = fill(-2); p.leftMargin = px(18);
        t.addView(tx, p);
        return act(t, id, 1.03f, null, on -> {
            t.setBackground(round(on ? c("fbg") : 0x1AFFFFFF, 0, 0, 30));
            a.setTextColor(on ? c("ffg") : c("ink")); b.setTextColor(on ? c("ffg2") : c("mute"));
            q.setBackground(round(on ? Color.BLACK : lit ? Color.WHITE : 0x29FFFFFF, 0, 0, 27));
            tint(iv, on ? Color.WHITE : lit ? Color.BLACK : c("ink"));
        }, r);
    }

    // ---------------------------------------------------------------- tiles
    /** Ring, coloured glow and gloss around a card, as on the launcher's apps. */
    private FrameLayout tile(FrameLayout card, float w, float hh, int glow, String id, Runnable r) {
        FrameLayout cell = frame();
        ImageView g = glowView(glow);
        cell.addView(g, around(74 * w / 304, 46 * hh / 172, 74 * w / 304, 96 * hh / 172));
        View ring = new View(this), gloss = new View(this);
        ring.setBackground(round(0, c("fbg"), 3, 27));
        cell.addView(ring, fp(-1, hh + 6, 0, -3, -3, -3, 0));
        Ui.clipRound(card, px(24));
        gloss.setBackground(new Ui.Lin(115, new int[]{0x38FFFFFF, 0}, new float[]{0, .4f}, 0));
        card.addView(gloss, fp(-1, -1, 0, 0, 0, 0, 0));
        cell.addView(card, fp(-1, hh, 0, 0, 0, 0, 0));
        return act(cell, id, 1.08f, g, on -> { ring.setVisibility(on ? View.VISIBLE : View.INVISIBLE); gloss.setVisibility(on ? View.VISIBLE : View.INVISIBLE); }, r);
    }

    static boolean light(int col) { return Color.red(col) * 3 + Color.green(col) * 6 + Color.blue(col) > 1700; }

    /** Speed-dial icon: a coloured square with the site's logo, its name below. */
    View dial(String[] s, String id, Runnable r) {
        int bg = Color.parseColor(s[3]);
        FrameLayout card = new FrameLayout(this);
        card.setBackground(new ColorDrawable(bg));
        ImageView iv = new ImageView(this);
        iv.setImageResource(getResources().getIdentifier("s_" + s[2], "drawable", getPackageName()));
        boolean bleed = " rutube smotrim okko kion ntv ozon ".contains(" " + s[2] + " ");   // logos drawn to the edge of the square
        card.addView(iv, bleed ? fp(-1, -1, 0, 0, 0, 0, 0) : fp(88, 88, Gravity.CENTER, 0, 0, 0, 0));
        FrameLayout cell = tile(card, DIAL, DIAL, Ui.alpha(Color.parseColor(s[4]), .8f), id, r);
        TextView t = text(s[0], 21, 1, c("ink"));
        t.setGravity(Gravity.CENTER);
        cell.addView(t, fp(DIAL + 56, 30, Gravity.TOP | Gravity.CENTER_HORIZONTAL, -28, DIAL + 14, -28, 0));
        return cell;
    }

    /** A visited page as a small browser window: a title bar with the site's icon, the page below. */
    View pageTile(String title, String sub, File shot, File fav, String logo, String id, Runnable r) {
        LinearLayout win = new LinearLayout(this);
        win.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL); bar.setPadding(px(16), 0, px(16), 0); bar.setBackgroundColor(c("fbg"));
        ImageView f = new ImageView(this);
        if (logo != null) f.setImageResource(getResources().getIdentifier("s_" + logo, "drawable", getPackageName()));
        else if (fav.exists()) load(f, fav);
        else { f.setImageResource(getResources().getIdentifier("ic_globe", "drawable", getPackageName())); tint(f, c("ffg")); }
        Ui.clipRound(f, px(6));
        bar.addView(f, lp(26, 26));
        TextView t = text(title, 19, 2, c("ffg"));
        LinearLayout.LayoutParams p = fill(-2); p.leftMargin = px(11);
        bar.addView(t, p);
        win.addView(bar, lp(-1, 46));
        FrameLayout pic = new FrameLayout(this);
        pic.setBackgroundColor(0xFF1C1C1E);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (shot.exists()) load(iv, shot);
        else { iv.setImageResource(getResources().getIdentifier("ic_globe", "drawable", getPackageName())); iv.setScaleType(ImageView.ScaleType.FIT_CENTER); iv.setPadding(0, px(48), 0, px(48)); tint(iv, 0x40FFFFFF); }
        pic.addView(iv, fp(-1, -1, 0, 0, 0, 0, 0));
        TextView u = text(sub, 17, 1, Color.WHITE);
        u.setPadding(px(12), 0, px(12), 0); u.setBackground(round(0xB3000000, 0, 0, 14));
        pic.addView(u, fp(-2, 28, Gravity.BOTTOM | Gravity.START, 12, 0, 12, 12));
        win.addView(pic, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout card = new FrameLayout(this);
        card.addView(win, fp(-1, -1, 0, 0, 0, 0, 0));
        return tile(card, TILE_W, PAGE_H, c("cardglow"), id, r);
    }
    void load(ImageView iv, File f) { io.execute(() -> { Bitmap b = Data.get(f); if (b != null) h.post(() -> iv.setImageBitmap(b)); }); }

    View wallTile(int idx, boolean sel, String id, Runnable r) {
        FrameLayout card = new FrameLayout(this);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        io.execute(() -> { Bitmap b = Wall.paint(idx, px(TILE_W), px(TILE_H)); h.post(() -> iv.setImageBitmap(b)); });
        card.addView(iv, fp(-1, -1, 0, 0, 0, 0, 0));
        View sh = new View(this);
        sh.setBackground(new Ui.Lin(180, new int[]{0, 0xB3000000}, new float[]{.45f, 1}, 0));
        card.addView(sh, fp(-1, -1, 0, 0, 0, 0, 0));
        card.addView(text(Themes.NAMES[idx], 22, 2, Color.WHITE), fp(-1, -2, Gravity.BOTTOM, 20, 0, 60, 20));
        if (sel) card.addView(icon("check", Color.WHITE), fp(26, 26, Gravity.BOTTOM | Gravity.END, 0, 0, 20, 20));
        return tile(card, TILE_W, TILE_H, c("cardglow"), id, r);
    }

    // ---------------------------------------------------------------- rows and grids
    LinearLayout section(LinearLayout col, String title) {
        LinearLayout sec = vbox();
        sec.setTag("box");
        TextView h2 = text(title, 28, 2, c("ink"));
        h2.setAlpha(.92f);
        sec.addView(h2, lp(-1, 40, SIDE, 0, SIDE, 0));
        Ui.Slide holder = new Ui.Slide(this, true, px(SIDE), 0);
        LinearLayout track = hbox();
        track.setPadding(px(SIDE), 0, px(SIDE), 0);
        holder.addView(track, new FrameLayout.LayoutParams(-2, px(PAGE_H)));
        sec.addView(holder, lp(-1, PAGE_H, 0, 24, 0, 24));
        col.addView(sec, lp(-1, -2, 0, 0, 0, 24));
        return track;
    }
    void addTile(LinearLayout track, View v) { track.addView(v, lp(TILE_W, PAGE_H, track.getChildCount() == 0 ? 0 : GAP, 0, 0, 0)); }

    final class Grid {
        final LinearLayout box; final int cols; final float w, hh, gap, vgap; LinearLayout line; int n;
        Grid(LinearLayout col, int cols, float w, float hh, float gap, float vgap) { box = vbox(); this.cols = cols; this.w = w; this.hh = hh; this.gap = gap; this.vgap = vgap; col.addView(box, lp(-1, -2)); }
        void add(View v) {
            if (n % cols == 0) { line = hbox(); box.addView(line, lp(-1, hh, 0, n == 0 ? 0 : vgap, 0, 0)); }
            line.addView(v, lp(w, hh, n++ % cols == 0 ? 0 : gap, 0, 0, 0));
        }
    }

    TextView title(String s) { TextView t = text(s, 60, 3, c("ink")); t.setLetterSpacing(-0.03f); return t; }
}
