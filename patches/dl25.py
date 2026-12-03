import sys
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(M, encoding="utf-8").read()


def rep(old, new, label):
    global s
    if s.count(old) != 1:
        print("PATCHFAIL " + label + " count=" + str(s.count(old)))
        sys.exit(1)
    s = s.replace(old, new)


# ---- 1. state fields
rep('''    private List<Vid> queue = new ArrayList<>();
    private int queuePos = -1;
''', '''    /** Source-aware playback context (queue, source type, source channel, autoplay). */
    private final PlaybackContext ctx = new PlaybackContext();
    private org.schabi.newpipe.extractor.linkhandler.ListLinkHandler ctxTab;
    private org.schabi.newpipe.extractor.Page ctxNext;
    private boolean ctxLoading;
    private int skipBudget;
    private boolean panelIsCtx;
    private ProfileScreen hiddenProfile;
''', "fields")

# ---- 2. main list click = global feed context
rep('''                queue = new ArrayList<>(items);
                queuePos = pos;
                play(items.get(pos).url, items.get(pos).name);''', '''                dropHiddenProfile();
                ctx.startGlobal(items, pos);
                skipBudget = 0;
                play(items.get(pos).url, items.get(pos).name);''', "listclick")

# ---- 3. feed panel click
rep('''            queue = new ArrayList<>(panelData);
            queuePos = pos;
            if (lmode() != 2) panelOpen = false;''', '''            skipBudget = 0;
            if (panelIsCtx && ctx.sourceType() != PlaybackContext.Source.GLOBAL_FEED) {
                ctx.moveTo(pos);
            } else {
                dropHiddenProfile();
                ctx.startGlobal(panelData, pos);
            }
            if (lmode() != 2) panelOpen = false;''', "panelclick")

# ---- 4. panel data source
rep('''        List<Vid> src = !feedAll.isEmpty() ? feedAll : (queue != null && !queue.isEmpty() ? queue : loadVids("history"));''',
    '''        List<Vid> src = !feedAll.isEmpty() ? feedAll : (ctx.size() > 0 ? ctx.queue() : loadVids("history"));
        panelIsCtx = feedAll.isEmpty() && ctx.size() > 0;''', "panelsrc")

# ---- 5. swipe / next / prev
i0 = s.index("    private void swipeVideo(int d) {")
i1 = s.index("    private void hookVideoSize() {")
s = s[:i0] + '''    private void swipeVideo(int d) {
        if (ctx.size() == 0) {
            Toast.makeText(this, "No other video in the queue. Start a video from a list or the Feed panel.", Toast.LENGTH_SHORT).show();
            return;
        }
        Vid n = ctx.step(d);
        if (n == null) {
            if (d > 0 && ctx.sourceType() == PlaybackContext.Source.CHANNEL && ctx.hasMore()) {
                loadMoreChannel(() -> {
                    Vid m = ctx.step(1);
                    if (m != null) {
                        skipBudget = 0;
                        play(m.url, m.name);
                    } else {
                        endOfQueue();
                    }
                });
                return;
            }
            Toast.makeText(this, d > 0 ? (ctx.sourceType() == PlaybackContext.Source.CHANNEL ? "End of this channel's videos" : "Last video in the queue") : "First video in the queue", Toast.LENGTH_SHORT).show();
            return;
        }
        skipBudget = 0;
        play(n.url, n.name);
    }

    /** Called when a video ends. Channel context stays in the channel; feed context follows the feed order. */
    private void autoAdvance() {
        ctx.setAutoplayEnabled(prefs.getBoolean("autonext", true));
        if (!ctx.autoplayEnabled()) return;
        Vid n = ctx.nextForAutoplay();
        if (n != null) {
            skipBudget = 3;
            play(n.url, n.name);
            return;
        }
        if (ctx.sourceType() == PlaybackContext.Source.CHANNEL && ctx.hasMore()) {
            loadMoreChannel(() -> {
                Vid m = ctx.nextForAutoplay();
                if (m != null) {
                    skipBudget = 3;
                    play(m.url, m.name);
                } else {
                    endOfQueue();
                }
            });
            return;
        }
        endOfQueue();
    }

    private void endOfQueue() {
        if (ctx.sourceType() == PlaybackContext.Source.CHANNEL) {
            Toast.makeText(this, "End of this channel's videos", Toast.LENGTH_SHORT).show();
        } else if (ctx.size() > 1) {
            Toast.makeText(this, "End of the queue", Toast.LENGTH_SHORT).show();
        }
    }

    /** Loads the next page of the source channel into the queue (once at a time, only for the current context). */
    private void loadMoreChannel(final Runnable done) {
        if (ctxLoading || ctxTab == null || ctxNext == null || ctx.sourceType() != PlaybackContext.Source.CHANNEL) return;
        ctxLoading = true;
        final int gen = ctx.generation();
        final org.schabi.newpipe.extractor.linkhandler.ListLinkHandler tab = ctxTab;
        final org.schabi.newpipe.extractor.Page np = ctxNext;
        status.setText("Loading more channel videos...");
        io.execute(() -> {
            final List<Vid> add = new ArrayList<>();
            org.schabi.newpipe.extractor.Page nn = null;
            boolean ok = true;
            try {
                org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage<InfoItem> pg =
                        ChannelTabInfo.getMoreItems(ServiceList.YouTube, tab, np);
                for (InfoItem it : pg.getItems()) {
                    if (it instanceof StreamInfoItem) add.add(Vid.of((StreamInfoItem) it));
                }
                nn = pg.getNextPage();
            } catch (Throwable e) {
                android.util.Log.w("Mawj", "channel queue page failed: " + e);
                ok = false;
            }
            final org.schabi.newpipe.extractor.Page fnn = nn;
            final boolean fok = ok;
            runOnUiThread(() -> {
                ctxLoading = false;
                if (gen != ctx.generation()) return;
                ctxNext = fok ? fnn : null;
                ctx.appendPage(add, ctxNext != null);
                done.run();
            });
        });
    }

    private void dropHiddenProfile() {
        ProfileScreen h = hiddenProfile;
        hiddenProfile = null;
        if (h != null) h.dlg.dismiss();
    }

''' + s[i1:]

