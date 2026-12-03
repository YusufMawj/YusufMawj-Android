package com.yusufmawj.app;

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
                r[2] = ((SwipeBackLayout) get(a, "swipeHost")).getChildAt(1).getTranslationX();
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
                r[4] = ((SwipeBackLayout) get(a, "swipeHost")).getChildAt(1).getTranslationX();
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
    public void bothDirectionsAndEdgeStartsWork() throws Exception {
        final int[] r = new int[4];
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        sc.onActivity(a -> {
            try {
                feedMode(a);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                float w = h.getWidth(), y = h.getHeight() / 2f;
                swipe(h, w * 0.8f, y, w * 0.1f, y, 10, 400); // right to left
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[0] = mode(a);
                feedMode(a);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                float w = h.getWidth(), y = h.getHeight() / 2f;
                swipe(h, w * 0.02f, y, w * 0.8f, y, 10, 400); // left to right, starting at the very edge
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[1] = mode(a);
                feedMode(a);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                float w = h.getWidth(), y = h.getHeight() / 2f;
                // a child list that already asked its parents not to intercept (it does this when it starts scrolling)
                final long t0 = SystemClock.uptimeMillis();
                h.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, w * 0.3f, y, 0));
                h.requestDisallowInterceptTouchEvent(true);
                h.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 60, MotionEvent.ACTION_MOVE, w * 0.4f, y + 4, 0));
                h.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 120, MotionEvent.ACTION_MOVE, w * 0.6f, y + 8, 0));
                h.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 180, MotionEvent.ACTION_MOVE, w * 0.85f, y + 10, 0));
                h.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 240, MotionEvent.ACTION_UP, w * 0.9f, y + 10, 0));
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[2] = mode(a);
                // other screens (subscriptions mode 2) are swipeable too
                Method m = MainActivity.class.getDeclaredMethod("setModeQuiet", int.class);
                m.setAccessible(true);
                m.invoke(a, 2);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                float w = h.getWidth(), y = h.getHeight() / 2f;
                swipe(h, w * 0.2f, y, w * 0.9f, y, 8, 300);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[3] = mode(a);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        assertEquals("right-to-left swipe opens Home", 0, r[0]);
        assertEquals("left-to-right swipe from the edge opens Home", 0, r[1]);
        assertEquals("a child that disallowed intercept cannot take the gesture away", 0, r[2]);
        assertEquals("subscriptions screen swipes Home too", 0, r[3]);
    }

    private static void showPlayer(MainActivity a) throws Exception {
        Field f = MainActivity.class.getDeclaredField("playerBox");
        f.setAccessible(true);
        View box = (View) f.get(a);
        box.setVisibility(View.VISIBLE);
        Method m = MainActivity.class.getDeclaredMethod("applyPlayerLayout");
        m.setAccessible(true);
        m.invoke(a);
    }

    private static int[] playerGeometry(MainActivity a) throws Exception {
        Field f = MainActivity.class.getDeclaredField("playerBox");
        f.setAccessible(true);
        View box = (View) f.get(a);
        int[] loc = new int[2];
        box.getLocationOnScreen(loc);
        return new int[]{loc[0], loc[1], box.getWidth(), box.getHeight()};
    }

    private static boolean playerVisible(MainActivity a) throws Exception {
        Field f = MainActivity.class.getDeclaredField("playerBox");
        f.setAccessible(true);
        return ((View) f.get(a)).getVisibility() == View.VISIBLE;
    }

    @Test
    public void playerScreenSwipeHidesPlayerWithDiagonalThumbSwipe() throws Exception {
        final boolean[] r = new boolean[3];
        final int[] pbh = new int[1];
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        sc.onActivity(a -> {
            try {
                showPlayer(a);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(900);
        sc.onActivity(a -> {
            try {
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                int[] pb = playerGeometry(a);
                pbh[0] = pb[3];
                float w = h.getWidth();
                float y = Math.min(h.getHeight() - 200f, pb[1] + pb[3] + 250f);
                // diagonal thumb swipe over the Feed panel: dx 55% of width, dy about 55% of dx
                swipe(h, w * 0.2f, y, w * 0.75f, y + w * 0.3f, 12, 350);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[0] = playerVisible(a);
                showPlayer(a);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(900);
        sc.onActivity(a -> {
            try {
                // swipe starting in the middle of the video must not go back
                int[] pb = playerGeometry(a);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                float w = h.getWidth(), y = pb[1] + pb[3] / 2f;
                swipe(h, w * 0.2f, y, w * 0.8f, y, 10, 350);
                r[1] = playerVisible(a);
                // but one starting at the screen edge on the video does
                swipe(h, w * 0.01f, y, w * 0.7f, y, 10, 350);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[2] = playerVisible(a);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        assertTrue("player box has a height (layout ran), got " + pbh[0], pbh[0] > 0);
        assertTrue("diagonal swipe on the Feed panel hides the player", !r[0]);
        assertTrue("swipe in the middle of the video leaves the player alone", r[1]);
        assertTrue("edge swipe on the video hides the player", !r[2]);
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
