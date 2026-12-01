package com.yusufmawj.app;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts WebVTT / TTML / YouTube srv3 caption text to SubRip (.srt). Pure Java. */
public final class SrtConverter {
    private SrtConverter() {
    }

    private static final Pattern TAGS = Pattern.compile("<[^>]*>");
    private static final Pattern TTML_P = Pattern.compile("<p\\b([^>]*)>(.*?)</p>", Pattern.DOTALL);

    /** Returns SRT text, or an empty string when no cues were found. */
    public static String convert(String content, String suffix) {
        if (content == null) return "";
        String s = content.replace("\r\n", "\n").replace("\r", "\n");
        if (s.startsWith("\uFEFF")) s = s.substring(1);
        String sfx = suffix == null ? "" : suffix.toLowerCase();
        if (sfx.equals("srt")) return s;
        if (sfx.equals("vtt") || s.trim().startsWith("WEBVTT")) return fromVtt(s);
        return fromTtml(s);
    }

    static long parseClock(String t) {
        t = t.trim();
        if (t.endsWith("ms")) return (long) Double.parseDouble(t.substring(0, t.length() - 2));
        if (t.endsWith("s") && !t.contains(":")) return Math.round(Double.parseDouble(t.substring(0, t.length() - 1)) * 1000);
        String[] p = t.replace(',', '.').split(":");
        double sec = 0;
        for (String x : p) sec = sec * 60 + Double.parseDouble(x);
        return Math.round(sec * 1000);
    }

    static String stamp(long ms) {
        if (ms < 0) ms = 0;
        long h = ms / 3600000;
        long m = (ms / 60000) % 60;
        long s = (ms / 1000) % 60;
        long r = ms % 1000;
        return String.format(java.util.Locale.US, "%02d:%02d:%02d,%03d", h, m, s, r);
    }

    static String unescape(String t) {
        Matcher m = Pattern.compile("&#(x?)([0-9a-fA-F]+);").matcher(t);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            int cp = Integer.parseInt(m.group(2), m.group(1).isEmpty() ? 10 : 16);
            m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(cp))));
        }
        m.appendTail(sb);
        return sb.toString().replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&apos;", "'").replace("&nbsp;", " ").replace("&amp;", "&");
    }

    private static String emit(List<String[]> cues) {
        StringBuilder out = new StringBuilder();
        int n = 1;
        for (String[] c : cues) {
            out.append(n++).append('\n').append(c[0]).append(" --> ").append(c[1]).append('\n').append(c[2]).append("\n\n");
        }
        return out.toString();
    }

    public static String fromVtt(String s) {
        List<String[]> cues = new ArrayList<>();
        for (String block : s.split("\n\n+")) {
            String[] lines = block.split("\n");
            int ti = -1;
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].contains("-->")) {
                    ti = i;
                    break;
                }
            }
            if (ti < 0) continue;
            try {
                String[] se = lines[ti].split("-->");
                String a = se[0].trim();
                String b = se[1].trim().split("\\s+")[0];
                StringBuilder text = new StringBuilder();
                for (int i = ti + 1; i < lines.length; i++) {
                    String l = unescape(TAGS.matcher(lines[i]).replaceAll("")).trim();
                    if (l.isEmpty()) continue;
                    if (text.length() > 0) text.append('\n');
                    text.append(l);
                }
                if (text.length() == 0) continue;
                cues.add(new String[]{stamp(parseClock(a)), stamp(parseClock(b)), text.toString()});
            } catch (RuntimeException ignored) {
            }
        }
        return emit(cues);
    }

    private static String attr(String attrs, String name) {
        Matcher m = Pattern.compile("(?:^|\\s)" + name + "=\"([^\"]*)\"").matcher(attrs);
        return m.find() ? m.group(1) : null;
    }

    public static String fromTtml(String s) {
        List<String[]> cues = new ArrayList<>();
        Matcher m = TTML_P.matcher(s);
        while (m.find()) {
            try {
                String at = m.group(1);
                long start, end;
                String bg = attr(at, "begin");
                if (bg != null) {
                    start = parseClock(bg);
                    String en = attr(at, "end");
                    String du = attr(at, "dur");
                    end = en != null ? parseClock(en) : start + (du != null ? parseClock(du) : 2000);
                } else {
                    String t = attr(at, "t");
                    String d = attr(at, "d");
                    if (t == null) continue;
                    start = Long.parseLong(t);
                    end = start + (d == null ? 2000 : Long.parseLong(d));
                }
                String body = m.group(2).replaceAll("<br\\s*/?>", "\n");
                String text = unescape(TAGS.matcher(body).replaceAll("")).trim();
                if (text.isEmpty()) continue;
                cues.add(new String[]{stamp(start), stamp(end), text});
            } catch (RuntimeException ignored) {
            }
        }
        return emit(cues);
    }
}
