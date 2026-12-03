package com.yusufmawj.app;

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
