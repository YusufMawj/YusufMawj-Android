import sys
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(M, encoding="utf-8").read()
old = '''        StringBuilder sb = new StringBuilder();
        if (it.views >= 0) sb.append(Vid.fmtViews(it.views, "ar".equals(contentLang())));
        if (it.when != null && !it.when.isEmpty()) {
            if (sb.length() > 0) sb.append("  \\u2022  ");
            sb.append(it.when);
        }'''
new = '''        StringBuilder sb = new StringBuilder();
        androidx.core.text.BidiFormatter bf = androidx.core.text.BidiFormatter.getInstance("ar".equals(contentLang()));
        if (it.views >= 0) sb.append(bf.unicodeWrap(Vid.fmtViews(it.views, "ar".equals(contentLang()))));
        if (it.when != null && !it.when.isEmpty()) {
            if (sb.length() > 0) sb.append("  \\u2022  ");
            sb.append(bf.unicodeWrap(it.when));
        }'''
if s.count(old) != 1: print("PATCHFAIL meta"); sys.exit(1)
s = s.replace(old, new)
a = '            sub.setText(metaFor(it, upName.isEmpty()));'
if s.count(a) != 1: print("PATCHFAIL sub"); sys.exit(1)
s = s.replace(a, '            sub.setTextDirection("ar".equals(contentLang()) ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);\n' + a)
open(M, "w", encoding="utf-8").write(s)
print("dl24c applied")