# ---- 6. autoplay listener
rep('''                else if (st == Player.STATE_ENDED && prefs.getBoolean("autonext", true)
                        && queuePos >= 0 && queuePos + 1 < queue.size()) {
                    queuePos++;
                    play(queue.get(queuePos).url, queue.get(queuePos).name);
                }''', '''                else if (st == Player.STATE_ENDED) autoAdvance();''', "listener")

rep('''        player.addListener(listener);''', '''        skipBudget = 0;
        player.addListener(listener);''', "budget reset")

# ---- 7. play failure: skip unavailable videos while autoplaying
rep('''                runOnUiThread(() -> {
                    status.setText("Could not load: " + e);''', '''                runOnUiThread(() -> {
                    if (skipBudget > 0 && ctx.size() > 0) {
                        skipBudget--;
                        ctx.markFailed(url);
                        Vid nx = ctx.nextForAutoplay();
                        if (nx != null) {
                            Toast.makeText(this, "Skipped an unavailable video", Toast.LENGTH_SHORT).show();
                            play(nx.url, nx.name);
                            return;
                        }
                    }
                    status.setText("Could not load: " + e);''', "playfail")

# ---- 8. channel profile pick starts a channel context and keeps the page for returning
rep('''                queue = new ArrayList<>(vl);
                queuePos = i;
                Vid pick = vl.get(i);
                dlg.dismiss();
                play(pick.url, pick.name);''', '''                Vid pick = vl.get(i);
                ctx.startChannel(ci != null && ci.getId() != null ? ci.getId() : PlaybackContext.channelIdOf(url), vl, i, next != null);
                ctxTab = tab;
                ctxNext = next;
                skipBudget = 0;
                if (hiddenProfile != null && hiddenProfile != ProfileScreen.this) dropHiddenProfile();
                hiddenProfile = ProfileScreen.this;
                dlg.hide();
                play(pick.url, pick.name);''', "channelpick")

rep('''            dlg.setOnDismissListener(d -> {
                if (profileDlg == dlg) profileDlg = null;
            });''', '''            dlg.setOnDismissListener(d -> {
                if (profileDlg == dlg) profileDlg = null;
                if (hiddenProfile != null && hiddenProfile.dlg == dlg) hiddenProfile = null;
            });''', "dismiss listener")

rep('''        if (profileDlg != null && profileDlg.isShowing()) return;
        new ProfileScreen(url, nameHint == null ? "" : nameHint);''', '''        if (profileDlg != null && profileDlg.isShowing()) return;
        if (hiddenProfile != null) {
            String cid = PlaybackContext.channelIdOf(url);
            if (url.equals(hiddenProfile.url) || (cid != null && cid.equals(ctx.sourceChannelId()))) {
                hiddenProfile.dlg.show();
                return;
            }
            dropHiddenProfile();
        }
        new ProfileScreen(url, nameHint == null ? "" : nameHint);''', "openChannelProfile")

