package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class FeedFilterTest {
    private static MainActivity.Vid v(String url, String chan, long ts) {
        MainActivity.Vid x = new MainActivity.Vid();
        x.url = url;
        x.chan = chan;
        x.ts = ts;
        return x;
    }

    private static List<MainActivity.Vid> data() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("a1", "العربية", 100));
        l.add(v("a2", "العربية", 300));
        l.add(v("b1", "BBC News عربي", 200));
        l.add(v("c1", "CNBC عربية", 400));
        l.add(v("u1", null, 50));
        return l;
    }

    private static String urls(List<MainActivity.Vid> l) {
        StringBuilder s = new StringBuilder();
        for (MainActivity.Vid x : l) s.append(x.url).append(' ');
        return s.toString().trim();
    }

    @Test
    public void allChannelsNewestFirst() {
        assertEquals("c1 a2 b1 a1 u1", urls(FeedFilter.apply(data(), null, FeedFilter.NEWEST, 0, null)));
    }

    @Test
    public void oneChannelOnly() {
        assertEquals("a2 a1", urls(FeedFilter.apply(data(), "العربية", FeedFilter.NEWEST, 0, null)));
    }

    @Test
    public void oldestOrderExact() {
        List<MainActivity.Vid> l = new ArrayList<>(data());
        l.remove(4);
        assertEquals("a1 b1 a2 c1", urls(FeedFilter.apply(l, null, FeedFilter.OLDEST, 0, null)));
    }

    @Test
    public void unwatchedAndWatched() {
        Set<String> w = new HashSet<>(Arrays.asList("a2", "c1"));
        assertEquals("b1 a1 u1", urls(FeedFilter.apply(data(), null, FeedFilter.NEWEST, FeedFilter.WATCH_UNWATCHED, w)));
        assertEquals("c1 a2", urls(FeedFilter.apply(data(), null, FeedFilter.NEWEST, FeedFilter.WATCH_WATCHED, w)));
    }

    @Test
    public void combinedChannelOrderWatch() {
        Set<String> w = new HashSet<>(Arrays.asList("a2"));
        assertEquals("a1", urls(FeedFilter.apply(data(), "العربية", FeedFilter.NEWEST, FeedFilter.WATCH_UNWATCHED, w)));
    }

    @Test
    public void unclassifiedIsSeparate() {
        assertEquals("u1", urls(FeedFilter.apply(data(), FeedFilter.UNCLASSIFIED, FeedFilter.NEWEST, 0, null)));
        assertEquals(1, (int) FeedFilter.channelCounts(data()).get(FeedFilter.UNCLASSIFIED));
        assertEquals(2, (int) FeedFilter.channelCounts(data()).get("العربية"));
    }

    @Test
    public void noResultsIsEmptyNotCrash() {
        assertTrue(FeedFilter.apply(data(), "nope", FeedFilter.NEWEST, 0, null).isEmpty());
        assertTrue(FeedFilter.apply(new ArrayList<MainActivity.Vid>(), null, 0, 0, null).isEmpty());
    }

    @Test
    public void searchPartialArabicEnglishAndCase() {
        List<String> names = Arrays.asList("العربية", "BBC News عربي", "CNBC عربية", "Al Jazeera");
        assertEquals(3, FeedFilter.matchNames(names, "عرب").size());
        assertEquals(1, FeedFilter.matchNames(names, "bbc").size());
        assertEquals(1, FeedFilter.matchNames(names, "JAZ").size());
        assertEquals(4, FeedFilter.matchNames(names, "").size());
    }
}
