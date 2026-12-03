import sys
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(M, encoding="utf-8").read()
old = "                return mode == 1 && playerBox != null && !fullscreen;"
if s.count(old) != 1:
    print("PATCHFAIL canSwipe"); sys.exit(1)
s = s.replace(old, "                return mode != 0 && playerBox != null && !fullscreen;")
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
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Finger-following "swipe back to Home" for the list screens (Feed, Subscriptions, ...).
 * Ownership is decided in dispatchTouchEvent, before children or the disallow-intercept flag can matter, so a
 * ListView that already started scrolling cannot take the gesture away. A horizontal drag in either direction
 * works (the page follows the finger), a vertical drag scrolls as before.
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
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            recycle();
            if (state != ANIM) {
                downX = ev.getX();
                downY = ev.getY();
                state = host.canSwipe() ? UNDECIDED : IGNORE;
                vt = VelocityTracker.obtain();
                vt.addMovement(ev);
            }
            return super.dispatchTouchEvent(ev);
        }
        if (state == DRAG) {
            handleDrag(ev);
            return true;
        }
        if (state == UNDECIDED) {
            if (vt != null) vt.addMovement(ev);
            if (a == MotionEvent.ACTION_MOVE && claim(ev)) {
                // the children get a cancel, from now on this view owns the gesture
                MotionEvent cancel = MotionEvent.obtain(ev);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                return true;
            }
        }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (state != ANIM) state = IDLE;
            recycle();
        }
        return super.dispatchTouchEvent(ev);
    }

    /** Decides ownership once: clearly horizontal = ours (either direction), clearly vertical = the list's. */
    private boolean claim(MotionEvent ev) {
        float dx = ev.getX() - downX, dy = ev.getY() - downY;
        float ax = Math.abs(dx), ay = Math.abs(dy);
        if (ax > slop && ax > ay * 1.2f) {
            state = DRAG;
            sign = dx > 0 ? 1 : -1;
            originX = ev.getX();
            drag = 0;
            beginDrag();
            return true;
        }
        if (ay > slop && ay > ax * 1.2f || ay > slop * 3 || ax > slop * 3) {
            state = IGNORE;
        }
        return false;
    }

    private void handleDrag(MotionEvent ev) {
        if (vt != null) vt.addMovement(ev);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                drag = (ev.getX() - originX) * sign;
                apply(offsetFor(drag));
                break;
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
                break;
            default:
                break;
        }
    }

    /** One-to-one follow, rubber band when pulled back past the start, light resistance in the last 8% of the width. */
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
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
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

# tests: both directions, no edge strip, disallow flag set by a scrolling child cannot take the gesture
T = "app/src/androidTest/java/com/yusufmawj/app/SwipeBackUiTest.java"
t = open(T, encoding="utf-8").read()
i0 = t.index("    @Test\n    public void rtlSwipesTheOtherWayAndEdgesAreIgnored()")
i1 = t.index("    @Test\n    public void homeModeIsNotSwipeable()")
new = '''    @Test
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

'''
t = t[:i0] + new + t[i1:]
open(T, "w", encoding="utf-8").write(t)

G = "app/build.gradle"
g = open(G, encoding="utf-8").read()
if g.count("versionCode 36") != 1 or g.count("'0.26.0'") != 1:
    print("PATCHFAIL gradle"); sys.exit(1)
g = g.replace("versionCode 36", "versionCode 37").replace("'0.26.0'", "'0.26.1'")
open(G, "w", encoding="utf-8").write(g)
open("VERSION", "w").write("0.26.1\n")
print("dl26b applied")
