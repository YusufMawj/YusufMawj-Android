package com.yusufmawj.app;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class FeedFilterUiTest {
    private static final String ALL = "\u0643\u0644 \u0627\u0644\u0642\u0646\u0648\u0627\u062A";
    private UiDevice d;
    private ActivityScenario<MainActivity> sc;

    @Before
    public void setUp() throws Exception {
        d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        d.executeShellCommand("mkdir -p /data/local/tmp/shots");
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences p = c.getSharedPreferences("mawj", Context.MODE_PRIVATE);
        p.edit().clear().putString("subs", "[{\"url\":\"https://www.youtube.com/channel/UCahpxixMCwoANAftn6IxkTg\",\"name\":\"AlArabiya\"},"
                + "{\"url\":\"https://www.youtube.com/channel/UCelk6aHijZq-GJBBB9YpReA\",\"name\":\"BBC News Arabic\"}]").commit();
        sc = ActivityScenario.launch(MainActivity.class);
    }

    @After
    public void tearDown() {
        sc.close();
    }

    private boolean waitText(String t, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (d.hasObject(By.textContains(t))) return true;
            Thread.sleep(500);
        }
        return false;
    }

    @Test
    public void filterBarShowsInFeedOnly() throws Exception {
        assertTrue("no bar on Search", !d.hasObject(By.textContains(ALL)));
        d.findObject(By.text("Feed")).click();
        assertTrue("bar visible in Feed", waitText(ALL, 10000));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/10_feed_bar.png");
        d.findObject(By.text("Search")).click();
        Thread.sleep(500);
        assertTrue("bar hidden again on Search", !d.hasObject(By.textContains(ALL)));
    }

    @Test
    public void filterWorksWithLiveData() throws Exception {
        d.findObject(By.text("Feed")).click();
        assertTrue("feed sync did not finish in 120s", waitText("Synced", 120000) || waitText("Sync failed", 1000));
        assertTrue("no videos arrived (network or YouTube error)", !d.hasObject(By.textContains("Sync failed")));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/11_feed_all.png");
        d.findObject(By.textContains(ALL)).click();
        assertTrue("channel list shows counts", waitText(ALL + " (", 5000));
        assertTrue("both channels listed", d.hasObject(By.textContains("AlArabiya (")) && d.hasObject(By.textContains("BBC News Arabic (")));
        UiObject2 q = d.findObject(By.clazz("android.widget.EditText"));
        q.setText("bbc");
        Thread.sleep(800);
        assertTrue("search narrows to BBC", d.hasObject(By.textContains("BBC News Arabic (")) && !d.hasObject(By.textContains("AlArabiya (")));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/12_channel_search.png");
        d.findObject(By.textContains("BBC News Arabic (")).click();
        Thread.sleep(1500);
        assertTrue("bar shows chosen channel", d.hasObject(By.textContains("BBC News Arabic \u25BC")));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/13_feed_bbc.png");
        d.findObject(By.text("\u00D7")).click();
        Thread.sleep(1000);
        assertTrue("reset returns to all channels", d.hasObject(By.textContains(ALL + " \u25BC")));
    }
}
