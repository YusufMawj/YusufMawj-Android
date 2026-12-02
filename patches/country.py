import sys
P = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(P, encoding="utf-8").read()
def rep(old, new):
    global s
    if s.count(old) != 1:
        print("PATCHFAIL", old[:70], s.count(old)); sys.exit(1)
    s = s.replace(old, new)

rep("    private String lastKioskId, lastKioskLabel;\n",
    "    private String lastKioskId, lastKioskLabel;\n    private Button ccBtn;\n")

rep("        root.addView(liveTabs);\n",
"""        ccBtn = new Button(this);
        ccBtn.setAllCaps(false);
        ccBtn.setTextSize(12);
        ccBtn.setTextColor(Color.WHITE);
        ccBtn.setBackgroundColor(Color.parseColor("#7F0000"));
        ccBtn.setContentDescription("country selector");
        ccBtn.setOnClickListener(v -> showCountryPicker(() -> {
            if (lastKioskId != null) loadKiosk(lastKioskId, lastKioskLabel);
        }));
        refreshCc();
        liveTabs.addView(ccBtn, new LinearLayout.LayoutParams(0, -2, 1.1f));
        root.addView(liveTabs);
""")

old_pick = s[s.index("    private void showCountryPicker() {"):]
old_pick = old_pick[:old_pick.index("        }).show();\n    }\n") + len("        }).show();\n    }\n")]
new_pick = """    private String ccName(String code) {
        String en = new Locale("", code).getDisplayCountry(Locale.ENGLISH);
        String ar = new Locale("", code).getDisplayCountry(new Locale("ar"));
        if (en == null || en.isEmpty()) en = code;
        if (ar == null || ar.isEmpty() || ar.equals(en)) return en;
        return en + " / " + ar;
    }

    private String ccNameForQuery() {
        String n = new Locale("", contentCountry()).getDisplayCountry("ar".equals(contentLang()) ? new Locale("ar") : Locale.ENGLISH);
        return (n == null || n.isEmpty()) ? contentCountry() : n;
    }

    private void refreshCc() {
        if (ccBtn != null) ccBtn.setText("\\uD83C\\uDF10 " + contentCountry() + " \\u25BE");
    }

    private void showCountryPicker() {
        showCountryPicker(null);
    }

    private void showCountryPicker(final Runnable after) {
        String[] names = new String[COUNTRIES.length];
        for (int i = 0; i < names.length; i++) {
            String mark = COUNTRIES[i][0].equals(contentCountry()) ? "\\u2714 " : "";
            names[i] = mark + ccName(COUNTRIES[i][0]) + " (" + COUNTRIES[i][0] + ")";
        }
        new AlertDialog.Builder(this).setTitle("Country / \\u0627\\u0644\\u062F\\u0648\\u0644\\u0629").setItems(names, (d, w) -> {
            prefs.edit().putString("cc", COUNTRIES[w][0]).apply();
            applyContentLocale();
            refreshCc();
            if (after != null) after.run();
            else Toast.makeText(this, "Content country: " + ccName(COUNTRIES[w][0]) + ". Reload Trending / Live / search.", Toast.LENGTH_LONG).show();
        }).show();
    }
"""
rep(old_pick, new_pick)

rep('out = searchItems("trending now", YoutubeSearchQueryHandlerFactory.VIDEOS);',
    'out = searchItems("ar".equals(contentLang()) ? "\\u0627\\u0644\\u0623\\u0643\\u062B\\u0631 \\u0645\\u0634\\u0627\\u0647\\u062F\\u0629 \\u0641\\u064A " + ccNameForQuery() : "trending in " + ccNameForQuery(), YoutubeSearchQueryHandlerFactory.VIDEOS);')
rep('out = searchItems("top music hits this week", YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS);',
    'final String mq = "ar".equals(contentLang()) ? "\\u0623\\u063A\\u0627\\u0646\\u064A \\u062A\\u0631\\u0646\\u062F " + ccNameForQuery() : "top music hits " + ccNameForQuery();\n                        out = searchItems(mq, YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS);')
rep('if (out.isEmpty()) out = searchItems("top music hits this week", YoutubeSearchQueryHandlerFactory.VIDEOS);',
    'if (out.isEmpty()) out = searchItems(mq, YoutubeSearchQueryHandlerFactory.VIDEOS);')
rep('note = " (search-based: YouTube no longer publishes this list)";',
    'note = " (search-based for " + contentCountry() + ", not official YouTube trending: YouTube no longer publishes this list)";')
rep('status.setText(label + ": " + fin.size() + " videos" + fnote);',
    'status.setText(label + ": " + fin.size() + " videos | Country: " + ccName(contentCountry()) + " (" + contentCountry() + ")" + fnote);')
rep('status.setText(label + ": YouTube returned no videos for this list (not a connection error). Press Retry.");',
    'status.setText(label + ": YouTube returned no videos for " + ccName(contentCountry()) + " (not a connection error). Press Retry or choose another country.");')
open(P, "w", encoding="utf-8").write(s)
print("COUNTRY OK")
