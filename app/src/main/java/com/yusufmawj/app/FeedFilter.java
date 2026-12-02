package com.yusufmawj.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Pure logic for the Feed filters: channel, order and watched state combine independently. */
public final class FeedFilter {
    private FeedFilter() {
    }

    public static final String UNCLASSIFIED = "\u0000unclassified";
    public static final int WATCH_ALL = 0, WATCH_UNWATCHED = 1, WATCH_WATCHED = 2;
    public static final int NEWEST = 0, OLDEST = 1;

    public static String chanKey(MainActivity.Vid v) {
        return v.chan == null || v.chan.trim().isEmpty() ? UNCLASSIFIED : v.chan;
    }

    /** chan == null means all channels. */
    public static List<MainActivity.Vid> apply(List<MainActivity.Vid> all, String chan, int order, int watch, Set<String> watchedUrls) {
        List<MainActivity.Vid> out = new ArrayList<>();
        for (MainActivity.Vid v : all) {
            if (chan != null && !chan.equals(chanKey(v))) continue;
            boolean w = watchedUrls != null && watchedUrls.contains(v.url);
            if (watch == WATCH_UNWATCHED && w) continue;
            if (watch == WATCH_WATCHED && !w) continue;
            out.add(v);
        }
        if (order == OLDEST) {
            java.util.Collections.sort(out, (a, b) -> {
                if (a.ts == b.ts) return 0;
                if (a.ts == 0) return 1;
                if (b.ts == 0) return -1;
                return a.ts < b.ts ? -1 : 1;
            });
        } else {
            MainActivity.Vid.sortNewest(out);
        }
        return out;
    }

    /** channel key -> number of videos, sorted by name (unclassified last). */
    public static LinkedHashMap<String, Integer> channelCounts(List<MainActivity.Vid> all) {
        TreeMap<String, Integer> t = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        int unclassified = 0;
        for (MainActivity.Vid v : all) {
            String k = chanKey(v);
            if (UNCLASSIFIED.equals(k)) {
                unclassified++;
            } else {
                Integer c = t.get(k);
                t.put(k, c == null ? 1 : c + 1);
            }
        }
        LinkedHashMap<String, Integer> r = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : t.entrySet()) r.put(e.getKey(), e.getValue());
        if (unclassified > 0) r.put(UNCLASSIFIED, unclassified);
        return r;
    }

    /** Partial, case-insensitive match; Arabic and English names. */
    public static List<String> matchNames(List<String> names, String q) {
        String s = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<String> r = new ArrayList<>();
        for (String n : names) {
            if (s.isEmpty() || n.toLowerCase(Locale.ROOT).contains(s)) r.add(n);
        }
        return r;
    }
}
