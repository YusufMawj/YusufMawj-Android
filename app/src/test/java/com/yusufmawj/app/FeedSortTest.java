package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class FeedSortTest {
    private static MainActivity.Vid v(String url, long ts) {
        MainActivity.Vid x = new MainActivity.Vid();
        x.url = url;
        x.ts = ts;
        return x;
    }

    @Test
    public void newestFirst() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("a", 1000)); l.add(v("b", 3000)); l.add(v("c", 2000));
        MainActivity.Vid.sortNewest(l);
        assertEquals("b", l.get(0).url);
        assertEquals("c", l.get(1).url);
        assertEquals("a", l.get(2).url);
    }

    @Test
    public void unknownDatesLast() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("u", 0)); l.add(v("a", 5)); l.add(v("b", 9));
        MainActivity.Vid.sortNewest(l);
        assertEquals("u", l.get(2).url);
        assertEquals("b", l.get(0).url);
    }

    @Test
    public void stableForEqualTimes() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("x", 7)); l.add(v("y", 7)); l.add(v("z", 7));
        MainActivity.Vid.sortNewest(l);
        assertEquals("x", l.get(0).url);
        assertEquals("z", l.get(2).url);
    }

    @Test
    public void dedupeKeepsFirst() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("a", 1)); l.add(v("a", 2)); l.add(v("b", 3));
        assertEquals(2, MainActivity.Vid.dedupe(l).size());
        assertEquals(1, MainActivity.Vid.dedupe(l).get(0).ts);
    }

    @Test
    public void emptyListOk() {
        List<MainActivity.Vid> l = new ArrayList<>();
        MainActivity.Vid.sortNewest(l);
        assertEquals(0, MainActivity.Vid.dedupe(l).size());
    }
}
