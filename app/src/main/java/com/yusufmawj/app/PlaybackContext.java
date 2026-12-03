package com.yusufmawj.app;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Source-aware playback context. Pure Java (no Android types) so it is unit tested on the JVM.
 * CHANNEL: queue = that channel's videos in channel order, autoplay never leaves the channel.
 * GLOBAL_FEED: queue = the list the video was started from (feed/search/trending/history), order untouched.
 * STANDALONE: a single video opened from an external link; no queue is invented.
 */
final class PlaybackContext {
    enum Source { CHANNEL, GLOBAL_FEED, STANDALONE }

    private Source sourceType = Source.STANDALONE;
    private String sourceChannelId;
    private final List<MainActivity.Vid> queue = new ArrayList<>();
    private int index = -1;
    private boolean autoplayEnabled = true;
    private boolean hasMore;
    private final Set<String> failed = new HashSet<>();
    private int generation;

    Source sourceType() { return sourceType; }

    String sourceChannelId() { return sourceChannelId; }

    String currentVideoId() { return index >= 0 && index < queue.size() ? queue.get(index).url : null; }

    int currentQueueIndex() { return index; }

    List<String> queueVideoIds() {
        List<String> ids = new ArrayList<>();
        for (MainActivity.Vid v : queue) ids.add(v.url);
        return ids;
    }

    List<MainActivity.Vid> queue() { return new ArrayList<>(queue); }

    int size() { return queue.size(); }

    boolean autoplayEnabled() { return autoplayEnabled; }

    void setAutoplayEnabled(boolean on) { autoplayEnabled = on; }

    boolean hasMore() { return hasMore; }

    /** Changes on every new context so a late network result can tell it is stale. */
    int generation() { return generation; }

    void startGlobal(List<MainActivity.Vid> list, int pos) {
        begin(Source.GLOBAL_FEED, null, list, pos, false);
    }

    void startChannel(String channelId, List<MainActivity.Vid> list, int pos, boolean more) {
        begin(Source.CHANNEL, channelId, list, pos, more);
    }

    void startStandalone(String url) {
        MainActivity.Vid v = new MainActivity.Vid();
        v.url = url;
        v.name = url;
        List<MainActivity.Vid> one = new ArrayList<>();
        one.add(v);
        begin(Source.STANDALONE, null, one, 0, false);
    }

    private void begin(Source src, String channelId, List<MainActivity.Vid> list, int pos, boolean more) {
        String sel = list != null && pos >= 0 && pos < list.size() ? list.get(pos).url : null;
        queue.clear();
        failed.clear();
        Set<String> seen = new LinkedHashSet<>();
        if (list != null) {
            for (MainActivity.Vid v : list) {
                if (v == null || v.url == null || !seen.add(v.url)) continue;
                queue.add(v);
            }
        }
        index = -1;
        for (int i = 0; i < queue.size(); i++) {
            if (queue.get(i).url.equals(sel)) {
                index = i;
                break;
            }
        }
        if (index < 0 && !queue.isEmpty()) index = 0;
        sourceType = src;
        sourceChannelId = src == Source.CHANNEL ? channelId : null;
        hasMore = src == Source.CHANNEL && more;
        generation++;
    }

    /** Makes queue position i current. Returns the video, or null when i is out of range. */
    MainActivity.Vid moveTo(int i) {
        if (i < 0 || i >= queue.size()) return null;
        index = i;
        return queue.get(i);
    }

    /** Next (d=1) or previous (d=-1) item in the queue; null at either end. No wrap-around. */
    MainActivity.Vid step(int d) { return moveTo(index + d); }

    /** Next item that has not failed to load, after the current one; null at the end. No wrap-around. */
    MainActivity.Vid nextForAutoplay() {
        for (int n = index + 1; n < queue.size(); n++) {
            if (!failed.contains(queue.get(n).url)) return moveTo(n);
        }
        return null;
    }

    void markFailed(String url) {
        if (url != null) failed.add(url);
    }

    /** Appends a further channel page (channel context only). Skips videos already queued. Returns how many were added. */
    int appendPage(List<MainActivity.Vid> more, boolean stillMore) {
        if (sourceType != Source.CHANNEL) return 0;
        Set<String> have = new HashSet<>(queueVideoIds());
        int added = 0;
        if (more != null) {
            for (MainActivity.Vid v : more) {
                if (v == null || v.url == null || !have.add(v.url)) continue;
                queue.add(v);
                added++;
            }
        }
        hasMore = stillMore;
        return added;
    }

    /** Channel id from a channel url: the id after /channel/, otherwise the last path segment (for example @handle). */
    static String channelIdOf(String url) {
        if (url == null) return null;
        String u = url.trim();
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (u.isEmpty()) return null;
        int c = u.indexOf("/channel/");
        if (c >= 0) {
            String r = u.substring(c + 9);
            int sl = r.indexOf('/');
            return sl >= 0 ? r.substring(0, sl) : r;
        }
        int sl = u.lastIndexOf('/');
        String last = sl >= 0 ? u.substring(sl + 1) : u;
        return last.isEmpty() ? null : last;
    }
}
