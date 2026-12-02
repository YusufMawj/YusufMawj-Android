import re, sys
p = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(p, encoding="utf-8").read()

def rep(old, new):
    global s
    if s.count(old) != 1:
        print("PATCHFAIL count=%d for %r" % (s.count(old), old[:60])); sys.exit(1)
    s = s.replace(old, new)

# 1. retry button, created after the tab bar
rep("""        root.addView(liveTabs);
        chrome.add(liveTabs);
""", """        root.addView(liveTabs);
        chrome.add(liveTabs);
        retryBtn = new Button(this);
        retryBtn.setText("Retry / \\u0625\\u0639\\u0627\\u062F\\u0629 \\u0627\\u0644\\u0645\\u062D\\u0627\\u0648\\u0644\\u0629");
        retryBtn.setVisibility(View.GONE);
        retryBtn.setOnClickListener(v -> {
            if (lastKioskId != null) loadKiosk(lastKioskId, lastKioskLabel);
        });
        root.addView(retryBtn);
        chrome.add(retryBtn);
""")
rep("    private LinearLayout liveTabs;\n", "    private LinearLayout liveTabs;\n    private Button retryBtn;\n    private String lastKioskId, lastKioskLabel;\n    private int kioskReq = 0;\n")
rep("""        mode = m;
        if (liveTabs != null) liveTabs.setVisibility(View.GONE);
""", """        mode = m;
        kioskReq++;
        if (liveTabs != null) liveTabs.setVisibility(View.GONE);
        if (retryBtn != null) retryBtn.setVisibility(View.GONE);
""")

# 2. new loadKiosk
a = s.index("    private void loadKiosk(final String id, final String label) {")
b = s.index("    private static final String CATALOG_URL")
new = '''    private boolean online() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Throwable e) {
            return true;
        }
    }

    private List<StreamInfoItem> kioskItems(String id) throws Exception {
        org.schabi.newpipe.extractor.kiosk.KioskExtractor<?> ke =
                ServiceList.YouTube.getKioskList().getExtractorById(id, null);
        ke.fetchPage();
        List<StreamInfoItem> out = new ArrayList<>();
        for (InfoItem it : ke.getInitialPage().getItems()) {
            if (it instanceof StreamInfoItem) out.add((StreamInfoItem) it);
        }
        return out;
    }

    private List<StreamInfoItem> searchItems(String q, String filter) throws Exception {
        SearchInfo si = SearchInfo.getInfo(ServiceList.YouTube,
                ServiceList.YouTube.getSearchQHFactory().fromQuery(q, Collections.singletonList(filter), ""));
        List<StreamInfoItem> out = new ArrayList<>();
        for (InfoItem it : si.getRelatedItems()) {
            if (it instanceof StreamInfoItem) out.add((StreamInfoItem) it);
        }
        return out;
    }

    /** Loads a YouTube kiosk. YouTube retired its Trending page and the Music trends list is empty, so those two fall back to a labelled search. */
    private void loadKiosk(final String id, final String label) {
        setModeQuiet(0);
        lastKioskId = id;
        lastKioskLabel = label;
        final int req = kioskReq;
        if (liveTabs != null) liveTabs.setVisibility(View.VISIBLE);
        items.clear();
        adapter.notifyDataSetChanged();
        status.setText("Loading " + label + "...");
        if (!online()) {
            status.setText("Offline: no internet connection. Check the connection and press Retry.");
            retryBtn.setVisibility(View.VISIBLE);
            return;
        }
        io.execute(() -> {
            try {
                List<StreamInfoItem> out = new ArrayList<>();
                String note = "";
                try {
                    out = kioskItems(id);
                } catch (Throwable e) {
                    android.util.Log.w("Mawj", "kiosk " + id + " failed: " + e);
                    if (!"Trending".equals(id) && !"trending_music".equals(id)) throw e;
                }
                if (out.isEmpty() && ("Trending".equals(id) || "trending_music".equals(id))) {
                    android.util.Log.w("Mawj", "kiosk " + id + " is empty on YouTube, using search fallback");
                    if ("Trending".equals(id)) {
                        out = searchItems("trending now", YoutubeSearchQueryHandlerFactory.VIDEOS);
                    } else {
                        out = searchItems("top music hits this week", YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS);
                        if (out.isEmpty()) out = searchItems("top music hits this week", YoutubeSearchQueryHandlerFactory.VIDEOS);
                    }
                    note = " (search-based: YouTube no longer publishes this list)";
                }
                java.util.LinkedHashMap<String, StreamInfoItem> uniq = new java.util.LinkedHashMap<>();
                for (StreamInfoItem it : out) {
                    if (!uniq.containsKey(it.getUrl())) uniq.put(it.getUrl(), it);
                }
                final List<StreamInfoItem> fin = new ArrayList<>(uniq.values());
                final String fnote = note;
                runOnUiThread(() -> {
                    if (req != kioskReq) return;
                    items.clear();
                    items.addAll(vids(fin));
                    listKind = "kiosk";
                    adapter.notifyDataSetChanged();
                    if (fin.isEmpty()) {
                        status.setText(label + ": YouTube returned no videos for this list (not a connection error). Press Retry.");
                        retryBtn.setVisibility(View.VISIBLE);
                    } else {
                        status.setText(label + ": " + fin.size() + " videos" + fnote);
                        retryBtn.setVisibility(View.GONE);
                    }
                });
            } catch (Throwable e) {
                android.util.Log.w("Mawj", "kiosk " + id + " error: " + e);
                runOnUiThread(() -> {
                    if (req != kioskReq) return;
                    items.clear();
                    adapter.notifyDataSetChanged();
                    status.setText((online() ? label + " could not be loaded (YouTube or network error). " : "Offline: no internet connection. ") + "Press Retry.");
                    retryBtn.setVisibility(View.VISIBLE);
                });
            }
        });
    }

'''
s = s[:a] + new + s[b:]
open(p, "w", encoding="utf-8").write(s)
print("PATCHED OK")
