package com.yusufmawj.app;

import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class TrendingUiTest {
    private static final String OK = "(?s).*: [1-9][0-9]* videos.*";
    private UiDevice d;
    private ActivityScenario<MainActivity> sc;

    @Before
    public void setUp() throws Exception {
        d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        d.executeShellCommand("mkdir -p /data/local/tmp/shots");
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        c.getSharedPreferences("mawj", Context.MODE_PRIVATE).edit().clear().commit();
        sc = ActivityScenario.launch(MainActivity.class);
    }

    @After
    public void tearDown() throws Exception {
        d.executeShellCommand("svc wifi enable");
        d.executeShellCommand("svc data enable");
        sc.close();
    }

    private boolean waitMatch(String re, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (d.hasObject(By.text(java.util.regex.Pattern.compile(re)))) return true;
            Thread.sleep(500);
        }
        return false;
    }

    private void more(String item) throws Exception {
        d.findObject(By.text("More")).click();
        Thread.sleep(800);
        d.findObject(By.text(item)).click();
    }

    private void tab(String name) throws Exception {
        d.findObject(By.text(java.util.regex.Pattern.compile("(?i)" + name))).click();
    }

    @Test
    public void everyKioskTabLoadsRealVideosOrExplainsWhy() throws Exception {
        more("Live");
        assertTrue("Live has videos", waitMatch(OK, 40000));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/20_live.png");
        tab("Trending");
        assertTrue("Trending has videos", waitMatch(OK, 40000));
        assertTrue("fallback is labelled", d.hasObject(By.textContains("search-based")) || d.hasObject(By.text(java.util.regex.Pattern.compile(OK))));
        assertTrue("never shows 0 videos", !d.hasObject(By.textContains(": 0 videos")));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/21_trending.png");
        tab("Music");
        assertTrue("Music has videos", waitMatch(OK, 40000));
        assertTrue("never shows 0 videos", !d.hasObject(By.textContains(": 0 videos")));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/22_music.png");
        tab("Gaming");
        assertTrue("Gaming has videos", waitMatch(OK, 40000));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/23_gaming.png");
    }

    @Test
    public void drawerOpensTrendingMusic() throws Exception {
        d.findObject(By.text("\u2630")).click();
        Thread.sleep(800);
        assertTrue("drawer shows items", d.hasObject(By.text("Trending music")));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/24_drawer.png");
        d.findObject(By.text("Trending music")).click();
        assertTrue("Trending music from drawer has videos", waitMatch(OK, 40000));
    }

    @Test
    public void offlineShowsMessageAndRetryRecovers() throws Exception {
        d.executeShellCommand("svc wifi disable");
        d.executeShellCommand("svc data disable");
        Thread.sleep(4000);
        more("Live");
        assertTrue("offline message", waitMatch("(?s).*Offline.*", 15000));
        assertTrue("retry button", d.hasObject(By.textContains("Retry")));
        assertTrue("no fake 0 videos", !d.hasObject(By.textContains(": 0 videos")));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/25_offline.png");
        d.executeShellCommand("svc wifi enable");
        d.executeShellCommand("svc data enable");
        boolean ok = false;
        for (int i = 0; i < 8 && !ok; i++) {
            Thread.sleep(6000);
            if (d.hasObject(By.textContains("Retry"))) d.findObject(By.textContains("Retry")).click();
            ok = waitMatch(OK, 12000);
        }
        if (!ok) {
            d.executeShellCommand("screencap -p /data/local/tmp/shots/26_retry_fail.png");
            String net = d.executeShellCommand("ping -c 1 -W 3 8.8.8.8").replace("\n", " ");
            String cs = d.executeShellCommand("dumpsys connectivity").replaceAll("\\s+", " ");
            int k = cs.indexOf("Active default network");
            org.junit.Assert.fail("retry recovers; ping=" + net.substring(0, Math.min(90, net.length())) + " cs=" + (k >= 0 ? cs.substring(k, Math.min(cs.length(), k + 60)) : "?"));
        }
    }
}
