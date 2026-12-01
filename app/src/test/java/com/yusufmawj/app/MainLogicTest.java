package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class MainLogicTest {
    @Test
    public void vidJsonRoundTripKeepsFields() throws Exception {
        MainActivity.Vid v = new MainActivity.Vid();
        v.url = "https://www.youtube.com/watch?v=abc";
        v.name = "Title \u0639\u0631\u0628\u064a";
        v.uploader = "Chan";
        v.thumb = "https://i.ytimg.com/x.jpg";
        v.when = "2 days ago";
        v.dur = 125;
        JSONObject o = v.toJson();
        MainActivity.Vid r = MainActivity.Vid.from(new JSONObject(o.toString()));
        assertEquals(v.url, r.url);
        assertEquals(v.name, r.name);
        assertEquals(v.uploader, r.uploader);
        assertEquals(v.thumb, r.thumb);
        assertEquals(v.when, r.when);
        assertEquals(125, r.dur);
    }

    @Test
    public void vidNullFieldsBecomeNullAgain() throws Exception {
        MainActivity.Vid v = new MainActivity.Vid();
        v.url = "u";
        v.name = "n";
        MainActivity.Vid r = MainActivity.Vid.from(new JSONObject(v.toJson().toString()));
        assertNull(r.thumb);
        assertNull(r.when);
        assertEquals("", r.uploader);
    }

    @Test
    public void userAgentMatchesClientParam() {
        assertTrue(MainActivity.uaFor("https://x.googlevideo.com/v?c=ANDROID&a=1").contains("com.google.android.youtube"));
        assertTrue(MainActivity.uaFor("https://x.googlevideo.com/v?c=IOS&a=1").contains("com.google.ios.youtube"));
        assertEquals(AppDownloader.USER_AGENT, MainActivity.uaFor("https://x.googlevideo.com/v?c=WEB"));
    }

    @Test
    public void debugTagReportsClientAndLength() {
        assertEquals("[client WEB, clen]", MainActivity.dbg("https://h/v?c=WEB&clen=10&x=1"));
        assertEquals("[client ?, no-clen]", MainActivity.dbg("https://h/v?x=1"));
    }
}
