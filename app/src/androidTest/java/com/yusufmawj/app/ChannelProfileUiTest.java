package com.yusufmawj.app;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Rect;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;

import org.junit.After;
import org.junit.Test;

public class ChannelProfileUiTest {
    private static final String ID = "UCahpxixMCwoANAftn6IxkTg";
    private UiDevice d;
    private ActivityScenario<MainActivity> sc;
    private SharedPreferences p;

    private void start(String subsJson) throws Exception {
        d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        d.executeShellCommand("mkdir -p /data/local/tmp/shots");
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        p = c.getSharedPreferences("mawj", Context.MODE_PRIVATE);
        p.edit().clear().putString("subs", subsJson).commit();
        sc = ActivityScenario.launch(MainActivity.class);
    }

    @After
    public void tearDown() throws Exception {
        d.setOrientationNatural();
        if (sc != null) sc.close();
    }

    private boolean waitText(String t, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (d.hasObject(By.text(t))) return true;
            Thread.sleep(500);
        }
        return false;
    }

    private boolean waitContains(String t, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (d.hasObject(By.textContains(t))) return true;
            Thread.sleep(500);
        }
        return false;
    }

    private boolean waitDesc(String t, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (d.hasObject(By.desc(t))) return true;
            Thread.sleep(500);
        }
        return false;
    }

    private int occurrences(String hay, String needle) {
        int n = 0, i = 0;
        while ((i = hay.indexOf(needle, i)) >= 0) {
            n++;
            i += needle.length();
        }
        return n;
    }

    private String ALARABIYA() {
        return "[{\"url\":\"https://www.youtube.com/channel/" + ID + "\",\"name\":\"AlArabiya\"}]";
    }

    @Test
    public void channelNameInFeedOpensProfileAndSubscribeWorks() throws Exception {
        start(ALARABIYA());
        d.findObject(By.text("Feed")).click();
        assertTrue("feed rows with channel link", waitDesc("channel link", 60000));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/30_feed_links.png");
        d.findObject(By.desc("channel link")).click();
        assertTrue("profile opens (followed channel)", waitText("Unsubscribe", 60000));
        assertTrue("honest local-follow note", d.hasObject(By.textContains("Local follow")));
        Thread.sleep(3000);
        d.executeShellCommand("screencap -p /data/local/tmp/shots/31_profile.png");
        d.findObject(By.text("Unsubscribe")).click();
        assertTrue("unsubscribed state", waitText("Subscribe", 5000));
        assertTrue("removed from storage", !p.getString("subs", "").contains(ID));
        d.findObject(By.text("Subscribe")).click();
        assertTrue("subscribed again", waitText("Unsubscribe", 5000));
        assertTrue("no duplicate in storage", occurrences(p.getString("subs", ""), ID) == 1);
        d.setOrientationLeft();
        Thread.sleep(2000);
        assertTrue("profile survives rotation", d.hasObject(By.text("Unsubscribe")) || d.hasObject(By.textContains("Local follow")));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/32_profile_land.png");
        d.setOrientationNatural();
        Thread.sleep(1500);
        d.pressBack();
        Thread.sleep(1500);
        assertTrue("back returns to the feed", !d.hasObject(By.textContains("Local follow")) && d.hasObject(By.text("Feed")));
        assertTrue("feed list still there", d.hasObject(By.desc("channel link")));
    }

    @Test
    public void tappingNextToChannelNameStillDoesNotOpenProfile() throws Exception {
        start(ALARABIYA());
        d.findObject(By.text("Feed")).click();
        assertTrue("feed rows", waitDesc("channel link", 60000));
        UiObject2 link = d.findObject(By.desc("channel link"));
        Rect r = link.getVisibleBounds();
        d.click(Math.max(2, r.left - 60), r.centerY());
        Thread.sleep(3000);
        assertTrue("row tap did not open the profile", !d.hasObject(By.textContains("Local follow")));
    }

    @Test
    public void profileOpensFromSubscriptionsScreen() throws Exception {
        start(ALARABIYA());
        d.findObject(By.text("Subs")).click();
        assertTrue("subs row", waitText("AlArabiya", 10000));
        d.findObject(By.text("AlArabiya")).click();
        assertTrue("profile from Subs", waitText("Unsubscribe", 60000));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/33_profile_from_subs.png");
    }

    @Test
    public void brokenChannelShowsErrorAndRetry() throws Exception {
        start("[{\"url\":\"https://www.youtube.com/channel/UCzzzzzzzzzzzzzzzzzzzzzz\",\"name\":\"BrokenChannel\"}]");
        d.findObject(By.text("Subs")).click();
        assertTrue("subs row", waitText("BrokenChannel", 10000));
        d.findObject(By.text("BrokenChannel")).click();
        assertTrue("error message", waitContains("Could not load this channel", 60000));
        assertTrue("retry button", d.hasObject(By.textContains("Retry")));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/34_profile_error.png");
    }
}
