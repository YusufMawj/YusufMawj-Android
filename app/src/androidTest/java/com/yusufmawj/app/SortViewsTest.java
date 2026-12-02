package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class SortViewsTest {

    private static MainActivity.Vid v(String url, long ts, long views) {
        MainActivity.Vid x = new MainActivity.Vid();
        x.url = url;
        x.name = url;
        x.ts = ts;
        x.views = views;
        return x;
    }

    private static String order(List<MainActivity.Vid> l) {
        StringBuilder sb = new StringBuilder();
        for (MainActivity.Vid x : l) sb.append(x.url);
        return sb.toString();
    }

    @Test
    public void newestFirstUnknownLast() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("a", 100, 5));
        l.add(v("b", 0, 5));
        l.add(v("c", 300, 5));
        MainActivity.Vid.sortBy(l, 1);
        assertEquals("cab", order(l));
    }

    @Test
    public void oldestFirstUnknownLast() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("c", 300, 5));
        l.add(v("b", 0, 5));
        l.add(v("a", 100, 5));
        MainActivity.Vid.sortBy(l, 2);
        assertEquals("acb", order(l));
    }

    @Test
    public void mostViewedUnknownLast() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("a", 1, 50));
        l.add(v("b", 1, -1));
        l.add(v("c", 1, 9000));
        MainActivity.Vid.sortBy(l, 3);
        assertEquals("cab", order(l));
    }

    @Test
    public void leastViewedUnknownLast() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("c", 1, 9000));
        l.add(v("b", 1, -1));
        l.add(v("a", 1, 50));
        MainActivity.Vid.sortBy(l, 4);
        assertEquals("acb", order(l));
    }

    @Test
    public void relevanceKeepsSourceOrder() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("b", 1, 5));
        l.add(v("a", 9, 99999));
        MainActivity.Vid.sortBy(l, 0);
        assertEquals("ba", order(l));
    }

    @Test
    public void viewsFormatting() {
        assertEquals("1.2K views", MainActivity.Vid.fmtViews(1234, false));
        assertEquals("3M views", MainActivity.Vid.fmtViews(3000000, false));
        assertEquals("2.5B views", MainActivity.Vid.fmtViews(2500000000L, false));
        assertEquals("900 views", MainActivity.Vid.fmtViews(900, false));
        assertEquals("0 views", MainActivity.Vid.fmtViews(0, false));
        assertTrue(MainActivity.Vid.fmtViews(1500, true).contains("\u0623\u0644\u0641"));
        assertTrue(MainActivity.Vid.fmtViews(2000000, true).contains("\u0645\u0644\u064A\u0648\u0646"));
        assertTrue(MainActivity.Vid.fmtViews(10, true).contains("\u0645\u0634\u0627\u0647\u062F\u0629"));
    }

    @Test
    public void viewsSurviveJsonRoundTrip() throws Exception {
        MainActivity.Vid y = MainActivity.Vid.from(v("u", 1, 42000).toJson());
        assertEquals(42000, y.views);
        MainActivity.Vid z = MainActivity.Vid.from(v("u2", 1, -1).toJson());
        assertEquals(-1, z.views);
    }

    @Test
    public void dedupeKeepsFirstOccurrence() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("x", 1, 5));
        l.add(v("y", 1, 6));
        l.add(v("x", 2, 7));
        List<MainActivity.Vid> r = MainActivity.Vid.dedupe(l);
        assertEquals(2, r.size());
        assertEquals(5, r.get(0).views);
    }
}
