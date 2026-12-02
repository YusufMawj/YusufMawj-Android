package com.yusufmawj.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertTrue;

import android.util.Log;
import android.widget.EditText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class AppUiTest {
    private ActivityScenario<MainActivity> scenario;
    private UiDevice device;

    @Before
    public void setUp() {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        scenario = ActivityScenario.launch(MainActivity.class);
    }

    @After
    public void tearDown() throws Exception {
        device.setOrientationNatural();
        scenario.close();
    }

    private void typeAndGo(String text) {
        onView(isAssignableFrom(EditText.class)).perform(replaceText(text), closeSoftKeyboard());
        onView(withText("Go")).perform(click());
    }

    private String waitForAny(long ms, String... startsOrContains) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            for (String s : startsOrContains) {
                if (device.hasObject(By.textContains(s))) return s;
            }
            Thread.sleep(500);
        }
        return null;
    }

    @Test
    public void mainControlsAreVisible() {
        for (String t : new String[]{"Search", "Feed", "Subs", "More", "Go", "i"}) {
            onView(withText(t)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void moreMenuListsAllSections() {
        onView(withText("More")).perform(click());
        for (String t : new String[]{"Playlists", "History", "Downloads", "Trending", "Live", "Settings"}) {
            onView(withText(t)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void settingsOpensAndCloses() {
        onView(withText("More")).perform(click());
        onView(withText("Settings")).perform(click());
        onView(withText("Clear history")).check(matches(isDisplayed()));
        pressBack();
        onView(withText("More")).check(matches(isDisplayed()));
    }

    @Test
    public void emptyScreensShowMessages() {
        onView(withText("More")).perform(click());
        onView(withText("History")).perform(click());
        onView(withText("History is empty.")).check(matches(isDisplayed()));
        onView(withText("More")).perform(click());
        onView(withText("Downloads")).perform(click());
        onView(withText("No downloads yet.")).check(matches(isDisplayed()));
        onView(withText("More")).perform(click());
        onView(withText("Playlists")).perform(click());
        onView(withText("No playlists. Open a video and tap Add to playlist.")).check(matches(isDisplayed()));
    }

    @Test
    public void subscriptionsEmptyMessage() {
        onView(withText("Subs")).perform(click());
        assertTrue(device.wait(androidx.test.uiautomator.Until.hasObject(By.textStartsWith("No subscriptions yet")), 5000));
    }

    @Test
    public void aboutShowsLicense() {
        onView(withText("i")).perform(click());
        assertTrue("About title missing", device.wait(androidx.test.uiautomator.Until.hasObject(By.text("About")), 5000));
        onView(withText(org.hamcrest.Matchers.containsString("GPL-3.0"))).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).check(matches(isDisplayed()));
    }

    @Test
    public void emptyInputDoesNothing() {
        onView(withText("Go")).perform(click());
        onView(withText("Go")).check(matches(isDisplayed()));
    }

    @Test
    public void backFromSubsReturnsToSearch() {
        onView(withText("Subs")).perform(click());
        pressBack();
        assertTrue(device.wait(androidx.test.uiautomator.Until.hasObject(By.textStartsWith("Type a search")), 5000));
    }

    @Test
    public void repeatedNavigationDoesNotCrash() {
        for (int i = 0; i < 30; i++) {
            onView(withText("Subs")).perform(click());
            onView(withText("Feed")).perform(click());
            onView(withText("Search")).perform(click());
        }
        onView(withText("Go")).check(matches(isDisplayed()));
    }

    @Test
    public void rotationKeepsControls() throws Exception {
        device.setOrientationLeft();
        Thread.sleep(1500);
        onView(withText("More")).check(matches(isDisplayed()));
        device.setOrientationNatural();
        Thread.sleep(1500);
        onView(withText("More")).check(matches(isDisplayed()));
    }

    @Test
    public void invalidYoutubeLinkFailsGracefully() throws Exception {
        typeAndGo("https://www.youtube.com/watch?v=zzzzzzzzzzz");
        String r = waitForAny(60000, "Could not load", "No playable", "Playing");
        Log.i("QA", "invalidLink outcome=" + r);
        assertTrue("app neither reported an error nor played", r != null);
    }

    @Test
    public void searchReportsResultsOrError() throws Exception {
        typeAndGo("nasa");
        String r = waitForAny(60000, "Search failed", " results");
        Log.i("QA", "search outcome=" + r);
        assertTrue("search hung", r != null);
    }
}
