package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.UiDevice;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Layout-engine checks with the player box forced visible (no network video needed). */
public class PlayerLayoutTest {
    private static Object get(Object o, String n) throws Exception {
        Field f = MainActivity.class.getDeclaredField(n);
        f.setAccessible(true);
        return f.get(o);
    }

    private static void call(Object o, String n, Class<?>[] t, Object... a) throws Exception {
        Method m = MainActivity.class.getDeclaredMethod(n, t);
        m.setAccessible(true);
        m.invoke(o, a);
    }

    private static void shot(UiDevice d, String name) throws Exception {
        d.executeShellCommand("mkdir -p /data/local/tmp/shots");
        d.executeShellCommand("screencap -p /data/local/tmp/shots/" + name + ".png");
    }

    private static void layout(ActivityScenario<MainActivity> sc, int mode, boolean open) throws Exception {
        sc.onActivity(a -> {
            try {
                ((View) get(a, "playerBox")).setVisibility(View.VISIBLE);
                Field f = MainActivity.class.getDeclaredField("panelOpen");
                f.setAccessible(true);
                f.setBoolean(a, open);
                call(a, "setLayoutMode", new Class<?>[]{int.class}, mode);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(900);
    }

    @Test
    public void immersiveStandardBrowseLayouts() throws Exception {
        UiDevice d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        layout(sc, 0, false);
        shot(d, "20_player_immersive");
        sc.onActivity(a -> {
            try {
                View pb = (View) get(a, "playerBox");
                View root = (View) get(a, "rootView");
                assertEquals("player uses full width", root.getWidth(), pb.getWidth());
                assertTrue("player is tall enough", pb.getHeight() >= 150 * a.getResources().getDisplayMetrics().density * 0.9f);
                assertEquals("chrome hidden in immersive", View.GONE, ((View) get(a, "status")).getVisibility());
                assertEquals("handle visible", View.VISIBLE, ((View) get(a, "feedHandle")).getVisibility());
                assertEquals("feed panel collapsed by default", View.GONE, ((View) get(a, "feedPanel")).getVisibility());
                assertEquals("controls hidden by default", View.GONE, ((View) get(a, "ctlScroll")).getVisibility());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        layout(sc, 0, true);
        shot(d, "21_player_feed_open");
        sc.onActivity(a -> {
            try {
                assertEquals("panel expands", View.VISIBLE, ((View) get(a, "feedPanel")).getVisibility());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        layout(sc, 1, false);
        shot(d, "22_player_standard");
        sc.onActivity(a -> {
            try {
                assertEquals("chrome back in standard", View.VISIBLE, ((View) get(a, "status")).getVisibility());
                assertEquals("no handle in standard", View.GONE, ((View) get(a, "feedHandle")).getVisibility());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        layout(sc, 2, false);
        shot(d, "23_player_browse");
        sc.onActivity(a -> {
            try {
                assertEquals("browse shows the feed list", View.VISIBLE, ((View) get(a, "feedPanel")).getVisibility());
                assertEquals("browse hides chrome", View.GONE, ((View) get(a, "status")).getVisibility());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        layout(sc, 0, false);
        sc.close();
    }

    @Test
    public void landscapeIsFullscreenVideo() throws Exception {
        UiDevice d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        layout(sc, 0, false);
        sc.onActivity(a -> a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
        Thread.sleep(2500);
        shot(d, "24_player_landscape");
        sc.onActivity(a -> {
            try {
                View pb = (View) get(a, "playerBox");
                View root = (View) get(a, "rootView");
                assertEquals("landscape: video fills the height", root.getHeight(), pb.getHeight());
                assertEquals("landscape: nav hidden", View.GONE, ((View) get(a, "status")).getVisibility());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        sc.onActivity(a -> a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
        Thread.sleep(1500);
        sc.close();
    }
}
