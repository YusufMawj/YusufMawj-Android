package com.yusufmawj.app;

import java.io.File;
import java.io.FileWriter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;

/** Network probe, never fails: records which audio tracks real Arabic news videos expose. */
public class AudioProbeTest {
    @Test
    public void probeRealAudioTracks() throws Exception {
        StringBuilder out = new StringBuilder();
        try {
            NewPipe.init(new AppDownloader(), new Localization("ar", "SA"));
            String[][] chans = {{"AlArabiya", "UCahpxixMCwoANAftn6IxkTg"}, {"BBCArabic", "UCelk6aHijZq-GJBBB9YpReA"}};
            for (String[] c : chans) {
                try {
                    okhttp3.Response r = new okhttp3.OkHttpClient().newCall(new okhttp3.Request.Builder()
                            .url("https://www.youtube.com/feeds/videos.xml?channel_id=" + c[1]).build()).execute();
                    String xml = r.body().string();
                    Matcher m = Pattern.compile("<yt:videoId>([^<]+)</yt:videoId>").matcher(xml);
                    int n = 0;
                    while (m.find() && n < 2) {
                        n++;
                        String vid = m.group(1);
                        try {
                            StreamInfo s = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=" + vid);
                            out.append(c[0]).append(' ').append(vid).append(" audioStreams=").append(s.getAudioStreams().size())
                                    .append(" subs=").append(s.getSubtitles() == null ? 0 : s.getSubtitles().size()).append('\n');
                            java.util.Set<String> seen = new java.util.LinkedHashSet<>();
                            for (AudioStream a : s.getAudioStreams()) {
                                seen.add(a.getFormat() + " " + AudioPick.label(a) + " id=" + a.getAudioTrackId());
                            }
                            for (String x : seen) out.append("   ").append(x).append('\n');
                            AudioStream p = AudioPick.pick(s.getAudioStreams(), null);
                            out.append("   PICK ").append(AudioPick.label(p)).append('\n');
                        } catch (Throwable e) {
                            out.append(c[0]).append(' ').append(vid).append(" stream failed: ").append(e).append('\n');
                        }
                    }
                } catch (Throwable e) {
                    out.append(c[0]).append(" feed failed: ").append(e).append('\n');
                }
            }
        } catch (Throwable e) {
            out.append("probe failed: ").append(e).append('\n');
        }
        File f = new File("build/probe.txt");
        f.getParentFile().mkdirs();
        try (FileWriter w = new FileWriter(f)) {
            w.write(out.toString());
        }
    }
}
