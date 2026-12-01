package com.yusufmawj.app;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;

import org.junit.Test;

public class ShotsTest {
    @Test
    public void takeScreenshots() throws Exception {
        UiDevice d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        d.executeShellCommand("mkdir -p /data/local/tmp/shots");
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(2000);
        d.executeShellCommand("screencap -p /data/local/tmp/shots/1_home.png");
        d.click(40, 90);
        Thread.sleep(1200);
        d.executeShellCommand("screencap -p /data/local/tmp/shots/2_drawer.png");
        if (d.hasObject(By.text("Live"))) {
            d.findObject(By.text("Live")).click();
            Thread.sleep(8000);
        }
        d.executeShellCommand("screencap -p /data/local/tmp/shots/3_live.png");
        sc.close();
    }
}