# ---- 9. queue dialog
i0 = s.index("    private void showQueue() {")
i1 = s.index("    private static final int DLG_TEXT")
s = s[:i0] + '''    private void showQueue() {
        if (ctx.size() == 0) {
            Toast.makeText(this, "Queue is empty. Start a video from a list to build a queue.", Toast.LENGTH_LONG).show();
            return;
        }
        final List<Vid> q = ctx.queue();
        String[] labels = new String[q.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = (i == ctx.currentQueueIndex() ? "\\u25B6 " : "") + q.get(i).name;
        String src = ctx.sourceType() == PlaybackContext.Source.CHANNEL ? " - channel" : "";
        new AlertDialog.Builder(this).setTitle("Queue (" + q.size() + ")" + src).setItems(labels, (d1, w) -> {
            Vid p = ctx.moveTo(w);
            if (p != null) {
                skipBudget = 0;
                play(p.url, p.name);
            }
        }).show();
    }

''' + s[i1:]

# ---- 10. pasted / shared / external link: standalone context, never inherits an old queue
rep('''        if (q.contains("youtu.be/") || q.contains("youtube.com/")) {
            play(q, q);
            return;
        }''', '''        if (q.contains("youtu.be/") || q.contains("youtube.com/")) {
            dropHiddenProfile();
            ctx.startStandalone(q);
            skipBudget = 0;
            play(q, q);
            return;
        }''', "go")

open(M, "w", encoding="utf-8").write(s)

# ---- new files
P = "app/src/main/java/com/yusufmawj/app/PlaybackContext.java"
open(P, "w", encoding="utf-8").write('''package com.yusufmawj.app;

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
''')

