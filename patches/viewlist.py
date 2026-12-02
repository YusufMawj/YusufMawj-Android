import sys
P = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(P, encoding="utf-8").read()
def rep(old, new):
    global s
    if s.count(old) != 1:
        print("PATCHFAIL", repr(old[:70]), s.count(old)); sys.exit(1)
    s = s.replace(old, new)

# 1. activity fields
rep("    private final List<Vid> items = new ArrayList<>();\n",
    "    private final List<Vid> items = new ArrayList<>();\n    private final List<Vid> searchAll = new ArrayList<>();\n    private LinearLayout sortBar;\n    private Button bSort;\n")

# 2. Vid.views field
rep("        boolean fresh;\n",
    "        boolean fresh;\n        long views = -1; // -1 = view count unavailable\n")

# 3. capture views from extractor items
rep("            v.when = it.getTextualUploadDate();\n",
    "            v.when = it.getTextualUploadDate();\n            try {\n                v.views = it.getViewCount();\n            } catch (Throwable ignored) {\n            }\n")

# 4. persist views
rep("            o.put(\"dur\", dur);\n",
    "            o.put(\"dur\", dur);\n            o.put(\"vw\", views);\n")
rep("            v.dur = o.optLong(\"dur\");\n",
    "            v.dur = o.optLong(\"dur\");\n            v.views = o.optLong(\"vw\", -1);\n")

# 5. sortBy + fmtViews helpers after dedupe
rep("            return new ArrayList<>(m.values());\n        }\n",
    """            return new ArrayList<>(m.values());
        }

        /** Sort mode: 0 keep source (relevance) order, 1 newest, 2 oldest, 3 most viewed, 4 least viewed. Unknown dates/views always go last. */
        static void sortBy(List<Vid> l, int mode) {
            if (mode == 1) {
                sortNewest(l);
                return;
            }
            if (mode < 2 || mode > 4) return;
            java.util.Collections.sort(l, (a, b) -> {
                if (mode == 2) {
                    if (a.ts == b.ts) return 0;
                    if (a.ts == 0) return 1;
                    if (b.ts == 0) return -1;
                    return a.ts < b.ts ? -1 : 1;
                }
                if (a.views == b.views) return 0;
                if (a.views < 0) return 1;
                if (b.views < 0) return -1;
                return mode == 3 ? Long.compare(b.views, a.views) : Long.compare(a.views, b.views);
            });
        }

        /** Abbreviated view count with label, English or Arabic by content language. */
        static String fmtViews(long v, boolean ar) {
            java.text.DecimalFormat df = new java.text.DecimalFormat("0.#", java.text.DecimalFormatSymbols.getInstance(Locale.US));
            if (v >= 1000000000L) return df.format(v / 1e9) + (ar ? " \\u0645\\u0644\\u064A\\u0627\\u0631 \\u0645\\u0634\\u0627\\u0647\\u062F\\u0629" : "B views");
            if (v >= 1000000L) return df.format(v / 1e6) + (ar ? " \\u0645\\u0644\\u064A\\u0648\\u0646 \\u0645\\u0634\\u0627\\u0647\\u062F\\u0629" : "M views");
            if (v >= 1000L) return df.format(v / 1e3) + (ar ? " \\u0623\\u0644\\u0641 \\u0645\\u0634\\u0627\\u0647\\u062F\\u0629" : "K views");
            return v + (ar ? " \\u0645\\u0634\\u0627\\u0647\\u062F\\u0629" : " views");
        }
""")

# 6. search results: keep relevance order in searchAll, apply current sort
rep("""                    items.clear();
                    items.addAll(vids(out));
                    listKind = "search";
                    adapter.notifyDataSetChanged();
                    status.setText(out.size() + " results");
""",
    """                    searchAll.clear();
                    searchAll.addAll(Vid.dedupe(vids(out)));
                    listKind = "search";
                    applySort();
                    status.setText(searchAll.size() + " results");
""")

