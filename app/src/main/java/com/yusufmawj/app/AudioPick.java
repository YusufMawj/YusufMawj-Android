package com.yusufmawj.app;

import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.AudioTrackType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/**
 * Chooses the audio stream. The language of captions never takes part: only the audio
 * track's own metadata does. Default = the original track, never a dub or an audio description.
 */
public final class AudioPick {
    private AudioPick() {
    }

    private static AudioStream best(List<AudioStream> l) {
        AudioStream b = null;
        for (AudioStream a : l) {
            if (b == null || a.getAverageBitrate() > b.getAverageBitrate()) b = a;
        }
        return b;
    }

    /** m4a streams only. chosenTrackId (may be null) is a manual user choice. Returns null if none. */
    public static AudioStream pick(List<AudioStream> all, String chosenTrackId) {
        if (all == null) return null;
        List<AudioStream> m4a = new ArrayList<>();
        for (AudioStream a : all) {
            if (a.getFormat() == MediaFormat.M4A) m4a.add(a);
        }
        if (m4a.isEmpty()) return null;
        if (chosenTrackId != null) {
            List<AudioStream> chosen = new ArrayList<>();
            for (AudioStream a : m4a) {
                if (chosenTrackId.equals(a.getAudioTrackId())) chosen.add(a);
            }
            if (!chosen.isEmpty()) return best(chosen);
        }
        List<AudioStream> original = new ArrayList<>();
        List<AudioStream> untyped = new ArrayList<>();
        List<AudioStream> notDubOrDesc = new ArrayList<>();
        for (AudioStream a : m4a) {
            AudioTrackType t = a.getAudioTrackType();
            if (t == AudioTrackType.ORIGINAL) original.add(a);
            else if (t == null) untyped.add(a);
            if (t != AudioTrackType.DUBBED && t != AudioTrackType.DESCRIPTIVE) notDubOrDesc.add(a);
        }
        if (!original.isEmpty()) return best(original);
        if (!untyped.isEmpty()) return best(untyped);
        if (!notDubOrDesc.isEmpty()) return best(notDubOrDesc);
        return best(m4a);
    }

    /** Short description of a stream's track for the status line. */
    public static String label(AudioStream a) {
        if (a == null) return "none";
        String lang = a.getAudioLocale() != null ? a.getAudioLocale().toLanguageTag() : "lang?";
        String type = a.getAudioTrackType() != null ? a.getAudioTrackType().name().toLowerCase(Locale.ROOT) : "type?";
        return lang + "/" + type;
    }

    /** One entry per distinct audio track id (m4a only): trackId -> readable label. */
    public static LinkedHashMap<String, String> tracks(List<AudioStream> all) {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        if (all == null) return m;
        for (AudioStream a : all) {
            if (a.getFormat() != MediaFormat.M4A) continue;
            String id = a.getAudioTrackId();
            if (id == null || m.containsKey(id)) continue;
            String name = a.getAudioTrackName() != null ? a.getAudioTrackName() : id;
            m.put(id, name + " (" + label(a) + ")");
        }
        return m;
    }
}
