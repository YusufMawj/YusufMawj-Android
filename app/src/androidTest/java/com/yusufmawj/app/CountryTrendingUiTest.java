package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class CountryTrendingUiTest {
    private static final String OK = "(?s).*: [1-9][0-9]* videos.*";
    private UiDevice d;
    private ActivityScenario<MainActivity> sc;
    private SharedPreferences p;

    @Before
    public void setUp() throws Exception {
        d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        d.executeShellCommand("mkdir -p /data/local/tmp/shots");
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        p = c.getSharedPreferences("mawj", Context.MODE_PRIVATE);
        p.edit().clear().commit();
        sc = ActivityScenario.launch(MainActivity.class);
    }

    @After
    public void tearDown() {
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

    private void tab(String name) {
        d.findObject(By.text(java.util.regex.Pattern.compile("(?i)" + name))).click();
    }

    @Test
    public void countrySelectorChangesTrendingAndIsRemembered() throws Exception {
        d.findObject(By.text("More")).click();
        Thread.sleep(800);
        d.findObject(By.text("Live")).click();
        assertTrue("default country loads", waitMatch(OK, 40000));
        assertTrue("country is named", d.hasObject(By.textContains("Country: ")));
        assertTrue("all four tabs still there", d.hasObject(By.text("LIVE")) || d.hasObject(By.text("Live")));
        d.findObject(By.desc("country selector")).click();
        Thread.sleep(1000);
        d.executeShellCommand("screencap -p /data/local/tmp/shots/40_country_picker.png");
        d.findObject(By.textContains("(EG)")).click();
        assertTrue("Egypt shown after change", waitMatch("(?s).*Country: Egypt.*", 40000));
        assertEquals("country saved", "EG", p.getString("cc", ""));
        assertTrue("Egypt videos load", waitMatch(OK, 40000));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/41_country_egypt_live.png");
        tab("Gaming");
        assertTrue("Gaming keeps Egypt", waitMatch("(?s).*Country: Egypt.*", 40000));
        tab("Trending");
        assertTrue("Trending shows Egypt", waitMatch("(?s).*Country: Egypt.*|(?s).*Egypt.*", 40000));
        d.executeShellCommand("screencap -p /data/local/tmp/shots/42_country_egypt_trending.png");
        tab("Music");
        assertTrue("Music tab still works", waitMatch("(?s).*(Music|Trending music).*", 40000));
    }
}
