package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SrtConverterTest {
    @Test
    public void vttToSrt() {
        String vtt = "WEBVTT\nKind: captions\n\n00:00:01.000 --> 00:00:03.500 align:start\nhello <c>world</c>\n\n00:01:02.250 --> 00:01:04.000\nsecond &amp; last\nline two\n";
        String srt = SrtConverter.convert(vtt, "vtt");
        assertEquals("1\n00:00:01,000 --> 00:00:03,500\nhello world\n\n2\n00:01:02,250 --> 00:01:04,000\nsecond & last\nline two\n\n", srt);
    }

    @Test
    public void shortVttTimestamps() {
        String srt = SrtConverter.convert("WEBVTT\n\n01:02.500 --> 01:03.000\nhi\n", "vtt");
        assertTrue(srt.contains("00:01:02,500 --> 00:01:03,000"));
    }

    @Test
    public void ttmlToSrt() {
        String t = "<tt><body><div><p begin=\"00:00:01.000\" end=\"00:00:02.500\">one<br/>two</p><p begin=\"3.5s\" end=\"4s\">it&#39;s</p></div></body></tt>";
        String srt = SrtConverter.convert(t, "ttml");
        assertEquals("1\n00:00:01,000 --> 00:00:02,500\none\ntwo\n\n2\n00:00:03,500 --> 00:00:04,000\nit's\n\n", srt);
    }

    @Test
    public void srv3ToSrt() {
        String t = "<timedtext><body><p t=\"1000\" d=\"1500\"><s>hi</s> <s>there</s></p></body></timedtext>";
        assertEquals("1\n00:00:01,000 --> 00:00:02,500\nhi there\n\n", SrtConverter.convert(t, "srv3"));
    }

    @Test
    public void emptyWhenNoCues() {
        assertEquals("", SrtConverter.convert("garbage", "vtt"));
    }
}
