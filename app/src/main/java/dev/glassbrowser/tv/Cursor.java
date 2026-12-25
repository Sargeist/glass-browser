package dev.glassbrowser.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

/** The pointer the remote's arrows move. It speeds up while an arrow is held, and scrolls the page at its edges. */
final class Cursor extends View implements Choreographer.FrameCallback {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final float k;
    private int dx, dy;
    private long last;
    private float speed;
    private boolean running;
    float x = -1, y;
    View target;

    Cursor(Context c, float k) {
        super(c);
        this.k = k;
        float s = 1.5f * k;
        arrow.moveTo(0, 0); arrow.lineTo(0, 26 * s); arrow.lineTo(6.5f * s, 20 * s); arrow.lineTo(11 * s, 30 * s); arrow.lineTo(15.5f * s, 28 * s); arrow.lineTo(11 * s, 18.5f * s); arrow.lineTo(19.5f * s, 18.5f * s); arrow.close();
        fill.setColor(0xFFFFFFFF);
        fill.setShadowLayer(6 * k, 0, 2 * k, 0x99000000);
        line.setStyle(Paint.Style.STROKE); line.setStrokeWidth(2.2f * k); line.setColor(0xFF10233F); line.setStrokeJoin(Paint.Join.ROUND);
    }

    private final Runnable hide = () -> animate().alpha(0).setDuration(250).start();
    void wake() { animate().cancel(); setAlpha(1); removeCallbacks(hide); postDelayed(hide, 5000); }
    boolean shown() { return getAlpha() > .5f; }

    boolean arrow(KeyEvent e) {
        int c = e.getKeyCode();
        int hx = c == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : c == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0, hy = c == KeyEvent.KEYCODE_DPAD_UP ? -1 : c == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : 0;
        if (hx == 0 && hy == 0) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            wake();
            if (e.getRepeatCount() == 0) {
                dx = hx; dy = hy; speed = 260 * k;
                if (!running) { running = true; last = 0; Choreographer.getInstance().postFrameCallback(this); }
            }
        } else stop();
        return true;
    }

    void stop() { dx = dy = 0; }

    @Override public void doFrame(long now) {
        if (dx == 0 && dy == 0 || !isAttachedToWindow() || target == null) { running = false; return; }
        float dt = last == 0 ? .016f : Math.min(.05f, (now - last) / 1e9f);
        last = now;
        speed = Math.min(1500 * k, speed + 1500 * k * dt);
        float nx = x + dx * speed * dt, ny = y + dy * speed * dt;
        float w = getWidth() - 4, h = getHeight() - 4;
        if (ny < 0 || ny > h) wheel(0, ny < 0 ? 1 : -1, dt);
        if (nx < 0 || nx > w) wheel(nx < 0 ? -1 : 1, 0, dt);
        x = Math.max(0, Math.min(w, nx)); y = Math.max(0, Math.min(h, ny));
        mouse(MotionEvent.ACTION_HOVER_MOVE, 0, 0);
        invalidate();
        Choreographer.getInstance().postFrameCallback(this);
    }

    /** A mouse wheel, so lists inside the page scroll too, not only the page itself. */
    private void wheel(int h, int v, float dt) { float n = speed / (90 * k) * dt; mouse(MotionEvent.ACTION_SCROLL, h * n, v * n); }

    private void mouse(int action, float hs, float vs) {
        MotionEvent.PointerProperties p = new MotionEvent.PointerProperties(); p.id = 0; p.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords c = new MotionEvent.PointerCoords(); c.x = x; c.y = y;
        c.setAxisValue(MotionEvent.AXIS_HSCROLL, hs); c.setAxisValue(MotionEvent.AXIS_VSCROLL, vs);
        long t = SystemClock.uptimeMillis();
        MotionEvent m = MotionEvent.obtain(t, t, action, 1, new MotionEvent.PointerProperties[]{p}, new MotionEvent.PointerCoords[]{c}, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_MOUSE, 0);
        target.dispatchGenericMotionEvent(m);
        m.recycle();
    }

    void click() {
        if (target == null) return;
        wake();
        long t = SystemClock.uptimeMillis();
        MotionEvent d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        d.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        target.dispatchTouchEvent(d);
        d.recycle();
        postDelayed(() -> {
            if (target == null) return;
            MotionEvent u = MotionEvent.obtain(t, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y, 0);
            u.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            target.dispatchTouchEvent(u);
            u.recycle();
        }, 60);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { if (x < 0) { x = w / 2f; y = h / 2f; } }

    @Override protected void onDraw(Canvas c) { c.translate(x, y); c.drawPath(arrow, fill); c.drawPath(arrow, line); }
}
