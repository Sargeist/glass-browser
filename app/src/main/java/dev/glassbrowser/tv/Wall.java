package dev.glassbrowser.tv;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/** The wallpapers, painted the same way the page painted them (1920x1080 design, cover-fitted, dithered). */
final class Wall {
    private Wall() { }

    static synchronized Bitmap paint(int idx, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b);
        float k = Math.max(w / 1920f, h / 1080f);
        g.translate((w - 1920 * k) / 2, (h - 1080 * k) / 2);
        g.scale(k, k);
        if (idx == 6 || idx < 0 || idx > 4) cherry(g); else scene(g, idx);
        dither(b);
        return b;
    }

    private static int hex(String s) { return Color.parseColor(s); }
    private static int a(int c, float al) { return Color.argb(Math.round(Math.max(0, Math.min(1, al)) * 255), Color.red(c), Color.green(c), Color.blue(c)); }

    private static void soft(Canvas g, float cx, float cy, float rx, float ry, float rot, String col, float al, boolean screen) {
        float[][] st = {{0, 1}, {.18f, .86f}, {.36f, .6f}, {.54f, .34f}, {.72f, .14f}, {.86f, .045f}, {1, 0}};
        int c = hex(col);
        int[] cs = new int[st.length];
        float[] pos = new float[st.length];
        for (int i = 0; i < st.length; i++) { pos[i] = st[i][0]; cs[i] = a(c, al * st[i][1]); }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new RadialGradient(0, 0, 1, cs, pos, Shader.TileMode.CLAMP));
        if (screen) p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        g.save();
        g.translate(cx, cy);
        g.rotate(rot);
        g.scale(rx, ry);
        g.drawRect(-1, -1, 1, 1, p);
        g.restore();
    }

    private static void cherry(Canvas g) {
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new RadialGradient(700, 470, 1300, new int[]{hex("#AD2831"), hex("#8f1a23"), hex("#6e0f18"), hex("#3f070d")}, new float[]{0, .3f, .6f, 1}, Shader.TileMode.CLAMP));
        g.drawRect(-400, -400, 2320, 1480, p);
        soft(g, 1500, 300, 1150, 230, -28, "#D8973C", .5f, true);
        soft(g, 1350, 840, 1050, 220, 24, "#D8973C", .38f, true);
        soft(g, 300, 900, 950, 260, -50, "#FD9BB7", .3f, true);
        soft(g, 900, 110, 850, 240, 8, "#FD9BB7", .26f, true);
        soft(g, 160, 260, 760, 280, 30, "#D8973C", .34f, true);
        soft(g, 1750, 620, 700, 520, 0, "#3f070d", .7f, false);
        soft(g, 1180, 1060, 950, 300, -12, "#3f070d", .6f, false);
        soft(g, 620, 450, 560, 360, -20, "#D8973C", .75f, true);
        soft(g, 600, 440, 330, 210, -20, "#F3E6BD", .7f, true);
        soft(g, 560, 470, 700, 110, -38, "#F3E6BD", .32f, true);
        soft(g, 640, 430, 700, 100, 32, "#FD9BB7", .3f, true);
    }

    private static long seed;
    private static double rnd() { seed = seed * 16807 % 2147483647; return seed / 2147483647.0; }

    private static final String[][] SKY = {{"#101a2c", "#3a4a68", "#b88470", "#e7b48c"}, {"#03050a", "#0a1020", "#17223a", "#24324e"},
            {"#1b2746", "#566a99", "#d99c95", "#f4cfa9"}, {"#01040b", "#041422", "#08243a", "#0d2f3f"}, {"#161618", "#1c1c1f", "#242428", "#2c2c30"}};
    private static final String[] SUN = {"#ffd2a6", "#c9d6ff", "#ffe2b8", "#5effc4", "#888888"};
    private static final int[][] SXY = {{1380, 600}, {1380, 600}, {760, 640}, {900, 420}, {1380, 600}};
    private static final String[][] L = {{"#5f6a86", "#3f4963", "#262e42", "#141925", "#090c13"}, {"#26304a", "#1a2236", "#121828", "#0b0f1a", "#06080d"},
            null, {"#0d1a24", "#09131b", "#060d13", "#04080c", "#020406"}, null};

    private static void scene(Canvas g, int idx) {
        seed = 7 + idx;
        String[] sky = SKY[idx];
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, 1080, new int[]{hex(sky[0]), hex(sky[1]), hex(sky[2]), hex(sky[3])}, new float[]{0, .35f, .55f, .68f}, Shader.TileMode.CLAMP));
        g.drawRect(0, 0, 1920, 1080, p);
        int sun = hex(SUN[idx]);
        Paint sp = new Paint(Paint.DITHER_FLAG);
        sp.setShader(new RadialGradient(SXY[idx][0], SXY[idx][1], 560, new int[]{a(sun, .7f), a(sun, 0)}, null, Shader.TileMode.CLAMP));
        if (idx != 4) g.drawRect(0, 0, 1920, 1080, sp);
        int[][] R5 = {{560, 120, 6}, {620, 150, 10}, {700, 170, 14}, {790, 130, 10}, {900, 90, 6}};
        if (idx == 0) for (int i = 0; i < 5; i++) ridge(g, R5[i][0], R5[i][1], R5[i][2], L[0][i], false);
        if (idx == 1) {
            stars(g, 160);
            Paint m = new Paint(Paint.ANTI_ALIAS_FLAG);
            m.setColor(hex("#e9eeff"));
            g.drawCircle(1380, 250, 34, m);
            for (int i = 0; i < 5; i++) ridge(g, R5[i][0], R5[i][1], R5[i][2], L[1][i], false);
        }
        if (idx == 2) {
            Paint m = new Paint(Paint.ANTI_ALIAS_FLAG);
            m.setColor(a(hex("#fff1d6"), .95f));
            g.drawCircle(760, 600, 46, m);
            ridge(g, 640, 22, 3, "#3a3f63", true);
            Paint wp = new Paint(Paint.DITHER_FLAG);
            wp.setShader(new LinearGradient(0, 640, 0, 1080, new int[]{hex("#e0a99a"), hex("#4c5d86"), hex("#0c1326")}, new float[]{0, .25f, 1}, Shader.TileMode.CLAMP));
            g.drawRect(0, 640, 1920, 1080, wp);
            Paint rp = new Paint(Paint.ANTI_ALIAS_FLAG);
            for (int i = 0; i < 46; i++) {
                double y = 652 + i * i * .2, ww = (260 - i * 4) * (.6 + rnd() * .8);
                double x = 760 - ww / 2 + (rnd() - .5) * 60;
                rp.setColor(a(hex("#ffe9c9"), (float) (.5 - i * .009)));
                float yy = Math.round(y), xx = Math.round(x), w2 = Math.round(ww), hh = Math.round((2 + i * .08) * 10) / 10f;
                g.drawRoundRect(new RectF(xx, yy, xx + w2, yy + hh), 1, 1, rp);
            }
        }
        if (idx == 3) {
            stars(g, 220);
            for (int k = 0; k < 3; k++) {
                Path d = new Path();
                d.moveTo(0, 520 - k * 60);
                for (int x = 0; x <= 1920; x += 40) d.lineTo(x, Math.round(300 - k * 70 + 70 * Math.sin(x / 260.0 + k * 1.7) + 30 * Math.sin(x / 90.0 + k)));
                d.lineTo(1920, 620 - k * 60);
                for (int x = 1920; x >= 0; x -= 40) d.lineTo(x, Math.round(560 - k * 50 + 40 * Math.sin(x / 300.0 + k)));
                d.close();
                RectF bb = new RectF();
                d.computeBounds(bb, true);
                float op = .9f - k * .2f;
                Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
                ap.setShader(new LinearGradient(0, bb.top, 0, bb.bottom, new int[]{a(hex("#5effc4"), 0), a(hex("#3ee6b0"), .55f * op), a(hex("#1fb38a"), 0)}, new float[]{0, .6f, 1}, Shader.TileMode.CLAMP));
                g.drawPath(d, ap);
            }
            int[][] R3 = {{700, 90, 6}, {780, 120, 10}, {880, 80, 6}};
            for (int i = 0; i < 3; i++) ridge(g, R3[i][0], R3[i][1], R3[i][2], L[3][i + 1], false);
        }
        if (idx == 4) { sp.setAlpha(64); g.drawRect(0, 0, 1920, 1080, sp); }
    }

    private static void ridge(Canvas g, float base, float amp, float rough, String col, boolean sea) {
        double[] ph = {rnd() * 6, rnd() * 6, rnd() * 6};
        Path d = new Path();
        d.moveTo(0, sea ? 650 : 1080);
        d.lineTo(0, base);
        for (int x = 0; x <= 1920; x += 24) {
            double y = base - amp * (.55 * Math.sin(x / 420.0 + ph[0]) + .3 * Math.sin(x / 170.0 + ph[1]) + .15 * Math.sin(x / 60.0 + ph[2])) - rough * rnd();
            d.lineTo(x, Math.round(y * 10) / 10f);
        }
        d.lineTo(1920, 1080);
        d.close();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(hex(col));
        g.drawPath(d, p);
    }

    private static void stars(Canvas g, int n) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < n; i++) {
            float cx = Math.round(rnd() * 1920), cy = Math.round(rnd() * 560);
            float r = Math.round((rnd() * 1.4 + .3) * 10) / 10f;
            float op = Math.round((rnd() * .6 + .2) * 100) / 100f;
            p.setColor(a(Color.WHITE, op));
            g.drawCircle(cx, cy, r, p);
        }
    }

    /** Blur (by scaling down and back up), darkening and the screen shade, baked into the wallpaper once so the TV never redraws them per frame. */
    static Bitmap finish(Bitmap b, int blur, float dim) {
        int w = b.getWidth(), h = b.getHeight();
        if (blur > 0) {
            int f = Math.max(2, blur / 2);
            Bitmap s1 = Bitmap.createScaledBitmap(b, Math.max(1, w / f), Math.max(1, h / f), true);
            Bitmap s2 = Bitmap.createScaledBitmap(s1, Math.max(1, w / Math.max(1, f / 3)), Math.max(1, h / Math.max(1, f / 3)), true);
            Bitmap up = Bitmap.createScaledBitmap(s2, w, h, true);
            b = up.isMutable() ? up : up.copy(Bitmap.Config.ARGB_8888, true);
        }
        if (!b.isMutable()) b = b.copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(b);
        if (dim > 0) c.drawColor(Color.argb(Math.round(dim * 255), 0, 0, 0));
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x59000000, 0, 0, 0x8C000000, 0xDB000000}, new float[]{0, .16f, .38f, .62f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        dither(b);
        return b;
    }

    static void dither(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] row = new int[w];
        int s = 987654321;
        for (int y = 0; y < h; y++) {
            b.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                s ^= s << 13; s ^= s >>> 17; s ^= s << 5;
                int n = ((s >>> 8) & 3) - 1;
                if (n == 0) continue;
                int c = row[x];
                int r = clamp(((c >> 16) & 255) + n), gg = clamp(((c >> 8) & 255) + n), bb = clamp((c & 255) + n);
                row[x] = 0xFF000000 | (r << 16) | (gg << 8) | bb;
            }
            b.setPixels(row, 0, w, 0, y, w, 1);
        }
    }

    private static int clamp(int v) { return v < 0 ? 0 : v > 255 ? 255 : v; }
}
