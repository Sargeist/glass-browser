package dev.glassbrowser.tv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.FocusFinder;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Small view helpers shared with Glass Launcher. */
final class Ui {
    private Ui() { }

    static int col(String s, int def) {
        if (s == null) return def;
        s = s.trim();
        try {
            if (s.startsWith("#")) {
                if (s.length() == 4) s = "#" + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2) + s.charAt(3) + s.charAt(3);
                return Color.parseColor(s);
            }
            if (s.startsWith("rgb")) {
                String[] p = s.substring(s.indexOf('(') + 1, s.indexOf(')')).split(",");
                int r = Math.round(Float.parseFloat(p[0].trim())), g = Math.round(Float.parseFloat(p[1].trim())), b = Math.round(Float.parseFloat(p[2].trim()));
                float a = p.length > 3 ? Float.parseFloat(p[3].trim()) : 1f;
                return Color.argb(Math.round(a * 255), r, g, b);
            }
        } catch (Exception ignored) { }
        return def;
    }

    static int alpha(int c, float a) { return Color.argb(Math.round(Color.alpha(c) * a), Color.red(c), Color.green(c), Color.blue(c)); }

    /** A FrameLayout whose children may be as long as they need along one axis (rows, scrolling pages). */
    static class Free extends FrameLayout {
        final boolean horiz;
        Free(Context c, boolean horiz) { super(c); this.horiz = horiz; setClipChildren(false); setClipToPadding(false); }
        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
            setMeasuredDimension(w, h);
            int un = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            for (int i = 0; i < getChildCount(); i++) {
                View ch = getChildAt(i);
                ViewGroup.LayoutParams lp = ch.getLayoutParams();
                int cw, chh;
                if (horiz) {
                    cw = lp.width >= 0 ? MeasureSpec.makeMeasureSpec(lp.width, MeasureSpec.EXACTLY) : un;
                    chh = lp.height >= 0 ? MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY) : MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
                } else {
                    cw = lp.width >= 0 ? MeasureSpec.makeMeasureSpec(lp.width, MeasureSpec.EXACTLY) : MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY);
                    chh = lp.height >= 0 ? MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY) : un;
                }
                ch.measure(cw, chh);
            }
        }
    }

    /** Lays children left to right and wraps, with gaps (chips). */
    static class Flow extends ViewGroup {
        int gx, gy;
        Flow(Context c, int gx, int gy) { super(c); this.gx = gx; this.gy = gy; setClipChildren(false); }
        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), x = 0, y = 0, lh = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE) continue;
                LayoutParams lp = c.getLayoutParams();
                c.measure(lp.width >= 0 ? MeasureSpec.makeMeasureSpec(lp.width, MeasureSpec.EXACTLY) : MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST),
                        lp.height >= 0 ? MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY) : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                if (x > 0 && x + c.getMeasuredWidth() > w) { x = 0; y += lh + gy; lh = 0; }
                x += c.getMeasuredWidth() + gx;
                lh = Math.max(lh, c.getMeasuredHeight());
            }
            setMeasuredDimension(w, y + lh);
        }
        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            int w = r - l, x = 0, y = 0, lh = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE) continue;
                if (x > 0 && x + c.getMeasuredWidth() > w) { x = 0; y += lh + gy; lh = 0; }
                c.layout(x, y, x + c.getMeasuredWidth(), y + c.getMeasuredHeight());
                x += c.getMeasuredWidth() + gx;
                lh = Math.max(lh, c.getMeasuredHeight());
            }
        }
    }

    static void clipRound(View v, final float r) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) { o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r); }
        });
        v.setClipToOutline(true);
    }

    /** Linear gradient at an angle (CSS degrees), for the gloss on a focused tile and the screen shades. */
    static final class Lin extends Drawable {
        final int[] cs; final float[] pos; final float deg; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG); float radius;
        Lin(float deg, int[] cs, float[] pos, float radius) { this.deg = deg; this.cs = cs; this.pos = pos; this.radius = radius; }
        @Override protected void onBoundsChange(Rect b) {
            double a = Math.toRadians(deg);
            float w = b.width(), h = b.height(), dx = (float) Math.sin(a), dy = (float) -Math.cos(a);
            float len = Math.abs(w * dx) + Math.abs(h * dy);
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            p.setShader(new LinearGradient(cx - dx * len / 2, cy - dy * len / 2, cx + dx * len / 2, cy + dy * len / 2, cs, pos, Shader.TileMode.CLAMP));
        }
        @Override public void draw(Canvas c) { Rect b = getBounds(); if (radius > 0) c.drawRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, p); else c.drawRect(b, p); }
        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static Bitmap glowBmp;
    /** A soft white blob, tinted per app; drawn once, scaled by the view (smooth on the TV, unlike blurred shadows). */
    static Bitmap glow() {
        if (glowBmp != null) return glowBmp;
        int w = 300, h = 208;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        float[] st = {0f, .2f, .4f, .6f, .78f, .9f, 1f};
        float[] al = {.9f, .85f, .7f, .45f, .2f, .07f, 0f};
        int[] cs = new int[st.length];
        for (int i = 0; i < st.length; i++) cs[i] = Color.argb(Math.round(al[i] * 255), 255, 255, 255);
        c.save();
        c.translate(150, 104);
        c.scale(136f / 92f, 1f);
        p.setShader(new RadialGradient(0, 0, 92, cs, st, Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, 92, p);
        c.restore();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        int s = 24680;
        for (int i = 0; i < px.length; i++) {
            int a = px[i] >>> 24;
            if (a == 0) continue;
            s ^= s << 13; s ^= s >>> 17; s ^= s << 5;
            a = Math.max(0, Math.min(255, a + ((s >>> 8) & 3) - 1));
            px[i] = (a << 24) | 0xFFFFFF;
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
        glowBmp = b;
        return b;
    }

    /** Where the focus goes when a container has nothing further in that direction; null hands the search to the parent. */
    interface Miss { View at(View from, int dir); }

    static View next(ViewGroup g, View f, int dir) { View n = FocusFinder.getInstance().findNextFocus(g, f, dir); return n == f ? null : n; }

    /** A line or column that keeps the focus inside itself unless told otherwise. */
    static class Nav extends LinearLayout {
        Miss miss;
        Nav(Context c, boolean vertical) { super(c); setOrientation(vertical ? VERTICAL : HORIZONTAL); setClipChildren(false); setClipToPadding(false); }
        @Override public View focusSearch(View f, int dir) {
            View n = next(this, f, dir);
            if (n != null) return n;
            if (miss == null) return f;
            n = miss.at(f, dir);
            return n != null ? n : super.focusSearch(f, dir);
        }
    }

    /**
     * Slides its only child under the focus like the launcher: the focus walks freely and the content moves only near an edge.
     * It scrolls for real (not by translation), so the system focus search sees true positions.
     */
    static class Slide extends Free {
        static boolean fast;
        final int m1, m2;
        int goal; Miss miss; Runnable moved;
        private boolean laid; private View last; private ValueAnimator an;
        /** Horizontal: m1 is the side padding. Vertical: room kept above and below the focused block. */
        Slide(Context c, boolean horiz, int m1, int m2) { super(c, horiz); this.m1 = m1; this.m2 = m2; }

        @Override public void requestChildFocus(View child, View focused) { super.requestChildFocus(child, focused); last = focused; if (laid) aim(focused, false); }
        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            super.onLayout(ch, l, t, r, b);
            if (!laid) { laid = true; if (last != null) aim(last, true); }
        }
        private void aim(View f, boolean now) {
            if (getChildCount() == 0) return;
            int a = 0;
            if (horiz) {
                for (View v = f; v != this; v = (View) v.getParent()) a += v.getLeft();
                int w = f.getWidth(), m = Math.round(w * .5f), t = goal;
                if (a - m1 - m < t) t = a - m1 - m; else if (a + w + m > t + getWidth() - m1) t = a + w + m - getWidth() + m1;
                to(t, now);
            } else {
                View box = f;
                for (View v = f; v != this; v = (View) v.getParent()) { if ("hero".equals(v.getTag())) { to(0, now); return; } if ("box".equals(v.getTag())) box = v; }
                for (View v = box; v != this; v = (View) v.getParent()) a += v.getTop();
                int bot = a + box.getHeight(), t = goal;
                if (a - m1 < t) t = a - m1; else if (bot + m2 > t + getHeight()) t = Math.min(a - m1, bot + m2 - getHeight());
                to(t, now);
            }
        }
        void to(int t, boolean now) {
            View c = getChildAt(0);
            t = Math.max(0, Math.min(t, horiz ? c.getMeasuredWidth() - getWidth() : c.getMeasuredHeight() - getHeight()));
            if (t == goal && !now) return;
            goal = t;
            if (moved != null) moved.run();
            if (an != null) an.cancel();
            if (now) { if (horiz) setScrollX(t); else setScrollY(t); return; }
            an = ValueAnimator.ofInt(horiz ? getScrollX() : getScrollY(), t);
            an.setDuration(fast ? 130 : 300);
            an.setInterpolator(new PathInterpolator(.2f, .75f, .25f, 1f));
            an.addUpdateListener(x -> { int v = (int) x.getAnimatedValue(); if (horiz) setScrollX(v); else setScrollY(v); });
            an.start();
        }
        @Override public View focusSearch(View f, int dir) {
            boolean side = dir == FOCUS_LEFT || dir == FOCUS_RIGHT;
            if (horiz && !side) return super.focusSearch(f, dir);
            View n = next(this, f, dir);
            if (n != null) return n;
            if (horiz) return f;
            n = miss == null ? null : miss.at(f, dir);
            return n != null ? n : f;
        }
    }
}
