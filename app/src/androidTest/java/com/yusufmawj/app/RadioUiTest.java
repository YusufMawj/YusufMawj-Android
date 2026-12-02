package com.yusufmawj.app;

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

public class RadioUiTest {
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

    private boolean wait(androidx.test.uiautomator.BySelector s, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (d.hasObject(s)) return true;
            Thread.sleep(500);
        }
        return false;
    }

    @Test
    public void radioListsStationsFavoriteDoesNotPlayAndPlayTogglesStop() throws Exception {
        d.findObject(By.text("More")).click();
        Thread.sleep(800);
        d.findObject(By.text("Radio")).click();
        assertTrue("stations load", wait(By.desc("play station"), 60000));
        assertTrue("source and country named", d.hasObject(By.textContains("radio-browser.info")));
        Thread.sleep(1500);
        d.executeShellCommand("screencap -p /data/local/tmp/shots/50_radio.png");
        d.findObject(By.desc("favorite")).click();
        Thread.sleep(800);
        assertTrue("favorite saved", p.getString("radiofav", "[]").length() > 5);
        assertTrue("favorite did not start playback", !d.hasObject(By.textContains("Stop")));
        d.findObject(By.desc("play station")).click();
        assertTrue("button turns into Stop", wait(By.textContains("Stop"), 10000));
        Thread.sleep(8000);
        d.executeShellCommand("screencap -p /data/local/tmp/shots/51_radio_playing.png");
        boolean playing = d.hasObject(By.textStartsWith("Playing:"));
        boolean err = d.hasObject(By.textStartsWith("Could not play"));
        android.util.Log.w("Mawj", "RADIO playing=" + playing + " error=" + err);
        d.findObject(By.textContains("Stop")).click();
        assertTrue("stop returns to Play", wait(By.textContains("Play"), 5000));
        d.pressBack();
        Thread.sleep(800);
        assertTrue("back closes radio", d.hasObject(By.text("More")));
    }
}