# 7. sort bar UI before the list
rep("        list = new ListView(this);\n",
    """        sortBar = new LinearLayout(this);
        sortBar.setOrientation(LinearLayout.HORIZONTAL);
        sortBar.setVisibility(View.GONE);
        bSort = new Button(this);
        bSort.setAllCaps(false);
        bSort.setContentDescription("sort order");
        bSort.setOnClickListener(v -> showSortPicker());
        sortBar.addView(bSort, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(sortBar);
        chrome.add(sortBar);
        list = new ListView(this);
""")

# 8. hide sort bar on mode switches
rep("        mode = m;\n",
    "        mode = m;\n        refreshSortBar();\n")

# 9. hide sort bar when a kiosk list shows
rep("                    listKind = \"kiosk\";\n                    adapter.notifyDataSetChanged();\n",
    "                    listKind = \"kiosk\";\n                    adapter.notifyDataSetChanged();\n                    refreshSortBar();\n")

# 10. meta line with views
rep("            sub.setText(it.when == null ? \"\" : (upName.isEmpty() ? \"\" : \"  \\u2022  \") + it.when);\n",
    "            sub.setText(metaFor(it, upName.isEmpty()));\n")

# 11. sort/meta methods before ResultAdapter
rep("    private class ResultAdapter extends ArrayAdapter<Vid> {\n",
    """    private static final String[] SORT_LABELS = {"Most relevant / \\u0627\\u0644\\u0623\\u0643\\u062B\\u0631 \\u0635\\u0644\\u0629", "Newest first / \\u0627\\u0644\\u0623\\u062D\\u062F\\u062B \\u0623\\u0648\\u0644\\u0627\\u064B", "Oldest first / \\u0627\\u0644\\u0623\\u0642\\u062F\\u0645 \\u0623\\u0648\\u0644\\u0627\\u064B", "Most viewed / \\u0627\\u0644\\u0623\\u0643\\u062B\\u0631 \\u0645\\u0634\\u0627\\u0647\\u062F\\u0629", "Least viewed / \\u0627\\u0644\\u0623\\u0642\\u0644 \\u0645\\u0634\\u0627\\u0647\\u062F\\u0629"};

    private int sortMode() {
        return prefs.getInt("sort_mode", 1);
    }

    private void applySort() {
        List<Vid> srt = new ArrayList<>(searchAll);
        Vid.sortBy(srt, sortMode());
        items.clear();
        items.addAll(srt);
        adapter.notifyDataSetChanged();
        refreshSortBar();
    }

    private void refreshSortBar() {
        if (bSort == null || sortBar == null) return;
        boolean show = mode == 0 && "search".equals(listKind) && !searchAll.isEmpty();
        sortBar.setVisibility(show ? View.VISIBLE : View.GONE);
        bSort.setText("Sort / \\u062A\\u0631\\u062A\\u064A\\u0628: " + SORT_LABELS[sortMode()] + " \\u25BE");
    }

    private void showSortPicker() {
        new AlertDialog.Builder(this).setTitle("Sort results / \\u062A\\u0631\\u062A\\u064A\\u0628 \\u0627\\u0644\\u0646\\u062A\\u0627\\u0626\\u062C")
                .setItems(SORT_LABELS, (d, w) -> {
                    prefs.edit().putInt("sort_mode", w).apply();
                    applySort();
                }).show();
    }

    /** Meta line: "125K views  \\u2022  3 days ago"; views hidden when unavailable. */
    private String metaFor(Vid it, boolean noUploader) {
        StringBuilder sb = new StringBuilder();
        if (it.views >= 0) sb.append(Vid.fmtViews(it.views, "ar".equals(contentLang())));
        if (it.when != null && !it.when.isEmpty()) {
            if (sb.length() > 0) sb.append("  \\u2022  ");
            sb.append(it.when);
        }
        if (sb.length() == 0) return "";
        return noUploader ? sb.toString() : "  \\u2022  " + sb;
    }

    private class ResultAdapter extends ArrayAdapter<Vid> {
""")

