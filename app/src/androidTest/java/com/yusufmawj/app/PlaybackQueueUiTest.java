package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;

import androidx.test.core.app.ActivityScenario;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Wiring check of the real activity: next/swipe and autoplay follow the playback context (no network video needed). */
public class PlaybackQueueUiTest {
    private static MainActivity.Vid v(String u) {
        MainActivity.Vid x = new MainActivity.Vid();
        x.url = u;
        x.name = u;
        return x;
    }

    private static PlaybackContext ctx(MainActivity a) throws Exception {
        Field f = MainActivity.class.getDeclaredField("ctx");
        f.setAccessible(true);
        return (PlaybackContext) f.get(a);
    }

    private static void call(MainActivity a, String n, Class<?>[] t, Object... args) throws Exception {
        Method m = MainActivity.class.getDeclaredMethod(n, t);
        m.setAccessible(true);
        m.invoke(a, args);
    }

    @Test
    public void swipeAndAutoplayFollowContext() throws Exception {
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        final int[] r = new int[4];
        final String[] src = new String[1];
        sc.onActivity(a -> {
            try {
                List<MainActivity.Vid> l = new ArrayList<>();
                for (int i = 1; i <= 4; i++) l.add(v("https://www.youtube.com/watch?v=chanvid" + i));
                ctx(a).startChannel("CH-A", l, 0, false);
                src[0] = ctx(a).sourceType().name() + "/" + ctx(a).sourceChannelId();
                call(a, "swipeVideo", new Class<?>[]{int.class}, 1);
                r[0] = ctx(a).currentQueueIndex();
                call(a, "swipeVideo", new Class<?>[]{int.class}, -1);
                r[1] = ctx(a).currentQueueIndex();
                a.getSharedPreferences("mawj", 0).edit().putBoolean("autonext", false).commit();
                call(a, "autoAdvance", new Class<?>[]{});
                r[2] = ctx(a).currentQueueIndex();
                a.getSharedPreferences("mawj", 0).edit().putBoolean("autonext", true).commit();
                call(a, "autoAdvance", new Class<?>[]{});
                r[3] = ctx(a).currentQueueIndex();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertEquals("CHANNEL/CH-A", src[0]);
        assertEquals("swipe next", 1, r[0]);
        assertEquals("swipe back", 0, r[1]);
        assertEquals("autoplay off must not move", 0, r[2]);
        assertEquals("autoplay on moves to next channel video", 1, r[3]);
    }
}
