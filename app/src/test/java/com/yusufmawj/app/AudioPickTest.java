package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.Test;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.AudioTrackType;

public class AudioPickTest {
    private static AudioStream a(String id, MediaFormat f, int br, String trackId, AudioTrackType t, String lang) {
        AudioStream.Builder b = new AudioStream.Builder().setId(id).setContent("https://x/" + id, true)
                .setMediaFormat(f).setAverageBitrate(br);
        if (trackId != null) b.setAudioTrackId(trackId).setAudioTrackName(trackId);
        if (t != null) b.setAudioTrackType(t);
        if (lang != null) b.setAudioLocale(new Locale(lang));
        return b.build();
    }

    @Test
    public void originalArabicBeatsHigherBitrateEnglishDub() {
        List<AudioStream> l = new ArrayList<>();
        l.add(a("dub", MediaFormat.M4A, 256, "en.1", AudioTrackType.DUBBED, "en"));
        l.add(a("orig", MediaFormat.M4A, 128, "ar.4", AudioTrackType.ORIGINAL, "ar"));
        assertEquals("orig", AudioPick.pick(l, null).getId());
    }

    @Test
    public void descriptiveNeverDefault() {
        List<AudioStream> l = new ArrayList<>();
        l.add(a("desc", MediaFormat.M4A, 256, "en.2", AudioTrackType.DESCRIPTIVE, "en"));
        l.add(a("orig", MediaFormat.M4A, 128, "ar.4", AudioTrackType.ORIGINAL, "ar"));
        assertEquals("orig", AudioPick.pick(l, null).getId());
    }

    @Test
    public void singleTrackIsKept() {
        List<AudioStream> l = new ArrayList<>();
        l.add(a("only", MediaFormat.M4A, 128, "en.4", AudioTrackType.ORIGINAL, "en"));
        assertEquals("only", AudioPick.pick(l, null).getId());
    }

    @Test
    public void noMetadataFallsBackToBestBitrate() {
        List<AudioStream> l = new ArrayList<>();
        l.add(a("lo", MediaFormat.M4A, 48, null, null, null));
        l.add(a("hi", MediaFormat.M4A, 128, null, null, null));
        assertEquals("hi", AudioPick.pick(l, null).getId());
    }

    @Test
    public void bestBitrateInsideOriginalTrack() {
        List<AudioStream> l = new ArrayList<>();
        l.add(a("o48", MediaFormat.M4A, 48, "ar.4", AudioTrackType.ORIGINAL, "ar"));
        l.add(a("o128", MediaFormat.M4A, 128, "ar.4", AudioTrackType.ORIGINAL, "ar"));
        l.add(a("d256", MediaFormat.M4A, 256, "en.1", AudioTrackType.DUBBED, "en"));
        assertEquals("o128", AudioPick.pick(l, null).getId());
    }

    @Test
    public void manualChoiceWins() {
        List<AudioStream> l = new ArrayList<>();
        l.add(a("dub", MediaFormat.M4A, 256, "en.1", AudioTrackType.DUBBED, "en"));
        l.add(a("orig", MediaFormat.M4A, 128, "ar.4", AudioTrackType.ORIGINAL, "ar"));
        assertEquals("dub", AudioPick.pick(l, "en.1").getId());
        assertEquals("orig", AudioPick.pick(l, "gone").getId());
    }

    @Test
    public void nonM4aIgnoredAndEmptyIsNull() {
        List<AudioStream> l = new ArrayList<>();
        l.add(a("webm", MediaFormat.WEBMA, 160, null, null, null));
        assertNull(AudioPick.pick(l, null));
        assertNull(AudioPick.pick(new ArrayList<AudioStream>(), null));
        assertNull(AudioPick.pick(null, null));
    }

    @Test
    public void trackListHasOneEntryPerTrack() {
        List<AudioStream> l = new ArrayList<>();
        l.add(a("o1", MediaFormat.M4A, 48, "ar.4", AudioTrackType.ORIGINAL, "ar"));
        l.add(a("o2", MediaFormat.M4A, 128, "ar.4", AudioTrackType.ORIGINAL, "ar"));
        l.add(a("d1", MediaFormat.M4A, 128, "en.1", AudioTrackType.DUBBED, "en"));
        assertEquals(2, AudioPick.tracks(l).size());
    }
}