T = "app/src/test/java/com/yusufmawj/app/PlaybackContextTest.java"
open(T, "w", encoding="utf-8").write('''package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class PlaybackContextTest {
    private static MainActivity.Vid v(String url, String ch) {
        MainActivity.Vid x = new MainActivity.Vid();
        x.url = url;
        x.name = url;
        x.chUrl = ch;
        return x;
    }

    private static List<MainActivity.Vid> chan(String ch, int n) {
        List<MainActivity.Vid> l = new ArrayList<>();
        for (int i = 1; i <= n; i++) l.add(v(ch + "-v" + i, "https://www.youtube.com/channel/" + ch));
        return l;
    }

    /** Edge 1: channel A, video 1 -> 2 -> 3 -> 4 in channel order. */
    @Test
    public void channelAutoplaysInOrder() {
        PlaybackContext c = new PlaybackContext();
        c.startChannel("A", chan("A", 4), 0, false);
        assertEquals(PlaybackContext.Source.CHANNEL, c.sourceType());
        assertEquals("A", c.sourceChannelId());
        assertEquals("A-v1", c.currentVideoId());
        assertEquals("A-v2", c.nextForAutoplay().url);
        assertEquals("A-v3", c.nextForAutoplay().url);
        assertEquals("A-v4", c.nextForAutoplay().url);
        assertNull(c.nextForAutoplay());
    }

    /** Edge 2: global feed follows the feed order, even across channels, and is not turned into a channel queue. */
    @Test
    public void globalFeedKeepsFeedOrder() {
        List<MainActivity.Vid> feed = new ArrayList<>();
        feed.add(v("f1", "chX"));
        feed.add(v("f2", "chX"));
        feed.add(v("f3", "chY"));
        feed.add(v("f4", "chX"));
        PlaybackContext c = new PlaybackContext();
        c.startGlobal(feed, 0);
        assertEquals(PlaybackContext.Source.GLOBAL_FEED, c.sourceType());
        assertNull(c.sourceChannelId());
        assertEquals("f2", c.nextForAutoplay().url);
        assertEquals("f3", c.nextForAutoplay().url);
        assertEquals("f4", c.nextForAutoplay().url);
        assertEquals(java.util.Arrays.asList("f1", "f2", "f3", "f4"), c.queueVideoIds());
    }

    /** Edge 3: channel A then channel B: autoplay follows B only. */
    @Test
    public void switchingChannelReplacesContext() {
        PlaybackContext c = new PlaybackContext();
        c.startChannel("A", chan("A", 3), 1, false);
        int g = c.generation();
        c.startChannel("B", chan("B", 3), 0, false);
        assertTrue(c.generation() != g);
        assertEquals("B", c.sourceChannelId());
        assertEquals("B-v2", c.nextForAutoplay().url);
        for (String id : c.queueVideoIds()) assertTrue(id.startsWith("B-"));
    }

    /** Edge 4: global feed, then a channel: channel-based. And back to the feed: global again, channel id cleared. */
    @Test
    public void feedToChannelAndBack() {
        PlaybackContext c = new PlaybackContext();
        List<MainActivity.Vid> feed = new ArrayList<>();
        feed.add(v("f1", "x"));
        feed.add(v("f2", "y"));
        c.startGlobal(feed, 0);
        c.startChannel("A", chan("A", 3), 0, false);
        assertEquals(PlaybackContext.Source.CHANNEL, c.sourceType());
        assertEquals("A-v2", c.nextForAutoplay().url);
        c.startGlobal(feed, 1);
        assertEquals(PlaybackContext.Source.GLOBAL_FEED, c.sourceType());
        assertNull(c.sourceChannelId());
        assertEquals("f2", c.currentVideoId());
    }

    /** Edge 5: autoplay flag is tracked; callers do not advance when it is off. */
    @Test
    public void autoplayFlag() {
        PlaybackContext c = new PlaybackContext();
        assertTrue(c.autoplayEnabled());
        c.setAutoplayEnabled(false);
        assertFalse(c.autoplayEnabled());
        c.startChannel("A", chan("A", 3), 0, false);
        assertFalse(c.autoplayEnabled());
        assertEquals("A-v1", c.currentVideoId());
    }

    /** Edge 6: end of the channel; more pages extend the queue; no wrap-around, no loop. */
    @Test
    public void endOfChannelAndPaging() {
        PlaybackContext c = new PlaybackContext();
        c.startChannel("A", chan("A", 2), 1, true);
        assertNull(c.nextForAutoplay());
        assertTrue(c.hasMore());
        List<MainActivity.Vid> page = chan("A", 4);
        assertEquals(2, c.appendPage(page, false));
        assertFalse(c.hasMore());
        assertEquals("A-v3", c.nextForAutoplay().url);
        assertEquals("A-v4", c.nextForAutoplay().url);
        assertNull(c.nextForAutoplay());
        assertEquals(4, c.size());
    }

    /** Edge 7: back and forward keep the queue order; ends do not wrap. */
    @Test
    public void backAndForward() {
        PlaybackContext c = new PlaybackContext();
        c.startChannel("A", chan("A", 3), 0, false);
        assertNull(c.step(-1));
        assertEquals("A-v2", c.step(1).url);
        assertEquals("A-v3", c.step(1).url);
        assertNull(c.step(1));
        assertEquals("A-v2", c.step(-1).url);
        assertEquals("A-v1", c.step(-1).url);
        assertEquals(0, c.currentQueueIndex());
        assertEquals("A-v3", c.moveTo(2).url);
        assertNull(c.moveTo(7));
        assertEquals(2, c.currentQueueIndex());
    }

    /** Edge 8 and 9 (model part): the context is plain state, unchanged by anything except an explicit new start. */
    @Test
    public void contextSurvivesWithoutNewStart() {
        PlaybackContext c = new PlaybackContext();
        c.startChannel("A", chan("A", 4), 2, false);
        List<String> before = c.queueVideoIds();
        assertEquals("A-v3", c.currentVideoId());
        assertEquals(before, c.queueVideoIds());
        assertEquals("A", c.sourceChannelId());
        assertEquals(2, c.currentQueueIndex());
    }

    /** Edge 10: external link = single video, no channel, no invented queue. */
    @Test
    public void externalLinkIsStandalone() {
        PlaybackContext c = new PlaybackContext();
        c.startChannel("A", chan("A", 3), 0, true);
        c.startStandalone("https://youtu.be/xyz");
        assertEquals(PlaybackContext.Source.STANDALONE, c.sourceType());
        assertNull(c.sourceChannelId());
        assertEquals(1, c.size());
        assertEquals("https://youtu.be/xyz", c.currentVideoId());
        assertNull(c.nextForAutoplay());
        assertFalse(c.hasMore());
        assertEquals(0, c.appendPage(chan("A", 2), true));
    }

    @Test
    public void duplicatesAreRemovedAndSelectionKept() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("a", null));
        l.add(v("b", null));
        l.add(v("a", null));
        l.add(v("c", null));
        PlaybackContext c = new PlaybackContext();
        c.startGlobal(l, 3);
        assertEquals(java.util.Arrays.asList("a", "b", "c"), c.queueVideoIds());
        assertEquals("c", c.currentVideoId());
        assertEquals(2, c.currentQueueIndex());
    }

    @Test
    public void unavailableVideoIsSkipped() {
        PlaybackContext c = new PlaybackContext();
        c.startChannel("A", chan("A", 4), 0, false);
        assertEquals("A-v2", c.nextForAutoplay().url);
        c.markFailed("A-v3");
        assertEquals("A-v4", c.nextForAutoplay().url);
        assertNull(c.nextForAutoplay());
    }

    @Test
    public void emptyAndBadInput() {
        PlaybackContext c = new PlaybackContext();
        c.startGlobal(new ArrayList<MainActivity.Vid>(), 0);
        assertEquals(0, c.size());
        assertNull(c.currentVideoId());
        assertNull(c.nextForAutoplay());
        c.startGlobal(null, 3);
        assertNull(c.step(1));
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("a", null));
        c.startGlobal(l, 9);
        assertEquals("a", c.currentVideoId());
    }

    @Test
    public void channelIdParsing() {
        assertEquals("UC123", PlaybackContext.channelIdOf("https://www.youtube.com/channel/UC123"));
        assertEquals("UC123", PlaybackContext.channelIdOf("https://www.youtube.com/channel/UC123/videos?x=1"));
        assertEquals("@abc", PlaybackContext.channelIdOf("https://www.youtube.com/@abc/"));
        assertNull(PlaybackContext.channelIdOf(null));
        assertNull(PlaybackContext.channelIdOf(""));
    }
}
''')

