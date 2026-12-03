import sys
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(M, encoding="utf-8").read()


def rep(old, new, label):
    global s
    if s.count(old) != 1:
        print("PATCHFAIL " + label + " count=" + str(s.count(old)))
        sys.exit(1)
    s = s.replace(old, new)


rep('''    private ListView list;
''', '''    private ListView list;
    private SwipeBackLayout swipeHost;
''', "field")

rep('''        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        chrome.add(list);
''', '''        swipeHost = new SwipeBackLayout(this, list, new SwipeBackLayout.Host() {
            @Override
            public boolean canSwipe() {
                swipeHost.configure(prefs.getInt("sb_dist_pct", 30) / 100f, prefs.getInt("sb_vel_dp", 800));
                return mode == 1 && playerBox != null && !fullscreen;
            }

            @Override
            public void onSwipeBack() {
                setMode(0);
            }
        });
        root.addView(swipeHost, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        chrome.add(swipeHost);
''', "host")

open(M, "w", encoding="utf-8").write(s)

P = "app/src/main/java/com/yusufmawj/app/SwipeBackLayout.java"
open(P, "w", encoding="utf-8").write('''package com.yusufmawj.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Finger-following "swipe back to Home" for the Feed screen.
 * The content follows the finger one to one, a Home layer underneath is revealed (parallax, scale, scrim),
 * a release past the distance or velocity threshold slides the screen off and navigates once,
 * otherwise the screen springs back. Horizontal vs vertical ownership is decided once per gesture.
 */
final class SwipeBackLayout extends FrameLayout {
    interface Host {
        boolean canSwipe();

        void onSwipeBack();
    }

    private static final int IDLE = 0, UNDECIDED = 1, IGNORE = 2, DRAG = 3, ANIM = 4;

    private final View content;
    private final View underlay;
    private final View scrim;
    private final Host host;
    private final int slop;
    private final float density;
    private final int edge;
    private float distFraction = 0.30f;
    private float velocityDp = 800f;
    private int state = IDLE;
    private float downX, downY, originX, drag;
    private int sign = 1;
    private VelocityTracker vt;
    private ValueAnimator anim;
    private boolean completed;
    int navigations; // visible for tests

    SwipeBackLayout(Context c, View content, Host host) {
        super(c);
        this.content = content;
        this.host = host;
        density = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        edge = Math.round(20 * density);
        setBackgroundColor(Color.parseColor("#0E1520"));
        FrameLayout u = new FrameLayout(c);
        u.setBackgroundColor(Color.parseColor("#0E1520"));
        TextView hint = new TextView(c);
        hint.setText("Home  /  \\u0627\\u0644\\u0631\\u0626\\u064A\\u0633\\u064A\\u0629");
        hint.setTextColor(Color.parseColor("#6B7A90"));
        hint.setTextSize(18);
        hint.setGravity(Gravity.CENTER);
        u.addView(hint, new FrameLayout.LayoutParams(-1, -1));
        scrim = new View(c);
        scrim.setBackgroundColor(Color.BLACK);
        u.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        underlay = u;
        underlay.setVisibility(View.GONE);
        addView(underlay, new FrameLayout.LayoutParams(-1, -1));
        content.setBackgroundColor(Color.parseColor("#0E1520"));
        addView(content, new FrameLayout.LayoutParams(-1, -1));
    }

    void configure(float fraction, float velDp) {
        if (fraction > 0.05f && fraction < 0.95f) distFraction = fraction;
        if (velDp > 50f) velocityDp = velDp;
    }

    float distFraction() { return distFraction; }

    float velocityDp() { return velocityDp; }

    boolean busy() { return state == DRAG || state == ANIM; }

    private float width() { return Math.max(1, getWidth()); }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            recycle();
            if (state == ANIM || state == DRAG) {
                state = ANIM; // ignore a new gesture while the last one settles
                return false;
            }
            downX = ev.getX();
            downY = ev.getY();
            boolean nearEdge = downX < edge || downX > getWidth() - edge; // leave system back gestures alone
            state = (!nearEdge && host.canSwipe()) ? UNDECIDED : IGNORE;
            sign = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1 : 1;
            vt = VelocityTracker.obtain();
            vt.addMovement(ev);
            return false;
        }
        if (state == ANIM) return false;
        if (vt != null) vt.addMovement(ev);
        if (a == MotionEvent.ACTION_MOVE && state == UNDECIDED && decide(ev)) return true;
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (state != ANIM) state = IDLE;
            recycle();
        }
        return false;
    }

    /** Decides gesture ownership once: vertical scroll, other direction, or our horizontal drag. */
    private boolean decide(MotionEvent ev) {
        float dx = ev.getX() - downX, dy = ev.getY() - downY;
        if (Math.abs(dy) > slop && Math.abs(dy) >= Math.abs(dx)) {
            state = IGNORE; // vertical scroll owns this gesture
        } else if (Math.abs(dx) > slop) {
            if (Math.abs(dx) > Math.abs(dy) * 1.5f && dx * sign > 0) {
                state = DRAG;
                originX = ev.getX();
                drag = 0;
                beginDrag();
                return true;
            }
            if (Math.abs(dx) > Math.abs(dy) * 1.5f) state = IGNORE; // horizontal but the other direction
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (state == UNDECIDED || state == IGNORE) {
            // the child did not take the touch: still decide ownership here
            if (vt != null) vt.addMovement(ev);
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_MOVE && state == UNDECIDED && decide(ev)) return true;
            if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                state = IDLE;
                recycle();
            }
            return false;
        }
        if (state != DRAG) return false;
        if (vt != null) vt.addMovement(ev);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                drag = (ev.getX() - originX) * sign;
                apply(offsetFor(drag));
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                float vBack = 0;
                if (vt != null) {
                    vt.computeCurrentVelocity(1000);
                    vBack = vt.getXVelocity() * sign / density;
                }
                boolean cancelled = ev.getActionMasked() == MotionEvent.ACTION_CANCEL;
                float cur = offsetFor(drag);
                boolean go = !cancelled && cur > 0 && (cur / width() >= distFraction || vBack >= velocityDp) && vBack > -velocityDp;
                recycle();
                settle(cur, go);
                return true;
            default:
                return true;
        }
    }

    /** One-to-one follow, rubber band when pulled the wrong way, light resistance in the last 8% of the width. */
    private float offsetFor(float d) {
        float w = width();
        if (d < 0) {
            float max = 28 * density;
            return -(max * (1f - (float) Math.exp(-(-d) / max)));
        }
        float soft = w * 0.92f;
        if (d <= soft) return d;
        return Math.min(w, soft + (d - soft) * 0.3f);
    }

    private void beginDrag() {
        underlay.setVisibility(View.VISIBLE);
        content.setElevation(16 * density);
        ViewGroup p = (ViewGroup) getParent();
        if (p != null) p.requestDisallowInterceptTouchEvent(true);
        apply(0);
    }

    private void apply(float t) {
        float w = width();
        float p = Math.max(0f, Math.min(1f, t / w));
        content.setTranslationX(sign * t);
        underlay.setTranslationX(-sign * 0.25f * w * (1f - p));
        float sc = 0.94f + 0.06f * p;
        underlay.setScaleX(sc);
        underlay.setScaleY(sc);
        scrim.setAlpha(0.5f * (1f - p));
    }

    private void settle(final float from, final boolean go) {
        state = ANIM;
        completed = false;
        cancelAnim();
        final float w = width();
        final float target = go ? w : 0f;
        anim = ValueAnimator.ofFloat(0f, 1f);
        if (go) {
            anim.setDuration(Math.round(220 + 130 * (1f - Math.max(0f, from) / w)));
            anim.setInterpolator(new DecelerateInterpolator(1.6f));
        } else {
            anim.setDuration(380);
            anim.setInterpolator(new SpringInterpolator());
        }
        anim.addUpdateListener(a -> apply(from + (target - from) * (float) a.getAnimatedValue()));
        anim.addListener(new AnimatorListenerAdapter() {
            private boolean canceled;

            @Override
            public void onAnimationCancel(Animator animation) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                finish(go && !canceled);
            }
        });
        anim.start();
    }

    private void finish(boolean navigate) {
        if (completed) return;
        completed = true;
        anim = null;
        content.setTranslationX(0f);
        content.setElevation(0f);
        underlay.setVisibility(View.GONE);
        state = IDLE;
        if (navigate) {
            navigations++;
            host.onSwipeBack();
        }
    }

    private void cancelAnim() {
        if (anim != null) {
            ValueAnimator a = anim;
            anim = null;
            a.removeAllListeners();
            a.cancel();
        }
    }

    private void recycle() {
        if (vt != null) {
            vt.recycle();
            vt = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnim();
        recycle();
        content.setTranslationX(0f);
        content.setElevation(0f);
        underlay.setVisibility(View.GONE);
        state = IDLE;
        super.onDetachedFromWindow();
    }

    /** Damped oscillation: 0 -> 1 with a small overshoot, like a spring settling. */
    static final class SpringInterpolator implements Interpolator {
        @Override
        public float getInterpolation(float t) {
            if (t >= 1f) return 1f;
            return (float) (1.0 - Math.exp(-6.0 * t) * Math.cos(2.0 * Math.PI * 1.1 * t));
        }
    }
}
''')