open(P, "w", encoding="utf-8").write(s)

T = "app/src/androidTest/java/com/yusufmawj/app/SortViewsTest.java"
open(T, "w", encoding="utf-8").write('''package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class SortViewsTest {

    private static MainActivity.Vid v(String url, long ts, long views) {
        MainActivity.Vid x = new MainActivity.Vid();
        x.url = url;
        x.name = url;
        x.ts = ts;
        x.views = views;
        return x;
    }

    private static String order(List<MainActivity.Vid> l) {
        StringBuilder sb = new StringBuilder();
        for (MainActivity.Vid x : l) sb.append(x.url);
        return sb.toString();
    }

    @Test
    public void newestFirstUnknownLast() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("a", 100, 5));
        l.add(v("b", 0, 5));
        l.add(v("c", 300, 5));
        MainActivity.Vid.sortBy(l, 1);
        assertEquals("cab", order(l));
    }

    @Test
    public void oldestFirstUnknownLast() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("c", 300, 5));
        l.add(v("b", 0, 5));
        l.add(v("a", 100, 5));
        MainActivity.Vid.sortBy(l, 2);
        assertEquals("acb", order(l));
    }

    @Test
    public void mostViewedUnknownLast() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("a", 1, 50));
        l.add(v("b", 1, -1));
        l.add(v("c", 1, 9000));
        MainActivity.Vid.sortBy(l, 3);
        assertEquals("cab", order(l));
    }

    @Test
    public void leastViewedUnknownLast() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("c", 1, 9000));
        l.add(v("b", 1, -1));
        l.add(v("a", 1, 50));
        MainActivity.Vid.sortBy(l, 4);
        assertEquals("acb", order(l));
    }

    @Test
    public void relevanceKeepsSourceOrder() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("b", 1, 5));
        l.add(v("a", 9, 99999));
        MainActivity.Vid.sortBy(l, 0);
        assertEquals("ba", order(l));
    }

    @Test
    public void viewsFormatting() {
        assertEquals("1.2K views", MainActivity.Vid.fmtViews(1234, false));
        assertEquals("3M views", MainActivity.Vid.fmtViews(3000000, false));
        assertEquals("2.5B views", MainActivity.Vid.fmtViews(2500000000L, false));
        assertEquals("900 views", MainActivity.Vid.fmtViews(900, false));
        assertEquals("0 views", MainActivity.Vid.fmtViews(0, false));
        assertTrue(MainActivity.Vid.fmtViews(1500, true).contains("\\u0623\\u0644\\u0641"));
        assertTrue(MainActivity.Vid.fmtViews(2000000, true).contains("\\u0645\\u0644\\u064A\\u0648\\u0646"));
        assertTrue(MainActivity.Vid.fmtViews(10, true).contains("\\u0645\\u0634\\u0627\\u0647\\u062F\\u0629"));
    }

    @Test
    public void viewsSurviveJsonRoundTrip() throws Exception {
        MainActivity.Vid y = MainActivity.Vid.from(v("u", 1, 42000).toJson());
        assertEquals(42000, y.views);
        MainActivity.Vid z = MainActivity.Vid.from(v("u2", 1, -1).toJson());
        assertEquals(-1, z.views);
    }

    @Test
    public void dedupeKeepsFirstOccurrence() {
        List<MainActivity.Vid> l = new ArrayList<>();
        l.add(v("x", 1, 5));
        l.add(v("y", 1, 6));
        l.add(v("x", 2, 7));
        List<MainActivity.Vid> r = MainActivity.Vid.dedupe(l);
        assertEquals(2, r.size());
        assertEquals(5, r.get(0).views);
    }
}
''')
print("PATCHED OK", len(s))