U = "app/src/androidTest/java/com/yusufmawj/app/PlaybackQueueUiTest.java"
open(U, "w", encoding="utf-8").write('''package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;

import androidx.test.core.app.ActivityScenario;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Wiring check of the real activity: next/swipe and autoplay follow the playback context (no network video needed). */
public class PlaybackQueueUiTest {
    private static MainActivity.Vid v(String u) {
        MainActivity.Vid x = new MainActivity.Vid();
        x.url = u;
        x.name = u;
        return x;
    }

    private static PlaybackContext ctx(MainActivity a) throws Exception {
        Field f = MainActivity.class.getDeclaredField("ctx");
        f.setAccessible(true);
        return (PlaybackContext) f.get(a);
    }

    private static void call(MainActivity a, String n, Class<?>[] t, Object... args) throws Exception {
        Method m = MainActivity.class.getDeclaredMethod(n, t);
        m.setAccessible(true);
        m.invoke(a, args);
    }

    @Test
    public void swipeAndAutoplayFollowContext() throws Exception {
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        final int[] r = new int[4];
        final String[] src = new String[1];
        sc.onActivity(a -> {
            try {
                List<MainActivity.Vid> l = new ArrayList<>();
                for (int i = 1; i <= 4; i++) l.add(v("https://www.youtube.com/watch?v=chanvid" + i));
                ctx(a).startChannel("CH-A", l, 0, false);
                src[0] = ctx(a).sourceType().name() + "/" + ctx(a).sourceChannelId();
                call(a, "swipeVideo", new Class<?>[]{int.class}, 1);
                r[0] = ctx(a).currentQueueIndex();
                call(a, "swipeVideo", new Class<?>[]{int.class}, -1);
                r[1] = ctx(a).currentQueueIndex();
                a.getSharedPreferences("mawj", 0).edit().putBoolean("autonext", false).commit();
                call(a, "autoAdvance", new Class<?>[]{});
                r[2] = ctx(a).currentQueueIndex();
                a.getSharedPreferences("mawj", 0).edit().putBoolean("autonext", true).commit();
                call(a, "autoAdvance", new Class<?>[]{});
                r[3] = ctx(a).currentQueueIndex();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertEquals("CHANNEL/CH-A", src[0]);
        assertEquals("swipe next", 1, r[0]);
        assertEquals("swipe back", 0, r[1]);
        assertEquals("autoplay off must not move", 0, r[2]);
        assertEquals("autoplay on moves to next channel video", 1, r[3]);
    }
}
''')

G = "app/build.gradle"
g = open(G, encoding="utf-8").read()
if g.count("versionCode 34") != 1 or g.count("'0.24.1'") != 1:
    print("PATCHFAIL gradle")
    sys.exit(1)
g = g.replace("versionCode 34", "versionCode 35").replace("'0.24.1'", "'0.25.0'")
open(G, "w", encoding="utf-8").write(g)
open("VERSION", "w").write("0.25.0\n")
print("dl25 applied")