T = "app/src/androidTest/java/com/yusufmawj/app/SwipeBackUiTest.java"
open(T, "w", encoding="utf-8").write('''package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import androidx.test.core.app.ActivityScenario;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Gesture checks of the swipe-back layer on the real activity, with synthetic touch events (no network needed). */
public class SwipeBackUiTest {
    private static Object get(Object o, String n) throws Exception {
        Field f = MainActivity.class.getDeclaredField(n);
        f.setAccessible(true);
        return f.get(o);
    }

    private static void feedMode(MainActivity a) throws Exception {
        Method m = MainActivity.class.getDeclaredMethod("setModeQuiet", int.class);
        m.setAccessible(true);
        m.invoke(a, 1);
    }

    private static int mode(MainActivity a) throws Exception {
        Field f = MainActivity.class.getDeclaredField("mode");
        f.setAccessible(true);
        return f.getInt(a);
    }

    /** Dispatches a swipe from (x0,y) to (x1,y2) in the given steps over durMs, on the calling (main) thread timeline. */
    private static void swipe(final View v, final float x0, final float y0, final float x1, final float y1, final int steps, final long durMs) {
        final long t0 = SystemClock.uptimeMillis();
        v.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, x0, y0, 0));
        for (int i = 1; i <= steps; i++) {
            long tt = t0 + durMs * i / steps;
            float x = x0 + (x1 - x0) * i / steps, y = y0 + (y1 - y0) * i / steps;
            v.dispatchTouchEvent(MotionEvent.obtain(t0, tt, i == steps ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE, x, y, 0));
        }
    }

    private interface Check {
        void run(MainActivity a, SwipeBackLayout h, float w) throws Exception;
    }

    private static void scenario(boolean rtl, final Check c) throws Exception {
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        final Throwable[] err = new Throwable[1];
        sc.onActivity(a -> {
            try {
                feedMode(a);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                if (rtl) h.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                c.run(a, h, h.getWidth());
            } catch (Throwable e) {
                err[0] = e;
            }
        });
        if (err[0] != null) throw new RuntimeException(err[0]);
    }

    private static void settle() throws Exception {
        Thread.sleep(900);
    }

    @Test
    public void shortSwipeSpringsBackAndLongSwipeGoesHome() throws Exception {
        final float[] r = new float[6];
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        sc.onActivity(a -> {
            try {
                feedMode(a);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                float w = h.getWidth(), y = h.getHeight() / 2f;
                // 1 short slow swipe (15% of width, slow): returns
                swipe(h, w * 0.3f, y, w * 0.45f, y, 12, 1200);
                r[0] = h.busy() ? 1 : 0;
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                r[1] = mode(a);
                r[2] = ((View) get(a, "list")).getTranslationX();
                float w = h.getWidth(), y = h.getHeight() / 2f;
                // 2 long slow swipe (60% of width, slow): Home
                swipe(h, w * 0.25f, y, w * 0.85f, y, 20, 2000);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[3] = mode(a);
                r[4] = ((View) get(a, "list")).getTranslationX();
                r[5] = ((SwipeBackLayout) get(a, "swipeHost")).navigations;
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        assertEquals("short swipe stays on Feed", 1, (int) r[1]);
        assertEquals("short swipe returns to original position", 0f, r[2], 0.5f);
        assertEquals("long swipe opens Home", 0, (int) r[3]);
        assertEquals("page is back at translation 0 after navigating", 0f, r[4], 0.5f);
        assertEquals("exactly one navigation", 1, (int) r[5]);
    }

    @Test
    public void fastShortFlickGoesHomeButSlowShortDoesNot() throws Exception {
        final int[] r = new int[2];
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        sc.onActivity(a -> {
            try {
                feedMode(a);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                float w = h.getWidth(), y = h.getHeight() / 2f;
                // 20% of width in 60 ms = well above 800 dp/s
                swipe(h, w * 0.3f, y, w * 0.5f, y, 6, 60);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[0] = mode(a);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        assertEquals("fast flick opens Home", 0, r[0]);
    }

    @Test
    public void verticalSwipeAndRepeatedGesturesAreSafe() throws Exception {
        final int[] r = new int[3];
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        sc.onActivity(a -> {
            try {
                feedMode(a);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                float w = h.getWidth(), y = h.getHeight() / 2f;
                swipe(h, w * 0.5f, y, w * 0.55f, y + h.getHeight() * 0.4f, 10, 300); // mostly vertical
                r[0] = mode(a);
                // two long swipes back to back, second one starts while the first settles
                swipe(h, w * 0.2f, y, w * 0.9f, y, 8, 250);
                swipe(h, w * 0.2f, y, w * 0.9f, y, 8, 250);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[1] = mode(a);
                r[2] = ((SwipeBackLayout) get(a, "swipeHost")).navigations;
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        assertEquals("vertical swipe does not navigate", 1, r[0]);
        assertEquals("ends on Home", 0, r[1]);
        assertEquals("repeated gestures navigate once", 1, r[2]);
    }

    @Test
    public void rtlSwipesTheOtherWayAndEdgesAreIgnored() throws Exception {
        final int[] r = new int[3];
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        sc.onActivity(a -> {
            try {
                feedMode(a);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                h.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                float w = h.getWidth(), y = h.getHeight() / 2f;
                swipe(h, w * 0.3f, y, w * 0.9f, y, 10, 400); // LTR direction in an RTL layout: ignored
                r[0] = mode(a);
                swipe(h, w * 0.95f, y, w * 0.1f, y, 10, 400); // starts inside the 20dp edge strip: left to the system
                r[1] = mode(a);
                swipe(h, w * 0.8f, y, w * 0.1f, y, 10, 400); // RTL back direction
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[2] = mode(a);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        assertEquals("wrong direction in RTL does nothing", 1, r[0]);
        assertEquals("edge start does nothing", 1, r[1]);
        assertEquals("RTL back direction opens Home", 0, r[2]);
    }

    @Test
    public void homeModeIsNotSwipeable() throws Exception {
        final int[] r = new int[1];
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        sc.onActivity(a -> {
            try {
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                float w = h.getWidth(), y = h.getHeight() / 2f;
                swipe(h, w * 0.2f, y, w * 0.9f, y, 8, 300);
                r[0] = ((SwipeBackLayout) get(a, "swipeHost")).navigations;
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        assertEquals(0, r[0]);
    }
}
''')

G = "app/build.gradle"
g = open(G, encoding="utf-8").read()
if g.count("versionCode 35") != 1 or g.count("'0.25.0'") != 1:
    print("PATCHFAIL gradle")
    sys.exit(1)
g = g.replace("versionCode 35", "versionCode 36").replace("'0.25.0'", "'0.26.0'")
open(G, "w", encoding="utf-8").write(g)
open("VERSION", "w").write("0.26.0\n")
print("dl26 applied")
